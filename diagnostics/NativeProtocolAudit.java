package io.github.mio.autopickupisland;

import android.os.*;
import io.github.mio.autopickupisland.coloros.*;
import org.json.JSONObject;

/** Isolated native envelope cases, no source application or system requests. */
public final class NativeProtocolAudit {
    private static int checks;
    private static void check(boolean ok, String label) { checks++; if (!ok) throw new AssertionError(label); }
    public static void main(String[] args) throws Exception {
        var target = new UiAgentDomProtocol.Target("com.mxbc.mxsa", 12345,
                "com.mxbc.mxsa.modules.order.status.wait.OrderWaitTakeAwayActivity");
        var request = UiAgentNativeProtocol.request(target, 42, 7, true);
        check(UiAgentNativeProtocol.valid(request.bundle(), target, 42), "valid native");
        check(!UiAgentDomProtocol.validRequest(request.bundle(), target), "old DOM must reject");
        check(!UiAgentNativeProtocol.valid(request.bundle(), target, 43), "wrong task");
        check(!UiAgentNativeProtocol.valid(request.bundle(), new UiAgentDomProtocol.Target(target.packageName(), 12346, target.activity()), 42), "wrong uid");
        for (String key : new String[]{UiAgentNativeProtocol.KEY, "mio.native.task", "mio.native.generation", UiAgentDomProtocol.NONCE_KEY}) {
            Bundle data = new Bundle(request.bundle()); data.remove(key);
            check(!UiAgentNativeProtocol.valid(data, target, 42), "missing " + key);
        }
        Bundle expired = new Bundle(request.bundle()); expired.putLong("mio.createdElapsed", SystemClock.elapsedRealtime() - 5001);
        check(!UiAgentNativeProtocol.valid(expired, target, 42), "expired");
        Bundle future = new Bundle(request.bundle()); future.putLong("mio.createdElapsed", SystemClock.elapsedRealtime() + 5001);
        check(!UiAgentNativeProtocol.valid(future, target, 42), "future");
        Bundle malformed = new Bundle(request.bundle()); malformed.putString("mio.ignoreVisible", "true");
        check(!UiAgentNativeProtocol.valid(malformed, target, 42), "wrong option type");
        JSONObject value = new JSONObject().put("version", 1).put("task", 42).put("generation", 7)
                .put("sourceGeneration", 2).put("visited", 20).put("text", "取餐码\n8216\n草莓摇摇奶昔");
        check(UiAgentNativeProtocol.decode(value.toString(), 42, 7).ok(), "valid receipt");
        check(!UiAgentNativeProtocol.decode(value.toString(), 43, 7).ok(), "receipt task");
        check(!UiAgentNativeProtocol.decode(value.toString(), 42, 8).ok(), "receipt generation");
        check(!UiAgentNativeProtocol.decode("not json", 42, 7).ok(), "malformed receipt");
        value.put("text", "x".repeat(40001));
        check(!UiAgentNativeProtocol.decode(value.toString(), 42, 7).ok(), "text bound");
        value.put("text", "8216").put("visited", 6001);
        check(!UiAgentNativeProtocol.decode(value.toString(), 42, 7).ok(), "node bound");
        check(ColorOsCollectorScope.nativePackageAllowed("com.mxbc.mxsa"), "Mixue independent app");
        check(!ColorOsCollectorScope.nativePackageAllowed("com.tencent.mm"), "WeChat remains DOM");
        check(!ColorOsCollectorScope.nativePackageAllowed("com.tencent.mobileqq"), "no QQ expansion");
        Bundle receipt = new Bundle();
        receipt.putInt(UiAgentDomProtocol.VERSION_KEY, 1);
        receipt.putString(UiAgentDomProtocol.NONCE_KEY, request.nonce());
        receipt.putString("token", target.token()); receipt.putString("TargetActivity", target.activity());
        receipt.putString("mio.status", "STALE"); receipt.putInt("code", 1);
        receipt.putString("mio.timing", "type=3;stage=PAUSE;queue=2;source=5");
        check(UiAgentDomProtocol.read(receipt, request).timing().contains("PAUSE"), "safe source stage retained");
        for (String unsafe : new String[]{"page text", "type=3;stage=READ;queue=-1;source=2", "x".repeat(121)}) {
            receipt.putString("mio.timing", unsafe);
            check(UiAgentDomProtocol.read(receipt, request).timing().isEmpty(), "invalid timing stripped");
        }
        receipt.putString("mio.timing", "type=4;stage=READ;queue=1;source=5000");
        check(UiAgentDomProtocol.read(receipt, null).timing().isEmpty(), "foreign receipt leaks no timing");
        receipt.remove("mio.timing");
        check(UiAgentDomProtocol.read(receipt, request).timing().isEmpty(), "old source reply compatible");
        System.out.println("PASS " + checks + " native protocol assertions; no live app capture");
    }
}
