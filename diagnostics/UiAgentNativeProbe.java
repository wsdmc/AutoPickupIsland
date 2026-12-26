package io.github.mio.autopickupisland;

import android.os.*;
import io.github.mio.autopickupisland.coloros.UiAgentDomProtocol;
import io.github.mio.autopickupisland.coloros.UiAgentNativeProtocol;

/** Explicit real cross-process fixture read, never run as an idle/background audit. */
public final class UiAgentNativeProbe {
    public static void main(String[] args) {
        try {
            if (Looper.getMainLooper() == null) Looper.prepareMainLooper();
            boolean tea = args.length == 3 && args[2].equals("tea");
            if (args.length != 2 && !tea) throw new IllegalArgumentException("fixture UID and task required");
            int uid = Integer.parseInt(args[0]), task = Integer.parseInt(args[1]);
            var target = new UiAgentDomProtocol.Target("io.github.mio.autopickupfixture", uid,
                    "io.github.mio.autopickupfixture." + (tea ? "TeaPickupActivity" : "NativeTransportFixtureActivity"));
            if (tea) rawReceipt(target, task);
            java.util.concurrent.atomic.AtomicReference<UiAgentNativeProtocol.Result> output = new java.util.concurrent.atomic.AtomicReference<>();
            Thread worker = new Thread(() -> output.set(UiAgentNativeProtocol.read(target, task, 73, false, () -> true)));
            worker.start(); worker.join(7000);
            var result = output.get();
            if (result == null || !result.ok()) throw new AssertionError(result == null ? "NoResult" : result.status());
            if (!(tea ? result.text().contains("取餐码") : result.text().contains("8216"))
                    || !result.text().contains("草莓摇摇奶昔")) throw new AssertionError("TextMissing");
            Thread wrongTask = new Thread(() -> output.set(UiAgentNativeProtocol.read(target, task + 100, 74, false, () -> true)));
            wrongTask.start(); wrongTask.join(7000);
            if (output.get().ok() || !"REJECTED".equals(output.get().status())) throw new AssertionError("WrongTaskAccepted");
            System.out.println("PASS native UIAgent real fixture roundtrip; original text, UID/backend/nonce envelope, wrong-task rejection; no notification");
            System.exit(0);
        } catch (Throwable error) {
            System.err.println("FAIL native fixture: " + error.getClass().getSimpleName() + ":" + error.getMessage());
            System.exit(1);
        }
    }
    private static void rawReceipt(UiAgentDomProtocol.Target target, int task) throws Exception {
        var request = UiAgentNativeProtocol.request(target, task, 72, true);
        var done = new java.util.concurrent.CountDownLatch(1);
        Binder binder = new Binder() {
            @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
                if (code != FIRST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags);
                Bundle value = null;
                try {
                    data.enforceInterface(UiAgentDomProtocol.CALLBACK_DESCRIPTOR);
                    value = data.readTypedObject(Bundle.CREATOR);
                    if (Binder.getCallingUid() == target.uid() && value != null)
                        System.out.println("fixture receipt backend=" + value.getString("mio.reader", "NONE")
                                + "; status=" + value.getString("mio.status", "NONE")
                                + "; code=" + value.getInt("code", -1) + "; version=" + value.getInt(UiAgentDomProtocol.VERSION_KEY, -1));
                } finally {
                    if (value != null) UiAgentDomProtocol.read(value, request);
                    done.countDown();
                }
                return true;
            }
        };
        Class<?> callback = Class.forName(UiAgentDomProtocol.CALLBACK_DESCRIPTOR);
        Object proxy = java.lang.reflect.Proxy.newProxyInstance(callback.getClassLoader(), new Class<?>[]{callback},
                (p, method, values) -> method.getName().equals("asBinder") ? binder : null);
        Class<?> manager = Class.forName("miui.contentcatcher.sdk.ContentCatcherManager");
        manager.getMethod("onUIAgentEvent", Bundle.class, callback).invoke(manager.getMethod("getInstance").invoke(null), request.bundle(), proxy);
        if (!done.await(6, java.util.concurrent.TimeUnit.SECONDS)) throw new IllegalStateException("Raw receipt timeout");
    }
}
