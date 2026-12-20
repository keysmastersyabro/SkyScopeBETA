package dev.skyscope.ui;

import dev.skyscope.flips.AuctionTaxCalculator;
import dev.skyscope.flips.Coins;
import dev.skyscope.flips.FlipOpportunity;
import dev.skyscope.flips.ProfitLedger;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;

/**
 * Two read-only panels beside Hypixel's own menus: what SkyScope expects from the open auction, and good prices when
 * listing an item. The buttons copy a number; the player still types or pastes it and clicks everything themselves.
 */
final class AuctionHelper {
    private static final int ITEM_SLOT = 13, CHEST_WIDTH = 176, WIDTH = 138;
    private record Row(String label, String value, int color) {}
    private AuctionHelper() {}

    static void register(App app) {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof ContainerScreen container)) return;
            String title = container.getTitle().getString().strip();
            int x = width / 2 + CHEST_WIDTH / 2 + 6, space = width - x - 4;
            if (space < 100) return;
            int panel = Math.min(WIDTH, space), top = Math.max(8, height / 2 - 96);
            if (title.equals("BIN Auction View") && app.ui.get().auctionPanel)
                ScreenEvents.afterExtract(screen).register((current, g, mouseX, mouseY, delta) -> auction(g, client.font, app, container, x, top, panel));
            else if ((title.equals("Create BIN Auction") || title.equals("Create Auction")) && app.ui.get().relistHelper)
                relist(client, app, container, x, top, panel);
        });
    }

    private static void auction(GuiGraphicsExtractor g, Font font, App app, ContainerScreen screen, int x, int y, int width) {
        var seen = AuctionPurchaseScreen.read(screen, QuickBuyOverlay.BUY_SLOT);
        if (seen.itemName().isEmpty()) return;
        FlipOpportunity flip = seen.auctionId().isEmpty() ? null : app.inbox.find(seen.auctionId());
        if (flip == null) {
            // Hypixel's menu does not always name the auction; the one just opened counts only if its price matches.
            FlipOpportunity opened = app.inbox.find(app.openedAuctionId());
            flip = opened != null && opened.purchasePrice() == seen.price() ? opened : app.inbox.match(seen.itemName(), seen.price());
        }
        List<Row> rows = new ArrayList<>();
        if (flip != null) {
            rows.add(new Row("Sells for", Coins.compact(flip.effectiveWorth()), SkyScopeUi.TEXT));
            rows.add(new Row("Profit", Coins.signed(flip.netProfit()), SkyScopeUi.profit(flip.netProfit())));
            rows.add(new Row("Return", Coins.percent(flip.roiPercent()), SkyScopeUi.TEXT));
            rows.add(new Row("Sales a day", String.format(java.util.Locale.ROOT, "%.1f", flip.salesPerDay()), SkyScopeUi.TEXT));
            rows.add(new Row("Confidence", flip.confidencePercent() + "%", flip.confidencePercent() >= 70 ? SkyScopeUi.MINT : SkyScopeUi.AMBER));
            if (flip.estimatedSellHours() > 0) rows.add(new Row("Sells in", "~" + ChatFlipNotifier.hours(flip.estimatedSellHours()), SkyScopeUi.TEXT));
        }
        if (seen.price() > 0) {
            rows.add(new Row("Break-even", Coins.compact(ProfitLedger.breakEven(seen.price())), SkyScopeUi.MUTED));
            if (app.purse() >= 0 && app.purse() < seen.price()) rows.add(new Row("You need", Coins.compact(seen.price() - app.purse()) + " more", SkyScopeUi.ROSE));
        }
        if (rows.isEmpty()) return;
        panel(g, font, x, y, width, 24 + rows.size() * 12, flip == null ? "Not a SkyScope flip" : "SkyScope flip", flip == null ? SkyScopeUi.DIM : SkyScopeUi.SKY);
        int line = y + 21;
        for (Row row : rows) {
            g.text(font, row.label(), x + 8, line, SkyScopeUi.MUTED, false);
            SkyScopeUi.right(g, font, row.value(), x + width - 8, line, row.color());
            line += 12;
        }
    }

    private static void relist(Minecraft client, App app, ContainerScreen screen, int x, int y, int width) {
        List<Widgets.Push> buttons = new ArrayList<>();
        for (int index = 0; index < 3; index++) {
            int which = index;
            var button = new Widgets.Push(x + 8, y + 60 + index * 20, width - 16, 17, () -> label(prices(app, screen), which, app), index == 0 ? Widgets.Style.PRIMARY : Widgets.Style.PLAIN, () -> {
                long price = prices(app, screen)[which];
                if (price > 0) app.copy(Long.toString(price), "Copied " + Coins.full(price) + ". Paste it as the price");
            });
            buttons.add(button);
            Screens.getWidgets(screen).add(button);
        }
        ScreenEvents.beforeExtract(screen).register((current, g, mouseX, mouseY, delta) -> {
            long[] prices = prices(app, screen);
            for (int i = 0; i < 3; i++) { buttons.get(i).visible = prices[0] > 0 || prices[2] > 0; buttons.get(i).active = prices[i] > 0; }
        });
        ScreenEvents.afterBackground(screen).register((current, g, mouseX, mouseY, delta) -> {
            long[] prices = prices(app, screen);
            if (prices[0] <= 0 && prices[2] <= 0) return;
            panel(g, client.font, x, y, width, 126, "Price helper", SkyScopeUi.SKY);
            ProfitLedger.Trade held = app.ledger.holding(itemName(screen));
            SkyScopeUi.text(g, client.font, held == null ? "Purchase not recorded" : "You paid " + Coins.compact(held.paid()), x + 8, y + 22, width - 16, SkyScopeUi.MUTED);
            if (held != null && prices[0] > 0) {
                long profit = AuctionTaxCalculator.netProfit(prices[0], held.paid(), false);
                SkyScopeUi.text(g, client.font, "Profit at target " + Coins.signed(profit), x + 8, y + 34, width - 16, SkyScopeUi.profit(profit));
            }
            SkyScopeUi.text(g, client.font, "Click to copy:", x + 8, y + 48, width - 16, SkyScopeUi.DIM);
        });
    }
    private static String itemName(ContainerScreen screen) {
        var items = screen.getMenu().getContainer();
        return items.getContainerSize() <= ITEM_SLOT || items.getItem(ITEM_SLOT).isEmpty() ? "" : items.getItem(ITEM_SLOT).getHoverName().getString();
    }
    private static String label(long[] prices, int which, App app) {
        String name = switch (which) { case 0 -> "Target"; case 1 -> "−" + app.ui.get().relistUndercutPercent + "%"; default -> "Break-even"; };
        return name + "  " + (prices[which] > 0 ? Coins.compact(prices[which]) : "—");
    }
    /** Expected price, the same minus the chosen undercut, and break-even; 0 = unknown. */
    private static long[] prices(App app, ContainerScreen screen) {
        String name = itemName(screen);
        if (name.isEmpty()) return new long[3];
        ProfitLedger.Trade held = app.ledger.holding(name);
        long target = held == null ? 0 : held.target();
        if (target <= 0) {
            FlipOpportunity similar = app.inbox.newestNamed(name);
            target = similar == null ? 0 : similar.effectiveWorth();
        }
        return new long[]{target, undercut(target, app.ui.get().relistUndercutPercent), held == null ? 0 : ProfitLedger.breakEven(held.paid())};
    }
    static long undercut(long price, int percent) { return price <= 0 ? 0 : price - price / 100 * percent; }

    private static void panel(GuiGraphicsExtractor g, Font font, int x, int y, int width, int height, String title, int color) {
        SkyScopeUi.bordered(g, x, y, width, height, 5, 0xFF0E121B, SkyScopeUi.LINE);
        SkyScopeUi.text(g, font, title, x + 8, y + 7, width - 16, color);
    }
}
