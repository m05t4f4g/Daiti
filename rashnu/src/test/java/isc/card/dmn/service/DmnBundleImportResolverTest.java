package isc.card.dmn.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kie.dmn.validation.DMNValidator.ValidatorBuilder.ValidatorImportReaderResolver;

import java.io.File;
import java.io.Reader;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DmnBundleImportResolverTest {

    @TempDir
    Path tempDir;

    @Test
    void resolvesRelativeImportLocationUriByFilename() throws Exception {
        Path sharedBkm = tempDir.resolve("05_shared_bkm.dmn");
        Files.writeString(sharedBkm, "<definitions name=\"shared\"/>");

        ValidatorImportReaderResolver resolver =
                DmnBundleImportResolver.forFiles(List.of(sharedBkm.toFile()));

        try (Reader reader = resolver.newReader(
                "http://isc.card/dmn/profile-check/v2",
                "Profile Check",
                "./05_shared_bkm.dmn")) {
            StringWriter writer = new StringWriter();
            reader.transferTo(writer);
            assertEquals("<definitions name=\"shared\"/>", writer.toString());
        }
    }

    @Test
    void returnsNullWhenImportIsNotInBundle() throws Exception {
        File model = tempDir.resolve("10_profile_check.dmn").toFile();
        Files.writeString(model.toPath(), "<definitions/>");

        ValidatorImportReaderResolver resolver =
                DmnBundleImportResolver.forFiles(List.of(model));

        assertNull(resolver.newReader("urn:consumer", "Consumer", "missing.dmn"));
    }
}
