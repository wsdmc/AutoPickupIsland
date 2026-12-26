package io.github.mio.fixtureloader;

/** JVM-only: no hooks, installation, PackageManager calls or device dependency. */
public final class LoaderBoundaryAudit {
    public static void main(String[] args) {
        int passed = 0, admitted = 0;
        int[] uids = {-1, 0, 1000, 10482, 10483, 10484, 110483};
        Object[] names = {null, "", "com.miui.contentcatcher", "io.github.mio.autopickupfixture", "com.tencent.mm", "com.tencent.mobileqq", new Object()};
        Object[] flags = {null, 0, 0L, 1L, -1L, "0"};
        Object[] users = {null, 0, 0L, 1, -1, "0"};
        for (int uid : uids) for (int name = 0; name < names.length; name++)
            for (int flag = 0; flag < flags.length; flag++) for (int user = 0; user < users.length; user++) {
                boolean expect = uid == 10483 && name == 2 && flag == 2 && user == 1;
                boolean actual = FixtureLoaderPolicy.eligible(uid, new Object[]{names[name], flags[flag], users[user]});
                if (expect != actual) throw new AssertionError("BoundaryMismatch");
                passed++; if (actual) admitted++;
            }
        for (int uid : uids) for (Object[] malformed : new Object[][]{null, {}, {"com.miui.contentcatcher"},
                {"com.miui.contentcatcher", 0L}, {"com.miui.contentcatcher", 0L, 0, true}}) {
            if (FixtureLoaderPolicy.eligible(uid, malformed)) throw new AssertionError("MalformedAccepted"); passed++;
        }
        if (admitted != 1) throw new AssertionError("TooManyTargets");
        for (int uid : new int[]{-1, 0, 1000, 9999, 10000, 10483, 19999, 20000, 100000, 100001, 109999, 110000, 119999, 120000})
            for (int user : new int[]{-1, 0, 1, 2}) {
                boolean expected = uid >= 10000 && uid % 100000 >= 10000 && uid % 100000 < 20000 && uid / 100000 == user;
                if (FixtureLoaderPolicy.possibleAppQuery(uid, new Object[]{"com.miui.contentcatcher", 0L, user}) != expected)
                    throw new AssertionError("MultiUserBoundary");
                passed++;
            }
        System.out.println("PASS " + passed + " loader query-boundary assertions; exactly one eligible combination; not hook integration");
    }
}
