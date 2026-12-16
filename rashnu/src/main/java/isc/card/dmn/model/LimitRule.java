package isc.card.dmn.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class LimitRule {

    @JsonProperty("limit_id")
    private String limitId;

    // Boolean wrapper is important: Lombok generates getActive(), not isActive().
    private Boolean active;

    @JsonProperty("terminal_type")
    private String terminalType;

    @JsonProperty("txn_type")
    private String txnType;

    private String channel;
    private String scope;
    private String period;

    @JsonProperty("is_default")
    private Boolean isDefault;

    private String mintype;

    @JsonProperty("currency_kind")
    private String currencyKind;

    @JsonProperty("cap_count")
    private Long capCount;

    @JsonProperty("cap_per_txn")
    private Long capPerTxn;

    @JsonProperty("cap_total")
    private Long capTotal;

    @JsonProperty("min_total")
    private Long minTotal;
}