package dev.skyscope.hosted;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.skyscope.flips.FlipSettings;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class HostedFlipClientFilterTest {
    private static FlipSettings personal() {
        return new FlipSettings(FlipSettings.CURRENT_VERSION, 1_000_000, 4.5,
                99_000_000, 2_000_000, 60, .035, 120, 900, 30,
                52, 68, 4, .1, 120, true, true,
                List.of("necron"), List.of("pet"), false, 12, List.of("weapon"), List.of("legendary"));
    }

    /** What /v1/account/config returns: only the server's delivery fields, none of the mod-only ones. */
    private static JsonObject accountProfile() {
        JsonObject p = new JsonObject();
        p.addProperty("minimumNetProfit", 2_000_000);
        p.addProperty("minimumRoiPercent", 7);
        p.addProperty("maximumPurchasePrice", 0);
        p.addProperty("minimumEstimatedWorth", 0);
        p.addProperty("maximumAgeSeconds", 90);
        p.addProperty("perItemCooldownSeconds", 15);
        p.addProperty("minimumConfidencePercent", 70);
        p.addProperty("maximumRiskPercent", 40);
        p.addProperty("minimumSalesPerDay", 1);
        p.addProperty("maximumEstimatedSellHours", 24);
        p.addProperty("minimumSoldSamples", 6);
        p.addProperty("maximumVolatilityPercent", 50);
        JsonArray exclude = new JsonArray(); exclude.add("hyperion");
        p.add("excludeKeywords", exclude);
        p.add("includeKeywords", new JsonArray());
        p.add("categories", new JsonArray());
        p.add("rarities", new JsonArray());
        p.addProperty("allowActiveMarketBootstrap", true);
        return p;
    }

    @Test void accountProfileSetsConfidenceAndRiskFromTheWebsite() {
        FlipSettings merged = AccountSyncClient.fromAccountProfile(accountProfile(), personal());
        assertEquals(70, merged.minimumConfidencePercent());
        assertEquals(40, merged.maximumRiskPercent());
        assertEquals(2_000_000, merged.minimumNetProfit());
        assertEquals(7, merged.minimumRoiPercent());
        assertEquals(6, merged.minimumSoldSamples());
        assertEquals(List.of("hyperion"), merged.excludeKeywords());
        assertTrue(merged.categories().isEmpty());
    }

    @Test void accountProfileKeepsModOnlySettings() {
        FlipSettings merged = AccountSyncClient.fromAccountProfile(accountProfile(), personal());
        assertEquals(.035, merged.saleFeeRate());
        assertEquals(120, merged.queueSize());
        assertEquals(900, merged.duplicateWindowSeconds());
        assertTrue(merged.exactMatchingOnly());
        assertTrue(merged.blockHighCompetition());
    }

    @Test void missingProfileFieldsKeepLocalValues() {
        JsonObject partial = new JsonObject();
        partial.addProperty("minimumNetProfit", 500_000);
        FlipSettings merged = AccountSyncClient.fromAccountProfile(partial, personal());
        assertEquals(500_000, merged.minimumNetProfit());
        assertEquals(52, merged.minimumConfidencePercent());
        assertEquals(68, merged.maximumRiskPercent());
        assertEquals(List.of("necron"), merged.includeKeywords());
        assertEquals(List.of("legendary"), merged.rarities());
    }

    @Test void unchangedProfileRoundTripsWithoutChangingAnything() {
        FlipSettings local = personal().validated();
        JsonObject same = com.google.gson.JsonParser.parseString(new com.google.gson.Gson().toJson(local)).getAsJsonObject();
        assertEquals(local, AccountSyncClient.fromAccountProfile(same, local));
        assertEquals(local, AccountSyncClient.fromAccountProfile(null, local));
    }

    @Test void sameRevisionRestartPreservesUnsyncedBlacklistAdditionsAndRemovals() {
        FlipSettings remote = FlipSettings.defaults().withExcludedKeyword("old_item");
        FlipSettings local = FlipSettings.defaults().withExcludedKeyword("minos_relic");
        assertEquals(local.excludeKeywords(), AccountSyncClient.restoreLocalBlacklist(remote, local).excludeKeywords());
        assertTrue(AccountSyncClient.restoreLocalBlacklist(remote, FlipSettings.defaults()).excludeKeywords().isEmpty());
    }
}
