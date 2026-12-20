package dev.skyscope.ui;

import dev.skyscope.flips.*;
import dev.skyscope.hosted.*;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerTeam;

/** Everything the screens, the HUD, the keys and the commands share. All methods run on the game thread unless noted. */
public final class App {
    static App current;
    public final FlipInbox inbox;
    public final HostedFlipClient feed;
    public final AccountSyncClient account;
    public final FlipSettingsManager filters;
    public final QuickBuySettingsManager quick;
    public final ChatFlipSettingsManager chat;
    public final PlayerApiPreApi playerApi;
    public final UiSettingsManager ui;
    public final ProfitLedger ledger;
    public final NextFlip next = new NextFlip();
    final AlertLimiter limiter = new AlertLimiter();
    /** Bound key names for hints, filled in once the keys are registered. */
    public java.util.function.Supplier<String> nextKey = () -> "", newestKey = () -> "";
    public PriceClient prices;
    public Runnable cancelAutoBuy = () -> {};

    private long purse = -1, noticeUntil, lastSoundAt;
    private FlipTier lastSoundTier = FlipTier.NORMAL;
    private volatile boolean skyblock;
    private int ticks;
    private SkyblockText.Listings listings = SkyblockText.Listings.UNKNOWN;
    private String notice = "", openedAuctionId = "";
    private boolean noticeGood = true;

    public App(FlipInbox inbox, HostedFlipClient feed, AccountSyncClient account, FlipSettingsManager filters, QuickBuySettingsManager quick,
               ChatFlipSettingsManager chat, PlayerApiPreApi playerApi, UiSettingsManager ui, ProfitLedger ledger) {
        this.inbox = inbox; this.feed = feed; this.account = account; this.filters = filters; this.quick = quick;
        this.chat = chat; this.playerApi = playerApi; this.ui = ui; this.ledger = ledger;
        current = this;
    }

    // ---- what the game shows -------------------------------------------------------------------------------------
    long purse() { return purse; }
    boolean skyblock() { return skyblock; }
    SkyblockText.Listings listings() { return listings; }
    /** Any thread. */
    public boolean wantsPrices() { return skyblock && ui.get().itemPrices; }
    boolean linked() { return !account.deviceToken().isBlank(); }
    /** -1 while unknown. */
    long untilNextFlips() { return feed.snapshotClock().remaining(System.currentTimeMillis()); }
    String feedLabel() {
        if (!linked()) return "Not linked";
        if (inbox.paused()) return "Paused";
        return switch (feed.status().state()) {
            case "LIVE" -> "Live"; case "CONNECTING", "AUTHENTICATING", "SUBSCRIBING" -> "Connecting";
            case "RETRYING", "PROTOCOL_ERROR" -> "Reconnecting"; default -> "Off";
        };
    }
    int feedColor() {
        return switch (feedLabel()) { case "Live" -> SkyScopeUi.MINT; case "Off", "Not linked" -> SkyScopeUi.ROSE; default -> SkyScopeUi.AMBER; };
    }

    public void tick(Minecraft client) {
        AlertLimiter.Held held = limiter.drain(System.currentTimeMillis());
        if (held != null && chat.settings().enabled()) Mc.chat(ChatFlipNotifier.held(held));
        if (++ticks % 10 != 0) return;
        readSidebar(client);
        readManageAuctions(client);
    }
    private void readSidebar(Minecraft client) {
        purse = -1; skyblock = false;
        if (client.level == null) { listings = SkyblockText.Listings.UNKNOWN; return; }
        var board = client.level.getScoreboard();
        var sidebar = board.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (sidebar == null) return;
        skyblock = SkyblockText.isSkyblock(sidebar.getDisplayName().getString());
        for (var entry : board.listPlayerScores(sidebar)) {
            String line = PlayerTeam.formatNameForTeam(board.getPlayersTeam(entry.owner()), entry.ownerName()).getString();
            long coins = SkyblockText.purse(line);
            if (coins >= 0) purse = coins;
        }
    }
    private void readManageAuctions(Minecraft client) {
        if (!(Mc.screen(client) instanceof ContainerScreen container) || !container.getTitle().getString().strip().equals("Manage Auctions")) return;
        int active = 0, sold = 0, expired = 0;
        var items = container.getMenu().getContainer();
        for (int slot = 0; slot < items.getContainerSize(); slot++) {
            ItemLore lore = items.getItem(slot).get(DataComponents.LORE);
            if (lore == null) continue;
            switch (SkyblockText.auction(lore.lines().stream().map(Component::getString).toList())) {
                case ACTIVE -> active++; case SOLD -> sold++; case EXPIRED -> expired++; case NONE -> { }
            }
        }
        listings = new SkyblockText.Listings(active, sold, expired, System.currentTimeMillis());
    }

