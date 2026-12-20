package dev.skyscope.ui;

import static dev.skyscope.ui.ChatStyle.*;

import dev.skyscope.flips.AlertLimiter;
import dev.skyscope.flips.Coins;
import dev.skyscope.flips.FlipOpportunity;
import dev.skyscope.flips.FlipTier;
import dev.skyscope.flips.ProfitLedger;
import dev.skyscope.hosted.HostedSellerRowMessage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** Chat alerts: a small card per flip, with everything else in the tooltip. Nothing happens without a physical click. */
public final class ChatFlipNotifier {
    private ChatFlipNotifier() {}

    public static void post(Minecraft client, FlipOpportunity flip, FlipTier tier, ChatFlipSettings settings) {
        for (Component line : renderComponents(flip, tier, settings)) Mc.chat(line);
    }
    public static void postSellerRow(Minecraft client, HostedSellerRowMessage row, ChatFlipSettings settings) {
        for (Component line : renderSellerRowComponents(row, settings)) Mc.chat(line);
    }
    static Component held(AlertLimiter.Held held) {
        return Component.empty().append(edge(SKY)).append(text("+" + held.count() + " more flip" + (held.count() == 1 ? "" : "s"), WHITE)).append(dot())
                .append(profit(held.totalProfit())).append(text(" together  ", MUTED)).append(button("SHOW", SKY, "Open the flip list", new ClickEvent.RunCommand("/skyscope flip")));
    }
    /** The player's own purchase and sale, read from their chat. */
    static List<Component> bought(String item, int count, long paid, FlipOpportunity flip) {
        MutableComponent second = Component.empty().append(edge(0x4C8DFF)).append(text("Paid ", MUTED)).append(text(Coins.compact(paid), WHITE));
        if (flip != null) second.append(dot()).append(text("sell for ", MUTED)).append(text(Coins.compact(flip.effectiveWorth()), GOLD)).append(dot()).append(profit(flip.netProfit())).append(text(" expected", MUTED));
        else second.append(dot()).append(text("break-even ", MUTED)).append(text(Coins.compact(ProfitLedger.breakEven(paid)), WHITE));
        return List.of(Component.empty().append(edge(SKY)).append(gradient("BOUGHT", SKY, 0x4C8DFF, true)).append(" ").append(text(count(item, count), WHITE)), second);
    }
    static List<Component> sold(ProfitLedger.Trade trade, ProfitLedger.Summary session) {
        boolean loss = trade.counted() && trade.profit() < 0;
        int from = loss ? RED : GREEN, to = loss ? 0xE0457B : 0x22C1A0;
        MutableComponent first = Component.empty().append(edge(from)).append(gradient("SOLD", from, to, true)).append(" ").append(text(count(trade.item(), trade.count()), WHITE)).append(text(" for ", MUTED)).append(text(Coins.compact(trade.soldFor()), GOLD));
        if (!trade.counted()) return List.of(first);
        return List.of(first, Component.empty().append(edge(to)).append(profit(trade.profit())).append(text(" (" + Coins.percent(trade.roi()) + ")", MUTED)).append(dot())
                .append(text("held " + Coins.duration(trade.soldAt() - trade.boughtAt()), MUTED)).append(dot()).append(text("session ", MUTED)).append(profit(session.profit())));
    }
    private static String count(String item, int count) { return count > 1 ? count + "x " + item : item; }

    static List<String> render(FlipOpportunity flip, ChatFlipSettings settings) {
        return renderComponents(flip, FlipTier.NORMAL, settings).stream().map(Component::getString).toList();
    }

