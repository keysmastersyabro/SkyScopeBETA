package dev.skyscope.ui;

import dev.skyscope.flips.Coins;
import dev.skyscope.flips.FlipTier;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;

/** The settings pages. Every change is used and saved at once. */
final class SettingsPages {
    private SettingsPages() {}
    private static FlipTier next(FlipTier tier) { return FlipTier.values()[(tier.ordinal() + 1) % FlipTier.values().length]; }

    static final class Alerts extends FormPage {
        private final String[] amounts = new String[3];
        Alerts(SkyScopeScreen screen, App app, Font font) {
            super(screen, app, font);
            UiSettings s = app.ui.get();
            amounts[0] = Coins.compact(s.tierGood); amounts[1] = Coins.compact(s.tierGreat); amounts[2] = Coins.compact(s.tierInsane);
        }
        @Override String title() { return "Alerts"; }
        @Override String subtitle() { return "What you see and hear when a flip arrives"; }
        @Override void rows() {
            UiSettings s = app.ui.get();
            var chat = app.chat;
            section("Which flips");
            choice("Alert me from", "Smaller flips still show in the list", () -> s.alertFrom == FlipTier.NORMAL ? "All flips" : s.alertFrom.label() + " flips", () -> { s.alertFrom = next(s.alertFrom); app.ui.changed(); });
            toggle("Skip flips I can't afford", "Compares the price with your purse", () -> s.quietUnaffordable, value -> { s.quietUnaffordable = value; app.ui.changed(); });
            section("Chat");
            toggle("Chat alerts", "A card per flip, with open, copy and hide buttons", () -> chat.settings().enabled(), chat::setEnabled);
            choice("Chat layout", "", () -> switch (chat.settings().mode()) { case MINI -> "One line"; case COMPACT -> "Card"; case DETAILED -> "Detailed"; }, () -> {
                chat.setMode(chat.settings().mode().next()); rebuild();
            });
            if (chat.settings().mode() == ChatFlipSettings.Mode.DETAILED) {
                toggle("Show number of sales", "", () -> chat.settings().showEvidence(), chat::setEvidence);
                toggle("Show time to sell", "", () -> chat.settings().showSellTime(), chat::setSellTime);
                toggle("Show fees", "", () -> chat.settings().showFees(), chat::setFees);
                toggle("Show rarity", "", () -> chat.settings().showRarity(), chat::setRarity);
                toggle("Show category", "", () -> chat.settings().showCategory(), chat::setCategory);
                toggle("Show the command", "", () -> chat.settings().showAuctionId(), chat::setAuctionId);
            }
            toggle("My buys and sales", "Shows what you paid, the profit and your session total", () -> s.chatTrades, value -> { s.chatTrades = value; app.ui.changed(); });
            slider("Most flips at once", "When many flips arrive together, the rest become one line", 0, 20, 1, () -> s.chatBurst, value -> { s.chatBurst = value; app.ui.changed(); }, value -> value == 0 ? "All" : "" + value);
            toggle("10-second warning", "A chat line shortly before new flips", () -> s.chatCountdown, value -> { s.chatCountdown = value; app.ui.changed(); });
            section("Sounds");
            toggle("Sounds", "", () -> s.sounds, value -> { s.sounds = value; app.ui.changed(); });
            slider("Volume", "", 0, 100, 5, () -> s.volumePercent, value -> { s.volumePercent = value; app.ui.changed(); }, value -> value + "%");
            sound("Normal flip", s.soundNormal, value -> s.soundNormal = value, () -> s.soundNormal);
            sound("Good flip", s.soundGood, value -> s.soundGood = value, () -> s.soundGood);
            sound("Great flip", s.soundGreat, value -> s.soundGreat = value, () -> s.soundGreat);
            sound("Insane flip", s.soundInsane, value -> s.soundInsane = value, () -> s.soundInsane);
            sound("Item sold", s.soundSold, value -> s.soundSold = value, () -> s.soundSold);
            section("Flip sizes");
            amount(0, "Good from", "Profit after fees", value -> s.tierGood = value);
            amount(1, "Great from", "", value -> s.tierGreat = value);
            amount(2, "Insane from", "", value -> s.tierInsane = value);
        }
        private void sound(String label, UiSettings.Sound first, Consumer<UiSettings.Sound> change, java.util.function.Supplier<UiSettings.Sound> value) {
            choice(label, "", () -> FlipSounds.name(value.get()), () -> { change.accept(value.get().next()); app.ui.changed(); FlipSounds.play(value.get(), app.ui.get().volumePercent); });
        }
        private void amount(int index, String label, String hint, Consumer<Long> change) {
            Widgets.Field[] holder = new Widgets.Field[1];
            holder[0] = field(label, hint, "", amounts[index], 16, typed -> {
                amounts[index] = typed;
                long[] values = new long[3];
                boolean ok = true;
                try { for (int i = 0; i < 3; i++) values[i] = Coins.parse(amounts[i]); } catch (NumberFormatException bad) { ok = false; }
                // Saved only when the three sizes are in order, so a half-typed number never moves the others.
                ok = ok && values[0] > 0 && values[0] <= values[1] && values[1] <= values[2];
                if (holder[0] != null) holder[0].wrong = !ok;
                if (ok) { UiSettings s = app.ui.get(); s.tierGood = values[0]; s.tierGreat = values[1]; s.tierInsane = values[2]; app.ui.changed(); }
            });
        }
    }

