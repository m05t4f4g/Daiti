package isc.card.dmn.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import isc.card.dmn.model.LimitRule;
import isc.card.dmn.model.ProductConfig;
import org.kie.dmn.api.marshalling.DMNMarshaller;
import org.kie.dmn.backend.marshalling.v1x.DMNMarshallerFactory;
import org.kie.dmn.model.api.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * گام ۲: Instantiation — تزریق مقادیر YAML به DMN پارامتریک.
 *
 * <p>تغییرات کلیدی نسبت به نسخهٔ قبل:</p>
 * <ul>
 *   <li>مقادیر رگولاتوری از {@code caps.yaml} + {@code regulatoryOverrides} محصول
 *       محاسبه می‌شوند (به‌جای خواندن {@code regulatory:} block که از product YAML حذف شد).</li>
 *   <li>overrideها فقط در صورت داشتن تأییدیه و منقضی‌نشدن اعمال می‌شوند.</li>
 *   <li>پارامترهای {@code cap_<channel>} برای {@code channel=INTERNET} تولید می‌شوند
 *       (نام‌گذاری کانونیک یکسان).</li>
 * </ul>
 */
@Service
public class DmnInstantiator {

    private static final Logger log = LoggerFactory.getLogger(DmnInstantiator.class);
    private final ObjectMapper yamlMapper = new ObjectMapper(new YAMLFactory());

    @Value("${dmn.model.base-path}")
    private String basePath;

    public ProductConfig loadProductConfig(Path yamlPath) throws IOException {
        return yamlMapper.readValue(yamlPath.toFile(), ProductConfig.class);
    }

    public File instantiateDmn(Path dmnPath, ProductConfig config, Path outputDir) throws IOException {
        DMNMarshaller marshaller = DMNMarshallerFactory.newDefaultMarshaller();
        Definitions definitions;
        try (Reader reader = Files.newBufferedReader(dmnPath)) {
            definitions = marshaller.unmarshal(reader);
        }

        Map<String, Object> params = extractParameters(config);
        log.info("Instantiation parameters for {}: {}", dmnPath.getFileName(), params);

        int tablesTouched = 0;
        for (DRGElement drg : definitions.getDrgElement()) {
            DecisionTable dt = extractDecisionTable(drg);
            if (dt != null) {
                substituteInDecisionTable(dt, params);
                tablesTouched++;
            }
        }

        Files.createDirectories(outputDir);
        String outName = dmnPath.getFileName().toString().replace(".dmn", "-concrete.dmn");
        File outFile = outputDir.resolve(outName).toFile();
        try (Writer writer = Files.newBufferedWriter(outFile.toPath())) {
            marshaller.marshal(definitions, writer);
        }

        log.info("Instantiated DMN written to {} ({} decision tables touched)", outFile, tablesTouched);
        return outFile;
    }

    private DecisionTable extractDecisionTable(DRGElement drg) {
        if (drg instanceof Decision decision && decision.getExpression() instanceof DecisionTable dt) {
            return dt;
        }
        if (drg instanceof BusinessKnowledgeModel bkm
                && bkm.getEncapsulatedLogic() != null
                && bkm.getEncapsulatedLogic().getExpression() instanceof DecisionTable dt) {
            return dt;
        }
        return null;
    }

    private void substituteInDecisionTable(DecisionTable dt, Map<String, Object> params) {
        for (DecisionRule rule : dt.getRule()) {
            for (UnaryTests ut : rule.getInputEntry()) {
                String original = ut.getText();
                if (original != null) {
                    String replaced = substituteText(original, params);
                    if (!original.equals(replaced)) {
                        ut.setText(replaced);
                    }
                }
            }
        }
    }

    private String substituteText(String text, Map<String, Object> params) {
        if (text == null || text.isBlank()) return text;
        String result = text;

        List<String> keys = new ArrayList<>(params.keySet());
        keys.sort((a, b) -> Integer.compare(b.length(), a.length()));

        for (String key : keys) {
            Pattern p = Pattern.compile("\\b" + Pattern.quote(key) + "\\b");
            Matcher m = p.matcher(result);
            String value = String.valueOf(params.get(key));
            result = m.replaceAll(Matcher.quoteReplacement(value));
        }
        return result;
    }

