package dev.skyscope.ui;

import dev.skyscope.flips.Coins;
import dev.skyscope.flips.PriceBook;
import dev.skyscope.flips.ProfitLedger;
import dev.skyscope.flips.TradeChat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Market prices at the end of an item's tooltip. Reads the item in front of the player and a table on this computer. */
final class ItemPrices {
    private ItemPrices() {}
    private static ItemStack lastStack;
    private static List<Component> lastLines = List.of();
    private static long lastAt;

    static void register(App app, Supplier<PriceBook> book) {
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            if (!app.wantsPrices()) return;
            long now = System.currentTimeMillis();
            // The tooltip is rebuilt every frame; the item is read a few times per second.
            if (stack != lastStack || now - lastAt > 250 || now < lastAt) {
                lastLines = render(stack, book.get(), app.ledger, app.ui.get().itemPricesExact, now); lastStack = stack; lastAt = now;
            }
            lines.addAll(lastLines);
        });
    }

    static List<Component> render(ItemStack stack, PriceBook book, ProfitLedger ledger, boolean exact, long now) {
        CompoundTag tag = attributes(stack);
        String id = tag.getStringOr("id", "");
        if (id.isEmpty()) return List.of();
        String name = stack.getHoverName().getString();
        int count = Math.max(1, stack.getCount());
        PriceBook.Tags tags = tags(tag);
        PriceBook.Prices prices = !book.usable(now) || soulbound(stack) ? null : book.find(id, name, tags);
        ProfitLedger.Trade held = ledger.holding(name);
        if (prices == null && held == null) return List.of();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.empty());
        lines.add(ChatStyle.gradient("SkyScope", ChatStyle.SKY, ChatStyle.VIOLET, true));
        long sellsFor = 0;
        if (prices != null && prices.bazaar() != null) {
            lines.add(row("Bazaar buy", money(prices.bazaar().buy(), count, exact), ChatStyle.WHITE, each(prices.bazaar().buy(), count)));
            lines.add(row("Bazaar sell", money(prices.bazaar().sell(), count, exact), ChatStyle.GOLD, each(prices.bazaar().sell(), count)));
        } else if (prices != null) {
            PriceBook.Auction all = prices.auction(), same = prices.similar();
            if (all.lowestBin() > 0) lines.add(row("Lowest BIN", money(all.lowestBin(), count, exact), ChatStyle.GOLD, each(all.lowestBin(), count)));
            if (all.median() > 0) lines.add(row("Median", money(all.median(), count, exact), ChatStyle.SKY, volume(all)));
            if (same != null) {
                String label = (PriceBook.stars(tags) > 0 ? PriceBook.stars(tags) + "✪" : "") + (PriceBook.recombobulated(tags) ? (PriceBook.stars(tags) > 0 ? " " : "") + "Recomb" : "");
                lines.add(row(label + " median", money(same.median(), count, exact), ChatStyle.VIOLET, volume(same)));
            }
            sellsFor = same != null ? same.median() : all.median();
        }
        if (held != null) {
            lines.add(row("You paid", money((double) held.paid() / held.count(), held.count(), exact), ChatStyle.WHITE, Coins.duration(now - held.boughtAt()) + " ago"));
            if (sellsFor > 0) {
                long profit = dev.skyscope.flips.AuctionTaxCalculator.netProfit(sellsFor * held.count(), held.paid(), false);
                lines.add(Component.empty().append(ChatStyle.text("Profit at median ", ChatStyle.MUTED)).append(ChatStyle.profit(profit)));
            }
        }
        return List.copyOf(lines);
    }
    private static MutableComponent row(String label, String value, int color, String note) {
        MutableComponent line = Component.empty().append(ChatStyle.text(label + " ", ChatStyle.MUTED)).append(ChatStyle.text(value, color));
        return note.isEmpty() ? line : line.append(ChatStyle.text(" " + note, ChatStyle.DIM));
    }
    private static String money(double each, int count, boolean exact) {
        double total = each * count;
        if (total < 100 && total != Math.rint(total)) return String.format(Locale.ROOT, "%.1f", total);
        return exact ? Coins.full(Math.round(total)) : Coins.compact(Math.round(total));
    }
    private static String each(double price, int count) { return count == 1 ? "" : "(" + money(price, 1, false) + " each)"; }
    /** "12 a day" for things that sell daily, otherwise the number of sales seen. */
    static String volume(PriceBook.Auction a) {
        return a.perDay() >= 1 ? (a.perDay() >= 10 ? Coins.compact(Math.round(a.perDay())) : String.format(Locale.ROOT, "%.1f", a.perDay()).replace(".0", "")) + " a day"
                : a.sales() + (a.sales() == 1 ? " sale in " : " sales in ") + a.days() + " days";
    }
    /** Hypixel stores its item data directly in the custom data; older items kept it one level deeper. */
    static CompoundTag attributes(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return new CompoundTag();
        CompoundTag root = data.copyTag();
        return root.contains("id") ? root : root.getCompoundOrEmpty("ExtraAttributes");
    }
    private static boolean soulbound(ItemStack stack) {
        ItemLore lore = stack.get(DataComponents.LORE);
        return lore != null && lore.lines().stream().map(line -> TradeChat.strip(line.getString())).anyMatch(line -> line.contains("* Soulbound") || line.contains("* Co-op Soulbound"));
    }
    private static PriceBook.Tags tags(CompoundTag tag) {
        return new PriceBook.Tags() {
            @Override public String text(String key) {
                Tag value = tag.get(key);
                return value instanceof NumericTag number ? Long.toString(number.longValue()) : tag.getStringOr(key, "");
            }
            @Override public Map<String, Integer> levels(String key) {
                CompoundTag inner = tag.getCompoundOrEmpty(key);
                Map<String, Integer> all = new HashMap<>();
                for (String name : inner.keySet()) all.put(name, inner.getIntOr(name, 0));
                return all;
            }
        };
    }
}
