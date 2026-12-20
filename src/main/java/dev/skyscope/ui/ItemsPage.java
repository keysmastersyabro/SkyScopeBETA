package dev.skyscope.ui;

import dev.skyscope.flips.FlipSettings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/** The blocked list and the "only these" list. */
final class ItemsPage extends Page {
    private record Chip(String value, String label, int x, int y, int width) {}
    private boolean blocked = true;
    private String typed = "";
    private Widgets.Field field;
    private List<String> shown = null;
    private final List<Chip> chips = new ArrayList<>();

    ItemsPage(SkyScopeScreen screen, App app, Font font) { super(screen, app, font); }
    @Override String title() { return blocked ? "Blocked items" : "Only these items"; }
    @Override String subtitle() { return blocked ? "Flips with one of these words in the name never show up" : list().isEmpty() ? "Empty: every item can show up" : "Only flips with one of these words show up"; }
    private List<String> list() { FlipSettings s = app.inbox.settings(); return blocked ? s.excludeKeywords() : s.includeKeywords(); }
    @Override void build() {
        int half = (w - 4) / 2, at = y + HEAD;
        fixed(new Widgets.Push(x, at, half, 18, () -> "Blocked (" + app.inbox.settings().excludeKeywords().size() + ")", blocked ? Widgets.Style.PRIMARY : Widgets.Style.PLAIN, () -> { blocked = true; scroll = 0; rebuild(); }));
        fixed(new Widgets.Push(x + half + 4, at, w - half - 4, 18, () -> "Only these (" + app.inbox.settings().includeKeywords().size() + ")", blocked ? Widgets.Style.PLAIN : Widgets.Style.PRIMARY, () -> { blocked = false; scroll = 0; rebuild(); }));
        String kept = typed;
        field = fixed(new Widgets.Field(font, x, at + 24, w - 58, 18, "Item name", "Item name, for example hyperion", 400));
        field.setValue(kept);
        field.setResponder(value -> typed = value);
        fixed(new Widgets.Push(x + w - 54, at + 24, 54, 18, "Add", Widgets.Style.PRIMARY, this::add));
        viewY = at + 50; viewH = h - HEAD - 50;
        shown = null;
        arrange();
    }
    private void add() {
        if (typed.isBlank()) { app.notice("Type an item name first", false); return; }
        String message = app.addToList(blocked, typed);
        app.notice(message, message.startsWith("Added"));
        if (message.startsWith("Added")) field.setValue("");
    }
    private void arrange() {
        List<String> now = list();
        if (now.equals(shown)) return;
        shown = now; chips.clear();
        int cx = 0, cy = 0;
        for (String value : now) {
            String label = SkyScopeUi.fit(font, value.replace('_', ' '), w - 30);
            int width = font.width(label) + 26;
            if (cx > 0 && cx + width > w) { cx = 0; cy += 22; }
            chips.add(new Chip(value, label, cx, cy, width));
            cx += width + 5;
        }
        contentHeight = chips.isEmpty() ? 0 : cy + 20;
    }
    @Override void tick() { arrange(); }
    @Override void content(GuiGraphicsExtractor g, int top, int mouseX, int mouseY) {
        arrange();
        if (chips.isEmpty()) SkyScopeUi.center(g, font, SkyScopeUi.fit(font, blocked ? "Nothing is blocked" : "No limit: all items are allowed", w), x + w / 2, viewY + viewH / 2 - 8, SkyScopeUi.DIM);
        for (Chip chip : chips) {
            int cx = x + chip.x, cy = top + chip.y;
            if (cy > viewY + viewH || cy + 18 < viewY) continue;
            boolean hover = mouseX >= cx && mouseX < cx + chip.width && mouseY >= cy && mouseY < cy + 18;
            SkyScopeUi.box(g, cx, cy, chip.width, 18, 6, hover ? (blocked ? 0xFF4A2230 : SkyScopeUi.RAISED_HOVER) : SkyScopeUi.RAISED);
            g.text(font, chip.label, cx + 8, cy + 5, SkyScopeUi.TEXT, false);
            g.text(font, "×", cx + chip.width - 12, cy + 5, hover ? SkyScopeUi.ROSE : SkyScopeUi.DIM, false);
        }
    }
    @Override boolean click(MouseButtonEvent click, boolean doubled) {
        if (!inView(click.x(), click.y())) return false;
        for (Chip chip : chips) {
            double px = click.x() - x - chip.x, py = click.y() - viewY + scroll - chip.y;
            if (px < 0 || px >= chip.width || py < 0 || py >= 18) continue;
            List<String> left = new ArrayList<>(list());
            left.remove(chip.value);
            app.setList(blocked, left);
            app.notice("Removed " + chip.label, true);
            arrange();
            return true;
        }
        return false;
    }
    @Override boolean key(KeyEvent event) {
        if (!field.isFocused() || !event.isConfirmation()) return false;
        add();
        return true;
    }
}
