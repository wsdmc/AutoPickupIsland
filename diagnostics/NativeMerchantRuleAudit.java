package io.github.mio.autopickupisland;

import io.github.mio.autopickupisland.coloros.ColorOsCollectorScope;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.zip.ZipFile;

/** Actual firmware + verified downloaded XML through the production parser.
 * Tests merchant Activity/event wiring, not invented merchant pages or purchases. */
public final class NativeMerchantRuleAudit {
    private static int checks;
    private static void check(boolean ok, String label) { checks++; if (!ok) throw new AssertionError(label); }
    public static void main(String[] args) throws Exception {
        try (ZipFile apk = new ZipFile(args[0]); InputStream builtin = apk.getInputStream(apk.getEntry("assets/coloros/sys_aifluid_config_list.xml"));
                InputStream cloud = new FileInputStream(args[1])) {
            audit(builtin); audit(cloud);
        }
        System.out.println("PASS " + checks + " native merchant XML/event assertions; 5 packages/26 Activities per XML; no merchant capture");
    }
    @SuppressWarnings("unchecked") private static void audit(InputStream xml) throws Exception {
        Method parse = RuleRepository.class.getDeclaredMethod("parse", InputStream.class); parse.setAccessible(true);
        Object result = parse.invoke(null, xml);
        Field field = result.getClass().getDeclaredField("rules"); field.setAccessible(true);
        List<Rule> rules = (List<Rule>) field.get(result);
        int packages = 0, activities = 0;
        for (Rule rule : rules) {
            if (rule.webView) continue;
            packages++;
            check(ColorOsCollectorScope.nativePackageAllowed(rule.packageName), "loader envelope covers XML native package");
            for (Rule.Target target : rule.activities) {
                activities++;
                check(rule.activityTarget(target.value) == target, "exact Activity target");
                check(rule.activityTarget(target.value + "Fake") == null, "no suffix guesses");
                var event = rule.event(target.value, rule.originId, target.value, "", "", "取餐码\n8216",
                        target, "synthetic-audit");
                check(!event.webView && event.activity.equals(target.value) && event.sourcePackage.equals(rule.packageName), "native event identity");
                check(event.route.equals(target.value) && event.tagAppName.equals(rule.tagAppName), "observed Activity passed to PCR");
            }
            if (rule.packageName.equals("com.mxbc.mxsa")) {
                check(rule.tagAppName.equals("icecreamtea") && rule.activities.size() == 3, "Mixue native PCR tag and three pages");
                check(rule.activityTarget("com.mxbc.mxsa.modules.order.status.wait.OrderWaitTakeAwayActivity").ignoreVisibility, "Mixue waiting ignoreVis");
                check(rule.activityTarget("com.mxbc.mxsa.modules.order.status.finish.OrderFinishActivity").ignoreVisibility, "Mixue finish ignoreVis");
                check(!rule.activityTarget("com.mxbc.mxsa.modules.main.MainActivity").ignoreVisibility, "Mixue home visibility");
                check(rule.activityTarget("com.mxbc.mxsa.modules.webview.WebViewActivity") == null, "Mixue blacklisted web page");
            }
        }
        check(packages == 5 && activities == 26, "official native envelope count");
    }
}
