package isc.card.dmn.service;
import isc.card.dmn.model.LimitRule;
import isc.card.dmn.model.ProductConfig;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
@Service
public class DataBundleGenerator {
 private static final Logger log=LoggerFactory.getLogger(DataBundleGenerator.class);
 public Path generateParamLimitCsv(ProductConfig config,Path outputDir)throws IOException{
  List<LimitRule> rules=config.getLimitRules();
  if(rules==null)throw new IllegalArgumentException("Product has no limitRules");
  Files.createDirectories(outputDir);
  Path file=outputDir.resolve("param_limit_"+config.getSwitchProductId()+".csv");
  try(CSVPrinter p=new CSVPrinter(Files.newBufferedWriter(file,StandardCharsets.UTF_8),
   CSVFormat.DEFAULT.builder().setHeader("limflag_fn","counttot_fn","amounttxn_fn","amounttot_fn","minamounttot_fn","limit_id","product_id","limit_name","period","isadault","mintype").build())){
   for(LimitRule r:rules)p.printRecord(Boolean.TRUE.equals(r.getActive())?"Y":"N",sentinel(r.getCapCount()),sentinel(r.getCapPerTxn()),sentinel(r.getCapTotal()),sentinel(r.getMinTotal()),r.getLimitId(),config.getSwitchProductId(),LimitNameResolver.derive(r),r.getPeriod(),Boolean.TRUE.equals(r.getIsDefault())?"Y":"N",r.getMintype()==null?"N":r.getMintype());
  }
  log.info("Generated param_limit CSV: {}",file);return file;
 }
 private String sentinel(Object v){if(v==null)throw new IllegalStateException("Missing limit value; refusing to export as unlimited");if("UNLIMITED".equals(v)||"NONE".equals(v))return "-1.0";if("ZERO".equals(v))return "0.0";return v.toString();}
}
