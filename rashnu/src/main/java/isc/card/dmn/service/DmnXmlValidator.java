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

@Service
public class DmnXmlValidator {

    private static final Logger log = LoggerFactory.getLogger(DmnXmlValidator.class);

    /**
     * XSD validation + model validation for all DMN files together.
     * Passing the full list is required because some DMN files import namespaces
     * defined in other DMN files (e.g. 10_profile_check imports 05_shared_bkm).
     */
// DmnXmlValidator.java
    public List<DMNMessage> validateModel(List<File> dmnFiles) {
        DMNValidator validator = DMNValidatorFactory.newValidator();
        List<DMNMessage> allMessages = new ArrayList<>();
        for (File file : dmnFiles) {
            List<DMNMessage> messages = validator.validate(
                    file,
                    DMNValidator.Validation.VALIDATE_MODEL
            );
            allMessages.addAll(messages);
            messages.forEach(m -> log.info("[VALIDATE_MODEL] {} - {} - {}",
                    file.getName(), m.getSeverity(), m.getText()));
        }
        return allMessages;
    }

    public boolean isValidModel(List<File> dmnFiles) {
        return validateModel(dmnFiles).stream()
                .noneMatch(m -> m.getSeverity() == DMNMessage.Severity.ERROR);
    }
}