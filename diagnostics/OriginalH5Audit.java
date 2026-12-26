package io.github.mio.autopickupisland;

import java.lang.reflect.*;
import java.util.*;
import org.json.JSONArray;

/**
 * Runs unmodified Gleaner HTML parser against synthetic HTML, in a disposable app_process.
 * Does NOT instantiate application/services, collect pages, navigate, notify or use network.
 * Arg: original Gleaner APK. Never supply a user's captured HTML to this audit.
 * Obfuscated names below come from baksmali, NOT JADX's misleading mh.a -> ap.a alias.
 */
public final class OriginalH5Audit {
    private static int count;
    private final ClassLoader loader;
    private final Class<?> ruleType, inputType, callbackType, cssType;
    private final Object parser, helper;
    private OriginalH5Audit(String apk) throws Exception {
        loader = (ClassLoader) Class.forName("dalvik.system.DelegateLastClassLoader")
                .getConstructor(String.class, ClassLoader.class)
                .newInstance(apk, ClassLoader.getSystemClassLoader());
        // Only a diagnostic logging flag in this isolated process; APK bytes unchanged.
        loader.loadClass("di.h").getField("b").set(null, Boolean.FALSE);
        ruleType = loader.loadClass("mh.a$d");
        inputType = loader.loadClass("mh.a$b");
        callbackType = loader.loadClass("yk.p");
        cssType = loader.loadClass("oh.i");
        parser = loader.loadClass("mh.a").getConstructor().newInstance();
        helper = loader.loadClass("th.e").getField("a").get(null);
    }
    private static void check(boolean result, String label) {
        if (!result) throw new AssertionError(label);
        count++;
    }
    private Object rule(String field, int find, int result, String key,
                        String label, String tag, String attr) throws Exception {
        return ruleType.getConstructor(String.class, int.class, int.class, String.class,
                String.class, String.class, String.class)
                .newInstance(field, find, result, key, label, tag, attr);
    }
    private Object css(String method, String param, String link) throws Exception {
        return cssType.getConstructor(int.class, int.class, String.class, String.class,
                String.class, String.class, String.class, String.class, String.class)
                .newInstance(2, 1, ".code", "", "", "", method, param, link);
    }
    @SuppressWarnings("unchecked")
    private List<Map<String, String>> collect(String html, Object listRule,
            List<Object> itemRules, List<Object> fields, int expectedStatus) throws Exception {
        Object input = inputType.getConstructor(ruleType, List.class, String.class, List.class)
                .newInstance(listRule, itemRules, html, fields);
        Object[] received = new Object[2];
        int[] calls = {0};
        Object unit = loader.loadClass("jk.e0").getField("a").get(null);
        Object callback = Proxy.newProxyInstance(loader, new Class<?>[]{callbackType}, (proxy, method, args) -> {
            if (method.getName().equals("invoke")) {
                calls[0]++;
                received[0] = args[0]; received[1] = args[1];
                return unit;
            }
            return switch (method.getName()) {
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> args != null && args.length == 1 && proxy == args[0];
                case "toString" -> "SyntheticH5AuditCallback";
                default -> null;
            };
        });
        parser.getClass().getMethod("a", inputType, callbackType).invoke(parser, input, callback);
        check(calls[0] == 1 && Objects.equals(received[0], expectedStatus), "original collector completion/status");
        return received[1] == null ? List.of() : (List<Map<String, String>>)
                received[1].getClass().getMethod("a").invoke(received[1]);
    }
    private String text(String html, int result, String key, String label, String tag, String attr)
            throws Exception {
        List<Map<String, String>> rows = collect(html, null, List.of(),
                List.of(rule("code", 2, result, key, label, tag, attr)), 1);
        return rows.isEmpty() ? "" : rows.get(0).getOrDefault("code", "");
    }
    private void run() throws Exception {
        String html = "<div id='orders'><section class='order'><span class='code'>666</span>"
                + "<span class='status'>制作中</span></section><section class='order' style='display:none'>"
                + "<span class='code'>004</span><span class='status'>已完成</span></section></div>";
        List<Object> fields = List.of(rule("code", 2, 1, ".code", null, null, null),
                rule("status", 2, 1, ".status", null, null, null));
        List<Map<String, String>> rows = collect(html, rule("list", 1, 1, "orders", null, null, null),
                List.of(), fields, 1);
        check(rows.size() == 2, "original HTML parser keeps list item boundaries but does not render CSS visibility");
        check("666".equals(rows.get(0).get("code")) && "制作中".equals(rows.get(0).get("status")),
                "code and status stay in first order");
        check("004".equals(rows.get(1).get("code")), "second history item not merged into first row");
        rows = collect(html, null, List.of(rule("item", 2, 1, ".order:first-child", null, null, null)), fields, 1);
        check(rows.size() == 1 && "666".equals(rows.get(0).get("code")), "item selector scopes current order");
        check(text(html, 1, ".code", null, null, null).equals("666"), "resultType 1 selects first text");
        check(text(html, 2, ".code", null, null, null).equals("004"), "resultType 2 selects last text");
        check(text("<b class='code' data-code='0097'>other</b>", 1, ".code", null, null, "data-code")
                .equals("0097"), "attribute preserves leading zeros");
        check(text("<b class='code'>0521<i>old</i></b>", 5, ".code", null, null, null)
                .equals("0521"), "resultType 5 own text excludes child text");
        check(collect("", null, List.of(), fields, -1).isEmpty(), "empty HTML failure");
        check(collect(html, null, List.of(), List.of(), -1).isEmpty(), "empty rule list failure");
        // Wrapper is a ColorOS capture protocol, not raw HTML; use synthetic payload only.
        Object unpack = loader.loadClass("mh.a").getField("a").get(null);
        Method unwrap = unpack.getClass().getMethod("a", String.class);
        check(unwrap.invoke(unpack, new JSONArray().put("<p>old</p>").put("<p>current</p>").toString())
                .equals("<p>current</p>"), "capture wrapper selects last top-level entry");
        check(unwrap.invoke(unpack, new JSONArray().put(new JSONArray().put("route").put("<p>current</p>")).toString())
                .equals("<p>current</p>"), "capture wrapper selects second nested entry");
        Method condition = helper.getClass().getMethod("d", cssType, String.class);
        check(!(boolean) condition.invoke(helper, css("notnull", null, null), ""), "notnull rejects empty");
        check((boolean) condition.invoke(helper, css("contains", "取餐", null), "幸运取餐码"), "contains condition");
        check(!(boolean) condition.invoke(helper, css("equals", "已完成", null), "制作中"), "equals condition");
        Method transform = helper.getClass().getMethod("i", cssType, String.class);
        check(transform.invoke(helper, css(null, null, "pattern=[0-9]+"), "幸运取餐码666").equals("666"),
                "pattern link returns matched code");
        check(transform.invoke(helper, css(null, null, "制作中"), "making").equals("制作中"), "literal status mapping");
        check(transform.invoke(helper, css(null, null, "pattern=["), "666").equals("666"),
                "invalid original link regex retains result after caught exception");
    }
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("original Gleaner APK required");
        new OriginalH5Audit(args[0]).run();
        System.out.println("PASS " + count + " unmodified H5 parser assertions; synthetic HTML only, not live capture");
    }
}