    static List<Component> renderComponents(FlipOpportunity flip, FlipTier tier, ChatFlipSettings settings) {
        ChatFlipSettings safe = settings == null ? ChatFlipSettings.defaults() : settings.validated();
        boolean valid = AuctionOpenAction.valid(flip.auctionId());
        String command = "/viewauction " + flip.auctionId();
        long seconds = "WAITING".equals(flip.auctionState()) ? (flip.purchasableAt() - System.currentTimeMillis() + 999) / 1_000 : 0;
        int from = ChatStyle.from(tier), to = ChatStyle.to(tier);
        UnaryOperator<Style> open = style -> {
            Style hovered = style.withHoverEvent(new HoverEvent.ShowText(details(flip, tier)));
            return valid ? hovered.withClickEvent(new ClickEvent.RunCommand(command)) : hovered;
        };
        MutableComponent title = Component.empty().append(edge(from));
        if (tier != FlipTier.NORMAL) title.append(gradient(tier.label().toUpperCase(Locale.ROOT), from, to, true)).append(" ");
        title.append(text(flip.itemName(), rarity(flip.rarity())));
        if (flip.hasPricing()) title.append(" ").append(profit(flip.netProfit())).append(text(" " + Coins.percent(flip.roiPercent()), MUTED));
        else title.append(text(" no price yet", MUTED));
        if (seconds > 0) title.append(text(" in " + seconds + "s", GOLD));
        title.withStyle(open);
        MutableComponent buttons = Component.empty();
        if (valid) buttons.append(button("OPEN", GREEN, "Open this auction", new ClickEvent.RunCommand(command))).append(" ")
                .append(button("COPY", SKY, "Copy " + command, new ClickEvent.CopyToClipboard(command))).append(" ")
                .append(button("X", RED, "Never show " + flip.itemName() + " again", new ClickEvent.RunCommand("/skyscope hide " + flip.auctionId())));
        if (safe.mode() == ChatFlipSettings.Mode.MINI) return List.of(valid ? Component.empty().append(title).append(" ").append(buttons) : title);

        List<Component> lines = new ArrayList<>();
        lines.add(title);
        MutableComponent prices = Component.empty().append(edge(to));
        if (flip.hasPricing()) {
            prices.append(text(Coins.compact(flip.purchasePrice()), WHITE)).append(text(" → ", DIM)).append(text(Coins.compact(flip.effectiveWorth()), GOLD));
            if (flip.salesPerDay() > 0) prices.append(dot()).append(text(decimal(flip.salesPerDay()) + "/day", MUTED));
        }
        lines.add(Component.empty().append(prices.withStyle(open)).append("  ").append(buttons));
        if (safe.mode() == ChatFlipSettings.Mode.DETAILED) {
            List<String> parts = new ArrayList<>();
            if (safe.showEvidence()) parts.add(flip.soldSamples() + " sales");
            if (safe.showSellTime() && flip.estimatedSellHours() > 0) parts.add("sells in ~" + hours(flip.estimatedSellHours()));
            if (safe.showFees()) parts.add("fees " + Coins.compact(flip.estimatedFees()));
            if (safe.showRarity() && !flip.rarity().isBlank()) parts.add(flip.rarity().toLowerCase(Locale.ROOT));
            if (safe.showCategory() && !flip.category().isBlank()) parts.add(flip.category());
            if (!parts.isEmpty()) lines.add(Component.empty().append(edge(to)).append(text(String.join(" · ", parts), MUTED)));
            if (safe.showAuctionId()) { MutableComponent id = Component.empty().append(edge(to)).append(text(command, DIM)); lines.add(valid ? id.withStyle(open) : id); }
        }
        return List.copyOf(lines);
    }
    private static Component details(FlipOpportunity flip, FlipTier tier) {
        MutableComponent all = Component.empty().append(bold(flip.itemName(), rarity(flip.rarity())));
        if (tier != FlipTier.NORMAL) all.append("\n").append(gradient(tier.label() + " flip", ChatStyle.from(tier), ChatStyle.to(tier), false));
        all.append("\n");
        row(all, "Buy for", text(Coins.full(flip.purchasePrice()), WHITE));
        row(all, "Sells for about", text(Coins.full(flip.effectiveWorth()), GOLD));
        row(all, "Fees", text(Coins.full(flip.estimatedFees()), WHITE));
        row(all, "Profit", Component.empty().append(profit(flip.netProfit())).append(text(" (" + Coins.percent(flip.roiPercent()) + ")", MUTED)));
        all.append("\n");
        row(all, "Sales", text(flip.soldSamples() + " in 7 days, " + decimal(flip.salesPerDay()) + " a day", WHITE));
        if (flip.estimatedSellHours() > 0) row(all, "Usually sells in", text("about " + hours(flip.estimatedSellHours()), WHITE));
        row(all, "Confidence", text(flip.confidencePercent() + "%", flip.confidencePercent() >= 70 ? GREEN : GOLD));
        row(all, "Risk", text(flip.riskPercent() + "%", flip.riskPercent() <= 30 ? GREEN : GOLD));
        return AuctionOpenAction.valid(flip.auctionId()) ? all.append(text("\n\nClick to open the auction", SKY)) : all;
    }
    private static void row(MutableComponent all, String label, Component value) { all.append(text("\n" + label + "  ", MUTED)).append(value); }
    static String hours(double hours) {
        return hours < 1 ? Math.max(1, Math.round(hours * 60)) + "m" : hours < 48 ? decimal(hours) + "h" : Math.round(hours / 24) + "d";
    }
    private static String decimal(double value) { String text = String.format(java.util.Locale.ROOT, "%.1f", value); return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text; }