    /** One line of the player's own chat. */
    public void onGameMessage(String text) {
        Minecraft client = Minecraft.getInstance();
        TradeChat.Event event = TradeChat.parse(text, client.getUser().getName());
        if (event == null) return;
        long now = System.currentTimeMillis();
        switch (event.kind()) {
            case BOUGHT -> {
                FlipOpportunity flip = inbox.match(event.item(), event.coins());
                if (ledger.bought(event.item(), event.count(), event.coins(), flip, now) == null) return;
                if (ui.get().chatTrades) ChatFlipNotifier.bought(event.item(), event.count(), event.coins(), flip).forEach(Mc::chat);
                if (flip != null) notice("Bought " + event.item() + ", expected profit " + Coins.signed(flip.netProfit()), true);
            }
            case SOLD -> {
                ProfitLedger.Trade trade = ledger.sold(event.item(), event.count(), event.coins(), now);
                if (trade == null) return;
                listings = listings.soldOne();
                if (ui.get().chatTrades) ChatFlipNotifier.sold(trade, ledger.session()).forEach(Mc::chat);
                notice("Sold " + event.item() + " for " + Coins.compact(event.coins())
                        + (trade.counted() ? ", profit " + Coins.signed(trade.profit()) : ""), !trade.counted() || trade.profit() >= 0);
                if (ui.get().sounds) FlipSounds.play(ui.get().soundSold, ui.get().volumePercent);
            }
            case LISTED -> listings = listings.listed();
            case CANCELLED -> listings = listings.cancelled();
        }
    }
    /** Any /viewauction this player sends, whether from a key, a chat click or typed by hand. */
    public void onCommandSent(String command) {
        if (!command.startsWith("viewauction ")) return;
        openedAuctionId = command.substring(12).strip();
        next.markOpened(inbox.find(openedAuctionId));
    }
    String openedAuctionId() { return openedAuctionId; }

    // ---- alerts --------------------------------------------------------------------------------------------------
    boolean alerts(FlipOpportunity flip) {
        UiSettings options = ui.get();
        return options.tier(flip).compareTo(options.alertFrom) >= 0
                && !(options.quietUnaffordable && purse >= 0 && flip.purchasePrice() > purse);
    }
    public void announce(FlipOpportunity flip) {
        if (!alerts(flip)) return;
        UiSettings options = ui.get();
        FlipTier tier = options.tier(flip);
        long now = System.currentTimeMillis();
        if (chat.settings().enabled() && limiter.allow(now, options.chatBurst, flip.netProfit()))
            ChatFlipNotifier.post(Minecraft.getInstance(), flip, tier, chat.settings());
        // A snapshot brings many flips at once: one sound, unless a bigger flip follows.
        if (options.sounds && (now - lastSoundAt > 1_500 || tier.compareTo(lastSoundTier) > 0)) {
            lastSoundAt = now; lastSoundTier = tier;
            FlipSounds.play(options.sound(tier), options.volumePercent);
        }
    }
    public void announceSellerRow(HostedSellerRowMessage row) {
        FlipOpportunity flip = ChatFlipNotifier.asFlip(row);
        if (chat.settings().enabled() && alerts(flip) && inbox.rejection(flip) == null)
            ChatFlipNotifier.postSellerRow(Minecraft.getInstance(), row, chat.settings());
    }
    public void notice(String text, boolean good) { notice = text; noticeGood = good; noticeUntil = System.currentTimeMillis() + 4_000; }
    String notice() { return System.currentTimeMillis() < noticeUntil ? notice : ""; }
    boolean noticeGood() { return noticeGood; }

