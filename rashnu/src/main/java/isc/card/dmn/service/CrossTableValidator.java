package isc.card.dmn.service;
import isc.card.dmn.model.LimitRule;
import isc.card.dmn.model.ProductConfig;
import org.kie.dmn.feel.FEEL;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import java.util.*;
@Service
public class CrossTableValidator {
 private static final Logger log=LoggerFactory.getLogger(CrossTableValidator.class);
 private final FEEL feel=FEEL.newInstance(Thread.currentThread().getContextClassLoader(),List.of());
 public List<String> validate(ProductConfig config){
  List<String> violations=new ArrayList<>();
  if(config.getCrossTableConstraints()==null||config.getLimitRules()==null)return violations;
  Map<String,Object> context=buildContext(config);
  for(Map<String,Object> c:config.getCrossTableConstraints()){
   String id=String.valueOf(c.get("id")),expr=String.valueOf(c.get("expression"));
   try{Object result=feel.evaluate(expr,context);if(!Boolean.TRUE.equals(result)){violations.add("["+id+"] violated or indeterminate: "+expr);log.warn("Cross-table constraint [{}] failed: {}",id,expr);}else log.info("Cross-table constraint [{}] PASS",id);}
   catch(Exception e){violations.add("["+id+"] evaluation error: "+e.getMessage());log.error("Cross-table constraint [{}] failed: {}",id,expr,e);}
  }return violations;
 }
 private Map<String,Object> buildContext(ProductConfig config){
  Map<String,Object> ctx=new HashMap<>();ctx.put("customerGroup",config.getCustomerGroup());
  for(LimitRule r:config.getLimitRules()){
   String name=LimitNameResolver.derive(r);Map<String,Object> v=new HashMap<>();
   v.put("capPerTxn",r.capPerTxnAsLong());v.put("capCount",r.capCountAsLong());v.put("capTotal",r.capTotalAsLong());v.put("minTotal",r.minTotalAsLong());v.put("active",Boolean.TRUE.equals(r.getActive()));
   if(ctx.containsKey(name))throw new IllegalArgumentException("Duplicate canonical limit name: "+name);
   ctx.put(name,v);
  }return ctx;
 }
}
