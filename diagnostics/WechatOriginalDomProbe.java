package io.github.mio.autopickupisland;

import android.app.ActivityManager;
import android.content.Context;
import android.os.*;
import io.github.mio.autopickupisland.coloros.*;
import java.util.List;
import java.util.concurrent.*;

/** Explicit one-shot REAL page audit. Foreground known-brand AppBrand only; no
 * publishing, stored page text, network/remote recognition, clicking or polling.
 */
public final class WechatOriginalDomProbe {
    private static Context context;
    private static ActivityManager.RunningTaskInfo foreground() {
        var tasks = context.getSystemService(ActivityManager.class).getRunningTasks(1);
        if (tasks == null || tasks.isEmpty()) throw new IllegalStateException("NoForegroundTask");
        var task = tasks.get(0);
        if (task.topActivity == null || !ColorOsCollectorScope.activityAllowed(task.topActivity.getPackageName(), task.topActivity.getClassName())
                || !ColorOsCollectorScope.WECHAT.equals(task.topActivity.getPackageName()) || task.taskDescription == null)
            throw new IllegalStateException("NotWechatMiniProgram");
        return task;
    }
    public static void main(String[] args) throws Exception {
        try {
            boolean inspectProduct = args.length == 3 && "--inspect-product".equals(args[2]);
            if (args.length != 0 && ((args.length != 2 && !inspectProduct) || !"--expect-code".equals(args[0])
                    || !args[1].matches("[A-Za-z0-9]{1,10}")))
                throw new IllegalArgumentException("OnlyOptionalExpectedCode");
            String expectedCode = args.length >= 2 ? args[1] : null;
            Looper.prepareMainLooper();
            Class<?> thread = Class.forName("android.app.ActivityThread");
            context = (Context) thread.getMethod("getSystemContext").invoke(thread.getMethod("systemMain").invoke(null));
            var before = foreground();
            String label = before.taskDescription.getLabel();
            RuleRepository rules = RuleRepository.get(context);
            if (!rules.hasPageScope(ColorOsCollectorScope.WECHAT, label)) throw new IllegalStateException("NotConfiguredBrand");
            int uid = context.getPackageManager().getApplicationInfo(ColorOsCollectorScope.WECHAT, 0).uid;
            var target = new UiAgentDomProtocol.Target(ColorOsCollectorScope.WECHAT, uid, before.topActivity.getClassName());
            CountDownLatch done = new CountDownLatch(1);
            Throwable[] failure = {null};
            new Thread(() -> {
                try {
                    var result = OriginalDomPickup.read(context, target, label, rules, () -> {
                        try {
                            var after = foreground();
                            return after.taskId == before.taskId && before.topActivity.equals(after.topActivity)
                                    && java.util.Objects.equals(label, after.taskDescription.getLabel());
                        } catch (Throwable ignored) { return false; }
                    });
                    System.out.println("REAL DOM status=" + result.status());
                    if (result.event() == null) throw new IllegalStateException(result.status());
                    var event = result.event();
                    // SystemContext has no app code-cache directory. Use an
                    // isolated diagnostic-owned cache, never a real app's private
                    // directory or the installed module's live plugin cache.
                    java.io.File cache = new java.io.File("/data/local/tmp/mio-real-dom-audit/" + java.util.UUID.randomUUID());
                    if (!cache.mkdirs()) throw new IllegalStateException("AuditCacheUnavailable");
                    android.content.ContextWrapper auditContext = new android.content.ContextWrapper(context) {
                        @Override public Context getApplicationContext() { return this; }
                        @Override public java.io.File getCodeCacheDir() { return cache; }
                    };
                    var recognized = new ColorOsRecognizer().recognize(auditContext, event, true); // Local original PCR/ORT only.
                    if (!recognized.failure.isEmpty()) {
                        System.out.println("PCR failure=" + recognized.failure + "; at=" + recognized.failureSite);
                        throw new IllegalStateException("OriginalParserFailed");
                    }
                    // Diagnose a completed-order gate without printing the order time,
                    // code, route/query or page text. The audit context may only see the
                    // bundled rules; always identify its version instead of claiming it
                    // is the live app's cloud overlay.
                    ColorOsRecognitionPolicy policy = rules.recognitionPolicy();
                    System.out.println("POLICY auditXmlVersion=" + rules.version()
                            + "; pcrCompleted=" + "completed".equals(recognized.status)
                            + "; orderTimePresent=" + !recognized.orderTime.isEmpty()
                            + "; finishGapMinutes=" + policy.finishGapMinutes
                            + "; initialState=" + policy.initialState(recognized.status,
                                    recognized.orderTime, System.currentTimeMillis()));
                    if (expectedCode != null) {
                        boolean matches = expectedCode.equals(recognized.code);
                        System.out.println("EXPECTED codeMatches=" + matches);
                        if (!matches) throw new IllegalStateException("UnexpectedCode");
                    }
                    if (inspectProduct) {
                        // Explicit user-requested product inspection only; never dump the page.
                        System.out.println("PRODUCT extracted=" + PickupEvent.truncate(recognized.product, 48));
                        System.out.println("PRODUCT display=" + new ColorOsRecognizer().displayProduct(auditContext, event, recognized));
                        System.out.println("PRODUCT DOM contains user-named item=" + event.content.contains("小黄油拿铁"));
                    }
                    System.out.println("PASS real WeChat original DOM + PCR; actualRoute=" + event.pathObserved
                            + "; separateAppletId=" + !event.actualAppletId.isEmpty() + "; chars=" + event.content.length()
                            + "; hasCode=" + recognized.found() + "; codeLength=" + recognized.code.length()
                            + "; productLength=" + recognized.product.length() + "; waiting=" + recognized.waitingForCode(event)
                            + "; parserFailure=" + recognized.failure + "; no publish/upload");
                } catch (Throwable error) { failure[0] = error; }
                finally { done.countDown(); }
            }, "MioRealDomAudit").start();
            if (!done.await(20, TimeUnit.SECONDS)) throw new IllegalStateException("ProbeTimeout");
            if (failure[0] != null) throw new IllegalStateException(failure[0].getClass().getSimpleName());
        } catch (Throwable error) {
            System.err.println("FAIL real DOM audit: " + error.getClass().getSimpleName() + ":" + error.getMessage());
            System.exit(1);
        }
        System.exit(0);
    }
}
