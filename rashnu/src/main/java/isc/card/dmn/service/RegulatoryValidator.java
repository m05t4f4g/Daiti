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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class RegulatoryValidator {

    private static final Logger log = LoggerFactory.getLogger(RegulatoryValidator.class);

    @Value("${dmn.model.base-path}")
    private String basePath;

    private Map<String, Object> caps = new HashMap<>();

    @PostConstruct
    void loadCaps() throws IOException {
        Path capsFile = Path.of(basePath, "config", "regulatory", "caps.yaml");
        if (!Files.exists(capsFile)) {
            log.warn("[REGULATORY_CAPS] caps.yaml not found at {} — using built-in defaults", capsFile);
            caps.put("cbiDailyCap", 400_000_000L);
            caps.put("shaparakPosCap", 200_000_000L);
            caps.put("shaparakOnlineCap", 200_000_000L);
            caps.put("staticPinCap", 500_000L);
            caps.put("minAge", 7);
            caps.put("shahabRequired", true);
            return;
        }
        ObjectMapper yamlMapper = new ObjectMapper(new YAMLFactory());
        caps = yamlMapper.readValue(capsFile.toFile(), Map.class);
        log.info("[REGULATORY_CAPS] Loaded from {}: {}", capsFile, caps);
    }

    public List<String> validate(ProductConfig config) {
        List<String> violations = new ArrayList<>();
        if (config.getLimitRules() == null) {
            log.warn("[REGULATORY_SUMMARY] skipped: product has no limit rules");
            return violations;
        }

        long cbiDailyCap = asLong(caps.get("cbiDailyCap"), 400_000_000L);
        long shaparakPosCap = asLong(caps.get("shaparakPosCap"), 200_000_000L);
        long shaparakOnlineCap = asLong(caps.get("shaparakOnlineCap"), 200_000_000L);

        log.info("[REGULATORY_RULE_MAPPING] cbiDailyCap={} appliesTo=scope:ALL,txnType:WITHDRAWAL; "
                        + "shaparakPosCap={} appliesTo=txnType:PURCHASE,channel:POS; "
                        + "shaparakOnlineCap={} appliesTo=txnType:PURCHASE,channel:INTERNET",
                cbiDailyCap, shaparakPosCap, shaparakOnlineCap);

        int checks = 0;
        for (LimitRule rule : config.getLimitRules()) {
            Long capTotal = rule.capTotalAsLong();
            if (capTotal == null || capTotal < 0) continue;

            String txn = upper(rule.getTxnType());
            String channel = upper(rule.getChannel());
            String scope = upper(rule.getScope());

            // These are the checks currently defined by this validator. This change
            // improves their visibility without changing their matching semantics.
            if ("PURCHASE".equals(txn) && "POS".equals(channel)) {
                checks++;
                check(violations, "SHAPARAK_POS_PURCHASE", rule, capTotal, shaparakPosCap,
                        "POS purchase cap " + capTotal + " exceeds SHAPARAK " + shaparakPosCap);
            }
            if ("PURCHASE".equals(txn) && "INT".equals(channel)) {
                log.warn("[REGULATORY_CHECK] NOT_EVALUATED check=SHAPARAK_ONLINE_PURCHASE "
                                + "ruleId={} channel=INT reason=validator currently selects INTERNET only "
                                + "configuredOnlineMaximum={}",
                        rule.getRuleId(), shaparakOnlineCap);
            }
            if ("PURCHASE".equals(txn) && "INTERNET".equals(channel)) {
                checks++;
                check(violations, "SHAPARAK_ONLINE_PURCHASE", rule, capTotal, shaparakOnlineCap,
                        "Online purchase cap " + capTotal + " exceeds SHAPARAK " + shaparakOnlineCap);
            }
            if ("WITHDRAWAL".equals(txn) && "ALL".equals(scope)) {
                checks++;
                check(violations, "CBI_DAILY_WITHDRAWAL", rule, capTotal, cbiDailyCap,
                        "Daily withdrawal cap " + capTotal + " exceeds CBI " + cbiDailyCap);
            }
        }

        log.info("[REGULATORY_SUMMARY] checks={} violations={}", checks, violations.size());
        return violations;
    }

    private void check(List<String> violations, String checkName, LimitRule rule,
                       long actual, long maximum, String violationMessage) {
        boolean passed = actual <= maximum;
        String ruleId = rule.getRuleId() == null ? "unknown" : rule.getRuleId();

        if (passed) {
            log.info("[REGULATORY_CHECK] PASS check={} ruleId={} limitId={} scope={} txnType={} channel={} period={} capTotal={} maximum={}",
                    checkName, ruleId, rule.getLimitId(), rule.getScope(), rule.getTxnType(),
                    rule.getChannel(), rule.getPeriod(), actual, maximum);
        } else {
            violations.add(violationMessage);
            log.warn("[REGULATORY_CHECK] VIOLATED check={} ruleId={} limitId={} scope={} txnType={} channel={} period={} capTotal={} maximum={} finding={}",
                    checkName, ruleId, rule.getLimitId(), rule.getScope(), rule.getTxnType(),
                    rule.getChannel(), rule.getPeriod(), actual, maximum, violationMessage);
        }
    }

    private String upper(String value) {
        return value == null ? "" : value.toUpperCase();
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
