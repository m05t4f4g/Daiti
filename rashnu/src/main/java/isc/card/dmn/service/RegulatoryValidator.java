package isc.card.dmn.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import isc.card.dmn.model.LimitRule;
import isc.card.dmn.model.ProductConfig;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;

/**
 * اعتبارسنج حاکمیتی: مقایسهٔ سقف‌های محصول با سقف‌های نهاد ناظر (بانک مرکزی / شاپرک).
 *
 * <p>مکانیزم override:</p>
 * <ul>
 *   <li>پیش‌فرض از {@code config/regulatory/caps.yaml} خوانده می‌شود.</li>
 *   <li>هر محصول می‌تواند در YAML خود {@code regulatoryOverrides} تعریف کند.</li>
 *   <li>override فقط در صورت داشتن {@code approvedBy} و {@code approvalReference} و
 *       منقضی‌نشدن {@code expiresAt} اعمال می‌شود.</li>
 *   <li>در صورت نبود override، سقف پیش‌فرض اعمال می‌شود.</li>
 * </ul>
 *
 * <p>بررسی‌های اعمال‌شده:</p>
 * <ul>
 *   <li>{@code SHAPARAK_POS_PURCHASE}        — خرید POS در برابر shaparakPosCap</li>
 *   <li>{@code SHAPARAK_ONLINE_PURCHASE}     — خرید INTERNET در برابر shaparakOnlineCap</li>
 *   <li>{@code CBI_DAILY_PURCHASE}           — مجموع خرید روزانه (channel=ALL) در برابر cbiDailyCap</li>
 *   <li>{@code CBI_DAILY_WITHDRAWAL}         — مجموع برداشت روزانه (channel=ALL) در برابر cbiDailyCap</li>
 * </ul>
 */
@Service
public class RegulatoryValidator {

    private static final Logger log = LoggerFactory.getLogger(RegulatoryValidator.class);

    @Value("${dmn.model.base-path}")
    private String basePath;

    private Map<String, Object> defaultCaps = new HashMap<>();

    @PostConstruct
    void loadCaps() throws IOException {
        Path capsFile = Path.of(basePath, "config", "regulatory", "caps.yaml");
        if (!Files.exists(capsFile)) {
            log.warn("caps.yaml not found at {} — using built-in defaults", capsFile);
            defaultCaps.put("cbiDailyCap", 400_000_000L);
            defaultCaps.put("shaparakPosCap", 200_000_000L);
            defaultCaps.put("shaparakOnlineCap", 200_000_000L);
            defaultCaps.put("staticPinCap", 500_000L);
            defaultCaps.put("minAge", 7);
            defaultCaps.put("shahabRequired", true);
            return;
        }
        ObjectMapper yamlMapper = new ObjectMapper(new YAMLFactory());
        defaultCaps = yamlMapper.readValue(capsFile.toFile(), Map.class);
        log.info("[REGULATORY_CAPS] Loaded defaults from {}: {}", capsFile, defaultCaps);
    }

