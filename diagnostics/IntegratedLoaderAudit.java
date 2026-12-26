package io.github.mio.autopickupisland;

/** JVM-only policy regression. It does not install hooks or replace runtime verification. */
public final class IntegratedLoaderAudit {
    private static int checks;
    private static void check(boolean value, String label) {
        checks++;
        if (!value) throw new AssertionError(label);
    }
    private static Object[] query(String name, Object flags, Object user) { return new Object[]{name, flags, user}; }
    public static void main(String[] args) {
        String stock = "com.miui.contentcatcher", module = "io.github.mio.autopickupisland";
        check(CollectorLoaderPolicy.factoryQuery(10349, query(stock, 0L, 0)), "different-phone WeChat UID");
        check(CollectorLoaderPolicy.factoryQuery(99910349, query(stock, 0L, 999)), "secondary-profile same user");
        check(!CollectorLoaderPolicy.factoryQuery(10349, query(stock, 0L, 999)), "cross-user denied");
        check(!CollectorLoaderPolicy.factoryQuery(99910349, query(stock, 0L, 0)), "secondary to primary denied");
        for (int uid : new int[]{-1, 0, 1000, 9999, 20000, 99000, 100000})
            check(!CollectorLoaderPolicy.factoryQuery(uid, query(stock, 0L, 0)), "non-app uid " + uid);
        check(!CollectorLoaderPolicy.factoryQuery(10349, null), "null arguments");
        check(!CollectorLoaderPolicy.factoryQuery(10349, new Object[]{stock, 0L}), "short arguments");
        check(!CollectorLoaderPolicy.factoryQuery(10349, query(stock, 0, 0)), "int flags not long");
        check(!CollectorLoaderPolicy.factoryQuery(10349, query(stock, 0L, 0L)), "long user not int");
        check(!CollectorLoaderPolicy.factoryQuery(10349, query(stock, 1L, 0)), "factory accepts only original zero flags");
        check(!CollectorLoaderPolicy.factoryQuery(10349, query("com.tencent.mm", 0L, 0)), "unrelated package query");
        check(CollectorLoaderPolicy.moduleInfoQuery(10349, query(module, 1024L, 0)), "createPackageContext shared-library flags");
        check(!CollectorLoaderPolicy.moduleInfoQuery(10349, query(module, -1L, 0)), "negative app-info flags");
        check(!CollectorLoaderPolicy.moduleInfoQuery(10349, query(stock, 0L, 0)), "stock ApplicationInfo remains original");
        check(CollectorLoaderPolicy.sourceAllowed(10349, 10349, "com.tencent.mm", false), "WeChat identity from PMS");
        check(!CollectorLoaderPolicy.sourceAllowed(10350, 10349, "com.tencent.mm", true), "UID spoof");
        check(!CollectorLoaderPolicy.sourceAllowed(10349, 10349, "com.tencent.mobileqq", true), "QQ not implicitly added");
        check(CollectorLoaderPolicy.sourceAllowed(11842, 11842, "io.github.mio.autopickupfixture", true), "fixture UID portable");
        check(!CollectorLoaderPolicy.sourceAllowed(11842, 11842, "io.github.mio.autopickupfixture", false), "fixture signer mismatch");
        for (String name : io.github.mio.autopickupisland.coloros.ColorOsCollectorScope.NATIVE_PACKAGES) {
            check(CollectorLoaderPolicy.sourceAllowed(12345, 12345, name, false), "OEM native scope " + name);
            check(!CollectorLoaderPolicy.sourceAllowed(12346, 12345, name, true), "native UID spoof " + name);
        }
        check(!CollectorLoaderPolicy.sourceAllowed(12345, 12345, null, true), "null source");
        check(!CollectorLoaderPolicy.sourceAllowed(12345, 12345, "com.mxbc.mxsa.fake", true), "native package suffix spoof");
        check(CollectorLoaderPolicy.moduleMatches("/data/app/current/base.apk", "/data/app/current/base.apk", module, true), "loaded APK matches current install");
        check(!CollectorLoaderPolicy.moduleMatches("/data/app/old/base.apk", "/data/app/new/base.apk", module, true), "update requires system-server reload");
        check(!CollectorLoaderPolicy.moduleMatches("", "", module, true), "missing load identity");
        check(!CollectorLoaderPolicy.moduleMatches(null, "/data/app/base.apk", module, true), "null load identity");
        check(!CollectorLoaderPolicy.moduleMatches("/a", "/a", module, false), "disabled module");
        check(!CollectorLoaderPolicy.moduleMatches("/a", "/a", "io.github.mio.collectorcarrier", true), "legacy carrier cannot impersonate integrated APK");
        System.out.println("PASS " + checks + " integrated-loader boundary cases; no device/hook execution");
    }
}
