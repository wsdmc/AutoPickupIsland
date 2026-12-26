package io.github.mio.autopickupisland;

import android.os.Bundle;
import dalvik.system.DelegateLastClassLoader;

/** Explicit, fixed synthetic request only. Never reads phone UI, orders or credentials.
 * Not part of the automatic offline audit suite. OEM KMS may contact its service.
 */
public final class OriginalCloudTextProbe {
    public static void main(String[] args) {
        try {
            if (args.length != 2 || !("synthetic-network".equals(args[1]) || "synthetic-bounded-network".equals(args[1])))
                throw new IllegalArgumentException("Explicit synthetic-network required");
            var loader = new DelegateLastClassLoader(args[0], ClassLoader.getSystemClassLoader());
            Class<?> crypto = loader.loadClass("com.oplus.aiunit.plugin.cloud.KMSCryptUtil");
            String encrypted = (String) crypto.getMethod("encrypt", String.class).invoke(null, "MIO-SYNTHETIC-ONLY");
            if (encrypted == null || encrypted.isEmpty() || encrypted.equals("MIO-SYNTHETIC-ONLY"))
                throw new IllegalStateException("KMS_EMPTY");
            System.out.println("KMS encryption available; bytes=" + encrypted.length());
            Class<?> cloud = loader.loadClass("com.oplus.aiunit.plugin.cloud.CloudRequest");
            String content = "瑞幸咖啡\n等待取餐\n107\n取餐码\n小黄油拿铁\n冰\n合成测试门店\n下单时间\n2026-09-06 20:00:00";
            long deadline = android.os.SystemClock.elapsedRealtime() + CloudNamePolicy.WINDOW_MS;
            Bundle output = "synthetic-bounded-network".equals(args[1])
                    ? ColorOsCloudTextClient.recognize(loader, content, () -> android.os.SystemClock.elapsedRealtime() < deadline)
                    : (Bundle) cloud.getMethod("processContent", byte[].class, String.class, String.class, String.class)
                        .invoke(cloud.getConstructor().newInstance(), null, content, "luckin", "pages/order/detail/detail");
            if (output == null || output.isEmpty()) throw new IllegalStateException("EMPTY_CLOUD_RESULT");
            System.out.println("Synthetic cloud result: code=" + output.getStringArrayList("orderCodeList")
                    + "; product=" + output.getString("productName", "") + "; state=" + output.getString("orderStatus", ""));
            System.exit(0);
        } catch (Throwable failure) {
            while (failure instanceof java.lang.reflect.InvocationTargetException && failure.getCause() != null) failure = failure.getCause();
            // Do not echo URLs, response bodies, crypto material or arbitrary exception messages.
            System.err.println("FAIL original cloud synthetic probe: " + failure.getClass().getSimpleName());
            if (failure instanceof IllegalStateException) System.err.println(failure.getMessage());
            System.exit(1);
        }
    }
}
