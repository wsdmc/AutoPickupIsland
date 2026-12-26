package io.github.mio.autopickupisland;

import java.time.*;
import java.lang.reflect.*;
import static io.github.mio.autopickupisland.ColorOsLifecycleRules.*;

/** Offline branch/receipt tests. Optional arg: original ExSystemService APK on Android. */
public final class LifecycleRegression {
    private static int count;
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
        count++;
    }
    public static void main(String[] args) throws Exception {
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        long now = ZonedDateTime.of(2026, 9, 5, 23, 59, 0, 0, zone).toInstant().toEpochMilli();
        Order local = new Order("666", 1, Source.LOCAL, 20, "appenter");
        Closed userClosed = new Closed("666", 4, now - 1_000, 0);
        check(closedToday(local, userClosed, now, zone), "same-day explicit confirmation suppresses automatic replay");
        check(!closedToday(local, userClosed, now + 120_000, zone), "next-day same code is not yesterday's close");
        check(!closedToday(new Order("667", 1, Source.LOCAL, 21, "appenter"), userClosed, now, zone), "new code unaffected");
        check(!closedToday(new Order("666", 1, Source.LOCAL, 21, MANUAL_EVENT), userClosed, now, zone), "original manual event exemption");
        check(closedToday(new Order("666", 1, Source.BREENO, 21, "appenter"), userClosed, now, zone), "manual algorithm source alone is not event exemption");
        Closed timeout = new Closed("666", 3, 0, now - 1_000);
        check(!closedToday(local, timeout, now, zone), "active state 1 may return after timeout");
        check(closedToday(new Order("666", 0, Source.LOCAL, 21, "appenter"), timeout, now, zone), "non-active result suppressed after today's timeout");
        check(!closedToday(local, null, now, zone), "null close record safe");
        check(!closedToday(null, timeout, now, zone), "null incoming safe");
        check(rejectBySourceOrSequence(local, new Order("667", 1, Source.CLOUD, 19, "appenter")), "late older different-code result rejected");
        check(!rejectBySourceOrSequence(local, new Order("667", 1, Source.LOCAL, 20, "appenter")), "equal sequence allowed");
        check(!rejectBySourceOrSequence(local, new Order("667", 1, Source.BREENO, 1, MANUAL_EVENT)), "manual result can override older sequence");
        Order observer = new Order("666", 1, Source.OBSERVER, 30, "appenter");
        check(rejectBySourceOrSequence(observer, local), "local cannot replace same-code observer result");
        check(rejectBySourceOrSequence(new Order("666", 1, Source.BREENO, 10, MANUAL_EVENT), local), "local cannot replace same-code manual result");
        check(!rejectBySourceOrSequence(observer, new Order("666", 1, Source.BREENO, 31, MANUAL_EVENT)), "manual source allowed over observer");
        check(!rejectBySourceOrSequence(local, new Order("666", 1, Source.CLOUD, 10, "appenter")), "same-code cloud update does not use different-code seq gate");
        Order unknown = new Order(UNKNOWN_CODE, 1, Source.LOCAL, 31, "appenter");
        check(preserveShowingForUnknown(true, unknown), "unknown cannot end current matching card");
        check(!preserveShowingForUnknown(false, unknown), "first unknown card remains eligible");
        check(!preserveShowingForUnknown(true, local), "real code can replace unknown card");
        check(!recordableCode(UNKNOWN_CODE), "unknown never becomes closed or observed code");
        check(recordableCode("666"), "lucky code is a normal recordable actual code");
        Identity mini = identity(true, "luckincoffee瑞幸咖啡", "com.tencent.mm", "com.tencent.mm", 0);
        check(mini.identifier().equals("luckincoffee瑞幸咖啡com.tencent.mm"), "original uses actual task label + host, not fabricated appId");
        check(!mini.equals(new Identity(mini.identifier(), 10)), "work-profile identity differs");
        check(identity(false, "ignored", "com.lucky.luckyclient", "com.lucky.luckyclient", 0)
                .identifier().equals("com.lucky.luckyclient"), "native rule uses configured package");
        check(identity(true, "null", "com.tencent.mm", "com.tencent.mm", 0)
                .identifier().equals("com.tencent.mm"), "literal null label follows original fallback");
        NativePublishReceipt receipt = new NativePublishReceipt(100);
        check(receipt.canPost(99), "receipt permits posting before deadline");
        check(receipt.posted(101), "successful Binder return across deadline remains posted");
        check(receipt.state(102) == NativePublishReceipt.State.POSTED, "timeout cannot erase posted state");
        check(!receipt.posted(102), "duplicate completion ignored");
        receipt.failed();
        check(receipt.state(103) == NativePublishReceipt.State.POSTED, "late error cannot erase posted state");
        NativePublishReceipt late = new NativePublishReceipt(100);
        check(!late.canPost(100), "deadline is exclusive");
        check(!late.canPost(101), "expired callback cannot start notify");
        NativePublishReceipt failed = new NativePublishReceipt(100);
        failed.failed();
        check(!failed.canPost(50), "failed invocation cannot publish late");
        check(!failed.posted(50), "failed state terminal");
        if (args.length > 0) originalIdentity(args[0], mini, now);
        System.out.println("PASS " + count + " lifecycle/receipt assertions; no notifications or hooks exercised");
    }

    private static void originalIdentity(String apk, Identity transplanted, long now) throws Exception {
        ClassLoader loader = (ClassLoader) Class.forName("dalvik.system.DelegateLastClassLoader")
                .getConstructor(String.class, ClassLoader.class).newInstance(apk, ClassLoader.getSystemClassLoader());
        Class<?> type = loader.loadClass("n6.a");
        Constructor<?> constructor = type.getConstructor(String.class, int.class, long.class);
        Object a = constructor.newInstance(transplanted.identifier(), 0, now);
        Object b = constructor.newInstance(transplanted.identifier(), 0, now + 86_400_000);
        Object c = constructor.newInstance(transplanted.identifier(), 10, now);
        check(a.equals(b), "unmodified n6.a ignores timestamp for identity");
        check(!a.equals(c), "unmodified n6.a includes user ID");
        check(a.hashCode() == transplanted.hashCode(), "transplanted identity hash matches unmodified n6.a");
        type.getMethod("f", int.class).invoke(b, 2);
        check(a.equals(b) && a.hashCode() == b.hashCode(), "unmodified n6.a ignores replacement flag");
        Class<?> orderType = loader.loadClass("g6.g");
        Object orderA = orderType.getConstructor().newInstance();
        Object orderB = orderType.getConstructor().newInstance();
        check((long) orderType.getMethod("c").invoke(orderA) == Long.MAX_VALUE,
                "unmodified timeout timestamp defaults to MAX");
        check((long) orderType.getMethod("d").invoke(orderA) == Long.MAX_VALUE,
                "unmodified user-close timestamp defaults to MAX");
        check(orderA.equals(orderB), "unmodified default orders compare equal by empty code");
        check(orderType.getMethod("hashCode").getDeclaringClass() == Object.class,
                "unmodified order retains Object hashCode despite code equality");
    }
}
