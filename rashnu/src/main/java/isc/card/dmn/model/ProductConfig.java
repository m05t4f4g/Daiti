package isc.card.dmn.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class ProductConfig {

    @JsonProperty("switch_product_id")
    private String switchProductId;

    @JsonProperty("limit_rules")
    private List<LimitRule> limitRules;

    @JsonProperty("cross_table_constraints")
    private List<Map<String, Object>> crossTableConstraints;
}