package io.github.mio.autopickupisland;

import android.app.ActivityManager;
import android.app.assist.AssistStructure;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.*;
import java.lang.reflect.*;
import java.util.concurrent.*;

/** One-shot actual system transport + production native reader on fixture ONLY.
 * No real app sampling, notification publication, screenshot retention or network.
 */
public final class NativeAssistProbe {
    private static final String PACKAGE = "io.github.mio.autopickupfixture";
    private static final String ACTIVITY = PACKAGE + ".TeaPickupActivity";
    private static final String DESCRIPTOR = "android.app.IAssistDataReceiver";
    private static final CountDownLatch done = new CountDownLatch(1);
    private static Context context;
    private static ActivityManager.RunningTaskInfo before;
    private static volatile boolean passed;
    private static ActivityManager.RunningTaskInfo foreground() {
        var tasks = context.getSystemService(ActivityManager.class).getRunningTasks(1);
        if (tasks.isEmpty() || tasks.get(0).topActivity == null
                || !PACKAGE.equals(tasks.get(0).topActivity.getPackageName())
                || !ACTIVITY.equals(tasks.get(0).topActivity.getClassName()))
            throw new IllegalStateException("FixtureNotForeground");
        return tasks.get(0);
    }
    private static void receive(Bundle data) {
        try {
            if (foreground().taskId != before.taskId || data == null) throw new IllegalStateException("ChangedTask");
            data.setClassLoader(AssistStructure.class.getClassLoader());
            var structure = data.getParcelable("structure", AssistStructure.class);
            var visible = ColorOsNativeExtractor.extract(structure, before.topActivity, false);
            var ignore = ColorOsNativeExtractor.extract(structure, before.topActivity, true);
            if (!visible.status().equals("OK") || !visible.text().contains("取餐码")
                    || !ignore.status().equals("OK")) throw new IllegalStateException("MissingFixtureText");
            if (foreground().taskId != before.taskId) throw new IllegalStateException("ChangedTask");
            passed = true;
            System.out.println("PASS fixture native Assist transport; visibleChars=" + visible.text().length()
                    + "; ignoreChars=" + ignore.text().length() + "; nodes=" + visible.visited()
                    + "; missingOemVisibility=" + visible.fallbackVisibility() + "; no publish/upload");
        } catch (Throwable error) { System.out.println("FAIL native transport: " + error.getClass().getSimpleName()); }
        finally { done.countDown(); }
    }
    public static void main(String[] args) throws Exception {
        try {
            if (args.length != 0) throw new IllegalArgumentException("NoArguments");
            Looper.prepareMainLooper();
            Class<?> thread = Class.forName("android.app.ActivityThread");
            context = (Context) thread.getMethod("getSystemContext").invoke(thread.getMethod("systemMain").invoke(null));
            before = foreground();
            Binder binder = new Binder() {
                @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
                    if (code == INTERFACE_TRANSACTION) { if (reply != null) reply.writeString(DESCRIPTOR); return true; }
                    try {
                        if (code == FIRST_CALL_TRANSACTION) {
                            data.enforceInterface(DESCRIPTOR); receive(data.readTypedObject(Bundle.CREATOR)); return true;
                        }
                        if (code == FIRST_CALL_TRANSACTION + 1) {
                            data.enforceInterface(DESCRIPTOR);
                            Bitmap bitmap = data.readTypedObject(Bitmap.CREATOR);
                            if (bitmap != null) bitmap.recycle(); return true;
                        }
                    } catch (Throwable ignored) { done.countDown(); return true; }
                    return super.onTransact(code, data, reply, flags);
                }
            };
            Class<?> receiverType = Class.forName(DESCRIPTOR);
            Object receiver = Proxy.newProxyInstance(NativeAssistProbe.class.getClassLoader(), new Class<?>[]{receiverType},
                    (proxy, method, values) -> switch (method.getName()) {
                        case "asBinder" -> binder;
                        case "onHandleAssistData" -> { receive((Bundle) values[0]); yield null; }
                        case "onHandleAssistScreenshot" -> { if (values[0] instanceof Bitmap b) b.recycle(); yield null; }
                        case "toString" -> "MioFixtureNativeAudit";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> values != null && values.length == 1 && proxy == values[0];
                        default -> null;
                    });
            Object service = Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null);
            Method request = Class.forName("android.app.IActivityTaskManager").getMethod("requestAssistDataForTask",
                    receiverType, int.class, String.class, String.class, boolean.class);
            if (Boolean.FALSE.equals(request.invoke(service, receiver, before.taskId, "android", null, true)))
                throw new IllegalStateException("AssistRejected");
            if (!done.await(8, TimeUnit.SECONDS)) throw new IllegalStateException("Timeout");
        } catch (Throwable error) { System.out.println("FAIL native audit: " + error.getClass().getSimpleName()); }
        System.exit(passed ? 0 : 1);
    }
}
