package io.github.mio.autopickupisland;

import org.json.*;
import java.security.*;

/** Explicit one-shot query using production transport. No identifiers, pages, downloads or install. */
public final class RusTransportProbe {
    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 2 || !"--query".equals(args[0])
                || args.length == 2 && !"--firmware-baseline".equals(args[1]) && !"--download-target".equals(args[1]))
            throw new IllegalArgumentException("Explicit --query required; no caller-controlled targets");
        // Desktop diagnostic only: Android has this original transformation built in.
        try { javax.crypto.Cipher.getInstance("RSA/None/OAEPPadding"); }
        catch (GeneralSecurityException missing) {
            Security.addProvider((Provider) Class.forName("org.bouncycastle.jce.provider.BouncyCastleProvider")
                    .getConstructor().newInstance());
        }
        try {
            // The optional baseline is the MD5 of the byte-identical, embedded firmware XML.
            // It is not a claim that the server previously supplied it to this installation.
            JSONObject response = args.length == 2 && "--firmware-baseline".equals(args[1])
                    ? ColorOsRusTransport.query("da6ef5f9fe21b415e703e4df5e0130b2") : ColorOsRusTransport.query();
            System.out.println("HTTP 200; decrypted object; keys=" + response.names());
            JSONArray infos = response.optJSONArray("infos");
            System.out.println("infos=" + (infos == null ? "missing" : infos.length())
                    + "; hasUrl=" + response.has("url") + "; hasZipMd5=" + response.has("zipMd5")
                    + "; hasDecentralized=" + response.has("decentralizeData"));
            System.out.println("resultCode=" + response.optString("resultCode")
                    + "; field=" + response.optString("field") + "; msg=" + response.optString("msg"));
            if (infos != null) for (int i = 0; i < infos.length(); i++) {
                JSONObject info = infos.getJSONObject(i);
                if (i < 5) System.out.println("info[" + i + "] code=" + info.optString("code")
                        + "; type=" + info.optString("type"));
                if (!"sys_aifluid_config_list".equals(info.optString("code"))) continue;
                System.out.println("target XML: version=" + info.optString("version")
                        + "; type=" + info.optString("type") + "; isTxt=" + info.optString("isTxt"));
                if (args.length == 2 && "--download-target".equals(args[1])) verifyDownload(response);
            }
            Object decentralized = response.opt("decentralizeData");
            if (decentralized != null) {
                System.out.println("decentralized type=" + decentralized.getClass().getSimpleName()
                        + "; length=" + decentralized.toString().length());
                if (decentralized instanceof JSONObject)
                    System.out.println("decentralized keys=" + ((JSONObject) decentralized).names());
            }
        } catch (java.io.IOException unavailable) {
            System.out.println("Query did not return usable rules: " + unavailable.getMessage());
            System.exit(2);
        }
    }

    private static void verifyDownload(JSONObject response) throws Exception {
        ColorOsRusManifest manifest = ColorOsRusManifest.inspect(response);
        if (manifest.kind != ColorOsRusManifest.Kind.FULL) throw new java.io.IOException("NotFullTargetXml");
        String location = response.getString("url");
        System.out.println("archive host=" + new java.net.URL(location).getHost() + "; declared size=" + response.optString("size"));
        // Invoke the exact bounded production download path without enabling install_rus_rules.
        java.lang.reflect.Method download = ColorOsRusRules.class.getDeclaredMethod("download", String.class);
        download.setAccessible(true);
        byte[] archive;
        try { archive = (byte[]) download.invoke(null, location); }
        catch (java.lang.reflect.InvocationTargetException failure) { throw new java.io.IOException("ArchiveDownload:" + failure.getCause().getClass().getSimpleName() + ":" + failure.getCause().getMessage()); }
        ColorOsRusRules.verifyMd5(archive, response.getString("zipMd5"));
        byte[] xml = ColorOsRusRules.extract(archive, manifest.target.getString("fileName"));
        ColorOsRusRules.verifyMd5(xml, manifest.target.getString("md5"));
        String text = java.nio.charset.StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(xml)).toString();
        long version = RuleRepository.checkedCloudVersion(text);
        // Audit-owned unique outputs only; never writes the installed module's active rules.
        java.nio.file.Path output = java.nio.file.Paths.get("/data/local/tmp/mio-verified-rus-" + java.util.UUID.randomUUID() + ".xml");
        java.nio.file.Files.write(output, xml, java.nio.file.StandardOpenOption.CREATE_NEW);
        System.out.println("VERIFIED target XML; archiveBytes=" + archive.length + "; xmlBytes=" + xml.length
                + "; rootVersion=" + version + "; targetMd5=" + manifest.target.getString("md5") + "; saved=" + output);
        System.out.println("No installed rules changed; no unrelated files extracted to disk");
    }
}