    private Map<String, Object> extractParameters(ProductConfig config) throws IOException {
        Map<String, Object> params = new HashMap<>();

        // ── ۱) پارامترهای limitRules ──
        if (config.getLimitRules() != null) {
            for (LimitRule r : config.getLimitRules()) {
                Long capTotal = r.capTotalAsLong();
                Long capPerTxn = r.capPerTxnAsLong();
                Long capCount = r.capCountAsLong();

                String channel = normalizeChannel(r.getChannel());
                if (channel != null && capTotal != null && capTotal >= 0) {
                    params.put("cap_" + channel, capTotal);
                }
                if (channel != null && capPerTxn != null && capPerTxn >= 0) {
                    params.put("cap_txn_" + channel, capPerTxn);
                }
                if ("D".equalsIgnoreCase(r.getPeriod()) && channel != null
                        && capTotal != null && capTotal >= 0) {
                    params.put("cap_DAILY_" + channel, capTotal);
                }
                if (channel != null && capCount != null && capCount >= 0) {
                    params.put("cap_count_" + channel, capCount);
                }
            }
        }

        // ── ۲) سقف‌های رگولاتوری مؤثر (caps.yaml + overrideهای محصول) ──
        Map<String, Object> effectiveCaps = computeEffectiveCaps(config);
        effectiveCaps.forEach((k, v) -> {
            if (v != null && (v instanceof Number || v instanceof Boolean)) {
                params.put(k, v);
            }
        });

        return params;
    }

    /**
     * نام‌گذاری کانونیک کانال: {@code INT} → {@code INTERNET}.
     */
    private String normalizeChannel(String channel) {
        if (channel == null) return null;
        return "INT".equalsIgnoreCase(channel) ? "INTERNET" : channel;
    }

    /**
     * محاسبهٔ سقف‌های مؤثر: caps.yaml پیش‌فرض + overrideهای محصول.
     */
    private Map<String, Object> computeEffectiveCaps(ProductConfig config) throws IOException {
        Map<String, Object> caps = new HashMap<>(loadCapsYaml());

        if (config.getRegulatoryOverrides() == null) return caps;

        for (Map<String, Object> ov : config.getRegulatoryOverrides()) {
            // اعتبارسنجی تأییدیه
            if (ov.get("approvedBy") == null || ov.get("approvalReference") == null) {
                continue;
            }
            // بررسی انقضا
            String expiresAt = ov.get("expiresAt") == null ? null : String.valueOf(ov.get("expiresAt"));
            if (expiresAt != null) {
                try {
                    if (LocalDate.parse(expiresAt).isBefore(LocalDate.now())) {
                        log.warn("[INSTANTIATOR] Skip expired override: check={}", ov.get("check"));
                        continue;
                    }
                } catch (Exception e) {
                    continue;
                }
            }

            String check = String.valueOf(ov.get("check"));
            Object approvedMax = ov.get("approvedMaximum");

            switch (check) {
                case "SHAPARAK_POS_PURCHASE"    -> caps.put("shaparakPosCap", approvedMax);
                case "SHAPARAK_ONLINE_PURCHASE" -> caps.put("shaparakOnlineCap", approvedMax);
                case "CBI_DAILY_PURCHASE"       -> caps.put("cbiDailyCap", approvedMax);
                case "CBI_DAILY_WITHDRAWAL"     -> caps.put("cbiDailyCap", approvedMax);
                case "STATIC_PIN"               -> caps.put("staticPinCap", approvedMax);
                default -> log.warn("[INSTANTIATOR] Unknown override check: {}", check);
            }
        }

        return caps;
    }

    private Map<String, Object> loadCapsYaml() throws IOException {
        Path capsFile = Path.of(basePath, "config", "regulatory", "caps.yaml");
        if (!Files.exists(capsFile)) {
            Map<String, Object> defaults = new HashMap<>();
            defaults.put("cbiDailyCap", 400_000_000L);
            defaults.put("shaparakPosCap", 200_000_000L);
            defaults.put("shaparakOnlineCap", 200_000_000L);
            defaults.put("staticPinCap", 500_000L);
            defaults.put("minAge", 7);
            defaults.put("shahabRequired", true);
            return defaults;
        }
        return yamlMapper.readValue(capsFile.toFile(), Map.class);
    }
}