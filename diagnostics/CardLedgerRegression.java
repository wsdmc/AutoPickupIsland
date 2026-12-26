package io.github.mio.autopickupisland;

import java.time.*;
import static io.github.mio.autopickupisland.ColorOsLifecycleRules.*;
import static io.github.mio.autopickupisland.ColorOsCardLedger.*;

/** State-table replay only. No live notification, process hook, preference or network writes. */
public final class CardLedgerRegression {
    private static int count;
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final long DAY = at("2026-09-05T12:00:00");
    private static final Identity LUCKIN = new Identity("luckincoffee瑞幸咖啡com.tencent.mm", 0);
    private static long at(String value) { return LocalDateTime.parse(value).atZone(ZONE).toInstant().toEpochMilli(); }
    private static void check(boolean value, String label) {
        if (!value) throw new AssertionError(label);
        count++;
    }
    private static Candidate candidate(Identity identity, String app, String code, Source source,
                                       long seq, String product, String detail, long seenAt) {
        return new Candidate(identity, app, new Order(code, 1, source, seq,
                source == Source.BREENO ? MANUAL_EVENT : "appenter"), product, detail, seenAt);
    }
    private static Candidate luckin(String code, long seq) {
        return candidate(LUCKIN, "瑞幸咖啡", code, Source.LOCAL, seq, "生椰拿铁", "", DAY);
    }
    private static ColorOsCardLedger ledger() { return new ColorOsCardLedger(DAY - 86_400_000L, "隐藏应用", 16); }
    public static void main(String[] args) {
        ColorOsCardLedger table = ledger();
        Plan unknown = table.plan(luckin(UNKNOWN_CODE, 1), DAY, ZONE);
        check(unknown.action() == Action.CREATE, "first waiting result plans a card");
        check(table.current(LUCKIN) == null, "planning does not publish or mutate showing card");
        check(!table.commit(unknown, "", DAY), "missing native receipt never creates showing state");
        check(table.commit(unknown, "owned-unknown", DAY), "acknowledged unknown card recorded");
        Plan real = table.plan(luckin("666", 2), DAY, ZONE);
        check(real.action() == Action.REPLACE, "actual lucky code replaces unknown");
        check(table.current(LUCKIN).instanceId().equals("owned-unknown"), "old card survives unacknowledged replacement");
        check(table.commit(real, "owned-666", DAY + 1), "new receipt commits replacement");
        check(!table.closedByHost("owned-unknown", 4, 4, DAY + 2), "stale unknown button cannot close new real code");
        check(table.plan(luckin(UNKNOWN_CODE, 3), DAY, ZONE).action() == Action.KEEP_UNKNOWN,
                "return to unexpanded page cannot overwrite real code");
        Plan repeat = table.plan(luckin("666", 4), DAY, ZONE);
        check(repeat.action() == Action.UPDATE, "same code updates existing instance instead of new card");
        check(table.commit(repeat, "owned-666", DAY + 3), "same ID update acknowledged");
        check(table.firstSentAt(LUCKIN, "666") == DAY + 1, "repeat does not restart first-send time");
        check(table.closedByHost("owned-666", 4, 4, DAY + 4), "official confirm records exact instance");
        check(table.current(LUCKIN) == null && table.closedCount(LUCKIN) == 1, "confirmed card removed, close retained");
        check(table.plan(luckin("666", 5), DAY + 5, ZONE).action() == Action.CLOSED_TODAY,
                "same-day reread remains closed");
        check(table.plan(luckin("667", 6), DAY + 6, ZONE).action() == Action.CREATE, "different code appears immediately");
        check(table.plan(luckin("666", 7), DAY + 86_400_000L, ZONE).action() == Action.CREATE,
                "same code next day allowed without intervening order");
        Candidate manual = candidate(LUCKIN, "瑞幸咖啡", "666", Source.BREENO, 0, "手动餐品", "", DAY);
        check(table.plan(manual, DAY, ZONE).action() == Action.CREATE, "manual path exempt from automatic closed replay");

        ColorOsCardLedger waitingOnly = ledger();
        check(waitingOnly.commit(waitingOnly.plan(luckin(UNKNOWN_CODE, 1), DAY, ZONE), "waiting", DAY), "create waiting-only fixture");
        check(waitingOnly.closedByHost("waiting", 4, 4, DAY + 1), "waiting confirm removes exact instance");
        check(waitingOnly.closedCount(LUCKIN) == 0, "unknown never stored as closed code");
        check(waitingOnly.plan(luckin("666", 2), DAY, ZONE).action() == Action.CREATE, "real code unaffected by unknown confirm");

        ColorOsCardLedger race = ledger();
        Plan slow = race.plan(luckin("001", 1), DAY, ZONE);
        Plan fast = race.plan(luckin("002", 2), DAY, ZONE);
        check(race.commit(fast, "fast", DAY), "newer transaction commits first");
        check(!race.commit(slow, "slow", DAY), "late transaction cannot replace revised ledger");
        check(race.plan(luckin("001", 1), DAY, ZONE).action() == Action.OLD_RESULT, "replan rejects stale different-code sequence");
        Plan beforeConfirm = race.plan(luckin("003", 3), DAY, ZONE);
        check(race.closedByHost("fast", 4, 4, DAY), "confirm can race pending new card");
        check(!race.commit(beforeConfirm, "late", DAY), "pre-confirm plan must be reevaluated");
        check(race.plan(luckin("003", 3), DAY, ZONE).action() == Action.CREATE, "new code still eligible after reevaluation");

        ColorOsCardLedger cross = ledger();
        Identity nativeLuckin = new Identity("com.lucky.luckyclient", 0);
        Candidate nativeSame = candidate(nativeLuckin, "瑞幸咖啡", "666", Source.LOCAL, 2, "", "", DAY);
        check(cross.commit(cross.plan(luckin("666", 1), DAY, ZONE), "wx", DAY), "WeChat card seeded");
        check(cross.plan(nativeSame, DAY, ZONE).action() == Action.DUPLICATE_BRAND,
                "same code/app_name from native app suppressed like u0");
        Candidate nativeOld = candidate(nativeLuckin, "瑞幸咖啡", "111", Source.LOCAL, 1, "", "", DAY);
        check(cross.commit(cross.plan(nativeOld, DAY, ZONE), "native-old", DAY), "different code from native app allowed");
        Plan duplicate = cross.plan(nativeSame, DAY, ZONE);
        check(duplicate.action() == Action.END_FOR_DUPLICATE, "original ends superseded native card before same-brand duplicate check");
        check(cross.commit(duplicate, "native-old", DAY), "exact duplicate-side old instance end committed");
        check(cross.current(LUCKIN).instanceId().equals("wx"), "other host's matching card preserved");

        ColorOsCardLedger meals = ledger();
        Candidate blank = candidate(LUCKIN, "瑞幸咖啡", "666", Source.LOCAL, 10, "", "", DAY);
        check(meals.commit(meals.plan(blank, DAY, ZONE), "meal", DAY), "empty local product seeded");
        check(meals.commit(meals.plan(luckin("666", 11), DAY, ZONE), "meal", DAY), "local repeated update accepted");
        check(meals.current(LUCKIN).data().product().isEmpty(), "q1 does not fill meal name from LOCAL update");
        Candidate cloud = candidate(LUCKIN, "瑞幸咖啡", "666", Source.CLOUD, 12, "生椰拿铁", "制作中", DAY + 2);
        check(meals.commit(meals.plan(cloud, DAY, ZONE), "meal", DAY), "cloud update acknowledged");
        check(meals.current(LUCKIN).data().product().equals("生椰拿铁"), "cloud fills empty product");
        check(meals.current(LUCKIN).data().order().source() == Source.CLOUD, "q1 updates source when fields changed");
        Candidate cloudOther = candidate(LUCKIN, "瑞幸咖啡", "666", Source.CLOUD, 13, "另一餐品", "", DAY + 3);
        meals.commit(meals.plan(cloudOther, DAY, ZONE), "meal", DAY);
        check(meals.current(LUCKIN).data().product().equals("生椰拿铁"), "cloud does not replace nonempty product");
        meals.commit(meals.plan(manual, DAY, ZONE), "meal", DAY);
        check(meals.current(LUCKIN).data().product().equals("手动餐品"), "manual same-code update can replace product");
        check(meals.plan(cloudOther, DAY, ZONE).action() == Action.OLD_RESULT, "local/cloud cannot overwrite manual same-code state");

        ColorOsCardLedger daily = new ColorOsCardLedger(at("2026-09-04T00:00:00"), "隐藏应用", 16);
        long yesterday = at("2026-09-04T12:00:00");
        Candidate old = candidate(LUCKIN, "瑞幸咖啡", "666", Source.LOCAL, 1, "", "", yesterday);
        daily.commit(daily.plan(old, yesterday, ZONE), "yesterday", yesterday);
        check(daily.cleanup(at("2026-09-05T03:59:59"), ZONE).isEmpty()
                && daily.current(LUCKIN) != null, "no daily cleanup before 04:00");
        check(daily.cleanup(at("2026-09-05T04:00:00"), ZONE).equals(java.util.List.of("yesterday")),
                "old seen-time and old identity schedule exact old instance close");
        check(daily.firstSentAt(LUCKIN, "666") == 0, "old first-send records cleared");
        check(daily.current(LUCKIN) == null, "old active table cleared");
        ColorOsCardLedger recentStart = new ColorOsCardLedger(at("2026-09-05T03:00:00"), "隐藏应用", 16);
        recentStart.commit(recentStart.plan(old, yesterday, ZONE), "old", yesterday);
        check(recentStart.cleanup(at("2026-09-05T04:00:00"), ZONE).isEmpty()
                && recentStart.current(LUCKIN) != null, "04:00 alone does not bypass four-hour reference gate");
        check(recentStart.cleanup(at("2026-09-05T07:00:00"), ZONE).equals(java.util.List.of("old")),
                "four-hour reference gate opens at exact boundary");
        ColorOsCardLedger timeoutHistory = ledger();
        check(timeoutHistory.commit(timeoutHistory.plan(luckin("666", 1), DAY, ZONE), "timeout", DAY),
                "timeout cleanup fixture seeded");
        check(timeoutHistory.closedByHost("timeout", 3, 3, DAY + 1), "host timeout recorded");
        timeoutHistory.cleanup(DAY + 2, ZONE);
        check(timeoutHistory.closedCount(LUCKIN) == 1,
                "today's timeout survives cleanup with original MAX user-close sentinel");
        Candidate completed = new Candidate(LUCKIN, "瑞幸咖啡",
                new Order("666", 2, Source.LOCAL, 2, "appenter"), "", "", DAY);
        check(timeoutHistory.plan(completed, DAY + 3, ZONE).action() == Action.CLOSED_TODAY,
                "timeout still suppresses completed replay after cleanup");
        timeoutHistory.cleanup(at("2026-09-06T04:00:00"), ZONE);
        check(timeoutHistory.closedCount(LUCKIN) == 1,
                "original cleanup reference retains two milliseconds at four-hour boundary");
        timeoutHistory.cleanup(at("2026-09-06T04:00:00.002"), ZONE);
        check(timeoutHistory.closedCount(LUCKIN) == 0, "yesterday's timeout removed at next eligible cleanup");
        System.out.println("PASS " + count + " card-ledger replay assertions; host integration not exercised");
    }
}
