package io.github.mio.autopickupisland;

import android.content.Context;
import android.content.ContextWrapper;
import android.os.Bundle;
import android.os.Looper;
import dalvik.system.DelegateLastClassLoader;
import java.lang.reflect.*;
import java.util.*;

/** Isolated device-side original-PCR audit. No notification, network or host hook calls. */
public final class ColorOsPcrAudit {
    private static int assertions;
    private static Context auditContext;
    public static void main(String[] args) throws Exception {
        if (Looper.myLooper() == null) Looper.prepareMainLooper();
        Class<?> thread = Class.forName("android.app.ActivityThread");
        Object main = thread.getMethod("systemMain").invoke(null);
        Context system = (Context) thread.getMethod("getSystemContext").invoke(main);
        Context host = new ContextWrapper(system) {
            @Override public Context getApplicationContext() { return this; }
        };
        ClassLoader loader = new DelegateLastClassLoader(args[0], ClassLoader.getSystemClassLoader());
        Method assets = ColorOsRecognizer.class.getDeclaredMethod("assetContext", Context.class,
                java.io.File.class, ClassLoader.class);
        assets.setAccessible(true);
        Context context = (Context) assets.invoke(null, host, new java.io.File(args[0]), loader);
        auditContext = context;
        // Inject only into this disposable audit process; never changes the live module.
        Class<?> plugin = Class.forName("io.github.mio.autopickupisland.ColorOsRecognizer$Plugin");
        Constructor<?> ctor = plugin.getDeclaredConstructor(ClassLoader.class, Context.class);
        ctor.setAccessible(true);
        Field pluginField = ColorOsRecognizer.class.getDeclaredField("plugin");
        pluginField.setAccessible(true);
        pluginField.set(null, ctor.newInstance(loader, context));
        loader.loadClass("com.oplus.aiunit.plugin.utils.AssetUtils")
                .getMethod("setApplicationContext", Context.class).invoke(null, context);
        Class<?> processor = loader.loadClass("com.oplus.aiunit.plugin.business.OrderInfoProcessor");
        Object instance = processor.getField("INSTANCE").get(null);
        Method extract = processor.getMethod("oderInfoExtract", List.class, String.class, String.class);
        run(extract, instance, "kfc-detail", "kfc", "order/kfcOrderDetails/detail/index",
                "肯德基\n准备中\nA0270\n取餐码\n前面1单制作中，预计等待4分钟后取餐\n四味小食拼盘\n￥39.9\n下单时间\n2026-09-05 12:36:32");
        run(extract, instance, "kfc-list", "kfc", "home/pages/kfcNewOrderList/index",
                "肯德基\n我的订单\n取餐码 A0270\n2026-09-05 12:36:32\n四味小食拼盘\n共1件\n￥39.9");
        run(extract, instance, "luckin-detail", "luckin", "pages/order/orderDetail/orderDetail",
                "瑞幸咖啡\n等待取餐\n已制作完成，请前往自提点凭取餐码取餐\n004\n取餐码\n直减\n兑换券\n测试门店 No13804\n生椰拿铁\n冰\n下单时间\n2026-09-05 12:40:00");
        run(extract, instance, "luckin-coupon-only", "luckin", "",
                "瑞幸咖啡\n优惠券\n直减\n兑换券\n测试门店 No13804\n前往门店取餐");
        Bundle waiting = run(extract, instance, "luckin-not-expanded", "luckin", "pages/order/detail/detail",
                "瑞幸咖啡\n制作中\n取餐码\n生椰拿铁\n冰\n下单时间\n2026-09-05 12:40:00");
        check(waiting.getStringArrayList("orderCodeList").isEmpty(), "unexpanded page never invents a code");
        check("waiting".equals(waiting.getString("orderStatus")), "original Luckin waiting branch");
        Bundle lucky = run(extract, instance, "luckin-666-expanded", "luckin", "pages/order/detail/detail",
                "瑞幸咖啡\n等待取餐\n666\n取餐码\n幸运取餐码\n生椰拿铁\n冰\n下单时间\n2026-09-05 12:40:00");
        check(lucky.getStringArrayList("orderCodeList").contains("666"), "original accepts repeated-digit pickup code");
        Bundle luckyLabel = run(extract, instance, "luckin-666-lucky-label", "luckin", "pages/order/detail/detail",
                "瑞幸咖啡\n等待取餐\n幸运取餐码\n666\n生椰拿铁\n冰");
        check(luckyLabel.getStringArrayList("orderCodeList").contains("666"), "lucky label is accepted");
        Bundle inline = run(extract, instance, "luckin-666-inline-label", "luckin", "pages/order/detail/detail",
                "瑞幸咖啡\n等待取餐\n幸运取餐码 666\n生椰拿铁\n冰");
        check(inline.getStringArrayList("orderCodeList").contains("666"), "inline lucky code is accepted");
        Bundle advertisement = run(extract, instance, "luckin-666-advertisement", "luckin", "",
                "瑞幸咖啡\n活动中心\n赢取666幸运取餐码\n优惠券\n立即参与");
        check(advertisement.getStringArrayList("orderCodeList").isEmpty(), "ad sample is not a pickup code");
        verifyWaitingPolicy();
        Bundle starbucks = run(extract, instance, "starbucks-passphrase", "starbucks", "fixture/starbucks",
                "星巴克\n等待取餐\n取单口令\n318.测试咖啡\n小黄油拿铁\n冰");
        check(starbucks.getStringArrayList("orderCodeList").contains("318.测试咖啡"), "original Starbucks numeric-dot passphrase");
        Bundle starbucksInline = run(extract, instance, "starbucks-inline-passphrase", "starbucks", "fixture/starbucks",
                "星巴克\n等待取餐\n取单口令:319.测试咖啡\n小黄油拿铁\n冰");
        check(starbucksInline.getStringArrayList("orderCodeList").contains("319.测试咖啡"), "original inline passphrase");
        Bundle starbucksWrong = run(extract, instance, "starbucks-generic-fixture-negative", "starbucks", "fixture/starbucks",
                "星巴克\n等待取餐\n取餐码\nC318\n小黄油拿铁\n冰");
        check(starbucksWrong.getStringArrayList("orderCodeList").isEmpty(), "generic fixture is not Starbucks passphrase format");
        if (args.length > 1) {
            org.w3c.dom.Document doc = javax.xml.parsers.DocumentBuilderFactory.newInstance()
                    .newDocumentBuilder().parse(new java.io.File(args[1]));
            org.w3c.dom.NodeList nodes = doc.getElementsByTagName("string");
            for (int i = 0; i < nodes.getLength(); i++) {
                org.w3c.dom.Element node = (org.w3c.dom.Element) nodes.item(i);
                if (!"last_event".equals(node.getAttribute("name"))) continue;
                org.json.JSONObject event = new org.json.JSONObject(node.getTextContent());
                // Never print captured source text or identifiers from the user's actual page.
                run(extract, instance, "captured-last-event", event.optString("tagAppName"),
                        event.optString("route"), event.optString("content"));
            }
        }
        Method split = ColorOsRecognizer.class.getDeclaredMethod("contentLines", String.class);
        split.setAccessible(true);
        List<?> lines = (List<?>) split.invoke(null, "取餐码\n004\n已完成\n取餐码\n005\n已完成");
        check(lines.size() == 6, "repeated order boundaries retained");
        PickupEvent ad = new PickupEvent();
        ad.brand = "瑞幸咖啡";
        ad.content = "商品直减\n商品兑换券\n推荐芒果奶茶";
        ad.category = "tea";
        ColorOsRecognizer.Result empty = new ColorOsRecognizer.Result();
        empty.code = "004";
        check("瑞幸咖啡订单".equals(IslandPublisher.displayProduct(ad, empty)), "no promotion-derived product");
        check("base_bg_tea_style_common_cold.webp".equals(IslandPublisher.modelAsset(ad, empty)),
                "no recommendation-derived model");
        System.out.println("PASS " + assertions + " original-PCR/bridge assertions (not full-chain acceptance)");
    }

