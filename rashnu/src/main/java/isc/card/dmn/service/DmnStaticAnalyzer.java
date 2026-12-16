package isc.card.dmn.service;

import isc.card.dmn.model.AnalysisReport;
import org.kie.dmn.api.core.DMNMessage;
import org.kie.dmn.validation.DMNValidator;
import org.kie.dmn.validation.DMNValidatorFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static org.kie.dmn.validation.DMNValidator.Validation.ANALYZE_DECISION_TABLE;
import static org.kie.dmn.validation.DMNValidator.Validation.VALIDATE_COMPILATION;
import static org.kie.dmn.validation.DMNValidator.Validation.VALIDATE_MODEL;

/** Static analysis of a complete DMN bundle, including imported BKMs and types. */
@Service
public class DmnStaticAnalyzer {
    private static final Logger log = LoggerFactory.getLogger(DmnStaticAnalyzer.class);

    public AnalysisReport analyze(List<File> dmnFiles) {
        if (dmnFiles == null || dmnFiles.isEmpty()) {
            throw new IllegalArgumentException("No DMN files supplied for static analysis");
        }

        AnalysisReport report = new AnalysisReport();
        List<String> overlaps = new ArrayList<>();
        List<String> gaps = new ArrayList<>();
        List<String> subsumed = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        DMNValidator validator = DMNValidatorFactory.newValidator();
        final List<DMNMessage> messages;
        try {
            messages = validator.validateUsing(
                    VALIDATE_MODEL, VALIDATE_COMPILATION, ANALYZE_DECISION_TABLE
            ).theseModels(dmnFiles.toArray(File[]::new));
        } catch (Exception e) {
            String entry = "DMN bundle validation threw: " + e.getMessage();
            errors.add(entry);
            log.error("DMN bundle static analysis failed", e);
            report.setOverlaps(overlaps);
            report.setGaps(gaps);
            report.setSubsumed(subsumed);
            report.setErrors(errors);
            report.setValid(false);
            report.setMessage(entry);
            return report;
        }

        for (DMNMessage m : messages) {
            String text = m.getText() == null ? "" : m.getText();
            String lower = text.toLowerCase();
            String type = m.getMessageType() != null ? m.getMessageType().name() : "";
            String entry = "DMN bundle: " + text;
            log.info("[DMN_BUNDLE] {} {} - {}", m.getSeverity(), type, text);

            if (m.getSeverity() != DMNMessage.Severity.ERROR\n                    && (lower.contains("skipped") || lower.contains("cannot be performed"))) {
                log.info("[DMN_BUNDLE] SKIP-NOTIFICATION (not a finding): {}", text);
                continue;
            }

            if (type.contains("OVERLAP") || lower.contains("overlap")\n                    || type.contains("SUBS") || lower.contains("subsum")) {
                if (type.contains("SUBS") || lower.contains("subsum")) subsumed.add(entry);
                else overlaps.add(entry);
            } else if (type.contains("GAP") || lower.contains("gap")) {
                gaps.add(entry);
            } else if (m.getSeverity() == DMNMessage.Severity.ERROR) {
                errors.add(entry);
            }
        }

        report.setOverlaps(overlaps);
        report.setGaps(gaps);
        report.setSubsumed(subsumed);
        report.setErrors(errors);
        report.setValid(overlaps.isEmpty() && gaps.isEmpty() && errors.isEmpty());
        report.setMessage(report.isValid()
                ? "Static analysis passed: no overlaps, no gaps, no errors"
                : "Static analysis issues - overlaps=" + overlaps.size()
                + ", gaps=" + gaps.size() + ", subsumed=" + subsumed.size()
                + ", errors=" + errors.size());
        return report;
    }
}
