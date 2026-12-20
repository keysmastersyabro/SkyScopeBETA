package dev.skyscope.ui;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** SkyScope's own controls. All of them work with the keyboard and the narrator. */
final class Widgets {
    private Widgets() {}
    enum Style { PLAIN, PRIMARY, DANGER, QUIET }

    private abstract static class Control extends AbstractWidget {
        Control(int x, int y, int w, int h, String name) { super(x, y, w, h, Component.literal(name)); }
        abstract void press();
        @Override public void onClick(MouseButtonEvent click, boolean doubled) { press(); }
        @Override public boolean keyPressed(KeyEvent event) {
            if (!isActive() || !event.isSelection()) return false;
            playDownSound(Minecraft.getInstance().getSoundManager());
            press();
            return true;
        }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
        static Font font() { return Minecraft.getInstance().font; }
    }

    static final class Push extends Control {
        private final Supplier<String> label; private final Style style; private final Runnable action;
        Push(int x, int y, int w, int h, Supplier<String> label, Style style, Runnable action) {
            super(x, y, w, h, label.get()); this.label = label; this.style = style; this.action = action;
        }
        Push(int x, int y, int w, int h, String label, Style style, Runnable action) { this(x, y, w, h, () -> label, style, action); }
        @Override void press() { action.run(); }
        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            String text = label.get();
            if (!text.equals(getMessage().getString())) setMessage(Component.literal(text));
            boolean hot = active && isHoveredOrFocused();
            int fill = switch (style) {
                case PRIMARY -> hot ? 0xFF38A9E6 : SkyScopeUi.SKY_DARK;
                case DANGER -> hot ? 0xFF8E2F44 : 0xFF4A2230;
                case PLAIN -> hot ? 0xFF2D3A54 : 0xFF212A3C;
                case QUIET -> hot ? 0xFF1D2536 : 0;
            };
            int color = !active ? SkyScopeUi.DIM : style == Style.DANGER ? 0xFFFFB3BF : style == Style.QUIET && !hot ? SkyScopeUi.MUTED : SkyScopeUi.TEXT;
            SkyScopeUi.box(g, getX(), getY(), width, height, 4, active ? fill : 0xFF161C29);
            if (isFocused()) g.fill(getX() + 4, getY() + height - 1, getX() + width - 4, getY() + height, SkyScopeUi.SKY);
            SkyScopeUi.center(g, font(), SkyScopeUi.fit(font(), text, width - 6), getX() + width / 2, getY() + (height - 8) / 2, color);
        }
    }

    static final class Toggle extends Control {
        private final BooleanSupplier value; private final Consumer<Boolean> change;
        private final String name;
        Toggle(int x, int y, String name, BooleanSupplier value, Consumer<Boolean> change) {
            super(x, y, 30, 16, name); this.name = name; this.value = value; this.change = change;
        }
        @Override void press() { change.accept(!value.getAsBoolean()); }
        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            boolean on = value.getAsBoolean();
            setMessage(Component.literal(name + (on ? ": on" : ": off")));
            if (isFocused()) SkyScopeUi.box(g, getX() - 1, getY() - 1, width + 2, height + 2, 9, SkyScopeUi.SKY);
            SkyScopeUi.box(g, getX(), getY(), width, height, 8, on ? 0xFF2FB67C : isHovered() ? 0xFF3A465E : 0xFF2B3549);
            SkyScopeUi.box(g, getX() + (on ? width - 14 : 2), getY() + 2, 12, 12, 6, on ? 0xFFFFFFFF : 0xFFB6C1D4);
        }
    }

    /** One of a few named values; a click goes to the next one. */
    static final class Choice extends Control {
        private final Supplier<String> value; private final Runnable next;
        Choice(int x, int y, int w, String name, Supplier<String> value, Runnable next) {
            super(x, y, w, 18, name); this.value = value; this.next = next;
        }
        @Override void press() { next.run(); }
        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            boolean hot = isHoveredOrFocused();
            SkyScopeUi.box(g, getX(), getY(), width, height, 4, hot ? 0xFF2D3A54 : 0xFF212A3C);
            SkyScopeUi.center(g, font(), SkyScopeUi.fit(font(), value.get(), width - 18), getX() + width / 2 - 4, getY() + 5, SkyScopeUi.TEXT);
            g.text(font(), "›", getX() + width - 10, getY() + 5, hot ? SkyScopeUi.SKY : SkyScopeUi.DIM, false);
        }
    }

    static final class Slider extends Control {
        private final int minimum, maximum, step; private final IntSupplier value; private final IntConsumer change; private final IntFunction<String> show;
        Slider(int x, int y, int w, String name, int minimum, int maximum, int step, IntSupplier value, IntConsumer change, IntFunction<String> show) {
            super(x, y, w, 18, name);
            this.minimum = minimum; this.maximum = maximum; this.step = step; this.value = value; this.change = change; this.show = show;
        }
        @Override void press() {}
        static int valueAt(double part, int minimum, int maximum, int step) {
            return Math.clamp(minimum + Math.round(Math.clamp(part, 0, 1) * (maximum - minimum) / step) * step, minimum, maximum);
        }
        private int track() { return width - 40; }
        private void set(double mouseX) {
            int next = valueAt((mouseX - getX() - 4) / (track() - 8), minimum, maximum, step);
            if (next != value.getAsInt()) change.accept(next);
        }
        @Override public void onClick(MouseButtonEvent click, boolean doubled) { set(click.x()); }
        @Override protected void onDrag(MouseButtonEvent click, double dx, double dy) { set(click.x()); }
        @Override public boolean keyPressed(KeyEvent event) {
            int move = event.isLeft() ? -step : event.isRight() ? step : 0;
            if (move == 0) return false;
            change.accept(Math.clamp(value.getAsInt() + move, minimum, maximum));
            return true;
        }
        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            int now = value.getAsInt(), at = getX() + 4 + (track() - 8) * (now - minimum) / (maximum - minimum), y = getY() + 7;
            SkyScopeUi.box(g, getX(), y, track(), 4, 2, 0xFF2B3549);
            SkyScopeUi.box(g, getX(), y, at - getX(), 4, 2, SkyScopeUi.SKY_DARK);
            SkyScopeUi.box(g, at - 5, getY() + 4, 10, 10, 5, isHoveredOrFocused() ? SkyScopeUi.SKY : SkyScopeUi.TEXT);
            SkyScopeUi.right(g, font(), show.apply(now), getX() + width, getY() + 5, SkyScopeUi.MUTED);
        }
    }

    /** A text field in the SkyScope style. */
    static final class Field extends EditBox {
        private static final int PAD = 6;
        private final int boxHeight;
        boolean wrong;
        Field(Font font, int x, int y, int w, int h, String name, String hint, int maximumLength) {
            super(font, x + PAD, y + (h - 8) / 2, w - PAD * 2, 8, Component.literal(name));
            boxHeight = h;
            setBordered(false); setMaxLength(maximumLength); setTextColor(SkyScopeUi.TEXT);
            if (!hint.isEmpty()) setHint(Component.literal(hint).withStyle(style -> style.withColor(SkyScopeUi.DIM & 0xFFFFFF)));
        }
        int top() { return getY() - (boxHeight - 8) / 2; }
        @Override public boolean isMouseOver(double x, double y) {
            return visible && active && x >= getX() - PAD && x < getX() + width + PAD && y >= top() && y < top() + boxHeight;
        }
        @Override public void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            int border = wrong ? SkyScopeUi.ROSE : isFocused() ? SkyScopeUi.SKY : isMouseOver(mouseX, mouseY) ? 0xFF3A4761 : SkyScopeUi.LINE;
            SkyScopeUi.bordered(g, getX() - PAD, top(), width + PAD * 2, boxHeight, 4, SkyScopeUi.FIELD, border);
            super.extractWidgetRenderState(g, mouseX, mouseY, delta);
        }
    }
}
