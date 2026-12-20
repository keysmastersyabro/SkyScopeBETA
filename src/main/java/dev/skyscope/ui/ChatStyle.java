package dev.skyscope.ui;

import dev.skyscope.flips.Coins;
import dev.skyscope.flips.FlipTier;
import java.util.Locale;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/** Colours and building blocks of every SkyScope chat message, so all of them look the same. */
final class ChatStyle {
    static final int WHITE = 0xF4F7FB, MUTED = 0x9AA7B8, DIM = 0x5D6B7E, GOLD = 0xFFC857, GREEN = 0x4ADE80, RED = 0xFF6B6B, SKY = 0x56C7FF, VIOLET = 0xA78BFA;
    private ChatStyle() {}

    static MutableComponent text(String value, int color) { return Component.literal(value).withStyle(style -> style.withColor(color)); }
    static MutableComponent bold(String value, int color) { return Component.literal(value).withStyle(style -> style.withColor(color).withBold(true)); }
    static MutableComponent gradient(String value, int from, int to, boolean bold) {
        MutableComponent all = Component.empty();
        for (int i = 0; i < value.length(); i++) {
            int color = mix(from, to, value.length() < 2 ? 0 : (double) i / (value.length() - 1));
            all.append(Component.literal(value.substring(i, i + 1)).withStyle(style -> style.withColor(color).withBold(bold)));
        }
        return all;
    }
    static int mix(int a, int b, double t) {
        int r = (int) Math.round((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t), g = (int) Math.round((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t), l = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | g << 8 | l;
    }
    /** "SkyScope » text", used for answers to commands and short notes. */
    static MutableComponent message(Component body) { return Component.empty().append(gradient("SkyScope", SKY, VIOLET, true)).append(text(" » ", DIM)).append(body); }
    static MutableComponent message(String body) { return message(text(body, WHITE)); }

    static int from(FlipTier tier) { return switch (tier) { case NORMAL -> SKY; case GOOD -> GREEN; case GREAT -> 0xFFD166; case INSANE -> 0xFF7AE0; }; }
    static int to(FlipTier tier) { return switch (tier) { case NORMAL -> 0x4C8DFF; case GOOD -> 0x22C1A0; case GREAT -> 0xFF8A3D; case INSANE -> 0x9B7BFF; }; }
    /** The coloured edge that holds the lines of one card together. */
    static MutableComponent edge(int color) { return Component.literal("▌ ").withStyle(style -> style.withColor(color)); }
    static int rarity(String rarity) {
        return switch (rarity == null ? "" : rarity.toUpperCase(Locale.ROOT).replace(' ', '_')) {
            case "UNCOMMON" -> 0x55FF55; case "RARE" -> 0x6F8CFF; case "EPIC" -> 0xC77DFF; case "LEGENDARY" -> 0xFFAA00; case "MYTHIC" -> 0xFF7AFF;
            case "DIVINE", "SUPREME" -> 0x55FFFF; case "SPECIAL", "VERY_SPECIAL", "ULTIMATE" -> 0xFF6B6B; default -> WHITE;
        };
    }
    static MutableComponent profit(long value) { return bold(Coins.signed(value), value < 0 ? RED : GREEN); }
    static MutableComponent dot() { return text(" · ", DIM); }
    static MutableComponent button(String label, int color, String hint, ClickEvent click) {
        return bold("[" + label + "]", color).withStyle(style -> style.withClickEvent(click).withHoverEvent(new HoverEvent.ShowText(text(hint, WHITE))));
    }
}
