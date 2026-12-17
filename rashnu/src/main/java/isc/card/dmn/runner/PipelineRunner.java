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

        log.info("============================================================");
        log.info("=== RASHNU DMN PIPELINE STARTED ===");
        log.info("[PIPELINE_INPUT] dmnDir={} productConfig={}", dmnDir, productYaml);

        // Discover all DMN files
        List<File> dmnFiles = listDmnFiles(dmnDir);
        log.info("[PIPELINE_INPUT] discoveredDmnFiles={} directory={}", dmnFiles.size(), dmnDir);
        if (dmnFiles.isEmpty()) {
            throw new IllegalStateException("No DMN files found in " + dmnDir);
        }

        // Step 1: XSD + Model validation (all files together because of imports)
        log.info("--- STEP 1/5: DMN schema, model and compilation validation ---");
        List<DMNMessage> validationMessages = xmlValidator.validateModel(dmnFiles);
        long errorCount = validationMessages.stream()
                .filter(m -> m.getSeverity() == DMNMessage.Severity.ERROR).count();
        long warningCount = validationMessages.stream()
                .filter(m -> String.valueOf(m.getSeverity()).toUpperCase().contains("WARN")).count();
        log.info("[DMN_VALIDATION_RESULT] files={} messages={} errors={} warnings={}",
                dmnFiles.size(), validationMessages.size(), errorCount, warningCount);
        if (errorCount > 0) {
            throw new IllegalStateException("DMN source validation failed with "
                    + errorCount + " error(s). Instantiation and downstream validation were skipped.");
        }
        log.info("[DMN_VALIDATION_RESULT] PASS");

        // Step 2: Load product YAML + instantiate every DMN with parameters
        log.info("--- STEP 2/5: Product configuration and DMN instantiation ---");
        ProductConfig config = instantiator.loadProductConfig(productYaml);
        log.info("[PRODUCT_CONFIG] productCode={} switchProductId={} limitRules={}",
                config.getProductCode(), config.getSwitchProductId(),
                config.getLimitRules() == null ? 0 : config.getLimitRules().size());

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
        log.info("[DMN_INSTANTIATION] sourceFiles={} resolvedFiles={} outputDir={}",
                dmnFiles.size(), concreteFiles.size(), resolvedDir);

        // Step 3: Static analysis (Gap/Overlap/Subsumption)
        log.info("--- STEP 3/5: Static DMN decision-table analysis ---");
        AnalysisReport report = staticAnalyzer.analyze(concreteFiles);
        log.info("[DMN_ANALYSIS_REPORT] valid={} complete={} detail={}",
                report.isValid(), report.isComplete(), report.getMessage());
        logFindings("OVERLAP", report.getOverlaps(), "warn");
        logFindings("GAP", report.getGaps(), "warn");
        logFindings("SUBSUMED", report.getSubsumed(), "info");
        logFindings("ANALYSIS_ERROR", report.getErrors(), "error");
        logFindings("ANALYSIS_LIMITATION", report.getLimitations(), "warn");

        // Step 4: Cross-table + Regulatory validation
        log.info("--- STEP 4/5: Cross-table and regulatory validation ---");
        List<String> crossViolations = crossTableValidator.validate(config);
        List<String> regViolations = regulatoryValidator.validate(config);

        log.info("[CROSS_TABLE_RESULT] constraints={} violations={}",
                config.getCrossTableConstraints() == null ? 0 : config.getCrossTableConstraints().size(),
                crossViolations.size());
        log.info("[REGULATORY_RESULT] violations={}", regViolations.size());

        // Summary and promotion gate
        boolean passed = errorCount == 0 && report.isValid() && report.isComplete()
                && crossViolations.isEmpty() && regViolations.isEmpty();

        log.info("============================================================");
        log.info("[RASHNU_PIPELINE_SUMMARY] status={} validationErrors={} validationWarnings={} "
                        + "overlaps={} gaps={} subsumed={} analysisErrors={} analysisLimitations={} "
                        + "crossViolations={} regulatoryViolations={}",
                passed ? "PASS" : "FAIL",
                errorCount, warningCount,
                report.getOverlaps().size(), report.getGaps().size(), report.getSubsumed().size(),
                report.getErrors().size(), report.getLimitations().size(),
                crossViolations.size(), regViolations.size());

        if (!passed) {
            log.error("[RASHNU_PIPELINE_GATE] FAIL; CSV bundle was not generated. "
                            + "Fix the findings above and run the pipeline again.");
            throw new IllegalStateException("Rashnu validation FAILED. No data bundle was generated. "
                    + "See [RASHNU_PIPELINE_SUMMARY] and preceding finding logs.");
        }

        // Step 5: Generate the switch data bundle only after every gate passes.
        log.info("--- STEP 5/5: Data bundle generation ---");
        Path csv = bundleGenerator.generateParamLimitCsv(config, outputDir);
        log.info("[DATA_BUNDLE] Approved data bundle generated at: {}", csv);
        log.info("=== RASHNU DMN PIPELINE PASSED ===");
        log.info("============================================================");
    }

    private void logFindings(String category, List<String> findings, String level) {
        if (findings == null || findings.isEmpty()) {
            log.info("[{}] none", category);
            return;
        }
        for (String finding : findings) {
            switch (level) {
                case "error" -> log.error("[{}] {}", category, finding);
                case "warn" -> log.warn("[{}] {}", category, finding);
                default -> log.info("[{}] {}", category, finding);
            }
        }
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
