package io.github.mio.autopickupisland;

import android.os.*;
import io.github.mio.autopickupisland.coloros.ColorOsWebViewClient;
import io.github.mio.autopickupisland.coloros.UiAgentDomProtocol;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONArray;

/** Hard-scoped to the synthetic fixture. Unlike pure audits this CALLS UIAgent,
 * so it is deliberately NOT included in Run-IsolatedAudit.ps1's automatic suite. */
public final class UiAgentDomProbe {
    public static void main(String[] args) throws Exception {
        try { run(args); }
        catch (Throwable failure) {
            System.err.println("FAIL fixture probe: " + failure.getClass().getSimpleName() + ":" + failure.getMessage());
            System.exit(1); // A failed assertion is not a host/framework crash.
        }
    }
    private static void run(String[] args) throws Exception {
        boolean requireOriginal = args.length == 3 && "original".equals(args[2]);
        boolean nativeFactory = args.length >= 2 && args[1].startsWith("native_");
        String caseName = args.length >= 2 ? (nativeFactory ? args[1].substring(7) : args[1]) : "";
        if (!(args.length == 2 || requireOriginal) || !args[0].matches("[0-9]{5,9}")
                || !List.of("happy", "pause", "expired", "navigation", "nonce", "activity", "stock", "popup",
                    "configured", "missing_class", "selection_type", "class_limit", "method_limit").contains(caseName))
            throw new IllegalArgumentException("Fixture UID and test case required");
        var target = new UiAgentDomProtocol.Target("io.github.mio.autopickupfixture", Integer.parseInt(args[0]),
                "io.github.mio.autopickupfixture." + (nativeFactory ? "NativeFactoryDomActivity" : "UiAgentDomFixtureActivity"));
        var contentOptions = ColorOsWebViewClient.Request.content(List.of("pages/order/detail/detail"), false, false, false);
        var selection = new io.github.mio.autopickupisland.coloros.ColorOsWebViewSelector.Options(List.of(), "", true, false, false);
        if (caseName.equals("configured") || caseName.equals("missing_class")) {
            // Query only our fixture's actually installed version, not a guessed
            // current WeChat version. Synthetic XML exercises the SAME reader and
            // policy path as RUS data; this is NOT a real cloud update test.
            Object pm = Class.forName("android.app.AppGlobals").getMethod("getPackageManager").invoke(null);
            android.content.pm.PackageInfo info = (android.content.pm.PackageInfo) Class.forName("android.content.pm.IPackageManager")
                    .getMethod("getPackageInfo", String.class, long.class, int.class).invoke(pm, target.packageName(), 0L, 0);
            long version = info.getLongVersionCode();
            if (version <= 1 || version == Long.MAX_VALUE) throw new AssertionError("FixtureVersionOutsideTestRange");
            String actual = caseName.equals("configured") ? target.activity() + "$a" : "fixture.MissingRenderer";
            var xml = android.util.Xml.newPullParser();
            xml.setInput(new java.io.StringReader("<webviewname package_name=\"" + target.packageName() + "\">"
                    + "<item miniVersionCode=\"" + (version - 1) + "\">fixture.OldRenderer</item>"
                    + "<item miniVersionCode=\"" + (version + 1) + "\">fixture.FutureRenderer</item>"
                    + "<item miniVersionCode=\"" + version + "\">" + actual + "</item></webviewname>"));
            xml.nextTag();
            var names = io.github.mio.autopickupisland.coloros.ColorOsWebViewNames.read(xml);
            if (names == null) throw new AssertionError("FixtureRuleNotParsed");
            var policy = new ColorOsRecognitionPolicy.Builder();
            policy.webViewNames.put(names.packageName(), names);
            selection = policy.build().webSelection(target.packageName(), version, "pagechange", 4);
            if (!selection.classes().equals(List.of(actual))) throw new AssertionError("WrongInstalledVersionGroup");
        }
        var request = UiAgentDomProtocol.request(target, contentOptions, selection);
        String test = caseName;
        if (test.equals("stock")) {
            request.bundle().remove(UiAgentDomProtocol.VERSION_KEY);
            request.bundle().putInt("catch_way", 1); // Official read-only View XML, not DOM extension.
            request.bundle().putInt("max_time_limit", 150);
            request.bundle().putInt("max_process_time", 8);
        }
        if (test.equals("expired")) request.bundle().putLong("mio.createdElapsed", SystemClock.elapsedRealtime() - 10_000L);
        if (test.equals("navigation")) request.bundle().putInt("mio.resultType", 6);
        if (test.equals("activity")) request.bundle().putString("TargetActivity", "io.github.mio.autopickupfixture.OtherActivity");
        if (test.equals("selection_type")) request.bundle().putString("mio.ignoreVisible", "true");
        if (test.equals("class_limit")) request.bundle().putStringArrayList("mio.webClasses", new ArrayList<>(java.util.Collections.nCopies(257, "fixture.a")));
        if (test.equals("method_limit")) request.bundle().putString("mio.evaluateMethod", "x".repeat(129));
        var expected = test.equals("nonce") ? new UiAgentDomProtocol.Request(target, UUID.randomUUID().toString(), request.bundle()) : request;
        CountDownLatch done = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        long started = SystemClock.elapsedRealtime();
        String[] timing = {""};
        String[] failure = {"NoCallback"};
        Binder binder = new Binder() {
            @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
                if (code == INTERFACE_TRANSACTION) { if (reply != null) reply.writeString(UiAgentDomProtocol.CALLBACK_DESCRIPTOR); return true; }
                if (code != FIRST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags);
                Bundle result = null;
                boolean decoded = false;
                try {
                    data.enforceInterface(UiAgentDomProtocol.CALLBACK_DESCRIPTOR);
                    result = data.readTypedObject(Bundle.CREATOR); data.enforceNoDataAvail();
                    if (calls.incrementAndGet() != 1 || Binder.getCallingUid() != target.uid()) throw new AssertionError("ForeignSenderOrDuplicate");
                    if (test.equals("stock")) {
                        if (result == null || result.containsKey(UiAgentDomProtocol.VERSION_KEY)
                                || result.getInt("code", -1) != 1 || !target.token().equals(result.getString("token"))
                                || !"Not allowed when window set FLAG_SECURE".equals(result.getString("reason"))
                                || result.containsKey("content")) throw new AssertionError("StockSecureBoundaryChanged");
                        // This fixture deliberately has FLAG_SECURE to keep the
                        // installed automatic module out. Stock must deny it;
                        // forwarding it into our DOM extension would be a bug.
                        failure[0] = ""; decoded = true; return true;
                    }
                    if (result == null || result.getInt(UiAgentDomProtocol.VERSION_KEY, 0) != 1) throw new AssertionError("NotExtensionReply");
                    if (test.equals("happy") || test.equals("nonce") || test.equals("popup") || test.equals("configured")) {
                        SharedMemory memory = result.getParcelable("mio.content", SharedMemory.class);
                        if (memory == null) throw new AssertionError("NoMemory:" + result.getString("mio.status", "NO_STATUS"));
                        ByteBuffer writable = null;
                        boolean denied = false;
                        try { writable = memory.mapReadWrite(); }
                        catch (android.system.ErrnoException required) { denied = true; }
                        finally { if (writable != null) SharedMemory.unmap(writable); }
                        if (!denied) throw new AssertionError("MemoryNotReadOnly");
                    }
                    var output = UiAgentDomProtocol.read(result, expected); decoded = true;
                    timing[0] = output.timing();
                    if (test.equals("happy") || test.equals("popup") || test.equals("configured")) {
                        if (!output.ok()) throw new AssertionError(output.status());
                        if (requireOriginal && !("ORIGINAL:" + io.github.mio.autopickupisland.coloros.OriginalColorOsWebReader.FRAMEWORK_SHA256)
                                .equals(result.getString("mio.reader"))) throw new AssertionError("OriginalReaderNotUsed");
                        JSONArray rows = new JSONArray(output.raw());
                        if (!rows.getString(2).equals("pages/order/detail/detail") || !rows.getString(3).equals("wx0123456789abcdef")
                                || !rows.getString(5).equals(test.equals("popup") ? "orderId=fixture-popup" : "orderId=fixture-001")
                                || !rows.getString(1).contains(test.equals("popup") ? "9402" : "0521")
                                || !rows.getString(1).contains(test.equals("popup") ? "弹层测试拿铁" : "生椰拿铁")) throw new AssertionError("UnexpectedFixtureDom");
                    } else if (test.equals("pause")) {
                        if (output.ok() || !output.status().equals("STALE") || !output.raw().isEmpty()
                                || !output.timing().contains("stage=PAUSE")) throw new AssertionError("PauseNotCancelled:" + output.status() + ":" + output.timing());
                    } else if (test.equals("nonce")) {
                        if (output.ok() || !output.status().equals("IDENTITY_MISMATCH") || !output.raw().isEmpty()) throw new AssertionError("NonceAccepted");
                    } else if (output.ok() || !output.status().equals(test.equals("missing_class") ? "UNSUPPORTED" : "REJECTED")
                            || !output.raw().isEmpty()) throw new AssertionError("RejectedRequestCaptured:" + output.status());
                    failure[0] = "";
                } catch (Throwable error) { failure[0] = error.getClass().getSimpleName() + ":" + error.getMessage(); }
                finally {
                    if (test.equals("stock") && result != null) try {
                        ParcelFileDescriptor fd = result.getParcelable("content", ParcelFileDescriptor.class);
                        if (fd != null) fd.close();
                    } catch (Throwable ignored) { }
                    if (!decoded && result != null) UiAgentDomProtocol.read(result, null); // Close memory on all failure paths.
                    done.countDown();
                }
                return true;
            }
        };
        Class<?> callbackType = Class.forName(UiAgentDomProtocol.CALLBACK_DESCRIPTOR);
        Object callback = Proxy.newProxyInstance(callbackType.getClassLoader(), new Class<?>[]{callbackType}, (proxy, method, values) -> switch (method.getName()) {
            case "asBinder" -> binder;
            case "toString" -> "FixtureOnlyDomProbe";
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> values != null && values.length == 1 && proxy == values[0];
            default -> null;
        });
        Class<?> managerType = Class.forName("miui.contentcatcher.sdk.ContentCatcherManager");
        Object manager = managerType.getMethod("getInstance").invoke(null);
        managerType.getMethod("onUIAgentEvent", Bundle.class, callbackType).invoke(manager, request.bundle(), callback);
        if (!done.await(8, TimeUnit.SECONDS)) throw new AssertionError("Fixture callback timeout");
        if (!failure[0].isEmpty()) throw new AssertionError(failure[0]);
        long elapsed = SystemClock.elapsedRealtime() - started;
        if (test.equals("pause")) {
            Thread.sleep(5_000L); // Synthetic late callback must not send a second Binder result.
            if (calls.get() != 1 || !failure[0].isEmpty()) throw new AssertionError("LateCallbackReplied");
        }
        System.out.println("PASS UIAgent DOM " + (nativeFactory ? "native_" : "") + test
                + "; requireOriginal=" + requireOriginal + "; elapsed=" + elapsed + "; " + timing[0]
                + "; real cross-process fixture only; no WeChat capture");
    }
}
