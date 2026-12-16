package isc.card.dmn.service;

import isc.card.dmn.model.LimitRule;
import isc.card.dmn.model.ProductConfig;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * گام ۵: تولید بستهٔ داده‌ای (CSV) از LimitRuleهای کانونیک.
 * این خروجی معادل param_limit_140.csv است که در mapping_contract تعریف شده.
 */
@Service
public class DataBundleGenerator {

    private static final Logger log = LoggerFactory.getLogger(DataBundleGenerator.class);

    public Path generateParamLimitCsv(ProductConfig config, Path outputDir) throws IOException {
        List<LimitRule> rules = config.getLimitRules();
        if (rules == null) return null;

        Path file = outputDir.resolve("param_limit_" + config.getSwitchProductId() + ".csv");
        try (CSVPrinter printer = new CSVPrinter(new FileWriter(file.toFile()),
                CSVFormat.DEFAULT.builder()
                        .setHeader("limflag_fn", "counttot_fn", "amounttxn_fn", "amounttot_fn",
                                "minamounttot_fn", "limit_id", "product_id", "limit_name",
                                "period", "isadault", "mintype")
                        .build())) {

            for (LimitRule r : rules) {
                printer.printRecord(
                        Boolean.TRUE.equals(r.getActive()) ? "Y" : "N",
                        sentinel(r.getCapCount()),
                        sentinel(r.getCapPerTxn()),
                        sentinel(r.getCapTotal()),
                        sentinel(r.getMinTotal()),
                        r.getLimitId(),
                        config.getSwitchProductId(),
                        deriveLimitName(r),
                        r.getPeriod(),
                        Boolean.TRUE.equals(r.getIsDefault()) ? "Y" : "N",
                        r.getMintype() != null ? r.getMintype() : "N"
                );
            }
        }

        log.info("Generated param_limit CSV: {}", file);
        return file;
    }

    private String sentinel(Object val) {
        if (val == null) return "-1.0";
        if ("UNLIMITED".equals(val)) return "-1.0";
        if ("NONE".equals(val)) return "-1.0";
        if ("ZERO".equals(val)) return "0.0";
        return val.toString();
    }

    private String deriveLimitName(LimitRule r) {
        String name = r.getScope() + "_" + r.getTxnType() + "_" + r.getChannel() + "_" + r.getPeriod();
        if ("ALT".equalsIgnoreCase(r.getCurrencyKind())) name += "_ALT";
        return name;
    }
}
