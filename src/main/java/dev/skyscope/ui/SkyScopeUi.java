package dev.skyscope.ui;

import dev.skyscope.flips.FlipTier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Colours and drawing helpers shared by every SkyScope screen and the HUD. */
final class SkyScopeUi {
    static final int PANEL = 0xF70E121B, SIDE = 0xFF121826, RAISED = 0xFF19202F, RAISED_HOVER = 0xFF222C40;
    static final int SELECTED = 0xFF1C3049, LINE = 0xFF263043, FIELD = 0xFF0A0E16;
    static final int TEXT = 0xFFF1F5FB, MUTED = 0xFFA3B0C5, DIM = 0xFF6C7A92;
    static final int SKY = 0xFF4CC2FF, SKY_DARK = 0xFF1E7FB8, MINT = 0xFF4ADE9A, ROSE = 0xFFFF6B81, AMBER = 0xFFFFC65C, VIOLET = 0xFFC792FF;
    private SkyScopeUi() {}

    static int tier(FlipTier tier) {
        return switch (tier) { case NORMAL -> SKY; case GOOD -> MINT; case GREAT -> AMBER; case INSANE -> VIOLET; };
    }
    static int profit(long value) { return value > 0 ? MINT : value < 0 ? ROSE : MUTED; }
    static int alpha(int color, int percent) { return (color & 0xFFFFFF) | Math.clamp((color >>> 24) * percent / 100, 0, 255) << 24; }

    /** A filled box with rounded corners. Each pixel is drawn once, so it also works half transparent. */
    static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0 || color >>> 24 == 0) return;
        int r = Math.min(radius, Math.min(w, h) / 2);
        for (int row = 0; row < r; row++) {
            double up = r - row - 0.5;
            int inset = (int) Math.round(r - Math.sqrt(r * r - up * up));
            g.fill(x + inset, y + row, x + w - inset, y + row + 1, color);
            g.fill(x + inset, y + h - row - 1, x + w - inset, y + h - row, color);
        }
        g.fill(x, y + r, x + w, y + h - r, color);
    }
    static void bordered(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color, int border) {
        box(g, x, y, w, h, radius, border);
        box(g, x + 1, y + 1, w - 2, h - 2, Math.max(0, radius - 1), color | 0xFF000000);
    }
    /** Draws text that always fits: a name that is too long ends in "…". */
    static void text(GuiGraphicsExtractor g, Font font, String value, int x, int y, int width, int color) {
        g.text(font, fit(font, value, width), x, y, color, false);
    }
    static void right(GuiGraphicsExtractor g, Font font, String value, int right, int y, int color) {
        g.text(font, value, right - font.width(value), y, color, false);
    }
    static void center(GuiGraphicsExtractor g, Font font, String value, int middle, int y, int color) {
        g.text(font, value, middle - font.width(value) / 2, y, color, false);
    }
    static String fit(Font font, String value, int width) {
        if (font.width(value) <= width) return value;
        return width <= font.width("…") ? "" : font.plainSubstrByWidth(value, width - font.width("…")) + "…";
    }
    static void dot(GuiGraphicsExtractor g, int x, int y, int color) { box(g, x, y, 6, 6, 3, color); }
    /** Scroll position after a wheel movement or a list that became shorter. */
    static int scroll(int current, int contentHeight, int viewHeight) { return Math.clamp(current, 0, Math.max(0, contentHeight - viewHeight)); }
    static void scrollbar(GuiGraphicsExtractor g, int x, int y, int h, int scroll, int contentHeight) {
        if (contentHeight <= h) return;
        int bar = Math.max(16, h * h / contentHeight), at = y + (h - bar) * scroll / (contentHeight - h);
        box(g, x, at, 3, bar, 1, 0xFF3A4761);
    }
}
