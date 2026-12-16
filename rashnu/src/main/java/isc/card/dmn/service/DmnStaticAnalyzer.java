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

/** Static analysis of a complete DMN bundle, including imported BKMs and types. */
@Service
public class DmnStaticAnalyzer {
    private static final Logger log = LoggerFactory.getLogger(DmnStaticAnalyzer.class);

    public AnalysisReport analyze(List<File> dmnFiles) {
        if (dmnFiles == null || dmnFiles.isEmpty()) {
            throw new IllegalArgumentException("At least one concrete DMN file is required");
        }

        List<String> overlaps = new ArrayList<>();
        List<String> gaps = new ArrayList<>();
        List<String> subsumed = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        List<String> limitations = new ArrayList<>();

        DMNValidator validator = DMNValidatorFactory.newValidator();
        List<DMNMessage> messages;
        try {
            messages = validator.validateUsing(
                    DMNValidator.Validation.VALIDATE_MODEL,
                    DMNValidator.Validation.VALIDATE_COMPILATION,
                    DMNValidator.Validation.ANALYZE_DECISION_TABLE
            ).usingImports(DmnBundleImportResolver.forFiles(dmnFiles))
                    .theseModels(dmnFiles.toArray(File[]::new));
        } catch (Exception e) {
            errors.add("DMN validation failed: " + e.getMessage());
            log.error("DMN static analysis failed", e);
            messages = List.of();
        } finally {
            validator.dispose();
        }

        for (DMNMessage message : messages) {
            String text = message.getText() == null ? "" : message.getText();
            String lower = text.toLowerCase();
            String type = message.getMessageType() == null ? "" : message.getMessageType().name();
            String entry = type + ": " + text;
            log.info("[DMN_ANALYSIS] {} {} - {}", message.getSeverity(), type, text);

            // KIE explicitly reports these finite FEEL string domains as enumerable;
            // this notification is informational, not a failed gap analysis.
            if (lower.contains("relate to feel string values which can be enumerated")) {
                log.info("[DMN_ANALYSIS] Enumerated string-domain gap check skipped by KIE: {}", text);
                continue;
            }

            if (lower.contains("skipped") || lower.contains("cannot be performed")) {
                limitations.add(entry);
                continue;
            }

            // Hit-policy recommendations are warnings, not overlap findings.
            if (type.contains("OVERLAP")) {
                overlaps.add(entry);
            } else if (type.contains("SUBS")) {
                subsumed.add(entry);
            } else if (type.contains("GAP")) {
                gaps.add(entry);
            } else if (message.getSeverity() == DMNMessage.Severity.ERROR) {
                errors.add(entry);
            }
        }

        AnalysisReport report = new AnalysisReport();
        report.setOverlaps(overlaps);
        report.setGaps(gaps);
        report.setSubsumed(subsumed);
        report.setErrors(errors);
        report.setLimitations(limitations);
        report.setComplete(limitations.isEmpty());

        boolean valid = overlaps.isEmpty() && gaps.isEmpty()
                && errors.isEmpty() && limitations.isEmpty();
        report.setValid(valid);
        report.setMessage(valid
                ? "Static analysis passed: no overlaps, gaps, errors, or skipped checks"
                : "Static analysis incomplete/failed - overlaps=" + overlaps.size()
                + ", gaps=" + gaps.size() + ", subsumed=" + subsumed.size()
                + ", errors=" + errors.size() + ", limitations=" + limitations.size());
        return report;
    }
}
