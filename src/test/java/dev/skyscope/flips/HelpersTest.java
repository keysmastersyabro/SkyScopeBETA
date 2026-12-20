package dev.skyscope.flips;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HelpersTest {
    private static FlipOpportunity flip(String id, String name, String rarity, long price, long target, Instant at) {
        long fees = AuctionTaxCalculator.estimatedFees(target, false), profit = target - fees - price;
        return new FlipOpportunity(id, name, name.toUpperCase().replace(' ', '_'), price, target, target, profit, profit * 100.0 / price, "x", "", at,
                90, 10, fees, 20, 5, 5, "weapon", rarity, "SOLD_EXACT", 3, 2);
    }
    private static FlipSettings open() { return FlipPreset.DIAGNOSTIC.settings(); }

    @Test void coinsAreReadAndWrittenTheWayPlayersTypeThem() {
        assertEquals(1_600_000, Coins.parse("1.6m")); assertEquals(10_000, Coins.parse("10k")); assertEquals(1_600_000, Coins.parse("1,600,000"));
        assertEquals(2_000_000_000L, Coins.parse("2B")); assertEquals(0, Coins.parse(" "));
        for (String bad : new String[]{"abc", "-5k", "m", "1e9", "NaN", "Infinity", "1.2.3", "9999999b"}) assertThrows(NumberFormatException.class, () -> Coins.parse(bad), bad);
        assertEquals("950", Coins.compact(950)); assertEquals("12.5k", Coins.compact(12_500)); assertEquals("1M", Coins.compact(999_999));
        assertEquals("3.42M", Coins.compact(3_420_000)); assertEquals("1B", Coins.compact(999_999_999)); assertEquals("-1.5M", Coins.signed(-1_500_000));
        assertEquals("+5", Coins.signed(5)); assertEquals("0", Coins.signed(0)); assertEquals("2m 05s", Coins.duration(125_000));
        for (long amount : new long[]{0, 999, 100_000, 1_250_000, 45_000_000}) assertEquals(amount, Coins.parse(Coins.compact(amount)));
    }
    @Test void tiersFollowTheChosenLimits() {
        assertEquals(FlipTier.NORMAL, FlipTier.of(999_999, 1_000_000, 5_000_000, 25_000_000));
        assertEquals(FlipTier.GOOD, FlipTier.of(1_000_000, 1_000_000, 5_000_000, 25_000_000));
        assertEquals(FlipTier.INSANE, FlipTier.of(25_000_000, 1_000_000, 5_000_000, 25_000_000));
    }
    @Test void oneBurstPrintsAFewLinesThenOneSummary() {
        var limiter = new AlertLimiter();
        for (int i = 0; i < 5; i++) assertTrue(limiter.allow(1_000 + i, 5, 10));
        assertFalse(limiter.allow(1_010, 5, 10)); assertFalse(limiter.allow(1_020, 5, 30));
        assertNull(limiter.drain(1_500));
        assertEquals(new AlertLimiter.Held(2, 40), limiter.drain(6_000));
        assertNull(limiter.drain(6_001));
        assertTrue(limiter.allow(6_002, 5, 10));
        var unlimited = new AlertLimiter();
        for (int i = 0; i < 50; i++) assertTrue(unlimited.allow(1, 0, 1));
    }
    @Test void countdownIgnoresTheComputersOwnClock() {
        var clock = new SnapshotClock();
        assertEquals(-1, clock.remaining(5));
        clock.update(10_030_000, 10_000_000, 60_000, 777);
        assertEquals(30_000, clock.remaining(777)); assertEquals(1, clock.remaining(30_776));
        assertEquals(0, clock.remaining(30_777)); assertEquals(59_000, clock.remaining(31_777));
        assertEquals(-1, clock.remaining(777 + 30_000 + 600_001));
        clock.clear(); assertEquals(-1, clock.remaining(777));
    }
    @Test void onlyHypixelsOwnLinesCountAsTrades() {
        var bought = TradeChat.parse("§aYou purchased §r§6Hyperion §r§afor §r§6950,000,000 coins§r§a!", "Me");
        assertEquals(new TradeChat.Event(TradeChat.Kind.BOUGHT, "Hyperion", 950_000_000, 1, ""), bought);
        assertEquals(5, TradeChat.parse("You purchased 5x Recombobulator 3000 for 40,000,000 coins!", "Me").count());
        var sold = TradeChat.parse("[Auction] [MVP+] Buyer bought Withered Hyperion ✪✪✪ for 1,000,000 coins CLICK", "Me");
        assertEquals(TradeChat.Kind.SOLD, sold.kind()); assertEquals("Buyer", sold.player()); assertEquals(1_000_000, sold.coins());
        assertNull(TradeChat.parse("[Auction] [MVP+] Me bought Hyperion for 1 coins CLICK", "Me"));
        assertNull(TradeChat.parse("[MVP+] Troll: You purchased Hyperion for 1 coins!", "Me"));
        assertNull(TradeChat.parse("Party > Troll: [Auction] a bought Hyperion for 1 coins", "Me"));
        assertNull(TradeChat.parse("You purchased Hyperion for 99999999999999999999999 coins!", "Me"));
        assertEquals(TradeChat.Kind.LISTED, TradeChat.parse("BIN Auction started for Hyperion!", "Me").kind());
    }
    @Test void profitNeedsBothABuyAndASale(@TempDir Path dir) {
        Path file = dir.resolve("profit.json");
        var ledger = new ProfitLedger(file, 1_000);
        assertNotNull(ledger.bought("Sword ✪", 1, 1_000_000, null, 2_000));
        assertNull(ledger.bought("Sword ✪", 1, 1_000_000, null, 2_500), "the same line twice is one purchase");
        assertEquals(1, ledger.session().holding()); assertEquals(0, ledger.session().profit());
        var trade = ledger.sold("Sword", 1, 2_000_000, 9_000);
        assertTrue(trade.counted());
        assertEquals(AuctionTaxCalculator.netProfit(2_000_000, 1_000_000, false), ledger.session().profit());
        ledger.sold("Never bought here", 1, 5_000_000, 20_000);
        assertEquals(1, ledger.session().sold(), "a sale without a known price is not profit");
        JsonFile.flush();
        var again = new ProfitLedger(file, 50_000);
        assertEquals(2, again.newestFirst().size()); assertEquals(0, again.session().sold()); assertEquals(1, again.since(1).sold());
    }
    @Test void breakEvenIsTheLowestPriceWithoutALoss() {
        for (long paid : new long[]{1, 50_000, 9_700_000, 9_900_000, 97_000_000, 1_500_000_000L}) {
            long price = ProfitLedger.breakEven(paid);
            assertTrue(AuctionTaxCalculator.netProfit(price, paid, false) >= 0, "" + paid);
        }
        assertEquals(0, ProfitLedger.breakEven(0));
    }
    @Test void unreadableFilesAreKeptAsideAndUnwritableOnesDoNotThrow(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("a.json"); Files.writeString(file, "{broken");
        assertNull(JsonFile.read(file, FlipSettings.class)); assertTrue(Files.exists(dir.resolve("a.json.invalid")));
        Path blocked = dir.resolve("file"); Files.writeString(blocked, "x");
        JsonFile.saveSoon(blocked.resolve("under/a/file.json"), List.of(1)); assertDoesNotThrow(JsonFile::flush);
        assertDoesNotThrow(() -> new FlipSettingsManager(blocked.resolve("flips.json")).load());
    }
    @Test void sidebarAndMenuText() {
        assertEquals(12_345_678, SkyblockText.purse("§fPurse: §612,345\uD83D\uDC0D§6,678.4 §e(+5)")); assertEquals(5, SkyblockText.purse("Piggy: 5"));
        assertEquals(-1, SkyblockText.purse("Bits: 5")); assertTrue(SkyblockText.isSkyblock("§e§lSKYBLOCK CO-OP")); assertFalse(SkyblockText.isSkyblock("BED WARS"));
        assertEquals(SkyblockText.Auction.ACTIVE, SkyblockText.auction(List.of("§7Seller: Me", "§7Ends in: §e5h")));
        assertEquals(SkyblockText.Auction.SOLD, SkyblockText.auction(List.of("Seller: Me", "§7Status: §aSold!")));
        assertEquals(SkyblockText.Auction.EXPIRED, SkyblockText.auction(List.of("Seller: Me", "Status: §cExpired!")));
        assertEquals(SkyblockText.Auction.NONE, SkyblockText.auction(List.of("Click to create")));
        assertFalse(SkyblockText.Listings.UNKNOWN.listed().known());
    }
    @Test void commonDoesNotMeanUncommon() {
        assertTrue(FlipInbox.rarityMatches("COMMON", "common")); assertFalse(FlipInbox.rarityMatches("UNCOMMON", "common"));
        assertFalse(FlipInbox.rarityMatches("VERY_SPECIAL", "special")); assertTrue(FlipInbox.rarityMatches("VERY_SPECIAL", "very special"));
        assertTrue(FlipInbox.rarityMatches("LEGENDARY", "leg"));
    }
    @Test void expiredFlipsLeaveTheQueueWithoutANewFlip() {
        var inbox = new FlipInbox(open());
        Instant old = Instant.now().minusSeconds(175);
        assertTrue(inbox.accept(flip("a".repeat(32), "Old Sword", "EPIC", 1_000_000, 3_000_000, old), old).accepted());
        assertEquals(1, inbox.stats().queueSize());
        var later = new FlipInbox(open());
        Instant older = Instant.now().minusSeconds(200);
        assertTrue(later.accept(flip("a".repeat(32), "Old Sword", "EPIC", 1_000_000, 3_000_000, older), older).accepted());
        assertTrue(later.top().isEmpty()); assertNull(later.best());
        assertNotNull(later.find("a".repeat(32)), "still in the history");
        assertNotNull(later.match("Old Sword", 1_000_000)); assertNull(later.match("Old Sword", 999));
    }
    @Test void itemListsKeepFiftyAndPauseCountsAsAReason() {
        var many = java.util.stream.IntStream.range(0, 80).mapToObj(i -> "item " + i).toList();
        assertEquals(FlipSettings.MAXIMUM_LIST, FlipSettings.defaults().withExcludeKeywords(many).excludeKeywords().size());
        var inbox = new FlipInbox(open().withIncludeKeywords(List.of("ASPECT_OF_THE_END")));
        assertNull(inbox.rejection(flip("a".repeat(32), "Aspect of the End", "RARE", 1_000, 100_000, Instant.now())));
        inbox.setPaused(true);
        assertEquals("feed paused", inbox.rejection(flip("a".repeat(32), "Aspect of the End", "RARE", 1_000, 100_000, Instant.now())));
    }
}
