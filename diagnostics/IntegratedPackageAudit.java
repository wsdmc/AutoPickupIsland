package io.github.mio.autopickupisland;

import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.DocumentBuilderFactory;

/** Inspects actual packaged DEX definitions and assets, not source/build settings. */
public final class IntegratedPackageAudit {
    private static void require(boolean value, String reason) { if (!value) throw new AssertionError(reason); }
    private static String hash(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }
    private static Set<String> definedClasses(byte[] raw) {
        ByteBuffer dex = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        require(raw[0] == 'd' && raw[1] == 'e' && raw[2] == 'x', "DEX magic");
        int strings = dex.getInt(60), types = dex.getInt(68), classCount = dex.getInt(96), classes = dex.getInt(100);
        Set<String> result = new HashSet<>();
        for (int i = 0; i < classCount; i++) {
            int type = dex.getInt(classes + 32 * i);
            int string = dex.getInt(types + 4 * type);
            int offset = dex.getInt(strings + 4 * string);
            while ((raw[offset++] & 128) != 0) { }
            int end = offset; while (raw[end] != 0) end++;
            result.add(new String(raw, offset, end - offset, StandardCharsets.UTF_8));
        }
        return result;
    }
    public static void main(String[] args) throws Exception {
        try (ZipFile apk = new ZipFile(args[0])) {
            Set<String> classes = new HashSet<>();
            for (ZipEntry entry : Collections.list(apk.entries())) if (entry.getName().matches("classes[0-9]*\\.dex"))
                classes.addAll(definedClasses(apk.getInputStream(entry).readAllBytes()));
            for (String type : new String[]{"Lio/github/mio/autopickupisland/HookEntry;",
                    "Lio/github/mio/autopickupisland/SystemCollectorLoader;", "Lcom/miui/contentcatcher/Interceptor;",
                    "Lcom/miui/contentcatcher/CarrierAssetOwner;", "Lio/github/mio/autopickupisland/coloros/OriginalColorOsWebReader;"})
                require(classes.contains(type), "Missing integrated class: " + type);
            for (String type : new String[]{"Lmiui/contentcatcher/IInterceptor;", "Lmiui/security/IUIAgentCallback;",
                    "Lio/github/mio/fixtureloader/FixtureLoaderHook;", "Lde/robv/android/xposed/XposedBridge;"})
                require(!classes.contains(type), "Unexpected runtime stub/legacy entry: " + type);
            String init = new String(apk.getInputStream(apk.getEntry("assets/xposed_init")).readAllBytes(), StandardCharsets.UTF_8).trim();
            require(init.equals("io.github.mio.autopickupisland.HookEntry"), "Exactly one main Xposed entry");
            require(hash(apk.getInputStream(apk.getEntry("assets/coloros-original/oplus-framework.jar")).readAllBytes())
                    .equals("3b47a02bec547b3218f8a9ff94e11bb443e985b9b980314a9e0bedd82df8af78"), "OEM reader hash");
            byte[] xml = apk.getInputStream(apk.getEntry("assets/coloros/sys_aifluid_config_list.xml")).readAllBytes();
            require(hash(xml).equals("6aa689522754e9eb83a255538d03f4257d8f3aca96c14808b8313923d95c8a03"), "OEM XML unchanged");
            var parser = DocumentBuilderFactory.newInstance();
            parser.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            var document = parser.newDocumentBuilder().parse(new java.io.ByteArrayInputStream(xml));
            require(document.getElementsByTagName("scan").getLength() == 47, "All 47 firmware scan entries");
            require(document.getElementsByTagName("use_remote_img").item(0).getTextContent().equals("false"), "OEM remote image default");
            require(document.getElementsByTagName("useAccessibility").item(0).getTextContent().equals("false"), "OEM accessibility default");
            System.out.println("PASS integrated APK: loader + factory reader + unmodified OEM JAR/XML; no packaged API stubs/legacy loader; 47 OEM rules");
            System.out.println("APK SHA256=" + hash(Files.readAllBytes(Path.of(args[0]))));
        }
    }
}
