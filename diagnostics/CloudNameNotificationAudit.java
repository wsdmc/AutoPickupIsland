package io.github.mio.autopickupisland;

import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.*;

/** Synthetic objects only: never posts a notification or sends a PendingIntent. */
public final class CloudNameNotificationAudit {
    private static int count;
    private static void check(boolean value, String label) {
        if (!value) throw new AssertionError(label);
        count++;
    }
    private static Notification parcel(Notification source) {
        Parcel p = Parcel.obtain();
        try { source.writeToParcel(p, 0); p.setDataPosition(0); return Notification.CREATOR.createFromParcel(p); }
        finally { p.recycle(); }
    }
    public static void main(String[] args) throws Exception {
        if (android.os.Process.myUid() != 1000) throw new SecurityException("Use isolated app_process as UID 1000, not system_server");
        Looper.prepareMainLooper();
        // app_process is not a zygote child: initialize fonts in this diagnostic
        // process only before inflating TextViews. No system font changes.
        var fonts = android.graphics.Typeface.class.getDeclaredMethod("loadPreinstalledSystemFontMap");
        fonts.setAccessible(true); fonts.invoke(null);
        Class<?> thread = Class.forName("android.app.ActivityThread");
        Context context = (Context) thread.getMethod("getSystemContext").invoke(thread.getMethod("systemMain").invoke(null));
        Context module = context.createPackageContext(Constants.MODULE_PACKAGE, 0);
        check(module.getResources().getIdentifier("coloros_pickup_focus", "layout", Constants.MODULE_PACKAGE)
                == R.layout.coloros_pickup_focus, "installed template resource IDs must match candidate");
        PendingIntent action = PendingIntent.getBroadcast(context, 11906,
                new Intent("io.github.mio.synthetic.NEVER_SEND").setPackage(Constants.MODULE_PACKAGE),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_CANCEL_CURRENT);
        try {
            String instance = "11111111-1111-1111-1111-111111111111";
            Notification source = new Notification();
            source.contentIntent = action; source.deleteIntent = action;
            source.actions = new Notification.Action[]{new Notification.Action(0, "确认取餐", action)};
            source.flags = Notification.FLAG_ONGOING_EVENT; source.when = 12345;
            source.extras.putBoolean("mio.auto_pickup", true);
            source.extras.putBoolean("mio.voiceassist.native_memory_scene", true);
            source.extras.putString(NativePickupOwnership.INSTANCE, instance);
            source.extras.putString(NativePickupOwnership.CODE, "107");
            source.extras.putString("synthetic.model", "unchanged");
            source.extras.putCharSequence(Notification.EXTRA_TEXT, "拿铁");
            for (String key : CloudNameNotification.VIEWS) {
                RemoteViews view = new RemoteViews(Constants.MODULE_PACKAGE, R.layout.coloros_pickup_focus);
                view.setTextViewText(R.id.coloros_pickup_product, "拿铁");
                view.setTextViewText(R.id.coloros_pickup_code, "107");
                view.setOnClickPendingIntent(R.id.coloros_pickup_action_container, action);
                source.extras.putParcelable(key, view);
            }
            Notification copied = CloudNameNotification.copy(parcel(source), instance, "小黄油拿铁");
            check(copied != null, "owned template accepted");
            Notification result = parcel(copied);
            check(action.equals(result.contentIntent), "open PendingIntent preserved");
            check(action.equals(result.deleteIntent), "delete PendingIntent preserved");
            check(action.equals(result.actions[0].actionIntent), "confirmation action preserved");
            check(result.when == source.when, "original time preserved");
            check(result.flags == (source.flags | Notification.FLAG_ONLY_ALERT_ONCE), "only alert-once flag added");
            check(instance.equals(result.extras.getString(NativePickupOwnership.INSTANCE)), "same instance");
            check("107".equals(result.extras.getString(NativePickupOwnership.CODE)), "same code");
            check("unchanged".equals(result.extras.getString("synthetic.model")), "unrelated metadata preserved");
            check("拿铁".contentEquals(source.extras.getCharSequence(Notification.EXTRA_TEXT)), "original extras unchanged");
            for (String key : CloudNameNotification.VIEWS) {
                var updated = result.extras.getParcelable(key, RemoteViews.class).apply(module, null);
                var original = source.extras.getParcelable(key, RemoteViews.class).apply(module, null);
                check("小黄油拿铁".contentEquals(((TextView) updated.findViewById(R.id.coloros_pickup_product)).getText()), key + " name");
                check("107".contentEquals(((TextView) updated.findViewById(R.id.coloros_pickup_code)).getText()), key + " code");
                check(updated.findViewById(R.id.coloros_pickup_action_container).hasOnClickListeners(), key + " button bound (not sent)");
                check("拿铁".contentEquals(((TextView) original.findViewById(R.id.coloros_pickup_product)).getText()), key + " original view unchanged");
            }
            check(CloudNameNotification.copy(source, "old-instance", "新名称") == null, "wrong instance refused");
            check(CloudNameNotification.copy(source, instance, " ") == null, "empty name refused");
            check(CloudNameNotification.copy(null, instance, "新名称") == null, "null notification refused");
            for (String key : CloudNameNotification.VIEWS) {
                Notification invalid = parcel(source); invalid.extras.remove(key);
                check(CloudNameNotification.copy(invalid, instance, "新名称") == null, "missing template refused");
                invalid.extras.putParcelable(key, new RemoteViews("android", android.R.layout.simple_list_item_1));
                check(CloudNameNotification.copy(invalid, instance, "新名称") == null, "foreign template refused");
            }
            for (String marker : new String[]{"mio.auto_pickup", "mio.voiceassist.native_memory_scene"}) {
                Notification invalid = parcel(source); invalid.extras.remove(marker);
                check(CloudNameNotification.copy(invalid, instance, "新名称") == null, "non-owned notification refused");
            }
            System.out.println("PASS " + count + " cloud-name notification copy/render checks; no notification posted, no action sent");
        } finally { action.cancel(); }
        System.exit(0);
    }
}
