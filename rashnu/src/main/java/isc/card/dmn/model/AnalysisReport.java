package isc.card.dmn.model;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * Aggregated result of static DMN decision-table analysis
 * (gap / overlap / subsumption) across one or more DMN files.
 *
 * <p>Produced by {@code isc.card.dmn.service.DmnStaticAnalyzer} and consumed
 * by {@code isc.card.dmn.runner.PipelineRunner} and any reporting layer.</p>
 */
@Data
@NoArgsConstructor
public class AnalysisReport {

    /**
     * True iff no overlaps, no gaps, and no error-level messages were detected.
     */
    private boolean valid;

    /**
     * Overlapping rule pairs inside a decision table (UNIQUE hit policy violation).
     * Each entry is prefixed with the originating DMN file name.
     */
    private List<String> overlaps = new ArrayList<>();

    /**
     * Input-space regions that no rule covers (completeness gap).
     * Each entry is prefixed with the originating DMN file name.
     */
    private List<String> gaps = new ArrayList<>();

    /**
     * Rules that can never fire because a broader rule subsumes them
     * (redundant / dead rules).
     */
    private List<String> subsumed = new ArrayList<>();

    /**
     * Error-level DMN messages collected while validating the models.
     */
    private List<String> errors = new ArrayList<>();

    /**
     * Human-readable summary of the overall analysis outcome.
     */
    private String message;

    /**
     * Convenience constructor kept for callers that build reports manually.
     *
     * @param valid     overall validity flag
     * @param overlaps  list of overlap messages
     * @param gaps      list of gap messages
     * @param subsumed  list of subsumed-rule messages
     */
    public AnalysisReport(boolean valid,
                          List<String> overlaps,
                          List<String> gaps,
                          List<String> subsumed) {
        this.valid = valid;
        this.overlaps = overlaps;
        this.gaps = gaps;
        this.subsumed = subsumed;
    }
}