    private static Bundle run(Method extract, Object instance, String name, String brand,
                            String route, String text) {
        try {
            Bundle result = (Bundle) extract.invoke(instance, Arrays.asList(text.split("\\n")), brand, route);
            System.out.println(name + " codes=" + result.getStringArrayList("orderCodeList")
                    + " product=" + result.getString("productName")
                    + " status=" + result.getString("orderStatus")
                    + " orderPage=" + result.getBoolean("orderPageFlag")
                    + " processType=" + result.getString("processType"));
            PickupEvent event = new PickupEvent();
            event.tagAppName = brand;
            event.route = route;
            event.webView = true;
            event.pathObserved = !route.isEmpty();
            event.content = text;
            ColorOsRecognizer.Result adapted = new ColorOsRecognizer().recognize(auditContext, event, false);
            List<String> codes = result.getStringArrayList("orderCodeList");
            String first = codes == null || codes.isEmpty() ? "" : codes.get(0);
            check(first.equals(adapted.code), name + ": code matches original exactly");
            check(Objects.equals(result.getString("productName", ""), adapted.product), name + ": product parity");
            check(Objects.equals(result.getString("orderStatus", ""), adapted.status), name + ": status retained");
            check(Objects.equals(result.getString("orderTime", ""), adapted.orderTime), name + ": time retained");
            check(result.getBoolean("orderPageFlag") == adapted.orderPage, name + ": page flag retained");
            check("ColorOS-local".equals(adapted.engine), name + ": never substituted regex");
            return result;
        } catch (Throwable error) {
            Throwable root = error instanceof InvocationTargetException ? error.getCause() : error;
            System.out.println(name + " ERROR " + root);
            root.printStackTrace(System.out);
            throw new AssertionError(name, root);
        }
    }

    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        assertions++;
    }

    private static void verifyWaitingPolicy() throws Exception {
        String xml = "<config><scan isWebView=\"true\" category=\"coffee\" label=\"瑞幸咖啡\" package_name=\"com.tencent.mm\">"
                + "<need_waiting_status>true</need_waiting_status></scan></config>";
        Method parse = RuleRepository.class.getDeclaredMethod("parse", java.io.InputStream.class);
        parse.setAccessible(true);
        Object parsed = parse.invoke(null, new java.io.ByteArrayInputStream(
                xml.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        Field field = parsed.getClass().getDeclaredField("rules");
        field.setAccessible(true);
        Rule rule = ((List<Rule>) field.get(parsed)).get(0);
        check(rule.needWaitingStatus, "XML waiting policy retained");
        try (java.util.zip.ZipFile module = new java.util.zip.ZipFile("/data/local/tmp/mio-module-audit.apk");
             java.io.InputStream xmlInput = module.getInputStream(module.getEntry(
                     "assets/coloros/sys_aifluid_config_list.xml"))) {
            Object original = parse.invoke(null, xmlInput);
            boolean nativeLuckin = false, wechatLuckin = false;
            for (Rule item : (List<Rule>) field.get(original)) {
                if (!"luckin".equals(item.tagAppName)) continue;
                if ("com.tencent.mm".equals(item.packageName)) wechatLuckin |= item.needWaitingStatus;
                if ("com.lucky.luckyclient".equals(item.packageName)) nativeLuckin |= item.needWaitingStatus;
            }
            check(wechatLuckin, "shipped ColorOS XML enables WeChat Luckin waiting");
            check(nativeLuckin, "shipped ColorOS XML enables native Luckin waiting");
        }
        rule.packageName = "com.tencent.mm";
        PickupEvent event = rule.event("com.tencent.mm.plugin.appbrand.ui.AppBrandUI01",
                "gh_fa66ea1664f1", "pages/order/detail/detail", "", "", "取餐码", null, "test");
        check(event.needWaitingStatus, "rule waiting policy carried into event");
        PickupEvent decoded = PickupEvent.fromJson(event.toJson().toString());
        check(decoded != null && decoded.needWaitingStatus, "waiting policy survives process bridge");
        ColorOsRecognizer.Result result = new ColorOsRecognizer.Result();
        result.status = "waiting";
        check(result.waitingForCode(decoded), "unknown code is a semantic waiting state");
        check(!result.found(), "waiting never becomes a literal pickup code");
        result.code = "666";
        check(!result.waitingForCode(decoded) && result.found(), "real code supersedes waiting state");
        result.code = "";
        decoded.needWaitingStatus = false;
        check(!result.waitingForCode(decoded), "waiting policy disabled by default");
        decoded.needWaitingStatus = true;
        result.failure = "TestFailure";
        check(!result.waitingForCode(decoded), "parser failure cannot become waiting state");
    }
}
