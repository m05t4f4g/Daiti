package isc.card.dmn.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import java.math.BigDecimal;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class LimitRule {
    private String ruleId;
    private Integer limitId;
    private String scope;
    private String txnType;
    private String channel;
    private String period;
    private String currencyKind;
    private Object capPerTxn;
    private Object capCount;
    private Object capTotal;
    private Object minTotal;
    private Boolean active;
    private Boolean isDefault;
    private String mintype;

    public Long capCountAsLong() { return resolve(capCount, "capCount"); }
    public Long capPerTxnAsLong() { return resolve(capPerTxn, "capPerTxn"); }
    public Long capTotalAsLong() { return resolve(capTotal, "capTotal"); }
    public Long minTotalAsLong() { return resolve(minTotal, "minTotal"); }

    /**
     * UNLIMITED and NONE are the documented -1 sentinel. ZERO is exactly 0.
     * Null and malformed values are configuration errors, never silently
     * converted to unlimited (which could weaken a card limit).
     */
    private Long resolve(Object value, String field) {
        if (value == null) {
            throw new IllegalStateException("Missing required limit field " + field
                    + " for rule " + ruleId);
        }
        if (value instanceof Number number) {
            try {
                return new BigDecimal(number.toString()).longValueExact();
            } catch (ArithmeticException | NumberFormatException e) {
                throw new IllegalStateException("Non-integral/out-of-range " + field
                        + " for rule " + ruleId + ": " + value, e);
            }
        }
        String text = value.toString().trim();
        if ("UNLIMITED".equalsIgnoreCase(text) || "NONE".equalsIgnoreCase(text)) return -1L;
        if ("ZERO".equalsIgnoreCase(text)) return 0L;
        try {
            return new BigDecimal(text).longValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new IllegalStateException("Invalid " + field + " for rule "
                    + ruleId + ": " + value, e);
        }
    }
}