    static List<String> renderSellerRow(HostedSellerRowMessage row, ChatFlipSettings settings) {
        return renderSellerRowComponents(row, settings).stream().map(Component::getString).toList();
    }
    /** These rows have no auction id. Only the seller link can be clicked. */
    static List<Component> renderSellerRowComponents(HostedSellerRowMessage row, ChatFlipSettings settings) {
        ChatFlipSettings safe = settings == null ? ChatFlipSettings.defaults() : settings.validated();
        long seconds = Math.max(0, (row.purchasableAt() - System.currentTimeMillis() + 999) / 1_000);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.empty().append(edge(VIOLET)).append(text(row.itemName(), rarity(row.rarity()))).append(" ").append(profit(row.netProfit())).append(text(" " + Coins.percent(row.roiPercent()), MUTED))
                .append(seconds > 0 ? text(" in " + seconds + "s", GOLD) : Component.empty()));
        MutableComponent prices = Component.empty().append(edge(VIOLET)).append(text(Coins.compact(row.purchasePrice()), WHITE)).append(text(" → ", DIM)).append(text(Coins.compact(row.targetPrice()), GOLD));
        if (safe.mode() == ChatFlipSettings.Mode.DETAILED) prices.append(text(" · " + row.soldSamples() + " sales · " + row.confidencePercent() + "% sure" + (safe.showFees() ? " · fees " + Coins.compact(row.estimatedFees()) : ""), MUTED));
        lines.add(prices);
        MutableComponent seller = Component.empty().append(edge(VIOLET)).append(text("/ah " + row.sellerName(), SKY)).append(text(" and pick the matching item", MUTED));
        if (row.sellerName() != null && row.sellerName().matches("[A-Za-z0-9_]{1,16}"))
            seller.withStyle(style -> style.withClickEvent(new ClickEvent.RunCommand("/ah " + row.sellerName())));
        lines.add(seller);
        return List.copyOf(lines);
    }
    /** The same filters as normal flips; used because seller rows do not go through the queue. */
    static FlipOpportunity asFlip(HostedSellerRowMessage row) {
        return new FlipOpportunity("", row.itemName(), row.itemId(), row.purchasePrice(), row.targetPrice(), row.targetPrice(), row.netProfit(), row.roiPercent(),
                "", "", java.time.Instant.now(), row.confidencePercent(), row.riskPercent(), row.estimatedFees(), row.soldSamples(), row.salesPerDay(),
                row.volatilityPercent(), "", row.rarity(), row.valuationSource(), 0, row.estimatedSellHours());
    }
}
