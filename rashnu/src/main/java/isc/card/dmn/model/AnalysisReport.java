package isc.card.dmn.model;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class AnalysisReport {

    private boolean valid;
    private List<String> overlaps;
    private List<String> gaps;
    private List<String> subsumed;
}