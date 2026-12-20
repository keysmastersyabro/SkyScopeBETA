package dev.skyscope;

import com.mojang.blaze3d.platform.InputConstants;
import dev.skyscope.flips.*;
import dev.skyscope.hosted.*;
import dev.skyscope.ui.*;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

/** Account-linked SkyScope client with local display and purchase controls. */
public final class SkyScopeClient implements ClientModInitializer {
    public static final Path CONFIG = Path.of("config", "skyscope-public");
    private App app;
    private FlipInbox inbox;
    private FlipRankingSettingsManager ranking;
    private QuickBuySettingsManager quick;
    private ChatFlipSettingsManager chat;
    private UiSettingsManager ui;
    private HostedFlipClient feed;
    private AccountSyncClient account;
    private PriceClient prices;
    private JavaAutoBuyCoordinator autoBuy;
    private volatile long announcedFor;
    private String connectedToken = "";

    @Override public void onInitializeClient() {
        String version = FabricLoader.getInstance().getModContainer("skyscope")
            .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
        var filters = new FlipSettingsManager(CONFIG.resolve("flips.json"));
        ranking = new FlipRankingSettingsManager(CONFIG.resolve("ranking.json"));
        inbox = new FlipInbox(filters.load(), ranking.settings());
        quick = new QuickBuySettingsManager(CONFIG.resolve("quick-buy.json"));
        chat = new ChatFlipSettingsManager(CONFIG.resolve("chat-alerts.json"));
        ui = new UiSettingsManager(CONFIG.resolve("display.json"));
        var ledger = new ProfitLedger(CONFIG.resolve("profit.json"), System.currentTimeMillis());
        var backend = new BackendSettingsManager(CONFIG.resolve("backend.json"));
        account = new AccountSyncClient(backend, CONFIG.resolve("account-device.json"), inbox::settings, value -> app.applyFilters(value), version);
        feed = new HostedFlipClient(backend, account::deviceToken, inbox::settings, this::accept,
            row -> Minecraft.getInstance().execute(() -> app.announceSellerRow(row)), value -> app.applyFilters(value));
        var playerApi = new PlayerApiPreApi(new HypixelApiKeyStore(CONFIG), new PlayerApiReporter(account::deviceToken, version));
        prices = new PriceClient(account::deviceToken, () -> app != null && app.wantsPrices(), version);
        app = new App(inbox, feed, account, filters, quick, chat, playerApi, ui, ledger);
        app.prices = prices;
        QuickBuyOverlay.register(quick);

        autoBuy = new JavaAutoBuyCoordinator(inbox::best, inbox::dismiss, quick, account::deviceToken);
        autoBuy.register();
        app.cancelAutoBuy = autoBuy::cancel;
        InstantMedianControls.install(feed, CONFIG.resolve("instant-median.txt"), () -> !inbox.paused(), () -> chat.settings().enabled(), autoBuy);
        feed.setSnapshotTimingConsumer(this::announce);
        AuctionSellerScanner.register(playerApi);
        SkyScopeDisplay.register(app);
        ChatLines.registerPrices(app, prices::book);
        account.start();
        prices.start();
        feed.start();

        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("skyscope", "main"));
        var dashboard = key("dashboard", InputConstants.KEY_RSHIFT, category);
        var next = key("next_flip", InputConstants.KEY_N, category);
        var flips = key("flip_alert", InputConstants.KEY_B, category);
        var newest = key("open_newest", InputConstants.KEY_J, category);
        var copy = key("copy_newest", InputConstants.UNKNOWN.getValue(), category);
        var hide = key("hide_newest", InputConstants.UNKNOWN.getValue(), category);
        var pause = key("pause", InputConstants.UNKNOWN.getValue(), category);
        app.nextKey = () -> next.isUnbound() ? "" : next.getTranslatedKeyMessage().getString();
        app.newestKey = () -> newest.isUnbound() ? "" : newest.getTranslatedKeyMessage().getString();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            String token = account.deviceToken();
            if (!token.equals(connectedToken)) {
                autoBuy.cancel();
                // Close the old account session and queue before reconnecting after linking/revocation.
                if (!connectedToken.isBlank()) quick.setAutoBuyEnabled(false);
                connectedToken = token;
                inbox.clear();
                backend.setEnabled(!token.isBlank());
                if (token.isBlank()) feed.stop(); else feed.forceReconnect();
            }
            app.tick(client);
            while (dashboard.consumeClick()) app.show(null);
            while (flips.consumeClick()) app.show(SkyScopeScreen.Tab.FLIPS);
            while (next.consumeClick()) app.openNext();
            while (newest.consumeClick()) app.openNewest();
            while (copy.consumeClick()) app.copy(inbox.newest());
            while (hide.consumeClick()) app.hide(inbox.newest());
            while (pause.consumeClick()) app.setPaused(!inbox.paused());
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> { if (!overlay) app.onGameMessage(message.getString()); });
        ClientSendMessageEvents.COMMAND.register(app::onCommandSent);
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
            dispatcher.getRoot().addChild(ClientCommands.<FabricClientCommandSource>tree(this::command)));
        Runtime.getRuntime().addShutdownHook(new Thread(() -> { JsonFile.flush(); feed.close(); account.close(); prices.close(); playerApi.close(); }, "skyscope-client-shutdown"));
    }
    private static KeyMapping key(String name, int code, KeyMapping.Category category) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skyscope." + name, code, category));
    }

    private FlipInbox.Result accept(FlipOpportunity flip) {
        var result = inbox.accept(flip);
        if (result.accepted()) {
            autoBuy.prioritize(result.opportunity());
            Minecraft.getInstance().execute(() -> {
                try { app.announce(result.opportunity()); }
                finally { feed.markActionable(flip.auctionId()); }
            });
        }
        return result;
    }
    private void announce(HostedFlipClient.SnapshotTiming timing) {
        if (!ui.get().chatCountdown || !NextFlip.shouldAnnounce(timing, announcedFor)) return;
        announcedFor = timing.predictedPublicationAt();
        Minecraft.getInstance().execute(() -> { if (chat.settings().enabled() && !inbox.paused()) Mc.chat(NextFlip.announcement()); });
    }
    private int command(FabricClientCommandSource source, String action, String argument) {
        try {
            if (action.startsWith("chat.")) return chatCommand(source, action.substring(5));
            if (action.startsWith("quickbuy.") || action.startsWith("autobuy.")) {
                boolean auto = action.startsWith("autobuy."); String mode = action.substring(action.indexOf('.')+1);
                if (!mode.equals("status")) {
                    if (mode.equals("off")) autoBuy.cancel();
                    if (auto) quick.setAutoBuyEnabled(mode.equals("on")); else quick.setEnabled(mode.equals("on"));
                }
                say(source, (auto ? "Auto Buy: " : "Quick Buy: ") + ((auto ? quick.settings().autoBuyEnabled() : quick.settings().enabled()) ? "ON" : "OFF")); return 1;
            }
            if (action.startsWith("sort.")) {
                inbox.setSort(switch(action.substring(5)) {
                    case "profit" -> FlipInbox.Sort.NET_PROFIT; case "roi" -> FlipInbox.Sort.ROI;
                    case "fastest" -> FlipInbox.Sort.FASTEST_SALE; case "safe" -> FlipInbox.Sort.LOWEST_RISK;
                    case "newest" -> FlipInbox.Sort.NEWEST; default -> FlipInbox.Sort.QUALITY;
                }); say(source,"Flips are sorted by " + action.substring(5) + "."); return 1;
            }
            if (action.startsWith("ranking.")) {
                var value = switch(action.substring(8)) {
                    case "profit" -> FlipRankingSettings.profit(); case "liquid" -> FlipRankingSettings.liquid();
                    case "safe" -> FlipRankingSettings.safe(); default -> FlipRankingSettings.balanced();
                };
                inbox.updateRankingSettings(ranking.set(value)); inbox.setSort(FlipInbox.Sort.QUALITY);
                say(source,"Ranking updated."); return 1;
            }
            if (action.startsWith("preset.")) {
                app.applyPreset(FlipPreset.valueOf(action.substring(7).toUpperCase(java.util.Locale.ROOT)).settings());
                say(source,"Filter preset applied. Your item lists stayed the same."); return 1;
            }
            if (action.startsWith("blacklist.") || action.startsWith("whitelist."))
                return listCommand(source, action.startsWith("blacklist."), action.substring(10), argument);
            switch (action) {
                case "dashboard" -> app.show(null);
                case "flip" -> app.show(SkyScopeScreen.Tab.FLIPS);
                case "filters" -> app.show(SkyScopeScreen.Tab.FILTERS);
                case "alerts" -> app.show(SkyScopeScreen.Tab.ALERTS);
                case "profit.list" -> app.show(SkyScopeScreen.Tab.PROFIT);
                case "next" -> { if (!app.openNext()) say(source, "No flip could be opened."); }
                case "last" -> { if (!app.openNewest()) say(source, "No flip could be opened."); }
                case "copy" -> say(source, app.copy(inbox.newest()) ? "Copied /viewauction for " + inbox.newest().itemName() + "." : "There is no flip to copy yet.");
                case "hide" -> {
                    FlipOpportunity flip = inbox.find(argument);
                    if (flip == null) say(source, "That flip is too old to look up. Use /skyscope blacklist add <item>.");
                    else if (app.hide(flip)) say(source, "Hidden: " + flip.itemName() + ". Undo it on the Items page.");
                    else say(source, "Your blocked list is full.");
                }
                case "profit" -> say(source, app.sessionText());
                case "profit.reset" -> { app.ledger.resetSession(System.currentTimeMillis()); say(source, "Session profit starts from 0."); }
                case "hud.edit" -> SkyScopeDisplay.editHud(app);
                case "hud.on", "hud.off" -> { boolean on = action.endsWith(".on"); ui.get().hudStats = on; ui.get().hudFlips = on; ui.changed(); say(source, "HUD: " + (on ? "ON" : "OFF")); }
                case "sounds.on", "sounds.off", "sounds.status" -> {
                    if (!action.endsWith(".status")) { ui.get().sounds = action.endsWith(".on"); ui.changed(); }
                    say(source, "Sounds: " + (ui.get().sounds ? "ON" : "OFF"));
                }
                case "sounds.test" -> { SkyScopeDisplay.testSound(app); say(source, "Played the sound of a great flip."); }
                case "prices.on", "prices.off" -> { ui.get().itemPrices = action.endsWith(".on"); ui.changed(); say(source, "Prices under items: " + (ui.get().itemPrices ? "ON" : "OFF")); }
                case "countdown.on", "countdown.off" -> { ui.get().chatCountdown = action.endsWith(".on"); ui.changed(); say(source, "10-second warning: " + (ui.get().chatCountdown ? "ON" : "OFF")); }
                case "apikey" -> SkyScopeDisplay.openApiKey(app);
                case "help" -> ClientCommands.SPECS.forEach(s -> source.sendFeedback(ChatLines.command(s)));
                case "status" -> say(source,"Account: "+account.status().state()+" • profile: "+account.status().profile()+" • feed: "+feed.status().state()+" • queued: "+inbox.stats().queueSize());
                case "link" -> {
                    if (!argument.matches("[0-9]{6}")) { say(source,"Use the six-digit link code from your SkyScope account."); return 0; }
                    account.link(argument, message -> source.getClient().execute(() -> say(source,message)));
                    say(source,"Linking your account…");
                }
                case "sync" -> { account.refresh(); say(source,"Profile refresh requested. Current status: "+account.status().state()); }
                case "reconnect" -> {
                    if (account.deviceToken().isBlank()) { say(source,"Link your account first with /skyscope link <code>."); return 0; }
                    feed.forceReconnect(); say(source,"Feed reconnect requested.");
                }
                case "pause" -> { app.setPaused(true); say(source,"Alerts paused."); }
                case "resume" -> { app.setPaused(false); say(source,"Alerts resumed."); }
                case "clear" -> { autoBuy.cancel(); inbox.clear(); say(source,"Queue cleared."); }
                case "queue" -> {
                    var queue = inbox.top();
                    say(source,queue.size()+" queued flips.");
                    queue.stream().limit(10).forEach(f -> source.sendFeedback(ChatLines.flip(f, ui.get().tier(f))));
                }
                case "session" -> { var s=inbox.sessionSummary(); say(source,s.accepted()+" flips shown, worth about "+Coins.signed(s.totalExpectedProfit())+" together (an estimate). "+app.sessionText()); }
                case "why" -> {
                    var reasons=feed.whyRejections();
                    if(reasons.isEmpty()) say(source,"No server rejection details in this session.");
                    reasons.stream().limit(10).forEach(r -> say(source,r.itemName()+" • "+r.reason()+" • "+r.auctionId()));
                }
                case "dismiss" -> say(source,inbox.dismiss(argument)?"Removed from queue.":"No matching queued UUID.");
                case "reset" -> { app.applyPreset(FlipSettings.defaults()); say(source,"Filters reset to defaults. Your item lists stayed the same."); }
                default -> { return 0; }
            }
            return 1;
        } catch (Exception error) {
            LoggerFactory.getLogger("skyscope").warn("Command {} failed", action, error);
            source.sendError(Component.literal("SkyScope could not complete this action. Check your connection and local settings.")); return 0;
        }
    }
    private int listCommand(FabricClientCommandSource source, boolean blocked, String action, String item) {
        List<String> list = blocked ? inbox.settings().excludeKeywords() : inbox.settings().includeKeywords();
        String name = blocked ? "Blocked items" : "Only these items";
        switch (action) {
            case "list" -> say(source, list.isEmpty() ? name + ": none." : name + ": " + String.join(", ", list));
            case "add" -> say(source, app.addToList(blocked, item) + ".");
            case "remove" -> {
                var left = new java.util.ArrayList<>(list);
                if (!left.removeIf(value -> value.equalsIgnoreCase(item.strip()))) { say(source, "\"" + item + "\" is not in this list."); return 0; }
                app.setList(blocked, left); say(source, "Removed " + item + ".");
            }
            case "clear" -> { app.setList(blocked, List.of()); say(source, name + ": list cleared."); }
            default -> { return 0; }
        }
        return 1;
    }
    private int chatCommand(FabricClientCommandSource source,String action) {
        switch(action) {
            case "on" -> chat.setEnabled(true); case "off" -> chat.setEnabled(false);
            case "mini" -> chat.setMode(ChatFlipSettings.Mode.MINI); case "compact" -> chat.setMode(ChatFlipSettings.Mode.COMPACT); case "detailed" -> chat.setMode(ChatFlipSettings.Mode.DETAILED);
            case "status" -> { }
            default -> {
                boolean on=action.endsWith(".on"); String field=action.substring(0,action.indexOf('.'));
                switch(field) {
                    case "fees" -> chat.setFees(on); case "evidence" -> chat.setEvidence(on);
                    case "selltime" -> chat.setSellTime(on); case "uuid" -> chat.setAuctionId(on);
                    case "category" -> chat.setCategory(on); case "rarity" -> chat.setRarity(on);
                    default -> { return 0; }
                }
            }
        }
        say(source,"Chat alerts: "+(chat.settings().enabled()?"ON":"OFF")+" • "+chat.settings().mode()); return 1;
    }
    private static void say(FabricClientCommandSource source,String message) { source.sendFeedback(ChatLines.message(message)); }
}
