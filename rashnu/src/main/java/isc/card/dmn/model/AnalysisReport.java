package isc.card.dmn.model;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/** Aggregated result of DMN model validation and decision-table analysis. */
@Data
@NoArgsConstructor
public class AnalysisReport {

    /** True only when the analysis is complete and no blocking finding exists. */
    private boolean valid;

    /** False when one or more analyses were skipped or unsupported. */
    private boolean complete;

    private List<String> overlaps = new ArrayList<>();
    private List<String> gaps = new ArrayList<>();
    private List<String> subsumed = new ArrayList<>();
    private List<String> errors = new ArrayList<>();
    private List<String> limitations = new ArrayList<>();
    private String message;

    public AnalysisReport(boolean valid,
                          List<String> overlaps,
                          List<String> gaps,
                          List<String> subsumed) {
        this.valid = valid;
        this.complete = true;
        this.overlaps = overlaps;
        this.gaps = gaps;
        this.subsumed = subsumed;
    }
}
