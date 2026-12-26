package io.github.mio.autopickupisland;

import android.os.*;
import io.github.mio.autopickupisland.coloros.UiAgentPageSignal;
import java.util.concurrent.atomic.*;

/** Local Binder protocol test: no real app, touch event, page read or notification. */
public final class PageSignalAudit {
    private static int assertions;
    private static void check(boolean value) { if (!value) throw new AssertionError(); assertions++; }
    public static void main(String[] args) {
        AtomicBoolean active = new AtomicBoolean(true);
        AtomicInteger calls = new AtomicInteger();
        UiAgentPageSignal signal = new UiAgentPageSignal(android.os.Process.myUid(), active::get, calls::incrementAndGet);
        Bundle request = new Bundle(); signal.attach(request);
        IBinder binder = request.getBinder(UiAgentPageSignal.KEY);
        String nonce = request.getString(UiAgentPageSignal.NONCE);
        check(binder == signal); check(nonce.matches("[a-f0-9-]{36}"));
        check(UiAgentPageSignal.send(binder, nonce)); check(calls.get() == 1);
        active.set(false);
        check(UiAgentPageSignal.send(binder, nonce)); check(calls.get() == 1);
        active.set(true);
        check(UiAgentPageSignal.send(binder, "00000000-0000-0000-0000-000000000000")); check(calls.get() == 1);
        check(!UiAgentPageSignal.send(binder, "bad")); check(!UiAgentPageSignal.send(null, nonce));
        UiAgentPageSignal wrongUid = new UiAgentPageSignal(android.os.Process.myUid() + 1, active::get, calls::incrementAndGet);
        Bundle foreign = new Bundle(); wrongUid.attach(foreign);
        check(UiAgentPageSignal.send(wrongUid, foreign.getString(UiAgentPageSignal.NONCE))); check(calls.get() == 1);
        check(UiAgentPageSignal.send(binder, nonce)); check(calls.get() == 2);
        PickupEvent event = new PickupEvent();
        event.sourcePackage = "com.tencent.mm"; event.webView = true;
        event.actualTaskLabel = "fixture-luckin"; event.userId = 0;
        String identity = NativePickupOwnership.identity(event);
        check(identity.equals("0:fixture-luckincom.tencent.mm"));
        event.userId = 10; check(!identity.equals(NativePickupOwnership.identity(event)));
        String unknown = NativePickupOwnership.semantic(NativePickupOwnership.WAITING_LABEL, true);
        check(ColorOsLifecycleRules.UNKNOWN_CODE.equals(unknown));
        check(!ColorOsLifecycleRules.recordableCode(unknown));
        check("0107".equals(NativePickupOwnership.semantic("0107", false)));
        android.app.Notification notification = new android.app.Notification();
        String instance = java.util.UUID.randomUUID().toString();
        NativePickupOwnership.mark(notification, event, unknown, instance);
        check(instance.equals(notification.extras.getString(NativePickupOwnership.INSTANCE)));
        check(unknown.equals(notification.extras.getString(NativePickupOwnership.CODE)));
        check(!NativePickupOwnership.WAITING_LABEL.equals(notification.extras.getString(NativePickupOwnership.CODE)));
        var oldCard = new NativePickupOwnership.Owned(1, identity, "old", "107", 100);
        var newCard = new NativePickupOwnership.Owned(2, identity, "new", "108", 200);
        check(NativePickupOwnership.replaces(newCard, oldCard));
        check(!NativePickupOwnership.replaces(oldCard, newCard));
        check(!NativePickupOwnership.replaces(newCard, newCard));
        check(!NativePickupOwnership.replaces(newCard,
                new NativePickupOwnership.Owned(3, "other", "other", "107", 100)));
        check(!NativePickupOwnership.replaces(newCard,
                new NativePickupOwnership.Owned(3, identity, "other", "107", 200)));
        check(!NativePickupOwnership.replaces(newCard, null));
        check(!NativePickupOwnership.replaces(newCard,
                new NativePickupOwnership.Owned(3, identity, "other", "107", 0)));
        System.out.println("PASS " + assertions + " page-signal assertions; local Binder only, not live touch acceptance");
    }
}
