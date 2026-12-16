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

/**
 * Static analysis of DMN decision tables.
 *
 * <p>Categorization is based on {@link DMNMessage#getMessageType()} rather than
 * substring matching on {@code getText()}: the previous approach wrongly
 * classified "Gap analysis skipped" notifications as actual gap findings.</p>
 *
 * <p>Severity and text are used together to distinguish:
 * <ul>
 *   <li>real findings (overlap/gap/subsumed) — counted</li>
 *   <li>skip notifications ("cannot be performed", "skipped") — logged as INFO, not counted</li>
 *   <li>structural errors (missing variable, missing output values, type not found) — counted as errors</li>
 * </ul>
 */
@Service
public class DmnStaticAnalyzer {

    private static final Logger log = LoggerFactory.getLogger(DmnStaticAnalyzer.class);

    public AnalysisReport analyze(List<File> dmnFiles) {
        AnalysisReport report = new AnalysisReport();

        List<String> overlaps = new ArrayList<>();
        List<String> gaps = new ArrayList<>();
        List<String> subsumed = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        DMNValidator validator = DMNValidatorFactory.newValidator();

        for (File file : dmnFiles) {
            List<DMNMessage> messages;
            try {
                messages = validator.validate(
                        file,
                        DMNValidator.Validation.VALIDATE_MODEL,
                        DMNValidator.Validation.ANALYZE_DECISION_TABLE
                );
            } catch (Exception e) {
                String entry = file.getName() + ": validation threw - " + e.getMessage();
                errors.add(entry);
                log.error("DMN validation failed for {}", file.getName(), e);
                continue;
            }

            for (DMNMessage m : messages) {
                String text = m.getText() == null ? "" : m.getText();
                String lower = text.toLowerCase();
                String type = m.getMessageType() != null ? m.getMessageType().name() : "";
                String entry = file.getName() + ": " + text;

                log.info("[{}] {} {} - {}", file.getName(), m.getSeverity(), type, text);

                boolean isSkipNotification =
                        lower.contains("skipped") ||
                                lower.contains("cannot be performed");

                if (isSkipNotification) {
                    log.info("[{}] SKIP-NOTIFICATION (not a finding): {}", file.getName(), text);
                    continue;
                }

                if (type.contains("OVERLAP") || type.contains("SUBS")) {
                    if (type.contains("SUBS")) {
                        subsumed.add(entry);
                    } else {
                        overlaps.add(entry);
                    }
                } else if (type.contains("GAP")) {
                    gaps.add(entry);
                } else if (m.getSeverity() == DMNMessage.Severity.ERROR) {
                    errors.add(entry);
                }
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
                + ", gaps=" + gaps.size()
                + ", subsumed=" + subsumed.size()
                + ", errors=" + errors.size());

        return report;
    }
}