package io.github.mio.autopickupisland;

import android.os.Looper;
import android.view.View;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import io.github.mio.autopickupisland.coloros.ColorOsWebProtocol;
import io.github.mio.autopickupisland.coloros.ColorOsWebTextParser;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;

/** Isolated original-code comparison. Synthetic input ONLY; no live WebView/JS,
 * Activity, service registration, hooks, screenshots, notifications or network.
 * Original APK/framework bytes are unchanged. Never include this class in the app.
 */
public final class WebProtocolAudit {
    private static int assertions, parserCases, scriptCases;
    private final ClassLoader original;
    private final Class<?> contextType, ruleType;
    private final Object parser;
    private final Method parse;

    private WebProtocolAudit(String exApk, String frameworkJar) throws Exception {
        if (Looper.getMainLooper() == null) Looper.prepareMainLooper();
        original = (ClassLoader) Class.forName("dalvik.system.DelegateLastClassLoader")
                .getConstructor(String.class, ClassLoader.class)
                .newInstance(exApk + ":" + frameworkJar, ClassLoader.getSystemClassLoader());
        contextType = original.loadClass("i6.j");
        ruleType = original.loadClass("m6.k");
        parser = original.loadClass("i6.l").getConstructor().newInstance();
        parse = parser.getClass().getDeclaredMethod("o", String.class, contextType, ruleType);
        parse.setAccessible(true);
    }

    private static void check(boolean value, String label) {
        if (!value) throw new AssertionError(label);
        assertions++;
    }
    private static void put(Object receiver, String name, Object value) throws Exception {
        Field field = receiver.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(receiver, value);
    }
    private record Policy(List<String> filterPaths, Set<String> cloud) implements ColorOsWebTextParser.PathPolicy {
        @Override public boolean useCloud(String path) { return path != null && cloud.contains(path); }
    }
    private Object rawRule(Policy policy) throws Exception {
        if (policy == null) return null;
        Object rule = ruleType.getConstructor().newInstance();
        put(rule, "c", true);
        ArrayList<Object> paths = new ArrayList<>();
        Constructor<?> target = original.loadClass("m6.n").getConstructor(String.class, boolean.class);
        for (String path : policy.filterPaths) paths.add(target.newInstance(path, policy.useCloud(path)));
        put(rule, "e", paths);
        return rule;
    }

    private ColorOsWebTextParser.Result compare(String raw, String previous, Policy policy) throws Exception {
        Object state = contextType.getConstructor().newInstance();
        contextType.getMethod("r", String.class).invoke(state, previous);
        parse.invoke(parser, raw, state, rawRule(policy));
        ColorOsWebTextParser.Result migrated = ColorOsWebTextParser.parse(raw, previous, policy);
        ColorOsWebTextParser.State result = migrated.state();
        check(Objects.equals(contextType.getMethod("h").invoke(state), result.route), "original route, case " + parserCases);
        check(Objects.equals(contextType.getMethod("l").invoke(state), result.href), "original href, case " + parserCases);
        check(Objects.equals(contextType.getMethod("i").invoke(state), result.query), "original query, case " + parserCases);
        check(Objects.equals(contextType.getMethod("m").invoke(state), result.wechatAppId), "original appId, case " + parserCases);
        check(Objects.equals(contextType.getMethod("d").invoke(state), result.texts()), "original ordered texts, case " + parserCases);
        check(!migrated.limitExceeded(), "normal original input not size-rejected");
        parserCases++;
        return migrated;
    }

    private static JSONArray row(Object route, Object text, int size) throws Exception {
        JSONArray row = new JSONArray().put("https://fixture.invalid/frame.html").put(text)
                .put(route).put("gh_fixture").put("ali_fixture");
        if (size < 5) row.remove(4);
        if (size >= 6) row.put("orderId=fixture-001&raw=%2F");
        if (size > 6) row.put("extra");
        return row;
    }

