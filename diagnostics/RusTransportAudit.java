package io.github.mio.autopickupisland;

import org.json.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Offline request contract and response bounds; not an original-DEX differential test. */
public final class RusTransportAudit {
    private static int checks;
    interface Action { void run() throws Exception; }
    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        checks++;
    }
    static void rejects(Action action, String name) throws Exception {
        try { action.run(); } catch (Exception expected) { checks++; return; }
        throw new AssertionError(name);
    }
    static JSONObject encrypted(byte[] data, SecretKey key, byte[] iv) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/CTR/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new IvParameterSpec(iv));
        return new JSONObject().put("iv", Base64.getEncoder().encodeToString(iv))
                .put("cipher", Base64.getEncoder().encodeToString(cipher.doFinal(data)));
    }
    static JSONObject fullManifest() throws Exception {
        return new JSONObject().put("msg", "SUCCEED").put("resultCode", 1)
                .put("url", "https://example.allawntech.com/test.zip")
                .put("zipMd5", "1234567890abcdef1234567890abcdef")
                .put("infos", new JSONArray().put(new JSONObject().put("code", ColorOsRusManifest.FILTER)
                        .put("fileName", "synthetic.xml").put("type", "1").put("isTxt", "1")
                        .put("version", "20260906000000").put("md5", "1234567890abcdef1234567890abcdef")));
    }
    static JSONObject changedTarget(String key, Object value) throws Exception {
        JSONObject response = fullManifest();
        response.getJSONArray("infos").getJSONObject(0).put(key, value);
        return response;
    }
    public static void main(String[] args) throws Exception {
        JSONObject request = ColorOsRusTransport.requestJson(123456789L, "");
        check("Android16".equals(request.getString("androidVersion")), "OEM Android prefix");
        check("ColorOS16.1.0".equals(request.getString("osVersion")), "OEM OS version");
        check("PJZ110".equals(request.getString("productName")), "firmware product");
        check(request.getString("imei").matches("0{64}"), "OEM no-GUID fallback only");
        check(ColorOsRusTransport.fallbackDeviceId().matches("[0-9A-F]{64}"), "uppercase SHA256");
        check(ColorOsRusTransport.fallbackDeviceId().equals("60E05BD1B195AF2F94112FA7197A5C88289058840CE7C6DF9693756BC6250F55"), "known fallback digest");
        check(request.getLong("time") == 123456789L, "time forwarded");
        check("0".equals(request.getString("mode")), "JSON mode differs from HTTP mode");
        check("UNKNOWN".equals(request.getString("registrationId")), "no push registration copied");
        check(request.getJSONArray("infos").length() == 1, "only pickup XML requested");
        JSONObject info = request.getJSONArray("infos").getJSONObject(0);
        check("sys_aifluid_config_list".equals(info.getString("code")), "exact target");
        check("".equals(info.getString("md5")), "no fake installed checksum");
        String md5 = "1234567890abcdef1234567890abcdef";
        check(md5.equals(ColorOsRusTransport.requestJson(1L, md5).getJSONArray("infos")
                .getJSONObject(0).getString("md5")), "future verified checksum forwarded");
        rejects(() -> ColorOsRusTransport.requestJson(1L, "bad"), "malformed checksum");
        rejects(() -> ColorOsRusTransport.requestJson(1L, null), "null checksum");
        SecretKey key = new SecretKeySpec(new byte[32], "AES");
        byte[] iv = new byte[16];
        JSONObject envelope = encrypted("{\"infos\":[],\"msg\":\"合成测试\"}".getBytes(StandardCharsets.UTF_8), key, iv);
        JSONObject plain = ColorOsRusTransport.decryptResponse(envelope, key);
        check(plain.getJSONArray("infos").length() == 0 && "合成测试".equals(plain.getString("msg")), "UTF8 envelope round trip");
        rejects(() -> ColorOsRusTransport.decryptResponse(new JSONObject(), key), "missing fields");
        rejects(() -> ColorOsRusTransport.decryptResponse(new JSONObject().put("iv", "AA==").put("cipher", "AA=="), key), "short IV");
        rejects(() -> ColorOsRusTransport.decryptResponse(new JSONObject().put("iv", "!").put("cipher", "AA=="), key), "bad base64");
        rejects(() -> ColorOsRusTransport.decryptResponse(encrypted(new byte[0], key, iv), key), "empty cipher");
        rejects(() -> ColorOsRusTransport.decryptResponse(encrypted("not-json".getBytes(StandardCharsets.UTF_8), key, iv), key), "not JSON");
        rejects(() -> ColorOsRusTransport.decryptResponse(encrypted(new byte[]{(byte) 0xff}, key, iv), key), "invalid UTF8");
        rejects(() -> ColorOsRusTransport.decryptResponse(new JSONObject().put("iv", Base64.getEncoder().encodeToString(iv))
                .put("cipher", "A".repeat(2_000_001)), key), "oversize encrypted response");
        check(ColorOsRusManifest.inspect(fullManifest()).kind == ColorOsRusManifest.Kind.FULL, "full text manifest");
        check(ColorOsRusManifest.inspect(changedTarget("code", "unrelated_config")).kind == ColorOsRusManifest.Kind.NO_TARGET, "unrelated data never target");
        check(ColorOsRusManifest.inspect(changedTarget("code", "sys_aifluid_config_list_extra")).kind == ColorOsRusManifest.Kind.NO_TARGET, "target exact not prefix");
        check(ColorOsRusManifest.inspect(changedTarget("type", "0")).kind == ColorOsRusManifest.Kind.PATCH, "patch identified");
        check(ColorOsRusManifest.inspect(changedTarget("type", "2")).kind == ColorOsRusManifest.Kind.UNSUPPORTED, "unknown type rejected");
        check(ColorOsRusManifest.inspect(changedTarget("isTxt", "0")).kind == ColorOsRusManifest.Kind.UNSUPPORTED, "binary is not XML");
        check(ColorOsRusManifest.inspect(new JSONObject().put("msg", "wait to zip")).kind == ColorOsRusManifest.Kind.WAIT, "packing not updated");
        check(ColorOsRusManifest.inspect(new JSONObject().put("msg", "no new version")).kind == ColorOsRusManifest.Kind.NO_NEW, "OEM no-new separate from HTTP304");
        rejects(() -> ColorOsRusManifest.inspect(new JSONObject()), "missing manifest infos");
        rejects(() -> ColorOsRusManifest.inspect(fullManifest().put("resultCode", 0)), "service rejection");
        rejects(() -> ColorOsRusManifest.inspect(changedTarget("fileName", "../escape.xml")), "archive traversal");
        rejects(() -> ColorOsRusManifest.inspect(changedTarget("fileName", "C:\\escape.xml")), "windows path");
        rejects(() -> ColorOsRusManifest.inspect(changedTarget("md5", "bad")), "XML hash required");
        rejects(() -> ColorOsRusManifest.inspect(fullManifest().put("zipMd5", "bad")), "archive hash required");
        rejects(() -> ColorOsRusManifest.inspect(changedTarget("version", "2026x")), "malformed metadata version");
        rejects(() -> ColorOsRusManifest.inspect(fullManifest().put("url", "")), "missing archive URL");
        JSONObject duplicate = fullManifest();
        duplicate.getJSONArray("infos").put(new JSONObject(duplicate.getJSONArray("infos").getJSONObject(0).toString()));
        rejects(() -> ColorOsRusManifest.inspect(duplicate), "duplicate target rejected");
        System.out.println("PASS " + checks + " RUS request/envelope checks (offline; no server claims)");
    }
}
