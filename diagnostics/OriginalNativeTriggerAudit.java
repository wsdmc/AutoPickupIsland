package io.github.mio.autopickupisland;

import android.os.Looper;
import java.lang.reflect.*;

/** Unmodified i6.g.j early-gate execution only. No app pages, live event
 * subscriptions, singleton service initialization, network or notification calls.
 */
public final class OriginalNativeTriggerAudit {
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Original ExSystem APK required");
        if (Looper.getMainLooper() == null) Looper.prepareMainLooper();
        ClassLoader original = (ClassLoader) Class.forName("dalvik.system.DelegateLastClassLoader")
                .getConstructor(String.class, ClassLoader.class)
                .newInstance(args[0], ClassLoader.getSystemClassLoader());
        Class<?> eventType = original.loadClass("f6.i");
        Object reader = original.loadClass("i6.g").getConstructor().newInstance();
        Method gate = reader.getClass().getDeclaredMethod("j", eventType); gate.setAccessible(true);
        Method source = eventType.getMethod("d0", String.class);
        Method ignore = eventType.getMethod("O", boolean.class);
        int assertions = 0;
        for (String type : new String[]{"appenter", "activityenter", "activityexit", "appexit", "keyback", "viewfocused"}) {
            for (boolean ignored : new boolean[]{false, true}) {
                // Other branches consult a live f6.d/m6.e configuration. Do not
                // silently fake that singleton just to claim full event parity.
                if (!ignored && !type.equals("appenter") && !type.equals("activityenter")) continue;
                Object event = eventType.getConstructor().newInstance();
                source.invoke(event, type); ignore.invoke(event, ignored);
                if (!Boolean.FALSE.equals(gate.invoke(reader, event)))
                    throw new AssertionError("Unexpected original early gate: " + type);
                assertions++;
            }
        }
        System.out.println("PASS " + assertions + " original trigger early-gate assertions; enter events never extract here;"
                + " ignoreExtract also refuses; no claims about installed trigger registration or full scheduling");
    }
}