    private void parserCases() throws Exception {
        Policy policy = new Policy(List.of("detail", "list"), Set.of("detail"));
        List<Policy> policies = List.of(policy,
                new Policy(List.of("detail", "list"), Set.of()),
                new Policy(List.of("detail", "list"), Set.of("detail", "list")),
                new Policy(List.of(), Set.of()));
        for (Policy option : policies) {
            for (String previous : Arrays.asList(null, "", "detail", "list", "outside", "null")) {
                for (Object route : Arrays.asList("detail", "list", "outside", "", "null", JSONObject.NULL,
                        "detail/child", "detail?query=1", " detail ")) {
                    for (int size : new int[]{4, 5, 6, 7})
                        compare(row(route, "商品（冰）\n0521\n0521", size).toString(), previous, option);
                }
            }
        }
        for (Object text : Arrays.asList("", " ", JSONObject.NULL, 521, new JSONObject().put("x", 1)))
            compare(row("detail", text, 6).toString(), "", policy);
        for (String raw : Arrays.asList(null, "", "null", "[]", "{}", "[", " [ ] ", "[null]", "[1]"))
            compare(raw, "detail", policy);
        compare(row("detail", "text", 6).toString(), "", null);

        JSONArray list = row("list", "列表商品", 6);
        JSONArray detail = row("detail", "详情商品", 6);
        JSONArray outside = row("outside", "无关页面", 6);
        for (boolean stringEncoded : new boolean[]{false, true}) {
            for (JSONArray first : List.of(list, detail, outside)) {
                for (JSONArray second : List.of(list, detail, outside)) {
                    JSONArray batch = new JSONArray().put(stringEncoded ? first.toString() : first)
                            .put(stringEncoded ? second.toString() : second);
                    compare(batch.toString(), "", policy);
                    compare(batch.toString(), "detail", policy);
                }
            }
        }
        var duplicate = compare(new JSONArray().put(detail.toString()).put(detail.toString()).toString(), "", policy);
        check(duplicate.state().texts().equals(List.of("详情商品", "详情商品")), "original does not deduplicate DOM text");
        var partial = compare(new JSONArray().put(detail.toString()).put("[broken").put(list.toString()).toString(), "", policy);
        check(partial.malformed() && partial.state().texts().size() == 1, "original stops at malformed batch row, keeps earlier row");
        var detailThenList = compare(new JSONArray().put(detail.toString()).put(list.toString()).toString(), "", policy);
        check(detailThenList.state().texts().equals(List.of("详情商品")), "cloud-qualified detail is not overwritten by list");

        // Host-only safety limits intentionally exceed normal collection sizes; no raw comparison.
        check(ColorOsWebTextParser.parse("x".repeat(1_048_577), "", policy).limitExceeded(), "bounded input");
        JSONArray hugeBatch = new JSONArray();
        for (int i = 0; i < 65; i++) hugeBatch.put(detail.toString());
        var bounded = ColorOsWebTextParser.parse(hugeBatch.toString(), "", policy);
        check(bounded.limitExceeded() && bounded.state().texts().isEmpty(), "oversized batch rejected before partial merge");
        var missingPaths = ColorOsWebTextParser.parse(detail.toString(), "", new ColorOsWebTextParser.PathPolicy() {
            @Override public List<String> filterPaths() { return null; }
            @Override public boolean useCloud(String path) { throw new AssertionError("must not call"); }
        });
        check(missingPaths.state().texts().isEmpty(), "broken policy adapter null list fails closed");
    }

    /** Diagnostic-only interception of the script argument. No WebView constructor,
     * renderer, Activity, JavaScript execution or page capture is performed. */
    public static final class CaptureWebView extends WebView {
        String script;
        private CaptureWebView() { super((android.content.Context) null); }
        @Override public void evaluateJavascript(String script, ValueCallback<String> callback) {
            this.script = script;
        }
    }
    private void scriptCases() throws Exception {
        Class<?> helper = original.loadClass("android.view.viewextract.WebViewExtractHelper");
        Class<?> unsafe = Class.forName("sun.misc.Unsafe");
        Field singleton = unsafe.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        CaptureWebView view = (CaptureWebView) unsafe.getMethod("allocateInstance", Class.class)
                .invoke(singleton.get(null), CaptureWebView.class);
        for (String name : List.of("getPageId", "getDocumentHTML", "getLeafNodes", "getNodes")) {
            Method method = helper.getDeclaredMethod(name, View.class, String.class, Consumer.class);
            method.setAccessible(true);
            method.invoke(null, view, "", null);
            String migrated = switch (name) {
                case "getPageId" -> ColorOsWebProtocol.pageId();
                case "getDocumentHTML" -> ColorOsWebProtocol.documentHtml();
                case "getLeafNodes" -> ColorOsWebProtocol.legacyNodes(true);
                default -> ColorOsWebProtocol.legacyNodes(false);
            };
            check(migrated.equals(view.script), "original script bytes: " + name);
            scriptCases++;
        }
        Method content = helper.getDeclaredMethod("getMiniProgramContentByRoute", View.class, String.class,
                List.class, boolean.class, boolean.class, boolean.class, Consumer.class);
        content.setAccessible(true);
        for (List<String> paths : List.of(List.<String>of(), List.of("detail", "list"),
                List.of("引号\"/反斜杠\\/换行\n/%s", "detail?raw=%2F"))) {
            for (int flags = 0; flags < 8; flags++) {
                boolean ali = (flags & 1) != 0, label = (flags & 2) != 0, portal = (flags & 4) != 0;
                content.invoke(null, view, "", paths, ali, label, portal, null);
                check(ColorOsWebProtocol.contentByRoute(paths, ali, label, portal).equals(view.script), "original type4 exact formatting");
                scriptCases++;
            }
        }
        Method nodes = helper.getDeclaredMethod("getMiniProgramNodes", View.class, String.class, boolean.class, Consumer.class);
        nodes.setAccessible(true);
        for (boolean leaf : new boolean[]{false, true}) {
            nodes.invoke(null, view, "", leaf, null);
            check(ColorOsWebProtocol.miniProgramNodes(leaf).equals(view.script), "original type5 script bytes");
            scriptCases++;
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Original ExSystem APK and oplus-framework.jar required");
        WebProtocolAudit audit = new WebProtocolAudit(args[0], args[1]);
        audit.parserCases();
        audit.scriptCases();
        System.out.println("PASS " + assertions + " web-protocol assertions; original parser cases=" + parserCases
                + ", original script comparisons=" + scriptCases + "; no real DOM or full-chain acceptance");
    }
}
