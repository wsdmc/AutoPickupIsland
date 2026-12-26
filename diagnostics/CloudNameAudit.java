package io.github.mio.autopickupisland;

import java.io.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** JVM-only merge/response-boundary checks. No services, phone, network or notification. */
public final class CloudNameAudit {
    private static int assertions;
    private static void check(boolean pass) { if (!pass) throw new AssertionError("case " + assertions); assertions++; }
    private interface Action { void run() throws Exception; }
    private static void rejects(Action action) throws Exception {
        try { action.run(); } catch (IOException expected) { assertions++; return; }
        throw new AssertionError("expected IOException");
    }
    public static void main(String[] args) throws Exception {
        check("0528".equals(NativePickupCode.accept("0528", "icecreamtea")));
        check("C318".equals(NativePickupCode.accept("c318", "starbucks")));
        check("318.测试咖啡".equals(NativePickupCode.accept("318.测试咖啡", "starbucks")));
        check("318.Coffee".equals(NativePickupCode.accept("318.Coffee", "starbucks")));
        check(NativePickupCode.accept("318.测试咖啡", "icecreamtea").isEmpty());
        check(NativePickupCode.accept("318.测试咖啡", null).isEmpty());
        check(NativePickupCode.accept(null, "starbucks").isEmpty());
        check(NativePickupCode.accept("318.测\n试", "starbucks").isEmpty());
        check(NativePickupCode.accept("318.测\u202e试", "starbucks").isEmpty());
        check(NativePickupCode.accept("318." + "测".repeat(30), "starbucks").isEmpty());
        String id = "12345678-abcd-abcd-abcd-123456789abc";
        for (int bits = 0; bits < 64; bits++) {
            boolean enabled = (bits & 1) != 0, cancelled = (bits & 2) != 0;
            boolean revision = (bits & 4) != 0, timely = (bits & 8) != 0;
            boolean sameInstance = (bits & 16) != 0, sameCode = (bits & 32) != 0;
            check(CloudNamePolicy.current(enabled, cancelled, 10, revision ? 10 : 11, 1000,
                    timely ? 2000 : 999, id, sameInstance ? id : "abcdef12-abcd-abcd-abcd-123456789abc",
                    "107", sameCode ? "107" : "108") == (enabled && !cancelled && revision && timely && sameInstance && sameCode));
        }
        check(!CloudNamePolicy.current(true, false, -1, -1, 1000, 2000, id, id, "107", "107"));
        check(!CloudNamePolicy.current(true, false, 1, 1, 1000, 1000, id, id, "107", "107"));
        check(!CloudNamePolicy.current(true, false, 1, 1, 1000, 31001, id, id, "107", "107"));
        check(!CloudNamePolicy.current(true, false, 1, 1, 1000, 2000, "bad", "bad", "107", "107"));
        check(!CloudNamePolicy.current(true, false, 1, 1, 1000, 2000, id, id, "", ""));
        check(CloudNamePolicy.product("107", List.of("107"), "uncompleted", " 小黄油拿铁 ").equals("小黄油拿铁"));
        check(CloudNamePolicy.product("0107", List.of("107"), "uncompleted", "拿铁").isEmpty());
        check(CloudNamePolicy.product("107", List.of("107", "108"), "uncompleted", "拿铁").isEmpty());
        check(CloudNamePolicy.product("107", List.of(), "uncompleted", "拿铁").isEmpty());
        check(CloudNamePolicy.product("107", null, "uncompleted", "拿铁").isEmpty());
        check(CloudNamePolicy.product("107", List.of("107"), "completed", "拿铁").isEmpty());
        check(CloudNamePolicy.product("107", List.of("107"), "waiting", "拿铁").isEmpty());
        check(CloudNamePolicy.product("107", List.of("107"), "uncompleted", "null").isEmpty());
        check(CloudNamePolicy.product("107", List.of("107"), "uncompleted", "\n\t").isEmpty());
        check(CloudNamePolicy.product("107", List.of("107"), "uncompleted", "拿\n铁").isEmpty());
        check(CloudNamePolicy.product("107", List.of("107"), "uncompleted", "拿\u202e铁").isEmpty());
        check(CloudNamePolicy.product("107", List.of("107"), "uncompleted", "茶".repeat(49)).isEmpty());
        check(ColorOsCloudTextClient.bounded(new ByteArrayInputStream(new byte[10]), 10, () -> true).length == 10);
        rejects(() -> ColorOsCloudTextClient.bounded(new ByteArrayInputStream(new byte[11]), 10, () -> true));
        rejects(() -> ColorOsCloudTextClient.bounded(new ByteArrayInputStream(new byte[0]), 10, () -> false));
        AtomicInteger checks = new AtomicInteger();
        rejects(() -> ColorOsCloudTextClient.bounded(new ByteArrayInputStream(new byte[10]), 10, () -> checks.getAndIncrement() == 0));
        System.out.println("PASS " + assertions + " cloud-name merge/stream boundaries; JVM only, no network or native card acceptance");
    }
}
