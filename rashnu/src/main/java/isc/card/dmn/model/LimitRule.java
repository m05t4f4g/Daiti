package isc.card.dmn.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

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

    /**
     * Sentinel values: "UNLIMITED", "NONE", "ZERO" or numeric (Integer/Long/Double).
     * Type is Object to tolerate YAML strings AND numbers during deserialization.
     */
    private Object capPerTxn;
    private Object capCount;
    private Object capTotal;
    private Object minTotal;

    private Boolean active;
    private Boolean isDefault;
    private String mintype;

    /**
     * Convert any sentinel/numeric representation to a Long for calculation.
     * Returns null for NONE/UNLIMITED (no constraint).
     */
    public Long capCountAsLong() {
        return resolve(capCount);
    }

    public Long capPerTxnAsLong() {
        return resolve(capPerTxn);
    }

    public Long capTotalAsLong() {
        return resolve(capTotal);
    }

    public Long minTotalAsLong() {
        return resolve(minTotal);
    }

    private Long resolve(Object val) {
        if (val == null) return null;
        if (val instanceof Number n) return n.longValue();
        String s = val.toString().trim();
        if ("UNLIMITED".equalsIgnoreCase(s) || "NONE".equalsIgnoreCase(s)) return -1L;
        if ("ZERO".equalsIgnoreCase(s)) return 0L;
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return -1L;
        }
    }
}