    static final class HudOptions extends FormPage {
        HudOptions(SkyScopeScreen screen, App app, Font font) { super(screen, app, font); }
        @Override String title() { return "HUD"; }
        @Override String subtitle() { return "The two small panels you see while playing"; }
        @Override void rows() {
            UiSettings s = app.ui.get();
            section("Place");
            button("Position and size", "Drag the panels, scroll to resize", () -> "Move HUD", Widgets.Style.PRIMARY, () -> Mc.show(net.minecraft.client.Minecraft.getInstance(), new HudEditorScreen(screen, app)));
            slider("Background", "", 0, 100, 5, () -> s.hudOpacityPercent, value -> { s.hudOpacityPercent = value; app.ui.changed(); }, value -> value + "%");
            toggle("Only in SkyBlock", "Hides both panels everywhere else", () -> s.hudSkyblockOnly, value -> { s.hudSkyblockOnly = value; app.ui.changed(); });
            section("Status panel");
            toggle("Show status panel", "", () -> s.hudStats, value -> { s.hudStats = value; app.ui.changed(); });
            toggle("Time until next flips", "", () -> s.hudTimer, value -> { s.hudTimer = value; app.ui.changed(); });
            toggle("Session profit", "", () -> s.hudProfit, value -> { s.hudProfit = value; app.ui.changed(); });
            toggle("Purse", "", () -> s.hudPurse, value -> { s.hudPurse = value; app.ui.changed(); });
            toggle("Your listings", "Counted when you open Manage Auctions", () -> s.hudListings, value -> { s.hudListings = value; app.ui.changed(); });
            section("Flip cards");
            toggle("Show flip cards", "", () -> s.hudFlips, value -> { s.hudFlips = value; app.ui.changed(); });
            slider("Most cards", "", 1, 8, 1, () -> s.hudFlipCount, value -> { s.hudFlipCount = value; app.ui.changed(); }, value -> "" + value);
            slider("Show a flip for", "", 10, 180, 5, () -> s.hudFlipSeconds, value -> { s.hudFlipSeconds = value; app.ui.changed(); }, value -> value + "s");
        }
    }

    static final class Buying extends FormPage {
        Buying(SkyScopeScreen screen, App app, Font font) { super(screen, app, font); }
        @Override String title() { return "Buying"; }
        @Override String subtitle() { return "Help inside the auction menus"; }
        @Override void rows() {
            UiSettings s = app.ui.get();
            section("Information");
            toggle("Prices under items", "Lowest BIN, median and what you paid, on every item you point at", () -> s.itemPrices, value -> { s.itemPrices = value; app.ui.changed(); });
            toggle("Full numbers under items", "125,500,000 instead of 125.5M", () -> s.itemPricesExact, value -> { s.itemPricesExact = value; app.ui.changed(); });
            toggle("Flip info beside auctions", "Expected price, profit and sales", () -> s.auctionPanel, value -> { s.auctionPanel = value; app.ui.changed(); });
            toggle("Price helper when listing", "Good prices to copy for the item you sell", () -> s.relistHelper, value -> { s.relistHelper = value; app.ui.changed(); });
            slider("Sell faster by", "Second price of the helper, below the target", 0, 20, 1, () -> s.relistUndercutPercent, value -> { s.relistUndercutPercent = value; app.ui.changed(); }, value -> value + "%");
            section("Quick Buy");
            toggle("Click anywhere to buy", "In an auction, one click anywhere presses Buy or Confirm", () -> app.quick.settings().enabled(), value -> { if (!value) app.cancelAutoBuy.run(); app.quick.setEnabled(value); });
            section("Auto Buy");
            toggle("Buy flips by itself", "Opens, buys and confirms without you. Hypixel can ban you for this", SkyScopeUi.ROSE, () -> app.quick.settings().autoBuyEnabled(), value -> { if (!value) app.cancelAutoBuy.run(); app.quick.setAutoBuyEnabled(value); });
            section("Cheap item alerts");
            toggle("Instant median alerts", "Items under 100k with a weekly median above 3M. Auto Buy can buy these too", () -> app.feed.instantMedianAlertsEnabled(), value -> {
                try { app.feed.setInstantMedianAlertsEnabled(value); } catch (java.io.IOException error) { app.notice("This setting could not be saved", false); }
            });
        }
    }
}