    // ---- actions: each one follows a key press, a click or a typed command -----------------------------------------
    public boolean open(FlipOpportunity flip) {
        Minecraft client = Minecraft.getInstance();
        if (flip == null) { notice("There is no flip to open yet", false); return false; }
        if (!AuctionOpenAction.valid(flip.auctionId())) { notice("This flip has no valid auction id", false); return false; }
        if (client.player == null || client.getConnection() == null) { notice("Join a server first", false); return false; }
        next.markOpened(flip);
        client.getConnection().sendCommand(AuctionOpenAction.commandFor(flip.auctionId()));
        notice("Opening " + flip.itemName(), true);
        return true;
    }
    public boolean openNext() { return open(next.pick(inbox.top())); }
    public boolean openNewest() { return open(inbox.newest()); }
    public boolean copy(FlipOpportunity flip) {
        if (flip == null || !AuctionOpenAction.valid(flip.auctionId())) { notice("There is no flip to copy yet", false); return false; }
        return copy("/viewauction " + flip.auctionId(), "Copied the command for " + flip.itemName());
    }
    boolean copy(String text, String message) {
        Minecraft.getInstance().keyboardHandler.setClipboard(text);
        notice(message, true);
        return true;
    }
    /** Adds the item to the blocked list, by its id when known. */
    public boolean hide(FlipOpportunity flip) {
        if (flip == null) { notice("There is no flip to hide yet", false); return false; }
        FlipSettings now = inbox.settings();
        FlipSettings value = now.withExcludedKeyword(flip.itemTag().isBlank() ? flip.itemName() : flip.itemTag());
        if (value.excludeKeywords().size() == now.excludeKeywords().size() && now.excludeKeywords().size() >= FlipSettings.MAXIMUM_LIST) {
            notice("Your blocked list is full (" + FlipSettings.MAXIMUM_LIST + " items)", false); return false;
        }
        applyFilters(value);
        notice("Hidden: " + flip.itemName(), true);
        return true;
    }
    public void setPaused(boolean value) {
        if (value) cancelAutoBuy.run();
        inbox.setPaused(value);
        notice(value ? "Flip alerts paused" : "Flip alerts are on", !value);
    }
    /** Any thread. */
    public void applyFilters(FlipSettings value) { filters.saveQuietly(value); inbox.updateSettings(value); }
    /** A preset changes the numbers. The player's own item lists stay. */
    public void applyPreset(FlipSettings preset) {
        FlipSettings old = inbox.settings();
        applyFilters(preset.withIncludeKeywords(old.includeKeywords()).withExcludeKeywords(old.excludeKeywords()));
    }
    /** "a, b" or one item per call; returns a message for the player. */
    public String addToList(boolean blocked, String typed) {
        List<String> old = blocked ? inbox.settings().excludeKeywords() : inbox.settings().includeKeywords();
        var values = new java.util.ArrayList<>(old);
        for (String word : typed.split(",")) if (!word.isBlank()) values.add(word);
        setList(blocked, values);
        int size = (blocked ? inbox.settings().excludeKeywords() : inbox.settings().includeKeywords()).size();
        if (size == old.size()) return old.size() >= FlipSettings.MAXIMUM_LIST ? "This list is full (" + FlipSettings.MAXIMUM_LIST + " items)" : "That is already in the list";
        return "Added " + typed.strip();
    }
    public void setList(boolean blocked, List<String> values) {
        FlipSettings old = inbox.settings();
        applyFilters(blocked ? old.withExcludeKeywords(values) : old.withIncludeKeywords(values));
    }
    public String sessionText() {
        ProfitLedger.Summary s = ledger.session();
        long time = System.currentTimeMillis() - ledger.sessionStart();
        return "Session " + Coins.duration(time) + ": " + Coins.signed(s.profit()) + " from " + s.sold() + " sold flip" + (s.sold() == 1 ? "" : "s")
                + (s.sold() > 0 ? " (" + Coins.percent(s.roi()) + " return)" : "") + ", " + s.holding() + " not sold yet worth " + Coins.compact(s.holdingCost());
    }

    public void show(SkyScopeScreen.Tab tab) {
        Minecraft client = Minecraft.getInstance();
        // After the current input: a chat command closes the chat screen first.
        client.execute(() -> {
            Screen now = Mc.screen(client);
            Mc.show(client, new SkyScopeScreen(now instanceof SkyScopeScreen ? null : now, this, tab));
        });
    }
}
