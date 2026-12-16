package isc.card.dmn.service;

import org.kie.dmn.api.core.DMNMessage;
import org.kie.dmn.validation.DMNValidator;
import org.kie.dmn.validation.DMNValidatorFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.List;

/**
 * Validates a complete DMN model set. The multi-model API is important:
 * DMN imports must be resolved against the other files in the same model set.
 */
@Service
public class DmnXmlValidator {

    private static final Logger log = LoggerFactory.getLogger(DmnXmlValidator.class);

    public List<DMNMessage> validateModel(List<File> dmnFiles) {
        if (dmnFiles == null || dmnFiles.isEmpty()) {
            throw new IllegalArgumentException("At least one DMN file is required");
        }

        DMNValidator validator = DMNValidatorFactory.newValidator();
        try {
            List<DMNMessage> messages = validator.validateUsing(
                    DMNValidator.Validation.VALIDATE_SCHEMA,
                    DMNValidator.Validation.VALIDATE_MODEL,
                    DMNValidator.Validation.VALIDATE_COMPILATION
            ).theseModels(dmnFiles.toArray(File[]::new));

            messages.forEach(m -> log.info("[DMN_VALIDATION] {} - {} - {}",
                    m.getSeverity(), m.getMessageType(), m.getText()));
            return messages;
        } finally {
            validator.dispose();
        }
    }

    public boolean isValidModel(List<File> dmnFiles) {
        return validateModel(dmnFiles).stream()
                .noneMatch(m -> m.getSeverity() == DMNMessage.Severity.ERROR);
    }
}
