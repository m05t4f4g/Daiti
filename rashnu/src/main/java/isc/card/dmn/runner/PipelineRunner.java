package isc.card.dmn.runner;

import isc.card.dmn.model.AnalysisReport;
import isc.card.dmn.model.ProductConfig;
import isc.card.dmn.service.*;
import org.kie.dmn.api.core.DMNMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Component
public class PipelineRunner implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(PipelineRunner.class);

    private final DmnXmlValidator xmlValidator;
    private final DmnInstantiator instantiator;
    private final DmnStaticAnalyzer staticAnalyzer;
    private final CrossTableValidator crossTableValidator;
    private final RegulatoryValidator regulatoryValidator;
    private final DataBundleGenerator bundleGenerator;

    @Value("${dmn.model.base-path}")
    private String basePath;

    public PipelineRunner(DmnXmlValidator xmlValidator, DmnInstantiator instantiator,
                          DmnStaticAnalyzer staticAnalyzer, CrossTableValidator crossTableValidator,
                          RegulatoryValidator regulatoryValidator, DataBundleGenerator bundleGenerator) {
        this.xmlValidator = xmlValidator;
        this.instantiator = instantiator;
        this.staticAnalyzer = staticAnalyzer;
        this.crossTableValidator = crossTableValidator;
        this.regulatoryValidator = regulatoryValidator;
        this.bundleGenerator = bundleGenerator;
    }

    @Override
    public void run(String... args) throws Exception {
        Path base = Path.of(basePath);
        Path dmnDir = base.resolve("layer2/dmn");
        Path productYaml = base.resolve("layer3/products/140/product-140.yaml");
        Path outputDir = base.resolve("layer3/products/140/generated");
        Path resolvedDir = base.resolve("layer3/products/140/resolved");

        log.info("=== DMN Pipeline started ===");
        List<File> dmnFiles = listDmnFiles(dmnDir);
        if (dmnFiles.isEmpty()) throw new IllegalStateException("No DMN files found in " + dmnDir);
        log.info("Found {} DMN files", dmnFiles.size());

        // Validate the model set as a unit so DMN imports can be resolved.
        log.info("--- Step 1: Schema, model and compilation validation ---");
        List<DMNMessage> validationMessages = xmlValidator.validateModel(dmnFiles);
        long validationErrors = validationMessages.stream()
                .filter(m -> m.getSeverity() == DMNMessage.Severity.ERROR).count();
        if (validationErrors > 0) {
            throw new IllegalStateException("Source DMN validation failed with "
                    + validationErrors + " error(s); see preceding DMN diagnostics");
        }

        log.info("--- Step 2: Product instantiation ---");
        ProductConfig config = instantiator.loadProductConfig(productYaml);
        regulatoryValidator.applyCaps(config);
        log.info("Loaded product {} (switchId={})", config.getProductCode(), config.getSwitchProductId());

        // Clean stale files: old *-concrete.dmn files can accidentally be included
        // in a later analysis and have imports pointing at different filenames.
        Files.createDirectories(resolvedDir);
        try (var stream = Files.list(resolvedDir)) {
            stream.filter(p -> p.getFileName().toString().endsWith(".dmn"))
                    .forEach(p -> {
                        try { Files.delete(p); }
                        catch (Exception e) { throw new IllegalStateException("Cannot clean " + p, e); }
                    });
        }

        List<File> concreteFiles = new ArrayList<>();
        for (File dmn : dmnFiles) {
            concreteFiles.add(instantiator.instantiateDmn(dmn.toPath(), config, resolvedDir));
        }

        log.info("--- Step 3: Static analysis ---");
        AnalysisReport report = staticAnalyzer.analyze(concreteFiles);
        log.info("Static analysis: valid={}, complete={}, overlaps={}, gaps={}, errors={}, limitations={}",
                report.isValid(), report.isComplete(), report.getOverlaps().size(),
                report.getGaps().size(), report.getErrors().size(), report.getLimitations().size());

        log.info("--- Step 4: Cross-table and regulatory validation ---");
        List<String> crossViolations = crossTableValidator.validate(config);
        List<String> regViolations = regulatoryValidator.validate(config);
        crossViolations.forEach(v -> log.error("CROSS: {}", v));
        regViolations.forEach(v -> log.error("REG: {}", v));

        boolean passed = report.isValid() && report.isComplete()
                && crossViolations.isEmpty() && regViolations.isEmpty();

        log.info("=== DMN Pipeline summary ===");
        log.info("validationErrors={}, overlaps={}, gaps={}, analysisErrors={}, analysisLimitations={}, crossViolations={}, regViolations={}",
                validationErrors, report.getOverlaps().size(), report.getGaps().size(),
                report.getErrors().size(), report.getLimitations().size(),
                crossViolations.size(), regViolations.size());

        if (!passed) {
            throw new IllegalStateException("Rashnu validation FAILED. No approved data bundle was generated. "
                    + "Resolve the findings above before generating switch data.");
        }

        log.info("--- Step 5: Data bundle generation ---");
        Path csv = bundleGenerator.generateParamLimitCsv(config, outputDir);
        log.info("Approved data bundle generated at: {}", csv);
        log.info("=== DMN Pipeline PASSED ===");
    }

    private List<File> listDmnFiles(Path dir) {
        File[] files = dir.toFile().listFiles((d, name) -> name.endsWith(".dmn"));
        List<File> result = new ArrayList<>();
        if (files != null) {
            for (File file : files) result.add(file);
        }
        result.sort(Comparator.comparing(File::getName));
        return result;
    }
}
