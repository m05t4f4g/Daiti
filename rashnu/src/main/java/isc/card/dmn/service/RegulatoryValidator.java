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
            log.warn("caps.yaml not found at {} — using built-in defaults", capsFile);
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
        log.info("Loaded regulatory caps from {}: {}", capsFile, caps);
    }

    public List<String> validate(ProductConfig config) {
        List<String> violations = new ArrayList<>();
        if (config.getLimitRules() == null) return violations;

        long cbiDailyCap = asLong(caps.get("cbiDailyCap"), 400_000_000L);
        long shaparakPosCap = asLong(caps.get("shaparakPosCap"), 200_000_000L);
        long shaparakOnlineCap = asLong(caps.get("shaparakOnlineCap"), 200_000_000L);

        for (LimitRule r : config.getLimitRules()) {
            Long capTotal = r.capTotalAsLong();
            if (capTotal == null || capTotal < 0) continue;

            String txn = r.getTxnType() == null ? "" : r.getTxnType().toUpperCase();
            String channel = r.getChannel() == null ? "" : r.getChannel().toUpperCase();
            String scope = r.getScope() == null ? "" : r.getScope().toUpperCase();

            if ("PURCHASE".equals(txn) && "POS".equals(channel) && capTotal > shaparakPosCap) {
                violations.add("POS purchase cap " + capTotal + " exceeds SHAPARAK " + shaparakPosCap);
            }
            if ("PURCHASE".equals(txn) && "INTERNET".equals(channel) && capTotal > shaparakOnlineCap) {
                violations.add("Online purchase cap " + capTotal + " exceeds SHAPARAK " + shaparakOnlineCap);
            }
            if ("WITHDRAWAL".equals(txn) && "ALL".equals(scope) && capTotal > cbiDailyCap) {
                violations.add("Daily withdrawal cap " + capTotal + " exceeds CBI " + cbiDailyCap);
            }
        }

        violations.forEach(v -> log.warn("Regulatory violation: {}", v));
        return violations;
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