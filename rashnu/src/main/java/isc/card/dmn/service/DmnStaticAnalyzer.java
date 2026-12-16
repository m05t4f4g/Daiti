package isc.card.dmn.service;

import isc.card.dmn.model.AnalysisReport;
import org.kie.api.KieServices;
import org.kie.api.builder.KieBuilder;
import org.kie.api.builder.KieFileSystem;
import org.kie.api.builder.Message;
import org.kie.api.builder.ReleaseId;
import org.kie.api.runtime.KieContainer;
import org.kie.api.runtime.KieRuntimeFactory;
import org.kie.dmn.api.core.DMNModel;
import org.kie.dmn.api.core.DMNRuntime;
import org.kie.dmn.validation.DMNValidator;
import org.kie.dmn.validation.dtanalysis.DMNDTAnalyser;
import org.kie.dmn.validation.dtanalysis.model.DTAnalysis;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class DmnStaticAnalyzer {

    private static final Logger log = LoggerFactory.getLogger(DmnStaticAnalyzer.class);

    public AnalysisReport analyze(File dmnFile) {
        try {
            DMNRuntime runtime = createRuntime(dmnFile);

            DMNModel model = runtime.getModels()
                    .stream()
                    .findFirst()
                    .orElse(null);

            if (model == null) {
                log.warn("No DMN model found in {}", dmnFile);
                return new AnalysisReport(false, List.of(), List.of(), List.of());
            }

            DMNDTAnalyser analyser = new DMNDTAnalyser(List.of());

            List<DTAnalysis> analyses = analyser.analyse(
                    model,
                    Set.of(DMNValidator.Validation.ANALYZE_DECISION_TABLE)
            );

            List<String> overlaps = new ArrayList<>();
            List<String> gaps = new ArrayList<>();
            List<String> subsumed = new ArrayList<>();

            for (DTAnalysis analysis : analyses) {
                analysis.getOverlaps().forEach(o -> overlaps.add(o.toString()));
                analysis.getGaps().forEach(g -> gaps.add(g.toString()));
            }

            boolean valid = overlaps.isEmpty() && gaps.isEmpty();
            return new AnalysisReport(valid, overlaps, gaps, subsumed);

        } catch (Exception e) {
            log.error("Static analysis failed for {}", dmnFile, e);
            return new AnalysisReport(false, List.of(), List.of(), List.of());
        }
    }

    private DMNRuntime createRuntime(File dmnFile) {
        KieServices ks = KieServices.Factory.get();
        KieFileSystem kfs = ks.newKieFileSystem();

        ReleaseId releaseId = ks.newReleaseId(
                "isc.card.dmn",
                "dmn-static-analysis",
                "1.0.0"
        );

        kfs.generateAndWritePomXML(releaseId);
        kfs.write(
                "src/main/resources/" + dmnFile.getName(),
                ks.getResources().newFileSystemResource(dmnFile)
        );

        KieBuilder kieBuilder = ks.newKieBuilder(kfs).buildAll();

        if (kieBuilder.getResults().hasMessages(Message.Level.ERROR)) {
            throw new IllegalStateException(
                    "DMN build failed: " + kieBuilder.getResults().getMessages()
            );
        }

        KieContainer kieContainer = ks.newKieContainer(releaseId);

        return KieRuntimeFactory
                .of(kieContainer.getKieBase())
                .get(DMNRuntime.class);
    }
}