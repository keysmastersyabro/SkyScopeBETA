package dev.skyscope.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** A page made of labelled rows: text on the left, its control on the right. */
abstract class FormPage extends Page {
    private record Text(FormattedCharSequence line, int x, int y, int color) {}
    private record Group(int y, int height) {}
    private final List<Text> texts = new ArrayList<>();
    private final List<Group> groups = new ArrayList<>();
    private int at, groupStart;

    FormPage(SkyScopeScreen screen, App app, Font font) { super(screen, app, font); }
    abstract void rows();
    /** Space below the rows for fixed buttons. */
    int footer() { return 0; }
    @Override void build() {
        viewH -= footer();
        texts.clear(); groups.clear(); at = 0; groupStart = -1;
        rows();
        closeGroup();
        contentHeight = at;
    }
    private int controlWidth() { return Math.clamp(w * 2 / 5, 70, 150); }
    private void closeGroup() {
        if (groupStart >= 0) { groups.add(new Group(groupStart, at - groupStart + 2)); at += 10; }
        groupStart = -1;
    }
    final void section(String name) {
        closeGroup();
        texts.add(new Text(Component.literal(name).getVisualOrderText(), 2, at + 1, SkyScopeUi.SKY));
        at += 14; groupStart = at; at += 3;
    }
    /** Returns the y of the row, for its control. */
    private int row(String label, String hint, int control, int controlHeight, int hintColor) {
        int start = at, room = w - control - 26, y = start + 5;
        for (FormattedCharSequence line : font.split(Component.literal(label), room)) { texts.add(new Text(line, 9, y, SkyScopeUi.TEXT)); y += 10; }
        if (!hint.isEmpty()) for (FormattedCharSequence line : font.split(Component.literal(hint), room)) { texts.add(new Text(line, 9, y, hintColor)); y += 9; }
        int height = Math.max(controlHeight + 5, y - start + 3);
        at += height;
        return start + (height - controlHeight) / 2;
    }
    final void toggle(String label, String hint, BooleanSupplier value, Consumer<Boolean> change) { toggle(label, hint, SkyScopeUi.DIM, value, change); }
    final void toggle(String label, String hint, int hintColor, BooleanSupplier value, Consumer<Boolean> change) {
        moving(new Widgets.Toggle(x + w - 39, row(label, hint, 30, 16, hintColor), label, value, change));
    }
    final void slider(String label, String hint, int minimum, int maximum, int step, IntSupplier value, IntConsumer change, IntFunction<String> show) {
        int width = controlWidth();
        moving(new Widgets.Slider(x + w - width - 9, row(label, hint, width, 18, SkyScopeUi.DIM), width, label, minimum, maximum, step, value, change, show));
    }
    final void choice(String label, String hint, Supplier<String> value, Runnable next) {
        int width = Math.min(100, controlWidth());
        moving(new Widgets.Choice(x + w - width - 9, row(label, hint, width, 18, SkyScopeUi.DIM), width, label, value, next));
    }
    final Widgets.Push button(String label, String hint, Supplier<String> text, Widgets.Style style, Runnable action) {
        int width = Math.min(100, controlWidth());
        return moving(new Widgets.Push(x + w - width - 9, row(label, hint, width, 18, SkyScopeUi.DIM), width, 18, text, style, action));
    }
    final Widgets.Field field(String label, String hint, String placeholder, String value, int maximumLength, Consumer<String> change) {
        int width = Math.min(120, controlWidth());
        Widgets.Field field = new Widgets.Field(font, x + w - width - 9, row(label, hint, width, 18, SkyScopeUi.DIM), width, 18, label, placeholder, maximumLength);
        field.setValue(value);
        field.setResponder(change);
        return moving(field);
    }
    final void info(String label, String value, int color) {
        texts.add(new Text(Component.literal(label).getVisualOrderText(), 9, at + 5, SkyScopeUi.MUTED));
        String shown = SkyScopeUi.fit(font, value, w - font.width(label) - 30);
        texts.add(new Text(Component.literal(shown).getVisualOrderText(), w - 9 - font.width(shown), at + 5, color));
        at += 16;
    }
    final void note(String text, int color) {
        int y = at + 4;
        for (FormattedCharSequence line : font.split(Component.literal(text), w - 18)) { texts.add(new Text(line, 9, y, color)); y += 10; }
        at = y + 2;
    }
    final void buttons(String[] labels, Runnable[] actions) {
        int gap = 4, each = (w - 18 - gap * (labels.length - 1)) / labels.length;
        for (int i = 0; i < labels.length; i++) moving(new Widgets.Push(x + 9 + i * (each + gap), at + 3, each, 18, labels[i], Widgets.Style.PLAIN, actions[i]));
        at += 26;
    }
    @Override void content(GuiGraphicsExtractor g, int top, int mouseX, int mouseY) {
        for (Group group : groups) SkyScopeUi.box(g, x, top + group.y, w, group.height, 5, SkyScopeUi.SIDE);
        for (Text text : texts) {
            int line = top + text.y;
            if (line > viewY - 10 && line < viewY + viewH) g.text(font, text.line, x + text.x, line, text.color, false);
        }
    }
}
