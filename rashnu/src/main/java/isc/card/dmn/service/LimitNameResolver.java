package isc.card.dmn.service;

import isc.card.dmn.model.LimitRule;
import java.util.Map;

/** One canonical limit-name implementation shared by validation and export. */
public final class LimitNameResolver {
    private static final Map<String,String> TXN_SHORT = Map.ofEntries(
        Map.entry("PURCHASE","PUR"), Map.entry("WITHDRAWAL","WDR"),
        Map.entry("TRANSFER_OUT_LOCAL","TSFOUT"), Map.entry("TRANSFER_OUT_SHETAB","TSFOUT"),
        Map.entry("TRANSFER_IN","TSFIN"), Map.entry("DEPOSIT","DEP"),
        Map.entry("CHARGE","CHARGE"), Map.entry("FIXPIN","FIXPIN"),
        Map.entry("TICKET","TICKET"), Map.entry("BALANCE_INQUIRY","INQ"));
    private static final Map<String,String> PERIOD_LONG = Map.of(
        "D","DAILY","M","MONTHLY","Y","YEARLY","P","FIX");
    private LimitNameResolver() {}
    public static String derive(LimitRule r) {
        String scope = r.getScope() == null ? "ALL" : r.getScope();
        String txnType = r.getTxnType() == null ? "" : r.getTxnType().toUpperCase();
        String txn = TXN_SHORT.getOrDefault(txnType, txnType);
        String channel = r.getChannel() == null ? "ALL" : r.getChannel();
        String periodCode = r.getPeriod() == null ? "" : r.getPeriod().toUpperCase();
        String period = PERIOD_LONG.getOrDefault(periodCode, periodCode);
        String name = scope + "_" + txn + "_" + channel + "_" + period;
        return "ALT".equalsIgnoreCase(r.getCurrencyKind()) ? name + "_ALT" : name;
    }
}
