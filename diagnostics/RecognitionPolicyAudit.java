package io.github.mio.autopickupisland;

import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.ZipFile;
import io.github.mio.autopickupisland.coloros.ColorOsWebViewNames;

/** Isolated Android comparisons against the UNMODIFIED ExSystem APK.
 * Raw m6.k/n/l/m/h and g6.f.l/x are executed. Service-dependent g6.f.G/v/p are
 * smali-branch regression tests, not claimed as unmodified service execution.
 * Synthetic input + shipped rule XML only; no page capture, uploads or notifications.
 */
public final class RecognitionPolicyAudit {
    private static int assertions, rawComparisons, ruleCount;
    private static ClassLoader original;
    private static void check(boolean value, String label) {
        if (!value) throw new AssertionError(label);
        assertions++;
    }
    private static void parity(boolean value, String label) {
        check(value, label);
        rawComparisons++;
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 1 && (args.length != 2 || !"/data/local/tmp/mio-rus-verified-audit.xml".equals(args[1])))
            throw new IllegalArgumentException("Original ExSystem APK and optional verified RUS fixture required");
        original = (ClassLoader) Class.forName("dalvik.system.DelegateLastClassLoader")
                .getConstructor(String.class, ClassLoader.class)
                .newInstance(args[0], ClassLoader.getSystemClassLoader());
        TimeZone previousZone = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"));
            Parsed shipped;
            String shippedXml;
            try (ZipFile module = new ZipFile("/data/local/tmp/mio-module-audit.apk");
                 InputStream input = module.getInputStream(module.getEntry("assets/coloros/sys_aifluid_config_list.xml"))) {
                shippedXml = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                shipped = xml(shippedXml);
            }
            for (Rule rule : shipped.rules) compareRule(rule);
            check(ruleCount > 20, "shipped production catalog actually exercised");
            rawXmlReaders(shippedXml, shipped);
            webViewNames(shippedXml);
            if (args.length == 2) {
                byte[] received = java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(args[1]));
                ColorOsRusRules.verifyMd5(received, "b90ee6135c757746e77db08aaba29592");
                String cloudXml = new String(received, StandardCharsets.UTF_8);
                check(RuleRepository.checkedCloudVersion(cloudXml) == 20260702L, "actual downloaded XML root version");
                Parsed cloud = xml(cloudXml);
                check(cloud.rules.size() == 47, "actual cloud catalog size");
                for (Rule rule : cloud.rules) compareRule(rule);
                rawXmlReaders(cloudXml, cloud);
                webViewNames(cloudXml);
                System.out.println("Verified RUS XML 20260702 exercised against original rule/path readers; no active rules written");
            }
            webViewNameEdges();
            webSelectionBranches();
            syntheticPaths();
            xmlAndStatus(shipped);
            pageGate();
            rawTime();
            eventEvidence();
            System.out.println("PASS " + assertions + " recognition-policy assertions; raw comparisons="
                    + rawComparisons + ", rules=" + ruleCount
                    + "; no live capture or full-chain acceptance");
        } finally { TimeZone.setDefault(previousZone); }
    }

    private record Parsed(List<Rule> rules, ColorOsRecognitionPolicy policy) { }
    private static void webSelectionBranches() throws Exception {
        // Branch regression from i6.l.g/i/j SMALI, not unmodified service execution.
        var policy = xml("<config><webviewname package_name=\"com.eg.android.AlipayGphone\">"
                + "<item miniVersionCode=\"3411\">myweb_jar.t3</item>"
                + "<item miniVersionCode=\"3471\">myweb_jar.c4</item></webviewname></config>").policy;
        for (String pkg : List.of("com.tencent.mm", "com.eg.android.AlipayGphone", "com.ai.myapplication", "fixture.other")) {
            for (String source : List.of("appexit", "activityexit", "pagechange", "APPEXIT", "")) {
                for (int type : List.of(1, 3, 4)) {
                    for (long version : new long[]{0, 3410, 3411, 3470, 3471}) {
                        var selection = policy.webSelection(pkg, version, source, type);
                        check(selection.lastOnly() == (type != 4 || !pkg.equals("com.eg.android.AlipayGphone")), "g Alipay all-view vs i/j last-only");
                        check(selection.ignoreVisible() == (source.equals("appexit") || type == 4
                                && (source.equals("activityexit") || pkg.equals("com.ai.myapplication"))), "g/i/j visibility source difference");
                        List<String> expected = type == 4 && pkg.equals("com.eg.android.AlipayGphone") && version >= 3411
                                ? List.of(version >= 3471 ? "myweb_jar.c4" : "myweb_jar.t3") : List.of();
                        check(selection.classes().equals(expected), "only content stage consumes version class names");
                        check(selection.evaluateMethod().equals("evaluateJavascript") && !selection.enableWebGroup(), "OEM extraction defaults");
                    }
                }
            }
        }
        boolean refused = false;
        try { policy.webSelection("com.tencent.mm", 1, "appexit", 6); }
        catch (IllegalArgumentException required) { refused = true; }
        check(refused, "no navigation stage generated");
    }
    @SuppressWarnings("unchecked")
    private static Parsed parse(InputStream input) throws Exception {
        Method parser = RuleRepository.class.getDeclaredMethod("parse", InputStream.class);
        parser.setAccessible(true);
        Object result = parser.invoke(null, input);
        return new Parsed((List<Rule>) field(result, "rules"),
                (ColorOsRecognitionPolicy) field(result, "policy"));
    }
    private static Parsed xml(String text) throws Exception {
        return parse(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
    }
    private static Object field(Object object, String name) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }
    private static void put(Object object, String name, Object value) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(object, value);
    }

    private static void rawXmlReaders(String text, Parsed parsed) throws Exception {
        // Diagnostic process only. B/F/H/W never read instance state. Bypass m6.e's
        // constructor because it registers real ROM-update services in X(); do NOT run X.
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        Field singleton = unsafeClass.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        Class<?> rawType = original.loadClass("m6.e");
        Object raw = unsafeClass.getMethod("allocateInstance", Class.class)
                .invoke(singleton.get(null), rawType);
        Class<?> parserType = org.xmlpull.v1.XmlPullParser.class;
        Method paths = rawType.getDeclaredMethod("F", parserType);
        Method activities = rawType.getDeclaredMethod("H", parserType);
        Method black = rawType.getDeclaredMethod("B", parserType);
        Method preparing = rawType.getDeclaredMethod("W", parserType);
        for (Method method : List.of(paths, activities, black, preparing)) method.setAccessible(true);
        org.xmlpull.v1.XmlPullParser parser = android.util.Xml.newPullParser();
        parser.setInput(new StringReader(text));
        int index = -1, prepareIndex = 0;
        while (parser.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (parser.getEventType() != org.xmlpull.v1.XmlPullParser.START_TAG) continue;
            String name = parser.getName();
            if ("scan".equals(name)) index++;
            else if ("filter_paths".equals(name) || "monitor_activities".equals(name)) {
                boolean web = "filter_paths".equals(name);
                List<?> rawTargets = (List<?>) (web ? paths : activities).invoke(raw, parser);
                List<Rule.Target> targets = web ? parsed.rules.get(index).filterPaths : parsed.rules.get(index).activities;
                parity(rawTargets.size() == targets.size(), "raw XML target count");
                for (int i = 0; i < targets.size(); i++) {
                    Object originalTarget = rawTargets.get(i);
                    Class<?> type = originalTarget.getClass();
                    parity(targets.get(i).value.equals(type.getMethod("a").invoke(originalTarget)), "raw XML exact target value");
                    parity(targets.get(i).useCloud == (boolean) type.getMethod(web ? "b" : "c").invoke(originalTarget), "raw XML useCloud flag");
                    if (!web) parity(targets.get(i).ignoreVisibility == (boolean) type.getMethod("b").invoke(originalTarget), "raw XML ignoreVis flag");
                }
            } else if ("black_paths".equals(name)) {
                List<?> originalBlack = (List<?>) black.invoke(raw, parser);
                ArrayList<String> expected = new ArrayList<>();
                for (String item : parsed.rules.get(index).blackPaths.split(";"))
                    if (!item.trim().isEmpty()) expected.add(item.trim());
                parity(originalBlack.equals(expected), "raw XML blacklist includes literal null token");
            } else if (name.startsWith("order_prepare_status")) {
                Object entry = preparing.invoke(raw, parser);
                ColorOsRecognitionPolicy.PrepareStatus migrated = parsed.policy.preparing.get(prepareIndex++);
                parity(migrated.appName().equals(entry.getClass().getMethod("a").invoke(entry)), "raw XML prepare app name");
                parity(migrated.detailPath().equals(entry.getClass().getMethod("b").invoke(entry)), "raw XML prepare detail path");
                parity(migrated.statuses().equals(entry.getClass().getMethod("c").invoke(entry)), "raw XML prepare status list");
            }
        }
        check(index + 1 == parsed.rules.size(), "original XML readers traverse whole catalog");
    }

    private static void webViewNameEdges() throws Exception {
        webViewNames("""
                <config>
                <webviewname package_name="fixture.web">
                  <item miniVersionCode="7"> old.A ; old.B </item>
                  <item miniVersionCode="11"> new.A ; ;new.B;new.A; </item>
                  <item miniVersionCode="11">tie.must.not.win</item>
                  <item miniVersionCode=" 99 ">invalid.not.trimmed</item>
                  <item minVersionCode="1">wrong.attribute.spelling</item>
                  <item miniVersionCode="oops">invalid.number</item>
                  <item miniVersionCode="-9223372036854775808">lowest</item>
                  <item miniVersionCode="9223372036854775807">highest</item>
                  <item miniVersionCode="12"> ; ; </item>
                </webviewname>
                <webviewname package_name="fixture.replace"><item miniVersionCode="1">old</item></webviewname>
                <webviewname package_name="fixture.replace"><item miniVersionCode="2">replacement</item></webviewname>
                <webviewname package_name=" fixture.spaced "><item miniVersionCode="+2">value</item></webviewname>
                <webviewname><item miniVersionCode="1">missing.package</item></webviewname>
                </config>
                """);
        // Original I's closing-tag check is after next(), not before it. Keep
        // this cursor quirk visible rather than silently "fixing" OEM behavior.
        webViewNames("<config><webviewname package_name=\"fixture.empty\"/>"
                + "<webviewname package_name=\"fixture.following\"><item miniVersionCode=\"4\">after</item></webviewname></config>");
        String[] values = {null, "", " ", ";", ";a;;b;a;", " a \n ; b\t", "null", "a,b", "a\u00a0"};
        Class<?> rawItem = original.loadClass("m6.p$a");
        for (String value : values) {
            Object item = rawItem.getConstructor(long.class, String.class).newInstance(1L, value);
            parity(rawItem.getMethod("a").invoke(item).equals(new ColorOsWebViewNames.Item(1, value).classes()),
                    "original class-name splitting, whitespace, duplicates and literal null");
        }
    }

    private static void webViewNames(String text) throws Exception {
        ColorOsRecognitionPolicy migrated = xml(text).policy;
        Class<?> unsafeType = Class.forName("sun.misc.Unsafe");
        Field singleton = unsafeType.getDeclaredField("theUnsafe"); singleton.setAccessible(true);
        Class<?> readerType = original.loadClass("m6.e"), configType = original.loadClass("m6.h");
        Object reader = unsafeType.getMethod("allocateInstance", Class.class).invoke(singleton.get(null), readerType);
        Object config = configType.getConstructor().newInstance();
        Method read = readerType.getDeclaredMethod("I", org.xmlpull.v1.XmlPullParser.class, configType);
        read.setAccessible(true); // Never call m6.e constructor / ROM-update registration.
        var rawParser = android.util.Xml.newPullParser(); rawParser.setInput(new StringReader(text));
        var portParser = android.util.Xml.newPullParser(); portParser.setInput(new StringReader(text));
        Set<String> packages = new LinkedHashSet<>(Arrays.asList(null, "", "com.tencent.mm", "fixture.following"));
        int event;
        while ((event = rawParser.next()) != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            parity(event == portParser.next(), "webviewname parser event progression");
            if (event == org.xmlpull.v1.XmlPullParser.START_TAG && "webviewname".equals(rawParser.getName())) {
                packages.add(rawParser.getAttributeValue(null, "package_name"));
                read.invoke(reader, rawParser, config);
                ColorOsWebViewNames.read(portParser);
                parity(rawParser.getEventType() == portParser.getEventType()
                                && Objects.equals(rawParser.getName(), portParser.getName())
                                && rawParser.getLineNumber() == portParser.getLineNumber()
                                && rawParser.getColumnNumber() == portParser.getColumnNumber(),
                        "unmodified I parser cursor including empty-element behavior");
            }
        }
        parity(portParser.next() == org.xmlpull.v1.XmlPullParser.END_DOCUMENT, "webviewname parser end");
        packages.addAll(migrated.webViewNames.keySet());
        long[] versions = {Long.MIN_VALUE, -1, 0, 1, 2, 3, 4, 6, 7, 8, 10, 11, 12, 13, 99, 3410, 3411, 3470, 3471, 9999, Long.MAX_VALUE};
        for (String pkg : packages) {
            Object rawNames = configType.getMethod("E", String.class).invoke(config, pkg);
            ColorOsWebViewNames portNames = pkg == null ? null : migrated.webViewNames.get(pkg);
            parity((rawNames == null) == (portNames == null), "original package lookup/replacement");
            for (long version : versions) {
                Object expected = rawNames == null ? List.of() : rawNames.getClass().getMethod("b", long.class).invoke(rawNames, version);
                parity(expected.equals(portNames == null ? List.of() : portNames.select(version)),
                        "original stable descending first eligible group");
                check(migrated.webViewClasses(pkg, version).equals(version <= 0 ? List.of() : expected),
                        "i6.l.k installed-version gate");
            }
        }
    }

    private static void compareRule(Rule rule) throws Exception {
        Class<?> type = original.loadClass("m6.k");
        Object raw = type.getConstructor().newInstance();
        put(raw, "c", rule.webView);
        ArrayList<Object> paths = new ArrayList<>(), activities = new ArrayList<>();
        Constructor<?> pathCtor = original.loadClass("m6.n").getConstructor(String.class, boolean.class);
        Constructor<?> activityCtor = original.loadClass("m6.l")
                .getConstructor(String.class, boolean.class, boolean.class);
        for (Rule.Target item : rule.filterPaths) paths.add(pathCtor.newInstance(item.value, item.useCloud));
        for (Rule.Target item : rule.activities)
            activities.add(activityCtor.newInstance(item.value, item.ignoreVisibility, item.useCloud));
        put(raw, "e", paths);
        put(raw, "f", activities);
        ArrayList<String> black = new ArrayList<>();
        for (String entry : rule.blackPaths.split(";")) if (!entry.trim().isEmpty()) black.add(entry.trim());
        put(raw, "g", black);
        Method whitePath = type.getMethod("b", String.class), whiteActivity = type.getMethod("a", String.class);
        Method blacklist = type.getMethod("z", String.class), cloud = type.getMethod("w", String.class);
        LinkedHashSet<String> candidates = new LinkedHashSet<>(Arrays.asList(null, "", "null", "NULL",
                " ", "unknown", "black_all", "pages/order/detail/child"));
        for (Rule.Target target : rule.filterPaths) variations(candidates, target.value);
        for (Rule.Target target : rule.activities) variations(candidates, target.value);
        for (String value : black) variations(candidates, value);
        for (String value : candidates) {
            boolean path = (boolean) whitePath.invoke(raw, value);
            boolean activity = (boolean) whiteActivity.invoke(raw, value);
            boolean denied = (boolean) blacklist.invoke(raw, value);
            String identity = "rule " + ruleCount + " path=" + value;
            parity(path == rule.pathWhitelisted(value), identity + " raw white path");
            parity(activity == rule.activityWhitelisted(value), identity + " raw white activity");
            parity(denied == rule.isBlacklisted(value), identity + " raw blacklist");
            parity((boolean) cloud.invoke(raw, value) == rule.useCloud(value), identity + " raw useCloud");
            check((rule.pathTarget(value) != null) == (path && !denied), identity + " path selection");
            check((rule.activityTarget(value) != null) == (activity && !denied), identity + " activity selection");
        }
        ruleCount++;
    }
    private static void variations(Set<String> candidates, String value) {
        candidates.add(value);
        candidates.add(value + "/child");
        candidates.add("prefix." + value);
        candidates.add("/" + value);
        candidates.add(value + "?fixture=1");
        candidates.add(value.toUpperCase(Locale.ROOT));
    }

    private static Rule sampleRule(boolean webView, String blacklist) {
        Rule rule = new Rule();
        rule.webView = webView;
        rule.blackPaths = blacklist;
        rule.packageName = webView ? Constants.PKG_WECHAT : "fixture.native";
        rule.appName = "喜茶";
        rule.originId = webView ? "gh_fixture" : "";
        Rule.Target a = new Rule.Target();
        a.value = "pages/order/detail";
        a.useCloud = true;
        rule.filterPaths.add(a);
        Rule.Target b = new Rule.Target();
        b.value = "fixture.DetailActivity";
        b.useCloud = true;
        rule.activities.add(b);
        return rule;
    }
    private static void syntheticPaths() throws Exception {
        for (boolean web : new boolean[]{true, false}) {
            for (String black : List.of("", "black_all", "; black_all; ;", "black_all;pages/other",
                    "pages/order/detail", "fixture.DetailActivity")) compareRule(sampleRule(web, black));
        }
        Rule empty = new Rule();
        compareRule(empty);
        check(empty.pathTarget("pages/anything") == null, "empty whitelist is not allow-all");
    }

    private static void xmlAndStatus(Parsed shipped) throws Exception {
        ColorOsRecognitionPolicy defaults = xml("<config/>").policy;
        Object rawDefaults = original.loadClass("m6.h").getConstructor().newInstance();
        parity(defaults.useLabelPathChange == (boolean) rawDefaults.getClass().getMethod("I").invoke(rawDefaults), "raw path-change default");
        parity(defaults.sendCardWhenFuzzyMatch == (boolean) rawDefaults.getClass().getMethod("L").invoke(rawDefaults), "raw fuzzy-send default");
        parity(defaults.useRemoteAi == (boolean) rawDefaults.getClass().getMethod("o0").invoke(rawDefaults), "raw remote-text default");
        check(defaults.finishGapMinutes == 240, "smali m6.e constructor default gap");
        check(shipped.policy.useLabelPathChange && !shipped.policy.sendCardWhenFuzzyMatch, "shipped fuzzy switch not invented");
        check(shipped.policy.useRemoteAi && !shipped.policy.useRemoteImage
                && !shipped.policy.remoteImageSendCard && shipped.policy.useObserver, "all shipped algorithm flags retained");
        check(shipped.policy.preparing.size() == 3, "all native/WeChat prepare entries parsed");
        check(shipped.policy.blacklistedLabel("喜茶加盟助手"), "shipped fuzzy blacklist active");
        check(!shipped.policy.blacklistedLabel("喜茶GO"), "valid label not indiscriminately blocked");
        check(!shipped.policy.blacklistedLabel(null), "null label safe");
        ColorOsRecognitionPolicy policy = xml("<config>"
                + "<order_status_finish_time_gap>-1</order_status_finish_time_gap>"
                + "<order_prepare_status app_name=\"喜茶\" detail_activity=\"fixture.DetailActivity\" process_status=\"配餐中,待取餐\"/>"
                + "<order_prepare_status_wx app_name=\"喜茶\" detail_activity=\"pages/order/detail\" process_status=\"门店已接单,制茶中,确认取茶\"/>"
                + "<order_prepare_status_wx app_name=\"喜茶\" detail_activity=\"pages/order/detail\" process_status=\"二号规则\"/>"
                + "<order_prepare_status_ali app_name=\"喜茶\" detail_activity=\"pages/order/detail\" process_status=\"ALI准备中\"/>"
                + "</config>").policy;
        long now = System.currentTimeMillis();
        check(policy.initialState("completed", "", now) == 2, "disabled gap preserves completed");
        check(policy.initialState("uncompleted", "", now) == 1, "disabled gap preserves uncompleted");
        check(policy.initialState("waiting", "", now) == 0, "waiting before explicit override maps to unknown state");
        check(defaults.initialState("completed", "", now) == 1, "positive gap overrides completed even without time");
        check(defaults.initialState("completed", "broken", now) == 1, "invalid time follows original active fallback");
        check(xml("<config><order_status_finish_time_gap>90</order_status_finish_time_gap>"
                + "<order_status_finish_time_gap>bad</order_status_finish_time_gap></config>")
                .policy.finishGapMinutes == 90, "malformed later numeric value retains preceding one");
        usingPrepare(policy, ColorOsRecognitionPolicy.Host.WECHAT, "喜茶", "pages/order/detail", List.of("制茶中"), 1);
        usingPrepare(policy, ColorOsRecognitionPolicy.Host.WECHAT, "喜茶", "pages/order/detail", List.of("订单制茶中"), 8);
        usingPrepare(policy, ColorOsRecognitionPolicy.Host.WECHAT, "喜茶", "pages/order/detail", List.of("二号规则"), 8);
        usingPrepare(policy, ColorOsRecognitionPolicy.Host.WECHAT, "喜茶", "pages/order/detail/child", List.of("制茶中"), 0);
        usingPrepare(policy, ColorOsRecognitionPolicy.Host.ALIPAY, "喜茶", "pages/order/detail", List.of("制茶中"), 8);
        usingPrepare(policy, ColorOsRecognitionPolicy.Host.ALIPAY, "喜茶", "pages/order/detail", List.of("ALI准备中"), 1);
        usingPrepare(policy, ColorOsRecognitionPolicy.Host.NATIVE, "喜茶", "fixture.DetailActivity", List.of("配餐中"), 1);
        usingPrepare(policy, ColorOsRecognitionPolicy.Host.WECHAT, "其他品牌", "pages/order/detail", List.of("制茶中"), 0);
        usingPrepare(policy, ColorOsRecognitionPolicy.Host.WECHAT, "喜茶", "pages/order/detail", List.of(), 0);
        usingPrepare(policy, ColorOsRecognitionPolicy.Host.WECHAT, "喜茶", "pages/order/detail", null, 0);
        Constructor<?> prepareCtor = original.loadClass("m6.m").getConstructor(String.class, String.class, String.class);
        for (String statuses : List.of("配餐中, 待取餐", "", ",", "a,,b,", "a,a", "a\nb,c")) {
            Object raw = prepareCtor.newInstance("fixture", "detail", statuses);
            ColorOsRecognitionPolicy.PrepareStatus migrated = new ColorOsRecognitionPolicy.PrepareStatus(
                    ColorOsRecognitionPolicy.Host.NATIVE, "fixture", "detail", statuses);
            parity(raw.getClass().getMethod("c").invoke(raw).equals(migrated.statuses()), "raw status list splitting");
        }
        Rule rule = sampleRule(true, "");
        PickupEvent event = rule.event("MiniActivity", "gh_fixture", "pages/order/detail", "", "", "无准备状态", rule.filterPaths.get(0), "test");
        ColorOsRecognizer.Result result = new ColorOsRecognizer.Result();
        result.status = "completed";
        check(policy.orderState(event, rule, result, now) == 8, "time-empty prepare check overrides state");
        result.orderTime = "not-a-date";
        check(policy.orderState(event, rule, result, now) == 2, "nonempty invalid time still prevents prepare override");
        result.orderTime = "";
        result.status = "waiting";
        event.needWaitingStatus = true;
        check(policy.orderState(event, rule, result, now) == 1, "waiting semantic override is last");
        result.code = "666";
        check(policy.orderState(event, rule, result, now) == 8, "real lucky code no longer uses unknown override");
    }
    private static void usingPrepare(ColorOsRecognitionPolicy policy, ColorOsRecognitionPolicy.Host host,
                                     String name, String path, List<String> lines, int expected) {
        check(policy.preparingState(host, name, path, 0, lines) == expected, "smali prepare branch " + host + "/" + path);
    }

    private static void pageGate() throws Exception {
        Rule rule = sampleRule(true, "black_all");
        ColorOsRecognitionPolicy policy = xml("<config><use_label_path_change>true</use_label_path_change>"
                + "<use_remote_ai_plugin>true</use_remote_ai_plugin></config>").policy;
        check(!policy.rejectRealCodePage(true, rule, "pages/order/detail", false, false), "known exact page doesn't require PCR page flag");
        check(policy.rejectRealCodePage(true, rule, "pages/order/detail/child", false, true), "black-all child rejected despite page flag");
        check(policy.rejectRealCodePage(true, rule, "pages/order/detail", true, true), "default denies fuzzy even on known path");
        check(!policy.rejectRealCodePage(false, rule, "unknown", true, true), "mini gate not applied to native input");
        check(policy.rejectRealCodePage(true, null, "pages/order/detail", false, true), "bridge null rule fails safely");
        ColorOsRecognitionPolicy fuzzy = xml("<config><use_label_path_change>true</use_label_path_change>"
                + "<send_card_when_fuzzy_match>true</send_card_when_fuzzy_match></config>").policy;
        check(!fuzzy.rejectRealCodePage(true, rule, "pages/order/detail", true, true), "explicit fuzzy switch + page flag permits");
        check(fuzzy.rejectRealCodePage(true, rule, "pages/order/detail", true, false), "fuzzy switch still requires page flag");
        check(fuzzy.rejectRealCodePage(true, rule, "other", true, true), "fuzzy switch cannot override blacklist");
        rule.blackPaths = "";
        check(!fuzzy.rejectRealCodePage(true, rule, "other", true, true), "nonblack fuzzy page may be accepted when configured");
        check(fuzzy.rejectRealCodePage(true, rule, "", true, true), "empty actual path never accepted");
        check(!xml("<config/>").policy.rejectRealCodePage(true, rule, "other", true, false), "disabled path switch preserves original bypass");
        check(policy.remoteTextEligible(rule, "pages/order/detail", true, 1), "cloud eligibility uses exact configured page");
        check(!policy.remoteTextEligible(rule, "pages/order/detail/child", true, 1), "cloud eligibility does not prefix-match");
        check(!policy.remoteTextEligible(rule, "pages/order/detail", true, 2), "completed excludes remote text");
        check(!policy.remoteTextEligible(rule, "pages/order/detail", true, 8), "not-preparing excludes remote text");
        check(!policy.remoteTextEligible(rule, "pages/order/detail", false, 1), "no-code excludes remote text");
        for (int state = 0; state <= 8; state++) {
            check(ColorOsRecognitionPolicy.acceptNewLocalCandidate(state) == (state != 2 && state != 8),
                    "n6.e.a candidate-cache state gate " + state);
        }
    }

    private static void rawTime() throws Exception {
        Class<?> handler = original.loadClass("g6.f");
        Method status = handler.getMethod("l", String.class, long.class);
        Method within = handler.getMethod("x", String.class, long.class, boolean.class);
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm");
        ArrayList<String> times = new ArrayList<>(Arrays.asList(null, "", "bad", "2026-02-31T10:00",
                "2026-09-05T25:00", "2026-09-05T12:34:59+08:00"));
        long now = System.currentTimeMillis();
        for (int minutes : new int[]{-90, -1, 0, 1, 29, 30, 31, 239, 240, 241, 1500})
            times.add(format.format(new Date(now - minutes * 60_000L)));
        for (String time : times) for (long gap : new long[]{-1, 0, 30, 240}) {
            long before = System.currentTimeMillis();
            int raw = (int) status.invoke(null, time, gap);
            long after = System.currentTimeMillis();
            parity(raw == ColorOsRecognitionPolicy.stateFromTime(time, gap, before)
                    || raw == ColorOsRecognitionPolicy.stateFromTime(time, gap, after), "raw time status boundary");
            for (boolean nonpositive : new boolean[]{true, false}) {
                before = System.currentTimeMillis();
                boolean originalResult = (boolean) within.invoke(null, time, gap, nonpositive);
                after = System.currentTimeMillis();
                parity(originalResult == ColorOsRecognitionPolicy.withinTime(time, gap, nonpositive, before)
                        || originalResult == ColorOsRecognitionPolicy.withinTime(time, gap, nonpositive, after), "raw recent-time predicate");
            }
        }
    }

    private static void eventEvidence() {
        Rule rule = sampleRule(true, "");
        rule.launchPath = "pages/order/list";
        PickupEvent observed = rule.event("MiniActivity", "gh_fixture", "pages/order/detail", "fixture=1",
                "", "取餐码\n666", rule.filterPaths.get(0), "test");
        observed.actualTaskLabel = "喜茶GO";
        observed.fuzzyMatch = true;
        PickupEvent decoded = PickupEvent.fromJson(observed.toJson().toString());
        check(decoded != null && decoded.pathObserved && decoded.useCloud && decoded.webView
                && decoded.fuzzyMatch && "喜茶GO".equals(decoded.actualTaskLabel)
                && "喜茶".equals(decoded.ruleAppName) && "gh_fixture".equals(decoded.ruleOriginId), "evidence survives IPC");
        check("pages/order/detail".equals(decoded.recognitionPath()), "parser uses actual path, not launch path");
        check("pages/order/list".equals(decoded.openPath()), "configured launch path remains navigation-only");
        PickupEvent oddPath = rule.event("MiniActivity", "gh_fixture", "/pages/order/detail?fixture=1", "",
                "", "取餐码", null, "test");
        PickupEvent oddDecoded = PickupEvent.fromJson(oddPath.toJson().toString());
        check(oddDecoded != null && "/pages/order/detail?fixture=1".equals(oddDecoded.recognitionPath())
                && rule.pathTarget(oddDecoded.recognitionPath()) == null, "IPC cannot normalize a nonwhite actual path into a white one");
        observed.route = " pages/order/detail ";
        PickupEvent spaced = PickupEvent.fromJson(observed.toJson().toString());
        check(spaced != null && " pages/order/detail ".equals(spaced.recognitionPath())
                && rule.pathTarget(spaced.recognitionPath()) == null, "captured whitespace not silently canonicalized");
        PickupEvent missing = rule.event("MiniActivity", "gh_fixture", "", "", "", "取餐码\n666", null, "test");
        check(missing.isStructurallyValid() && !missing.pathObserved && missing.recognitionPath().isEmpty(), "unknown path retained as diagnostic event");
        ColorOsRecognizer.Result gated = new ColorOsRecognizer().recognize(null, missing, false);
        check(!gated.found() && "ActualMiniProgramPathUnavailable".equals(gated.failure), "no plugin/context access for unknown mini path");
        RouteCache.clear();
        RouteCache.update(observed);
        RouteCache.update(missing);
        check(RouteCache.best() == observed, "missing path cannot overwrite known navigation");
        RouteCache.clear();
        PickupEvent legacy = PickupEvent.fromJson("{\"sourcePackage\":\"com.tencent.mm\",\"activity\":\"MiniActivity\","
                + "\"appId\":\"gh_fixture\",\"route\":\"pages/order/detail\",\"modelFallback\":true}");
        check(legacy != null && !legacy.useCloud && !legacy.pathObserved, "legacy guessed route/model flag not trusted");
        Rule nativeRule = sampleRule(false, "");
        PickupEvent nativeEvent = nativeRule.event("fixture.DetailActivity", "", "wrong/config/path", "", "", "取餐码", null, "test");
        check("fixture.DetailActivity".equals(nativeEvent.recognitionPath()), "native PCR receives observed Activity");
        check(!new ColorOsRecognizer().recognize(null, null, false).found(), "null input safe");
    }
}
