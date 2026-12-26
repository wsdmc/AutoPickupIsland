package io.github.mio.autopickupisland;

import android.content.SharedPreferences;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;

/** Device-side assertions; private disposable preferences, no changes to user policy. */
public final class RuleRegression {
    private static int assertions;
    public static void main(String[] args) throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"));
        long beforeMidnight = java.time.ZonedDateTime.parse("2026-09-04T23:59:00+08:00[Asia/Shanghai]").toInstant().toEpochMilli();
        check(PickupDeduplication.suppress("tea|0521", "tea|0521", beforeMidnight + 20_000L, beforeMidnight), "same-day short repeat suppressed");
        check(!PickupDeduplication.suppress("tea|0521", "tea|0521", beforeMidnight + 120_000L, beforeMidnight), "midnight same code allowed");
        check(!PickupDeduplication.suppress("tea|0521", "tea|0521", beforeMidnight + 86_400_000L, beforeMidnight), "next day same code without intervening order allowed");
        check(!PickupDeduplication.suppress("coffee|0521", "tea|0521", beforeMidnight + 20_000L, beforeMidnight), "different scene same code allowed");
        check(!PickupDeduplication.suppress("tea|0521", "tea|0521", beforeMidnight - 20_000L, beforeMidnight), "clock rollback does not suppress indefinitely");
        check(PageChangeSignalService.relevantChange(0), "unspecified WebView content changes accepted");
        check(PageChangeSignalService.relevantChange(android.view.accessibility.AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT), "text changes accepted");
        check(PageChangeSignalService.relevantChange(android.view.accessibility.AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE), "subtree replacement accepted");
        check(!PageChangeSignalService.relevantChange(android.view.accessibility.AccessibilityEvent.CONTENT_CHANGE_TYPE_CONTENT_DESCRIPTION), "description-only changes ignored");
        check(PageChangeSignalService.signalDelay(10_000L, 0L) == 300L, "isolated change coalesces for 300ms");
        check(PageChangeSignalService.signalDelay(10_100L, 10_000L) == 900L, "burst throttled to one signal per second");
        check(PageChangeSignalService.signalDelay(11_000L, 10_000L) == 300L, "idle interval has no permanent polling penalty");
        Method inherited = SafeReflection.method(ReflectionChild.class, "number", int.class);
        check(inherited != null && (int) inherited.invoke(new ReflectionChild()) == 42, "protected reflection resolves inherited private method");
        check(inherited == SafeReflection.method(ReflectionChild.class, "number", int.class), "reflection lookup is cached");
        check(SafeReflection.method(ReflectionChild.class, "number", boolean.class) == null, "wrong return ABI is rejected");
        check(SafeReflection.method(ReflectionChild.class, "absent", int.class) == null, "missing symbol fails closed");
        check(SafeReflection.noArg(new ReflectionChild(), "broken") == null, "throwing getter cannot escape");
        check(SafeReflection.noArg(new ReflectionChild(), "staticGetter") == null, "static getter is not treated as instance method");
        check(SafeReflection.noArg(null, "number") == null, "null reflection receiver is safe");
        android.app.Notification card = new android.app.Notification();
        card.extras = new android.os.Bundle();
        check(!PickupNotificationScope.owns(Constants.PKG_VOICE_ASSIST, card), "ordinary XiaoAi notification stays untouched");
        card.extras.putBoolean("mio.auto_pickup", true);
        check(!PickupNotificationScope.owns(Constants.PKG_VOICE_ASSIST, card), "single marker cannot suppress background");
        card.extras.putBoolean("mio.voiceassist.native_memory_scene", true);
        check(PickupNotificationScope.owns(Constants.PKG_VOICE_ASSIST, card), "own native pickup card matches");
        check(!PickupNotificationScope.owns(Constants.PKG_WECHAT, card), "foreign package with same markers stays untouched");
        check(!PickupNotificationScope.owns(Constants.PKG_VOICE_ASSIST, null), "null notification stays untouched");
        Rule tea = nativeRule("TeaPickupActivity");
        Rule coffee = nativeRule("CoffeePickupActivity");
        Rule food = nativeRule("CateringPickupActivity");
        check(!RuleRepository.containsSameRule(List.of(tea), coffee), "same package/count, different activity survives");
        check(!RuleRepository.containsSameRule(List.of(tea, coffee), food), "third native activity survives");
        check(RuleRepository.containsSameRule(List.of(tea), nativeRule("TeaPickupActivity")), "exact duplicate suppressed");
        Rule changedFlag = nativeRule("TeaPickupActivity");
        changedFlag.activities.get(0).useCloud = true;
        check(!RuleRepository.containsSameRule(List.of(tea), changedFlag), "different extraction flags survive");
        Rule web1 = webRule("pages/order/one");
        Rule web2 = webRule("pages/order/two");
        check(!RuleRepository.containsSameRule(List.of(web1), web2), "different mini-program paths survive");
        Method parse = RuleRepository.class.getDeclaredMethod("parse", InputStream.class);
        parse.setAccessible(true);
        Object parsed;
        try (InputStream input = new FileInputStream(args[0])) { parsed = parse.invoke(null, input); }
        Field rulesField = parsed.getClass().getDeclaredField("rules");
        rulesField.setAccessible(true);
        List<Rule> fixtures = (List<Rule>) rulesField.get(parsed);
        List<Rule> merged = new ArrayList<>();
        for (Rule rule : fixtures) if (!RuleRepository.containsSameRule(merged, rule)) merged.add(rule);
        check(merged.size() == 4, "all four shipped fixtures survive merge");
        for (String activity : List.of("TeaPickupActivity", "CoffeePickupActivity", "CateringPickupActivity")) {
            int matches = 0;
            for (Rule rule : merged) if (rule.activityTarget(Constants.PKG_TEST_FIXTURE + "." + activity) != null) matches++;
            check(matches == 1, activity + " has exactly one matching rule");
        }
        // A separate preference file isolates this regression from the installed provider's state.
        File scratch = File.createTempFile("mio-rule-regression-", ".xml", new File("/data/local/tmp"));
        Constructor<?> constructor = Class.forName("android.app.SharedPreferencesImpl")
                .getDeclaredConstructor(File.class, int.class);
        constructor.setAccessible(true);
        SharedPreferences prefs = (SharedPreferences) constructor.newInstance(scratch, 0);
        prefs.edit().putString("cloud_applet_whitelist", "fixture-only")
                .putString("rules_overlay", "fixture-xml").putLong("rules_revision", 42)
                .putBoolean("local_image_ocr", false).putString("last_code", "C308").commit();
        BridgeProvider provider = new BridgeProvider();
        Field field = BridgeProvider.class.getDeclaredField("prefs");
        field.setAccessible(true);
        field.set(provider, prefs);
        provider.call("clear", null, null);
        check("fixture-only".equals(prefs.getString("cloud_applet_whitelist", "")), "clear preserves cloud policy");
        check("fixture-xml".equals(prefs.getString("rules_overlay", "")), "clear preserves imported policy");
        check(prefs.getLong("rules_revision", 0) == 42, "clear preserves revision");
        check(!prefs.contains("last_code"), "clear removes diagnostic result");
        prefs.edit().commit();
        scratch.delete();
        new File(scratch.getPath() + ".bak").delete();
        System.out.println("PASS: " + assertions + " assertions");
        System.exit(0);
    }
    private static Rule nativeRule(String activity) {
        Rule rule = new Rule();
        rule.packageName = Constants.PKG_TEST_FIXTURE;
        Rule.Target target = new Rule.Target();
        target.value = Constants.PKG_TEST_FIXTURE + "." + activity;
        rule.activities.add(target);
        return rule;
    }
    private static Rule webRule(String path) {
        Rule rule = nativeRule("unused");
        rule.activities.clear();
        rule.webView = true;
        rule.originId = "gh_fixture";
        Rule.Target target = new Rule.Target();
        target.value = path;
        rule.filterPaths.add(target);
        return rule;
    }
    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        assertions++;
        System.out.println("OK " + label);
    }
    private static class ReflectionParent {
        private int number() { return 42; }
        public Object broken() { throw new NullPointerException("fixture"); }
        public static Object staticGetter() { return "must not invoke"; }
    }
    private static final class ReflectionChild extends ReflectionParent { }
}
