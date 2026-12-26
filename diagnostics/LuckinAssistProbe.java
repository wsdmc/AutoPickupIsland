package io.github.mio.autopickupisland;

import android.app.ActivityManager;
import android.app.assist.AssistStructure;
import android.app.assist.AssistContent;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.*;
import java.lang.reflect.*;
import java.util.List;
import java.util.concurrent.*;

/** One-shot, foreground-guarded Luckin audit. Never clicks, publishes or starts a watch. */
public final class LuckinAssistProbe {
    private static final String DESCRIPTOR = "android.app.IAssistDataReceiver";
    private static final CountDownLatch DONE = new CountDownLatch(1);
    private static Context context;
    private static int taskId;
    private static String label;
    private static String output;

    private static ActivityManager.RunningTaskInfo foreground() {
        List<ActivityManager.RunningTaskInfo> tasks = context.getSystemService(ActivityManager.class)
                .getRunningTasks(1);
        if (tasks == null || tasks.isEmpty()) throw new IllegalStateException("no foreground task");
        ActivityManager.RunningTaskInfo task = tasks.get(0);
        String name = task.taskDescription == null ? "" : task.taskDescription.getLabel();
        if (task.topActivity == null || !"com.tencent.mm".equals(task.topActivity.getPackageName())
                || !task.topActivity.getClassName().contains(".appbrand.")
                || name == null || !(name.contains("瑞幸") || name.toLowerCase(java.util.Locale.ROOT).contains("luckin")))
            throw new IllegalStateException("foreground is not identified Luckin mini program");
        return task;
    }

    private static void receive(Bundle data) {
        try {
            ActivityManager.RunningTaskInfo current = foreground();
            if (current.taskId != taskId || !label.equals(current.taskDescription.getLabel()))
                throw new IllegalStateException("foreground changed; discard");
            if (data == null) throw new IllegalStateException("no data");
            data.setClassLoader(AssistStructure.class.getClassLoader());
            AssistStructure structure = data.getParcelable("structure", AssistStructure.class);
            AssistContent content = data.getParcelable("content", AssistContent.class);
            String text = AssistStructureExtractor.extract(structure, content, label);
            org.json.JSONObject result = new org.json.JSONObject();
            result.put("source", "one-shot-assist-not-js");
            result.put("route", ""); // Unknown; never substitute a configured route.
            result.put("tagAppName", "luckin");
            result.put("content", text);
            try (java.io.OutputStream stream = new java.io.FileOutputStream(output)) {
                stream.write(result.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            System.out.println("captured windows=" + (structure == null ? 0 : structure.getWindowNodeCount())
                    + " chars=" + text.length() + " pickupSignal=" + AssistStructureExtractor.looksLikePickup(text));
        } catch (Throwable error) {
            System.out.println("capture failed: " + error.getClass().getSimpleName());
        } finally { DONE.countDown(); }
    }

    public static void main(String[] args) throws Exception {
        try { capture(args); }
        catch (Throwable error) {
            System.out.println("probe stopped: " + error.getClass().getSimpleName());
        } finally { System.exit(0); }
    }

    private static void capture(String[] args) throws Exception {
        Looper.prepareMainLooper();
        output = args[0];
        if (!output.equals("/data/local/tmp/mio-luckin-audit/assist.json"))
            throw new IllegalArgumentException("unexpected output");
        Class<?> thread = Class.forName("android.app.ActivityThread");
        Object main = thread.getMethod("systemMain").invoke(null);
        context = (Context) thread.getMethod("getSystemContext").invoke(main);
        ActivityManager.RunningTaskInfo current = foreground();
        taskId = current.taskId;
        label = current.taskDescription.getLabel();
        Class<?> receiverClass = Class.forName(DESCRIPTOR);
        Binder binder = new Binder() {
            @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                    throws RemoteException {
                try {
                    if (code == FIRST_CALL_TRANSACTION) {
                        data.enforceInterface(DESCRIPTOR);
                        receive(data.readTypedObject(Bundle.CREATOR));
                        return true;
                    }
                    if (code == FIRST_CALL_TRANSACTION + 1) {
                        data.enforceInterface(DESCRIPTOR);
                        Bitmap bitmap = data.readTypedObject(Bitmap.CREATOR);
                        if (bitmap != null) bitmap.recycle();
                        return true;
                    }
                    return super.onTransact(code, data, reply, flags);
                } catch (Throwable error) { DONE.countDown(); return true; }
            }
        };
        Object receiver = Proxy.newProxyInstance(LuckinAssistProbe.class.getClassLoader(),
                new Class<?>[]{receiverClass}, (proxy, method, values) -> {
                    if (method.getName().equals("asBinder")) return binder;
                    if (method.getName().equals("onHandleAssistData")) receive((Bundle) values[0]);
                    return null;
                });
        Class<?> manager = Class.forName("android.app.ActivityTaskManager");
        Object service = manager.getMethod("getService").invoke(null);
        Method request = Class.forName("android.app.IActivityTaskManager").getMethod(
                "requestAutofillData", receiverClass, int.class, String.class, String.class, boolean.class);
        Object accepted = request.invoke(service, receiver, taskId, "android", null, true);
        System.out.println("one-shot accepted=" + accepted);
        if (!Boolean.FALSE.equals(accepted) && !DONE.await(8, TimeUnit.SECONDS))
            System.out.println("capture timeout");
    }
}
