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

    public PipelineRunner(DmnXmlValidator xmlValidator,
                          DmnInstantiator instantiator,
                          DmnStaticAnalyzer staticAnalyzer,
                          CrossTableValidator crossTableValidator,
                          RegulatoryValidator regulatoryValidator,
                          DataBundleGenerator bundleGenerator) {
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

        // Discover all DMN files
        List<File> dmnFiles = listDmnFiles(dmnDir);
        log.info("Found {} DMN files in {}", dmnFiles.size(), dmnDir);
        if (dmnFiles.isEmpty()) {
            throw new IllegalStateException("No DMN files found in " + dmnDir);
        }

        // ── Step 1: XSD + Model validation (all files together because of imports)
        log.info("--- Step 1: DMN XML validation ---");
        List<DMNMessage> validationMessages = xmlValidator.validateModel(dmnFiles);
        long errorCount = validationMessages.stream()
                .filter(m -> m.getSeverity() == DMNMessage.Severity.ERROR).count();
        log.info("Validation errors: {}", errorCount);
        if (errorCount > 0) {
            throw new IllegalStateException("DMN source validation failed with "
                    + errorCount + " error(s). Instantiation and downstream validation were skipped.");
        }

        // ── Step 2: Load product YAML + instantiate every DMN with parameters
        log.info("--- Step 2: Instantiation ---");
        ProductConfig config = instantiator.loadProductConfig(productYaml);
        log.info("Loaded product config: {} (switchId={})",
                config.getProductCode(), config.getSwitchProductId());

        List<File> concreteFiles = new ArrayList<>();
        Files.createDirectories(resolvedDir);
        // Remove stale DMNs before rewriting the bundle. Relative imports are
        // resolved by basename, so old *-concrete.dmn files must not linger.
        try (var stream = Files.list(resolvedDir)) {
            stream.filter(p -> p.getFileName().toString().endsWith(".dmn"))
                    .forEach(p -> {
                        try {
                            Files.delete(p);
                        } catch (Exception e) {
                            throw new IllegalStateException("Cannot clean stale DMN file " + p, e);
                        }
                    });
        }
        for (File dmn : dmnFiles) {
            concreteFiles.add(instantiator.instantiateDmn(dmn.toPath(), config, resolvedDir));
        }

        // ── Step 3: Static analysis (Gap/Overlap/Subsumption)
        log.info("--- Step 3: Static analysis (Drools DMNDTAnalyser) ---");
        AnalysisReport report = staticAnalyzer.analyze(concreteFiles);
        log.info("Static analysis: valid={}, complete={}, overlaps={}, gaps={}, subsumed={}, errors={}, limitations={}",
                report.isValid(), report.isComplete(),
                report.getOverlaps().size(), report.getGaps().size(),
                report.getSubsumed().size(), report.getErrors().size(),
                report.getLimitations().size());
        if (!report.isValid()) {
            report.getOverlaps().forEach(o -> log.warn("OVERLAP: {}", o));
            report.getGaps().forEach(g -> log.warn("GAP: {}", g));
            report.getSubsumed().forEach(s -> log.info("SUBSUMED: {}", s));
        }

        // ── Step 4: Cross-table + Regulatory validation
        log.info("--- Step 4: Cross-table & Regulatory validation ---");
        List<String> crossViolations = crossTableValidator.validate(config);
        List<String> regViolations = regulatoryValidator.validate(config);
        log.info("Cross-table violations: {}", crossViolations.size());
        crossViolations.forEach(v -> log.warn("CROSS: {}", v));
        log.info("Regulatory violations: {}", regViolations.size());
        regViolations.forEach(v -> log.warn("REG: {}", v));

        // ── Summary and promotion gate
        log.info("=== DMN Pipeline summary ===");
        log.info("validationErrors={}, overlaps={}, gaps={}, analysisErrors={}, analysisLimitations={}, crossViolations={}, regViolations={}",
                errorCount, report.getOverlaps().size(), report.getGaps().size(),
                report.getErrors().size(), report.getLimitations().size(),
                crossViolations.size(), regViolations.size());

        boolean passed = errorCount == 0 && report.isValid() && report.isComplete()
                && crossViolations.isEmpty() && regViolations.isEmpty();
        if (!passed) {
            throw new IllegalStateException("Rashnu validation FAILED. No data bundle was generated. "
                    + "Resolve validation findings and incomplete analyses first.");
        }

        // ── Step 5: Generate the switch data bundle only after every gate passes.
        log.info("--- Step 5: Data bundle generation ---");
        Path csv = bundleGenerator.generateParamLimitCsv(config, outputDir);
        log.info("Approved data bundle generated at: {}", csv);
        log.info("=== DMN Pipeline PASSED ===");
    }

    private List<File> listDmnFiles(Path dir) {
        File[] files = dir.toFile().listFiles((d, name) -> name.endsWith(".dmn"));
        List<File> list = new ArrayList<>();
        if (files != null) {
            for (File f : files) list.add(f);
        }
        return list;
    }
}