package isc.card.dmn.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import isc.card.dmn.model.ProductConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * گام ۲: Instanceiation
 * این سرویس فایل DMN پارامتریک را می‌خواند و مقادیر واقعی را از فایل YAML محصول تزریق می‌کند.
 */
@Service
public class DmnInstantiator {

    private static final Logger log = LoggerFactory.getLogger(DmnInstantiator.class);
    private final ObjectMapper yamlMapper = new ObjectMapper(new YAMLFactory());

    public ProductConfig loadProductConfig(Path yamlPath) throws IOException {
        return yamlMapper.readValue(yamlPath.toFile(), ProductConfig.class);
    }

    public File instantiateDmn(Path dmnPath, ProductConfig config, Path outputDir) throws IOException {
        String xml = Files.readString(dmnPath);

        Map<String, Object> params = extractParams(config);
        for (Map.Entry<String, Object> e : params.entrySet()) {
            xml = xml.replace(e.getKey(), String.valueOf(e.getValue()));
        }

        Files.createDirectories(outputDir);
        File concreteFile = outputDir.resolve(
                dmnPath.getFileName().toString().replace(".dmn", "-concrete.dmn")
        ).toFile();
        Files.writeString(concreteFile.toPath(), xml);
        log.info("Instantiated DMN written to {}", concreteFile);
        return concreteFile;
    }

    private Map<String, Object> extractParams(ProductConfig config) {
        Map<String, Object> params = new HashMap<>();

        if (config.getLimitRules() != null) {
            for (var rule : config.getLimitRules()) {
                params.put("cap_" + rule.getTerminalType(), rule.getCapTotal());
                params.put("cap_" + rule.getChannel(), rule.getCapTotal());
            }
        }

        params.put("cap_GENERAL", 100_000_000);
        params.put("cap_CUSTOMS", 500_000_000);
        params.put("cap_REAL_ESTATE", 300_000_000);
        params.put("cap_CAR_DEALER", 400_000_000);
        params.put("cap_FUEL", 50_000_000);
        params.put("cap_JEWELRY", 200_000_000);
        params.put("cap_MEDICAL", 150_000_000);
        params.put("cap_DAILY_POS", 400_000_000);
        params.put("cap_DAILY_ONLINE", 200_000_000);
        params.put("cap_DAILY_ATM", 400_000_000);
        return params;
    }
}