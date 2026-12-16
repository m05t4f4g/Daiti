package isc.card.dmn.service;

import isc.card.dmn.model.LimitRule;
import isc.card.dmn.model.ProductConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * گام ۴ (تکمیلی): اعتبارسنجی حاکمیتی
 * بررسی سقف‌های بانک مرکزی، شاپرک و نهاب.
 */
@Service
public class RegulatoryValidator {

    private static final Logger log = LoggerFactory.getLogger(RegulatoryValidator.class);

    // سقف‌های نمونه (در پروژهٔ واقعی از caps.yaml خوانده می‌شوند)
    private static final long CBI_DAILY_CAP = 400_000_000L;
    private static final long SHAPARAK_POS_CAP = 200_000_000L;
    private static final long SHAPARAK_ONLINE_CAP = 200_000_000L;

    public List<String> validate(ProductConfig config) {
        List<String> violations = new ArrayList<>();
        if (config.getLimitRules() == null) return violations;

        for (LimitRule rule : config.getLimitRules()) {
            if (rule.getCapTotal() instanceof Number n) {
                long cap = n.longValue();
                if (rule.getTxnType().equalsIgnoreCase("PURCHASE")
                        && rule.getChannel().equalsIgnoreCase("POS")
                        && cap > SHAPARAK_POS_CAP) {
                    violations.add("POS purchase cap " + cap + " exceeds SHAPARAK limit " + SHAPARAK_POS_CAP);
                }
                if (rule.getTxnType().equalsIgnoreCase("WITHDRAWAL")
                        && rule.getScope().equalsIgnoreCase("ALL")
                        && cap > CBI_DAILY_CAP) {
                    violations.add("Daily withdrawal cap " + cap + " exceeds CBI limit " + CBI_DAILY_CAP);
                }
            }
        }

        violations.forEach(v -> log.warn("Regulatory violation: {}", v));
        return violations;
    }
}
