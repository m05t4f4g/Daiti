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
                schemaMessages.forEach(m -> log.info("[VALIDATE_SCHEMA] {} - {} - {}",
                        file.getName(), m.getSeverity(), m.getText()));
            }

            List<DMNMessage> bundleMessages = validator.validateUsing(
                    VALIDATE_MODEL, VALIDATE_COMPILATION
            ).usingImports(DmnBundleImportResolver.forFiles(dmnFiles))
                    .theseModels(dmnFiles.toArray(File[]::new));

            allMessages.addAll(bundleMessages);
            bundleMessages.forEach(m -> log.info("[VALIDATE_DMN_BUNDLE] {} - {}",
                    m.getSeverity(), m.getText()));
            return allMessages;
        } finally {
            validator.dispose();
        }
    }

    public boolean isValidModel(List<File> dmnFiles) {
        return validateModel(dmnFiles).stream()
                .noneMatch(m -> m.getSeverity() == DMNMessage.Severity.ERROR);
    }
}
