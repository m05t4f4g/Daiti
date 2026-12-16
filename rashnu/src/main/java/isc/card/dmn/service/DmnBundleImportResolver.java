package isc.card.dmn.service;

import org.kie.dmn.validation.DMNValidator.ValidatorBuilder.ValidatorImportReaderResolver;

import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Resolves relative DMN import locationURIs against the files in one bundle.
 *
 * <p>KIE's validator import resolver supplies a Reader, not a Resource. The
 * contents are cached here so every import lookup receives a fresh Reader.</p>
 */
final class DmnBundleImportResolver {

    private DmnBundleImportResolver() {
    }

    static ValidatorImportReaderResolver forFiles(List<File> dmnFiles) {
        Map<String, String> contentByFileName = new HashMap<>();

        for (File file : dmnFiles) {
            final String content;
            try {
                content = Files.readString(file.toPath());
            } catch (IOException e) {
                throw new UncheckedIOException("Cannot read DMN import candidate " + file, e);
            }

            String previous = contentByFileName.putIfAbsent(file.getName(), content);
            if (previous != null) {
                throw new IllegalArgumentException(
                        "Ambiguous DMN import filename in bundle: " + file.getName());
            }
        }

        return (modelNamespace, modelName, locationURI) -> {
            if (locationURI == null || locationURI.isBlank()) {
                return null;
            }

            String normalized = locationURI.replace((char) 92, '/');
            int queryStart = normalized.indexOf('?');
            if (queryStart >= 0) {
                normalized = normalized.substring(0, queryStart);
            }
            int fragmentStart = normalized.indexOf('#');
            if (fragmentStart >= 0) {
                normalized = normalized.substring(0, fragmentStart);
            }

            int lastSlash = normalized.lastIndexOf('/');
            String fileName = lastSlash >= 0
                    ? normalized.substring(lastSlash + 1)
                    : normalized;
            String content = contentByFileName.get(fileName);
            return content == null ? null : new StringReader(content);
        };
    }
}
