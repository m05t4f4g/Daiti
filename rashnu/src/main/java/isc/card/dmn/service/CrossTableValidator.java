package isc.card.dmn.service;

import isc.card.dmn.model.LimitRule;
import isc.card.dmn.model.ProductConfig;
import org.kie.dmn.feel.FEEL;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Evaluates cross-table constraints (from product-140.yaml) using FEEL.
 *
 * <p>The context keys MUST match the exact limit names used in the constraint
 * expressions (e.g. {@code ALL_PUR_ALL_DAILY}). Those names follow the legacy
 * database encoding, NOT a direct concatenation of the full txn-type strings.
 * Therefore {@link #deriveLimitName(LimitRule)} maps transaction types and
 * periods to their legacy short codes before building the FEEL context.</p>
 */
@Service
public class CrossTableValidator {

    private static final Logger log = LoggerFactory.getLogger(CrossTableValidator.class);
    private static final Pattern RULE_REFERENCE = Pattern.compile("\\b([A-Za-z][A-Za-z0-9_]*)\\s*\\.");

    private final FEEL feel = FEEL.newInstance(
            Thread.currentThread().getContextClassLoader(),
            List.of()
    );

    private static final Map<String, String> TXN_SHORT = Map.ofEntries(
            Map.entry("PURCHASE", "PUR"),
            Map.entry("WITHDRAWAL", "WDR"),
            Map.entry("TRANSFER_OUT_LOCAL", "TSFOUT"),
            Map.entry("TRANSFER_OUT_SHETAB", "TSFOUT"),
            Map.entry("TRANSFER_IN", "TSFIN"),
            Map.entry("DEPOSIT", "DEP"),
            Map.entry("CHARGE", "CHARGE"),
            Map.entry("FIXPIN", "FIXPIN"),
            Map.entry("TICKET", "TICKET"),
            Map.entry("BALANCE_INQUIRY", "INQ")
    );

    private static final Map<String, String> PERIOD_LONG = Map.of(
            "D", "DAILY",
            "M", "MONTHLY",
            "Y", "YEARLY",
            "P", "FIX"
    );

    public List<String> validate(ProductConfig config) {
        List<String> violations = new ArrayList<>();
        if (config.getCrossTableConstraints() == null || config.getLimitRules() == null) {
            log.warn("[CROSS_TABLE_SUMMARY] skipped: constraints or limit rules are missing");
            return violations;
        }

        Map<String, Object> context = buildContext(config);
        int passed = 0;
        int violated = 0;
        int evaluationErrors = 0;

        for (Map<String, Object> constraint : config.getCrossTableConstraints()) {
            String id = String.valueOf(constraint.get("id"));
            String expression = String.valueOf(constraint.get("expression"));
            Map<String, Object> operands = referencedOperands(expression, context);

            try {
                Object result = feel.evaluate(expression, context);
                boolean isPassed = Boolean.TRUE.equals(result);
                if (isPassed) {
                    passed++;
                    log.info("[CROSS_TABLE] PASS id={} expression={} result={} operands={}",
                            id, expression, result, operands);
                } else {
                    violated++;
                    violations.add("[" + id + "] violated: " + expression);
                    log.warn("[CROSS_TABLE] VIOLATED id={} expression={} result={} operands={}",
                            id, expression, result, operands);
                }
            } catch (Exception e) {
                evaluationErrors++;
                violations.add("[" + id + "] evaluation error: " + e.getMessage());
                log.error("[CROSS_TABLE] EVALUATION_ERROR id={} expression={} operands={}",
                        id, expression, operands, e);
            }
        }

        log.info("[CROSS_TABLE_SUMMARY] total={} passed={} violated={} evaluationErrors={}",
                config.getCrossTableConstraints().size(), passed, violated, evaluationErrors);
        return violations;
    }

    private Map<String, Object> referencedOperands(String expression, Map<String, Object> context) {
        Set<String> names = new LinkedHashSet<>();
        Matcher matcher = RULE_REFERENCE.matcher(expression);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }

        Map<String, Object> operands = new LinkedHashMap<>();
        for (String name : names) {
            Object value = context.get(name);
            if (value != null) {
                operands.put(name, value);
            }
        }
        return operands;
    }

    private Map<String, Object> buildContext(ProductConfig config) {
        Map<String, Object> ctx = new HashMap<>();
        for (LimitRule r : config.getLimitRules()) {
            String name = deriveLimitName(r);
            Map<String, Object> rule = new HashMap<>();
            rule.put("capPerTxn", r.capPerTxnAsLong());
            rule.put("capCount", r.capCountAsLong());
            rule.put("capTotal", r.capTotalAsLong());
            rule.put("minTotal", r.minTotalAsLong());
            rule.put("active", Boolean.TRUE.equals(r.getActive()));
            ctx.put(name, rule);
        }
        return ctx;
    }

    /**
     * Build the legacy-canonical name: {@code <scope>_<txnShort>_<channel>_<periodLong>[_ALT]}.
     *
     * Examples:
     *   ALL / PURCHASE / ALL / D / MAIN      -> ALL_PUR_ALL_DAILY
     *   SHETAB / WITHDRAWAL / ATM / Y / ALT  -> SHETAB_WDR_ATM_YEARLY_ALT
     *   LOCAL / TRANSFER_OUT_LOCAL / PINPAD / D / MAIN -> LOCAL_TSFOUT_PINPAD_DAILY
     */
    private String deriveLimitName(LimitRule r) {
        String scope = r.getScope() == null ? "ALL" : r.getScope();
        String txn = TXN_SHORT.getOrDefault(r.getTxnType(), r.getTxnType());
        String channel = r.getChannel() == null ? "ALL" : r.getChannel();
        String period = PERIOD_LONG.getOrDefault(r.getPeriod(), r.getPeriod());
        String name = scope + "_" + txn + "_" + channel + "_" + period;
        if ("ALT".equalsIgnoreCase(r.getCurrencyKind())) name += "_ALT";
        return name;
    }
}
