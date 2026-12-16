package isc.card.dmn.service;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import isc.card.dmn.model.LimitRule;
import isc.card.dmn.model.ProductConfig;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
@Service
public class RegulatoryValidator {
 private static final Logger log=LoggerFactory.getLogger(RegulatoryValidator.class);
 private static final Set<String> ONLINE=Set.of("INT","INF","INTERNET","INTERNET_LOCAL","MOBILE_LOCAL");
 @Value("${dmn.model.base-path}") private String basePath;
 private Map<String,Object> caps=new HashMap<>();
 @PostConstruct void loadCaps()throws IOException{
  Path p=Path.of(basePath,"config","regulatory","caps.yaml");
  if(!Files.exists(p))throw new IOException("Required regulatory configuration not found: "+p);
  caps=new ObjectMapper(new YAMLFactory()).readValue(p.toFile(),Map.class);
  log.info("Loaded regulatory caps from {}: {}",p,caps);
 }
 public void applyCaps(ProductConfig config){
  Map<String,Object> effective=new LinkedHashMap<>();
  for(String key:List.of("cbiDailyCap","shaparakPosCap","shaparakOnlineCap","staticPinCap","minAge","shahabRequired")){
   if(!caps.containsKey(key))throw new IllegalStateException("Missing required regulatory cap: "+key);
   effective.put(key,caps.get(key));
  }
  config.setRegulatory(effective);
 }
 public List<String> validate(ProductConfig config){
  List<String> out=new ArrayList<>();if(config.getLimitRules()==null)return out;
  long cbi=asLong(caps.get("cbiDailyCap")),pos=asLong(caps.get("shaparakPosCap")),online=asLong(caps.get("shaparakOnlineCap"));
  // Product config says LEGAL. The CBI YAML comment limits this threshold to natural persons.
  boolean cbiApplies=!"LEGAL".equalsIgnoreCase(config.getCustomerGroup());
  for(LimitRule r:config.getLimitRules()){
   if(!Boolean.TRUE.equals(r.getActive())||!"D".equalsIgnoreCase(r.getPeriod()))continue;
   Long cap=r.capTotalAsLong();if(cap==null||cap<0)continue;
   String txn=upper(r.getTxnType()),channel=upper(r.getChannel()),scope=upper(r.getScope());
   if(cbiApplies&&"PURCHASE".equals(txn)&&"ALL".equals(scope)&&cap>cbi)
    out.add("Daily purchase cap "+cap+" exceeds CBI "+cbi+" for customerGroup="+config.getCustomerGroup());
   if("PURCHASE".equals(txn)&&"POS".equals(channel)&&cap>pos)
    out.add("POS purchase cap "+cap+" exceeds SHAPARAK "+pos);
   if("PURCHASE".equals(txn)&&ONLINE.contains(channel)&&cap>online)
    out.add("Online purchase cap "+cap+" exceeds SHAPARAK "+online+" (channel="+channel+")");
  }out.forEach(v->log.warn("Regulatory violation: {}",v));return out;
 }
 private String upper(String s){return s==null?"":s.toUpperCase(Locale.ROOT);}
 private long asLong(Object v){if(v instanceof Number n)return n.longValue();if(v==null)throw new IllegalStateException("Missing regulatory cap");try{return Long.parseLong(String.valueOf(v));}catch(NumberFormatException e){throw new IllegalStateException("Invalid regulatory cap: "+v,e);}}
}
