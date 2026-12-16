package isc.card.dmn.service;

import isc.card.dmn.model.LimitRule;
import isc.card.dmn.model.ProductConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class CrossTableValidator {

    private static final Logger log = LoggerFactory.getLogger(CrossTableValidator.class);

    public List<String> validate(ProductConfig config) {
        List<String> violations = new ArrayList<>();

        if (config.getCrossTableConstraints() == null || config.getLimitRules() == null) {
            return violations;
        }

        // getLimitId() returns String, so the map key must be String.
        Map<String, LimitRule> ruleMap = new HashMap<>();
        for (LimitRule r : config.getLimitRules()) {
            ruleMap.put(r.getLimitId(), r);
        }

        for (Map<String, Object> constraint : config.getCrossTableConstraints()) {
            String id = String.valueOf(constraint.get("id"));
            String expression = String.valueOf(constraint.get("expression"));

            log.info("Cross-table constraint [{}]: {}", id, expression);

            // TODO: evaluate the expression with the FEEL engine
        }

        return violations;
    }
}