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
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Step 2: Instantiation — inject YAML parameter values into a parameterized DMN.
 *
 * <p><b>Fix log:</b></p>
 * <ul>
 *   <li>Removed substitution from {@code InputExpression}. That text holds the
 *       <em>variable name</em> (e.g. {@code dailyCap}, {@code cbiDailyCap}) which
 *       must be resolved from DMNContext at runtime — substituting it into a
 *       literal number breaks semantics and produces wrong analysis results.</li>
 *   <li>Added extraction of the {@code regulatory} section from product YAML
 *       (cbiDailyCap, shaparakPosCap, shaparakOnlineCap, staticPinCap, minAge,
 *       shahabRequired) so that {@code 70_regulatory_check.dmn} rule entries
 *       like {@code > cbiDailyCap} become concrete {@code > 400000000} and can
 *       be analyzed by {@code DMNDTAnalyser}.</li>
 *   <li>Substitution happens on word boundaries with longest-key-first ordering
 *       to avoid partial replacements (e.g. {@code cap_ATM} vs {@code cap_ATM_DAILY}).</li>
 * </ul>
 */
@Service
public class DmnInstantiator {

    private static final Logger log = LoggerFactory.getLogger(DmnInstantiator.class);
    private final ObjectMapper yamlMapper = new ObjectMapper(new YAMLFactory());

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
        // Preserve the original filename: dependent DMN imports resolve locationURI relative to this directory.\n        String outName = dmnPath.getFileName().toString();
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

    /**
     * Only rule input entries (conditions) are substituted.
     * Input expressions are variable names resolved from DMNContext — leave them intact.
     */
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

    private Map<String, Object> extractParameters(ProductConfig config) {
        Map<String, Object> params = new HashMap<>();

        if (config.getLimitRules() != null) {
            for (LimitRule r : config.getLimitRules()) {
                Long capTotal = r.capTotalAsLong();
                Long capPerTxn = r.capPerTxnAsLong();
                Long capCount = r.capCountAsLong();

                if (r.getChannel() != null && capTotal != null && capTotal >= 0) {
                    params.put("cap_" + r.getChannel(), capTotal);
                }
                if (r.getChannel() != null && capPerTxn != null && capPerTxn >= 0) {
                    params.put("cap_txn_" + r.getChannel(), capPerTxn);
                }
                if ("D".equalsIgnoreCase(r.getPeriod()) && r.getChannel() != null
                        && capTotal != null && capTotal >= 0) {
                    params.put("cap_DAILY_" + r.getChannel(), capTotal);
                }
                if (r.getChannel() != null && capCount != null && capCount >= 0) {
                    params.put("cap_count_" + r.getChannel(), capCount);
                }
            }
        }

        // Regulatory thresholds (used by 70_regulatory_check.dmn InputEntries)
        if (config.getRegulatory() != null) {
            config.getRegulatory().forEach((k, v) -> {
                if (v != null) params.put(k, v);
            });
        }

        return params;
    }
}