package dev.skyscope.ui;

import dev.skyscope.flips.Coins;
import dev.skyscope.flips.FlipOpportunity;
import dev.skyscope.flips.ProfitLedger;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** The in-game overlay: a small status card and the best flips right now. */
final class Hud {
    static final int STATS_WIDTH = 128, FLIPS_WIDTH = 176, ROW = 13, CARD = 25;
    private record Line(String label, String value, int color) {}
    record Box(int x, int y, int width, int height) {
        boolean contains(double px, double py) { return px >= x && px < x + width && py >= y && py < y + height; }
    }
    private List<FlipOpportunity> flips = List.of();
    private FlipOpportunity upcoming;
    private long sortedAt, revision = -1;

    private Hud() {}
    static void register(App app) {
        Hud hud = new Hud();
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("skyscope", "hud"), (g, delta) -> hud.extract(g, app));
    }

    private void extract(GuiGraphicsExtractor g, App app) {
        Minecraft client = Minecraft.getInstance();
        var screen = Mc.screen(client);
        if (client.player == null || screen instanceof SkyScopeScreen || screen instanceof HudEditorScreen) return;
        UiSettings options = app.ui.get();
        boolean place = !options.hudSkyblockOnly || app.skyblock();
        if (place && options.hudStats) stats(g, client.font, app, box(options, true, STATS_WIDTH, statsHeight(options), g.guiWidth(), g.guiHeight()));
        if (place && options.hudFlips) {
            refresh(app, options);
            List<FlipOpportunity> shown = flips.subList(0, Math.min(flips.size(), room(options, g.guiWidth(), g.guiHeight())));
            if (!shown.isEmpty()) flips(g, client.font, app, box(options, false, FLIPS_WIDTH, flipsHeight(shown.size()), g.guiWidth(), g.guiHeight()), shown, upcoming);
        }
        String notice = app.notice();
        if (!notice.isEmpty()) notice(g, client.font, notice, app.noticeGood(), g.guiWidth() / 2, screen == null ? g.guiHeight() - 84 : 8, g.guiWidth() - 20);
    }
    /** Sorting happens at most four times a second, never once per frame. */
    private void refresh(App app, UiSettings options) {
        long now = System.currentTimeMillis();
        if (app.inbox.revision() == revision && now - sortedAt < 250) return;
        revision = app.inbox.revision(); sortedAt = now;
        List<FlipOpportunity> queue = app.inbox.top();
        Instant at = Instant.ofEpochMilli(now);
        upcoming = app.next.peek(queue);
        flips = queue.stream().filter(flip -> flip.ageMillis(at) < options.hudFlipSeconds * 1_000L && app.alerts(flip)).limit(options.hudFlipCount).toList();
    }

    // ---- shared with the editor ------------------------------------------------------------------------------------
    static int statsHeight(UiSettings options) { return 8 + ROW * (1 + (options.hudTimer ? 1 : 0) + (options.hudProfit ? 1 : 0) + (options.hudPurse ? 1 : 0) + (options.hudListings ? 1 : 0)); }
    static int flipsHeight(int count) { return count * (CARD + 3) - 3; }
    /** Where a panel is, in real screen pixels, with its size already scaled. */
    static Box box(UiSettings options, boolean stats, int width, int height, int screenWidth, int screenHeight) {
        int w = width * options.hudScalePercent / 100, h = height * options.hudScalePercent / 100;
        if (!stats && options.flipsX < 0) {
            Box above = box(options, true, STATS_WIDTH, statsHeight(options), screenWidth, screenHeight);
            int top = options.hudStats ? above.y() + above.height() + 4 : above.y();
            // Moved far down or right: keep the cards on the screen.
            return new Box(Math.clamp(above.x(), 4, Math.max(4, screenWidth - w - 4)), Math.clamp(top, 4, Math.max(4, screenHeight - h - 4)), w, h);
        }
        double x = stats ? options.statsX : options.flipsX, y = stats ? options.statsY : options.flipsY;
        return new Box(4 + (int) Math.round(x * Math.max(0, screenWidth - w - 8)), 4 + (int) Math.round(y * Math.max(0, screenHeight - h - 8)), w, h);
    }
    /** How many cards fit above the chat while they sit in their automatic place. */
    static int room(UiSettings options, int screenWidth, int screenHeight) {
        if (options.flipsX >= 0) return options.hudFlipCount;
        int top = box(options, false, FLIPS_WIDTH, 0, screenWidth, screenHeight).y(), free = screenHeight - 134 - top;
        return Math.clamp(free / Math.max(1, (CARD + 3) * options.hudScalePercent / 100), 2, 8);
    }
    private static void at(GuiGraphicsExtractor g, App app, Box box) {
        g.pose().pushMatrix();
        g.pose().translate(box.x(), box.y());
        g.pose().scale(app.ui.get().hudScalePercent / 100f);
    }

    static void stats(GuiGraphicsExtractor g, Font font, App app, Box box) {
        UiSettings options = app.ui.get();
        List<Line> lines = new ArrayList<>();
        if (options.hudTimer) {
            long left = app.untilNextFlips();
            boolean live = app.feedLabel().equals("Live");
            lines.add(new Line("Next flips", left < 0 || !live ? "—" : (left + 999) / 1_000 + "s", live && left >= 0 && left < 10_000 ? SkyScopeUi.AMBER : SkyScopeUi.TEXT));
        }
        if (options.hudProfit) {
            ProfitLedger.Summary s = app.ledger.session();
            lines.add(new Line("Profit", Coins.signed(s.profit()), s.sold() == 0 ? SkyScopeUi.TEXT : SkyScopeUi.profit(s.profit())));
        }
        if (options.hudPurse) lines.add(new Line("Purse", app.purse() < 0 ? "—" : Coins.compact(app.purse()), SkyScopeUi.TEXT));
        if (options.hudListings) {
            var listings = app.listings();
            lines.add(new Line("Listings", !listings.known() ? "open /ah once" : listings.active() + (listings.sold() > 0 ? " §a(" + listings.sold() + " sold)" : ""),
                    listings.known() ? SkyScopeUi.TEXT : SkyScopeUi.DIM));
        }
        at(g, app, box);
        SkyScopeUi.box(g, 0, 0, STATS_WIDTH, statsHeight(options), 5, SkyScopeUi.alpha(0xFF0E121B, options.hudOpacityPercent));
        g.text(font, "SkyScope", 7, 6, SkyScopeUi.SKY, true);
        String state = app.feedLabel();
        g.text(font, state, STATS_WIDTH - 7 - font.width(state), 6, app.feedColor(), true);
        int y = 6 + ROW;
        for (Line line : lines) {
            g.text(font, line.label(), 7, y, SkyScopeUi.MUTED, true);
            g.text(font, line.value(), STATS_WIDTH - 7 - font.width(line.value()), y, line.color(), true);
            y += ROW;
        }
        g.pose().popMatrix();
    }

    static void flips(GuiGraphicsExtractor g, Font font, App app, Box box, List<FlipOpportunity> flips, FlipOpportunity upcoming) {
        UiSettings options = app.ui.get();
        long now = System.currentTimeMillis();
        at(g, app, box);
        int y = 0;
        for (FlipOpportunity flip : flips) {
            boolean opened = app.next.opened(flip.auctionId());
            int color = SkyScopeUi.tier(options.tier(flip));
            SkyScopeUi.box(g, 0, y, FLIPS_WIDTH, CARD, 4, SkyScopeUi.alpha(0xFF0E121B, options.hudOpacityPercent));
            g.fill(0, y + 4, 2, y + CARD - 4, color);
            String profit = flip.hasPricing() ? Coins.signed(flip.netProfit()) : "?";
            g.text(font, profit, FLIPS_WIDTH - 6 - font.width(profit), y + 4, opened ? SkyScopeUi.DIM : color, true);
            int left = 7;
            String key = upcoming != null && upcoming.auctionId().equals(flip.auctionId()) ? app.nextKey.get() : "";
            if (!key.isEmpty() && key.length() <= 3) {
                SkyScopeUi.box(g, left, y + 3, font.width(key) + 6, 10, 2, SkyScopeUi.SKY_DARK);
                g.text(font, key, left + 3, y + 4, SkyScopeUi.TEXT, false);
                left += font.width(key) + 10;
            }
            g.text(font, SkyScopeUi.fit(font, flip.itemName(), FLIPS_WIDTH - left - font.width(profit) - 12), left, y + 4, opened ? SkyScopeUi.DIM : SkyScopeUi.TEXT, true);
            g.text(font, Coins.compact(flip.purchasePrice()) + " → " + Coins.compact(flip.effectiveWorth()), 7, y + 14, SkyScopeUi.MUTED, true);
            long wait = "WAITING".equals(flip.auctionState()) ? flip.purchasableAt() - now : 0;
            String age = opened ? "opened" : wait > 0 ? "buy in " + (wait + 999) / 1_000 + "s" : Coins.duration(flip.ageMillis(Instant.ofEpochMilli(now))) + " ago";
            g.text(font, age, FLIPS_WIDTH - 6 - font.width(age), y + 14, wait > 0 && !opened ? SkyScopeUi.AMBER : SkyScopeUi.DIM, true);
            y += CARD + 3;
        }
        g.pose().popMatrix();
    }
    static void notice(GuiGraphicsExtractor g, Font font, String text, boolean good, int middle, int y, int maximum) {
        String shown = SkyScopeUi.fit(font, text, maximum - 24);
        int w = font.width(shown) + 24;
        SkyScopeUi.bordered(g, middle - w / 2, y, w, 18, 5, SkyScopeUi.SIDE, good ? 0xFF2C7A57 : 0xFF8E4452);
        SkyScopeUi.dot(g, middle - w / 2 + 7, y + 6, good ? SkyScopeUi.MINT : SkyScopeUi.ROSE);
        g.text(font, shown, middle - w / 2 + 17, y + 5, SkyScopeUi.TEXT, false);
    }
}