    public List<String> validate(ProductConfig config) {
        List<String> violations = new ArrayList<>();
        if (config.getLimitRules() == null) return violations;

        // نقشهٔ overrideهای محصول
        Map<String, Map<String, Object>> overrides = new HashMap<>();
        if (config.getRegulatoryOverrides() != null) {
            for (Map<String, Object> ov : config.getRegulatoryOverrides()) {
                String checkName = String.valueOf(ov.get("check"));
                overrides.put(checkName, ov);
                log.info("[REG_OVERRIDE] Registered override check={} product={} approvedMaximum={} expiresAt={}",
                        checkName, config.getProductCode(),
                        ov.get("approvedMaximum"), ov.get("expiresAt"));
            }
        }

        long cbiDailyCap = asLong(defaultCaps.get("cbiDailyCap"), 400_000_000L);
        long shaparakPosCap = asLong(defaultCaps.get("shaparakPosCap"), 200_000_000L);
        long shaparakOnlineCap = asLong(defaultCaps.get("shaparakOnlineCap"), 200_000_000L);

        for (LimitRule r : config.getLimitRules()) {
            Long capTotal = r.capTotalAsLong();
            if (capTotal == null || capTotal < 0) continue;

            String txn = r.getTxnType() == null ? "" : r.getTxnType().toUpperCase();
            String channel = r.getChannel() == null ? "" : r.getChannel().toUpperCase();
            String scope = r.getScope() == null ? "" : r.getScope().toUpperCase();

            // ۱) SHAPARAK POS PURCHASE
            if ("PURCHASE".equals(txn) && "POS".equals(channel)) {
                long effectiveMax = effectiveMaximum("SHAPARAK_POS_PURCHASE", shaparakPosCap, overrides);
                if (capTotal > effectiveMax) {
                    violations.add("POS purchase cap " + capTotal
                            + " exceeds effective maximum " + effectiveMax
                            + " (check=SHAPARAK_POS_PURCHASE)");
                    log.warn("[REGULATORY_CHECK] VIOLATED check=SHAPARAK_POS_PURCHASE ruleId={} capTotal={} effectiveMax={}",
                            r.getRuleId(), capTotal, effectiveMax);
                } else {
                    log.info("[REGULATORY_CHECK] PASS check=SHAPARAK_POS_PURCHASE ruleId={} capTotal={} effectiveMax={}",
                            r.getRuleId(), capTotal, effectiveMax);
                }
            }

            // ۲) SHAPARAK ONLINE PURCHASE
            if ("PURCHASE".equals(txn) && "INTERNET".equals(channel)) {
                long effectiveMax = effectiveMaximum("SHAPARAK_ONLINE_PURCHASE", shaparakOnlineCap, overrides);
                if (capTotal > effectiveMax) {
                    violations.add("Online purchase cap " + capTotal
                            + " exceeds effective maximum " + effectiveMax
                            + " (check=SHAPARAK_ONLINE_PURCHASE)");
                    log.warn("[REGULATORY_CHECK] VIOLATED check=SHAPARAK_ONLINE_PURCHASE ruleId={} capTotal={} effectiveMax={}",
                            r.getRuleId(), capTotal, effectiveMax);
                } else {
                    log.info("[REGULATORY_CHECK] PASS check=SHAPARAK_ONLINE_PURCHASE ruleId={} capTotal={} effectiveMax={}",
                            r.getRuleId(), capTotal, effectiveMax);
                }
            }

            // ۳) CBI DAILY PURCHASE (مجموع خرید همهٔ کانال‌ها)
            if ("PURCHASE".equals(txn) && "ALL".equals(scope) && "ALL".equals(channel)) {
                long effectiveMax = effectiveMaximum("CBI_DAILY_PURCHASE", cbiDailyCap, overrides);
                if (capTotal > effectiveMax) {
                    violations.add("CBI daily purchase cap " + capTotal
                            + " exceeds effective maximum " + effectiveMax
                            + " (check=CBI_DAILY_PURCHASE)");
                    log.warn("[REGULATORY_CHECK] VIOLATED check=CBI_DAILY_PURCHASE ruleId={} capTotal={} effectiveMax={}",
                            r.getRuleId(), capTotal, effectiveMax);
                } else {
                    log.info("[REGULATORY_CHECK] PASS check=CBI_DAILY_PURCHASE ruleId={} capTotal={} effectiveMax={}",
                            r.getRuleId(), capTotal, effectiveMax);
                }
            }

            // ۴) CBI DAILY WITHDRAWAL (مجموع برداشت همهٔ کانال‌ها)
            if ("WITHDRAWAL".equals(txn) && "ALL".equals(scope) && "ALL".equals(channel)) {
                long effectiveMax = effectiveMaximum("CBI_DAILY_WITHDRAWAL", cbiDailyCap, overrides);
                if (capTotal > effectiveMax) {
                    violations.add("CBI daily withdrawal cap " + capTotal
                            + " exceeds effective maximum " + effectiveMax
                            + " (check=CBI_DAILY_WITHDRAWAL)");
                    log.warn("[REGULATORY_CHECK] VIOLATED check=CBI_DAILY_WITHDRAWAL ruleId={} capTotal={} effectiveMax={}",
                            r.getRuleId(), capTotal, effectiveMax);
                } else {
                    log.info("[REGULATORY_CHECK] PASS check=CBI_DAILY_WITHDRAWAL ruleId={} capTotal={} effectiveMax={}",
                            r.getRuleId(), capTotal, effectiveMax);
                }
            }
        }

        violations.forEach(v -> log.warn("[REGULATORY_VIOLATION] {}", v));
        return violations;
    }

    /**
     * محاسبهٔ سقف مؤثر: اگر override معتبر (تأییدشده و منقضی‌نشده) وجود داشت، آن را برگردان؛
     * وگرنه سقف پیش‌فرض.
     */
    private long effectiveMaximum(String checkName,
                                  long defaultMaximum,
                                  Map<String, Map<String, Object>> overrides) {
        Map<String, Object> ov = overrides.get(checkName);
        if (ov == null) return defaultMaximum;

        // بررسی وجود تأییدیه
        if (ov.get("approvedBy") == null || ov.get("approvalReference") == null) {
            log.warn("[REG_OVERRIDE] Override for {} lacks approval metadata — ignoring", checkName);
            return defaultMaximum;
        }

        // بررسی انقضا
        String expiresAt = ov.get("expiresAt") == null ? null : String.valueOf(ov.get("expiresAt"));
        if (expiresAt != null) {
            try {
                LocalDate expiry = LocalDate.parse(expiresAt);
                if (expiry.isBefore(LocalDate.now())) {
                    log.warn("[REG_OVERRIDE] Override for {} expired on {} — ignoring",
                            checkName, expiresAt);
                    return defaultMaximum;
                }
            } catch (Exception e) {
                log.warn("[REG_OVERRIDE] Invalid expiresAt '{}' for {} — ignoring override",
                        expiresAt, checkName);
                return defaultMaximum;
            }
        }

        long approvedMax = asLong(ov.get("approvedMaximum"), defaultMaximum);
        log.info("[REG_OVERRIDE] Using approved maximum {} for check={} (ref={}, expires={})",
                approvedMax, checkName, ov.get("approvalReference"), expiresAt);
        return approvedMax;
    }

    private long asLong(Object v, long fallback) {
        if (v instanceof Number n) return n.longValue();
        try {
            return Long.parseLong(String.valueOf(v));
        } catch (Exception e) {
            return fallback;
        }
    }
}