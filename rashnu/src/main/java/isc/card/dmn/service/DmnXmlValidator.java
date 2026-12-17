package isc.card.dmn.service;

import org.kie.dmn.api.core.DMNMessage;
import org.kie.dmn.validation.DMNValidator;
import org.kie.dmn.validation.DMNValidatorFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static org.kie.dmn.validation.DMNValidator.Validation.VALIDATE_COMPILATION;
import static org.kie.dmn.validation.DMNValidator.Validation.VALIDATE_MODEL;
import static org.kie.dmn.validation.DMNValidator.Validation.VALIDATE_SCHEMA;

@Service
public class DmnXmlValidator {

    private static final Logger log = LoggerFactory.getLogger(DmnXmlValidator.class);

    /**
     * Validate each file against the DMN schema, then validate/compile the
     * complete bundle together. Imports cannot be resolved reliably when
     * dependent models are compiled one at a time.
     */
    public List<DMNMessage> validateModel(List<File> dmnFiles) {
        if (dmnFiles == null || dmnFiles.isEmpty()) {
            throw new IllegalArgumentException("No DMN files supplied for validation");
        }

        DMNValidator validator = DMNValidatorFactory.newValidator();
        List<DMNMessage> allMessages = new ArrayList<>();
        try {
            for (File file : dmnFiles) {
                List<DMNMessage> schemaMessages = validator.validate(file, VALIDATE_SCHEMA);
                allMessages.addAll(schemaMessages);
                logMessages("VALIDATE_SCHEMA", file.getName(), schemaMessages);
            }

            List<DMNMessage> bundleMessages = validator.validateUsing(
                    VALIDATE_MODEL, VALIDATE_COMPILATION
            ).usingImports(DmnBundleImportResolver.forFiles(dmnFiles))
                    .theseModels(dmnFiles.toArray(File[]::new));

            allMessages.addAll(bundleMessages);
            logMessages("VALIDATE_DMN_BUNDLE",
                    "bundle (" + dmnFiles.size() + " DMN files)", bundleMessages);

            long errors = countBySeverity(allMessages, "ERROR");
            long warnings = countBySeverity(allMessages, "WARN");
            log.info("[DMN_VALIDATION_SUMMARY] files={} messages={} errors={} warnings={} other={}",
                    dmnFiles.size(), allMessages.size(), errors, warnings,
                    allMessages.size() - errors - warnings);
            return allMessages;
        } finally {
            validator.dispose();
        }
    }

    private void logMessages(String stage, String source, List<DMNMessage> messages) {
        if (messages.isEmpty()) {
            log.info("[{}] source={} result=PASS messages=0", stage, source);
            return;
        }

        for (DMNMessage message : messages) {
            String severity = String.valueOf(message.getSeverity());
            String type = message.getMessageType() == null
                    ? "UNKNOWN"
                    : message.getMessageType().name();
            String text = message.getText() == null ? "" : message.getText();

            if ("ERROR".equalsIgnoreCase(severity)) {
                log.error("[{}] source={} severity={} type={} message={}",
                        stage, source, severity, type, text);
            } else if (severity.toUpperCase().contains("WARN")) {
                log.warn("[{}] source={} severity={} type={} message={}",
                        stage, source, severity, type, text);
            } else {
                log.info("[{}] source={} severity={} type={} message={}",
                        stage, source, severity, type, text);
            }
        }
    }

    private long countBySeverity(List<DMNMessage> messages, String expected) {
        return messages.stream()
                .filter(message -> expected.equalsIgnoreCase(String.valueOf(message.getSeverity()))
                        || ("WARN".equals(expected)
                        && String.valueOf(message.getSeverity()).toUpperCase().contains("WARN")))
                .count();
    }

    public boolean isValidModel(List<File> dmnFiles) {
        return validateModel(dmnFiles).stream()
                .noneMatch(m -> m.getSeverity() == DMNMessage.Severity.ERROR);
    }
}
