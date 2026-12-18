package isc.card.dmn.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ProductConfig {

    private String productCode;
    private Integer switchProductId;
    private Integer switchCardCat;
    private String specializes;
    private String inheritanceMode;
    private List<String> overrides;

    private String name;
    private String category;
    private String customerGroup;
    private String cardType;

    private Profile profile;
    private Lifecycle lifecycle;
    private Eligibility eligibility;
    private List<AuthRule> authorizationMatrix;
    private List<LimitRule> limitRules;
    private GapPolicy gapPolicy;
    private List<Map<String, Object>> crossTableConstraints;
    private Map<String, Object> regulatory;
    private List<Map<String, Object>> regulatoryOverrides;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Profile {
        private String panLow;
        private String panHigh;
        private String bin;
        private String instidPrefix;
        private Integer panLength;
        private Integer currency;
        private Integer altCurrency;
        private Integer cardLifeMonths;
        private Integer expiryAlertDays;
        private Boolean checkExpiry;
        private Boolean hasMagneticStripe;
        private Boolean hasSmartChip;
        private Integer maxLinkedAccounts;
        private Boolean allowExtraAccountLink;
        private Boolean isVirtual;
        private Boolean hasCardOwner;
        private Boolean shadowCentralAccount;
        private Boolean makhanaRequired;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Lifecycle {
        private String initialState;
        private String activationChannel;
        private Boolean requiresValidPin;
        private Boolean reissueSamePan;
        private Boolean autoReissue;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Eligibility {
        private Boolean ageEnforced;
        private Integer minAge;
        private Integer maxCardsPerCustomer;
        private Map<String, Object> fees;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AuthRule {
        private String terminal;
        private String txn;
        private String decision;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GapPolicy {
        private Boolean allowed;
        private Boolean fallbackRequired;
        private String defaultDecision;
    }
}