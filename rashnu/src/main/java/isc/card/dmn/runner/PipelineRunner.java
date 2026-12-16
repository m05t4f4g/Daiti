package isc.card.dmn.runner;

import isc.card.dmn.model.AnalysisReport;
import isc.card.dmn.model.ProductConfig;
import isc.card.dmn.service.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.io.File;
import java.nio.file.Path;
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

        log.info("=== DMN Pipeline started ===");

        // گام ۱: اعتبارسنجی XML همهٔ فایل‌های DMN
        File[] dmnFiles = dmnDir.toFile().listFiles((d, n) -> n.endsWith(".dmn"));
        if (dmnFiles != null) {
            for (File f : dmnFiles) {
                boolean valid = xmlValidator.isValid(f);
                log.info("DMN XML validation [{}]: {}", f.getName(), valid ? "PASS" : "FAIL");
            }
        }

        // گام ۲: Instanceiation
        ProductConfig config = instantiator.loadProductConfig(productYaml);
        Path concreteDir = base.resolve("layer3/products/140/resolved");
        File concreteFile = instantiator.instantiateDmn(
                dmnDir.resolve("60_limit_evaluation.dmn"), config, concreteDir);

        // گام ۳: تحلیل ایستا (Gap/Overlap)
        AnalysisReport report = staticAnalyzer.analyze(concreteFile);
        log.info("Static analysis result: valid={}, overlaps={}, gaps={}, subsumed={}",
                report.isValid(), report.getOverlaps().size(), report.getGaps().size(), report.getSubsumed().size());

        // گام ۴: تحلیل بین‌بعدی و حاکمیتی
        List<String> crossViolations = crossTableValidator.validate(config);
        List<String> regViolations = regulatoryValidator.validate(config);
        log.info("Cross-table violations: {}", crossViolations);
        log.info("Regulatory violations: {}", regViolations);

        // گام ۵: تولید بستهٔ داده
        Path csv = bundleGenerator.generateParamLimitCsv(config, outputDir);
        log.info("Data bundle generated at: {}", csv);

        log.info("=== DMN Pipeline finished ===");
    }
}
