package isc.card.dmn.model;

import lombok.Data;

/**
 * Represents one cross-table constraint from the product YAML.
 * Add or rename fields to match the YAML structure used by CrossTableValidator.
 */
@Data
public class CrossTableConstraint {

    private String id;
    private String name;
    private String type;
    private String left;
    private String right;
    private String operator;
    private String message;
}
