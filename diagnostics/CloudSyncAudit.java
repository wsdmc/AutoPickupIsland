package io.github.mio.autopickupisland;
import java.time.*;
import java.io.*;
import java.util.zip.*;

public final class CloudSyncAudit {
    private static int count;
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); count++; }
    private interface Action { void run() throws Exception; }
    private static void rejects(Action a) throws Exception {
        try { a.run(); } catch (Exception expected) { count++; return; }
        throw new AssertionError("Expected rejection");
    }
    public static void main(String[] args) throws Exception {
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        long noon = ZonedDateTime.of(2026,9,6,12,0,0,0,zone).toInstant().toEpochMilli();
        check(CloudSyncJob.nextTime(noon, zone, 13, 0) == noon + 3600000);
        check(CloudSyncJob.nextTime(noon, zone, 12, 0) == noon + 86400000);
        check(CloudSyncJob.nextTime(noon, zone, 3, 0) == noon + 15 * 3600000L);
        rejects(() -> CloudSyncJob.nextTime(noon, zone, 24, 0));
        rejects(() -> CloudSyncJob.nextTime(noon, zone, 0, -1));
        ZoneId dst = ZoneId.of("America/New_York");
        long gap = ZonedDateTime.of(2026,3,8,0,0,0,0,dst).toInstant().toEpochMilli();
        check(CloudSyncJob.nextTime(gap, dst, 2, 30) > gap);
        check(ColorOsRusRules.canApplyVerifiedCloudRules()); // Full packages only; manifest tests reject patches.
        String xml = "<config><version>20260225</version><scan package_name=\"com.tencent.mm\" /></config>";
        check(RuleRepository.checkedCloudVersion(xml) == 20260225);
        rejects(() -> RuleRepository.checkedCloudVersion("<wrong/>"));
        rejects(() -> RuleRepository.checkedCloudVersion("<config><version>abc</version></config>"));
        rejects(() -> RuleRepository.checkedCloudVersion("<!DOCTYPE config>" + xml));
        rejects(() -> RuleRepository.checkedCloudVersion("<config><version>20260225</version></config>"));
        ColorOsRusRules.verifyMd5(new byte[0], "d41d8cd98f00b204e9800998ecf8427e"); count++;
        rejects(() -> ColorOsRusRules.verifyMd5(new byte[0], "00000000000000000000000000000000"));
        rejects(() -> ColorOsRusRules.verifyMd5(new byte[0], ""));
        rejects(() -> ColorOsRusRules.readBounded(new ByteArrayInputStream(new byte[10]), 9));
        check(ColorOsRusRules.readBounded(new ByteArrayInputStream(new byte[10]), 10).length == 10);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("target.xml")); zip.write(xml.getBytes(java.nio.charset.StandardCharsets.UTF_8)); zip.closeEntry();
        }
        check(ColorOsRusRules.extract(out.toByteArray(), "target.xml").length == xml.length());
        rejects(() -> ColorOsRusRules.extract(out.toByteArray(), "missing.xml"));
        check(ColorOsCloudRules.decideUpdate(-1, 1, 10, 10, "a", "a") == ColorOsCloudRules.UpdateDecision.CONFIG_CHANGED);
        check(ColorOsCloudRules.decideUpdate(1, 2, 20, 10, "b", "a") == ColorOsCloudRules.UpdateDecision.CONFIG_CHANGED);
        check(ColorOsCloudRules.decideUpdate(2, 2, 9, 10, "b", "a") == ColorOsCloudRules.UpdateDecision.ROLLBACK);
        check(ColorOsCloudRules.decideUpdate(2, 2, 10, 10, "a", "a") == ColorOsCloudRules.UpdateDecision.UNCHANGED);
        check(ColorOsCloudRules.decideUpdate(2, 2, 20, 10, "a", "a") == ColorOsCloudRules.UpdateDecision.UNCHANGED);
        check(ColorOsCloudRules.decideUpdate(2, 2, 10, 10, "b", "a") == ColorOsCloudRules.UpdateDecision.APPLY);
        check(ColorOsCloudRules.decideUpdate(2, 2, 20, 10, "b", "a") == ColorOsCloudRules.UpdateDecision.APPLY);
        check(ColorOsCloudRules.decideUpdate(0, 0, 0, 0, "b", "") == ColorOsCloudRules.UpdateDecision.APPLY);
        check(ColorOsCloudRules.decideUpdate(3, 4, 0, 0, "a", "") == ColorOsCloudRules.UpdateDecision.CONFIG_CHANGED);
        System.out.println("PASS " + count + " cloud-sync assertions; synthetic only, no live update or scheduled execution");
    }
}
