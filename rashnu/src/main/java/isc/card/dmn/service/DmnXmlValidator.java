package isc.card.dmn.service;

import org.kie.dmn.api.core.DMNMessage;
import org.kie.dmn.validation.DMNValidator;
import org.kie.dmn.validation.DMNValidatorFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.List;

@Service
public class DmnXmlValidator {

    private static final Logger log = LoggerFactory.getLogger(DmnXmlValidator.class);

    /**
     * اعتبارسنجی فایل DMN XML با XSD و قواعد معنایی.
     * از DMNValidatorFactory استفاده می‌کند که شامل اعتبارسنجی XSD (DMN 1.1 تا 1.5) است.
     */
    public List<DMNMessage> validate(File dmnFile) {
        DMNValidator validator = DMNValidatorFactory.newValidator();
        List<DMNMessage> messages = validator.validate(dmnFile);
        messages.forEach(m -> log.info("Validation message: {}", m));
        return messages;
    }

    public boolean isValid(File dmnFile) {
        return validate(dmnFile).stream()
                .noneMatch(m -> m.getSeverity() == DMNMessage.Severity.ERROR);
    }
}