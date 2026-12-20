package dev.skyscope.ui;

import static org.junit.jupiter.api.Assertions.*;
import dev.skyscope.flips.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UiLogicTest {
    @Test void onlyRealAuctionIdsAreAccepted() {
        assertTrue(AuctionOpenAction.valid("982c85391b30484dadfbc1005b1ea0a6")); assertTrue(AuctionOpenAction.valid("982c8539-1b30-484d-adfb-c1005b1ea0a6"));
        for (String bad : new String[]{"982c8539----484d----c1005b1ea0a6", "982c85391b30484dadfbc1005b1ea0a6-extra", "not-an-auction", "", null}) assertFalse(AuctionOpenAction.valid(bad));
    }
    @Test void displaySettingsSurviveOldAndBrokenFiles(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("display.json");
        Files.writeString(file, "{\"hudScalePercent\":9999,\"statsX\":-4,\"soundGood\":\"NO_SUCH\",\"alertFrom\":null,\"tierGood\":10,\"tierGreat\":5}");
        UiSettings s = new UiSettingsManager(file).get();
        assertEquals(200, s.hudScalePercent); assertEquals(0, s.statsX); assertEquals(UiSettings.Sound.PLING, s.soundGood);
        assertEquals(FlipTier.NORMAL, s.alertFrom); assertTrue(s.tierGreat >= s.tierGood); assertTrue(s.sounds, "a missing setting keeps its default");
        assertFalse(s.chatCountdown);
        var manager = new UiSettingsManager(dir.resolve("new.json")); manager.get().hudFlipCount = 7; manager.changed(); JsonFile.flush();
        assertEquals(7, new UiSettingsManager(dir.resolve("new.json")).get().hudFlipCount);
    }
    @Test void hudPanelsStayOnScreenAtEverySize() {
        UiSettings s = new UiSettings();
        for (double place : new double[]{0, 0.5, 1}) for (int scale : new int[]{50, 100, 200}) for (int[] size : new int[][]{{320, 240}, {640, 360}, {1920, 1080}}) {
            s.statsX = s.statsY = place; s.hudScalePercent = scale;
            Hud.Box box = Hud.box(s, true, Hud.STATS_WIDTH, Hud.statsHeight(s), size[0], size[1]);
            assertTrue(box.x() >= 0 && box.y() >= 0 && box.x() + box.width() <= size[0] && box.y() + box.height() <= size[1], box + " in " + size[0]);
            assertEquals(place, HudEditorScreen.part(box.x(), size[0] - box.width()), 0.02);
        }
    }
    @Test void slidersScrollingAndUndercut() {
        assertEquals(50, Widgets.Slider.valueAt(0.5, 0, 100, 5)); assertEquals(0, Widgets.Slider.valueAt(-3, 0, 100, 5)); assertEquals(180, Widgets.Slider.valueAt(9, 10, 180, 5));
        assertEquals(0, SkyScopeUi.scroll(-20, 500, 100)); assertEquals(400, SkyScopeUi.scroll(900, 500, 100)); assertEquals(0, SkyScopeUi.scroll(50, 60, 100));
        assertEquals(990_000, AuctionHelper.undercut(1_000_000, 1)); assertEquals(0, AuctionHelper.undercut(0, 5));
    }
    @Test void decimalsInFilters() {
        assertEquals(4.5, FiltersPage.decimal("4,5")); assertEquals(12, FiltersPage.decimal("12%")); assertEquals(0, FiltersPage.decimal(" "));
        for (String bad : new String[]{"x", "-1", "1e5", "1.2.3"}) assertThrows(NumberFormatException.class, () -> FiltersPage.decimal(bad));
    }
    @Test void theNextKeySkipsWhatWasAlreadyOpened() {
        FlipOpportunity a = flip("a"), b = flip("b"); var next = new NextFlip();
        assertEquals(a, next.peek(List.of(a, b))); assertFalse(next.opened(a.auctionId()));
        next.markOpened(a); next.markOpened(null);
        assertEquals(b, next.peek(List.of(a, b))); assertEquals(b, next.pick(List.of(a, b)));
        assertNull(next.peek(List.of()));
    }
    private static FlipOpportunity flip(String id) {
        return new FlipOpportunity(id.repeat(32), "Item " + id, "", 1, 2, 2, 1, 1, "", "", Instant.now(), 1, 1, 1, 1, 1, 1);
    }
}
