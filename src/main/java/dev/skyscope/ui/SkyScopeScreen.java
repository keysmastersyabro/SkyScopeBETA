package dev.skyscope.ui;

import dev.skyscope.flips.Coins;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The SkyScope window: a menu on the left and one page on the right. */
public final class SkyScopeScreen extends Screen {
    public enum Tab {
        FLIPS("Flips"), PROFIT("Profit"), FILTERS("Filters"), ITEMS("Items"), ALERTS("Alerts"), HUD("HUD"), BUYING("Buying"), ACCOUNT("Account");
        final String label;
        Tab(String label) { this.label = label; }
    }
    private static Tab lastTab = Tab.FLIPS;
    private final Screen parent;
    private final App app;
    private final Map<Tab, Page> pages = new EnumMap<>(Tab.class);
    private Tab tab;
    private int left, top, panelWidth, panelHeight, side;

    /** @param tab the page to open, or null for the page used last */
    SkyScopeScreen(Screen parent, App app, Tab tab) {
        super(Component.literal("SkyScope"));
        this.parent = parent; this.app = app; this.tab = tab != null ? tab : app.linked() ? lastTab : Tab.ACCOUNT;
    }
    Tab tab() { return tab; }
    Page page() {
        return pages.computeIfAbsent(tab, key -> switch (key) {
            case FLIPS -> new FlipsPage(this, app, font); case PROFIT -> new ProfitPage(this, app, font);
            case FILTERS -> new FiltersPage(this, app, font); case ITEMS -> new ItemsPage(this, app, font);
            case ALERTS -> new SettingsPages.Alerts(this, app, font); case HUD -> new SettingsPages.HudOptions(this, app, font);
            case BUYING -> new SettingsPages.Buying(this, app, font); case ACCOUNT -> new AccountPage(this, app, font);
        });
    }
    void select(Tab value) { tab = value; lastTab = value; rebuild(); }
    void include(AbstractWidget widget) { addWidget(widget); }
    void rebuild() { rebuildWidgets(); }
    void focus(AbstractWidget widget) { setFocused(widget); }

    @Override protected void init() {
        panelWidth = Math.min(660, width - 12); panelHeight = Math.min(400, height - 12);
        left = (width - panelWidth) / 2; top = (height - panelHeight) / 2;
        side = panelWidth < 420 ? 62 : 92;
        int step = Math.clamp((panelHeight - 34 - 50) / Tab.values().length, 14, 21), y = top + 34;
        for (Tab value : Tab.values()) {
            addWidget(new Item(left + 6, y, side - 12, step - 2, value));
            y += step;
        }
        int margin = panelWidth < 420 ? 8 : 14;
        page().layout(left + side + margin, top + 10, panelWidth - side - margin * 2 - 2, panelHeight - 20);
    }
    @Override protected void setInitialFocus() {}

    @Override public void tick() { page().tick(); }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        SkyScopeUi.box(g, left + 2, top + 4, panelWidth, panelHeight, 8, 0x50000000);
        SkyScopeUi.bordered(g, left, top, panelWidth, panelHeight, 8, SkyScopeUi.PANEL, SkyScopeUi.LINE);
        SkyScopeUi.box(g, left + 1, top + 1, side, panelHeight - 2, 7, SkyScopeUi.SIDE);
        g.fill(left + side, top + 1, left + side + 1, top + panelHeight - 1, SkyScopeUi.LINE);
        if (side > 70) SkyScopeUi.dot(g, left + 12, top + 14, SkyScopeUi.SKY);
        g.text(font, "SkyScope", left + (side > 70 ? 22 : 9), top + 13, SkyScopeUi.TEXT, true);
        for (GuiEventListener child : children()) if (child instanceof Item item) item.extractRenderState(g, mouseX, mouseY, delta);
        int x = left + (side > 70 ? 12 : 7), bottom = top + panelHeight, room = side - 14;
        if (panelHeight >= 220) {
            long until = app.untilNextFlips();
            SkyScopeUi.dot(g, x, bottom - 38, app.feedColor());
            SkyScopeUi.text(g, font, app.feedLabel(), x + 10, bottom - 39, room - 10, SkyScopeUi.TEXT);
            if (until >= 0 && app.linked()) SkyScopeUi.text(g, font, (side > 70 ? "Next in " : "In ") + (until + 999) / 1_000 + "s", x, bottom - 27, room, SkyScopeUi.MUTED);
            var session = app.ledger.session();
            if (session.sold() > 0) SkyScopeUi.text(g, font, Coins.signed(session.profit()), x, bottom - 15, room, SkyScopeUi.profit(session.profit()));
        }
        page().extract(g, mouseX, mouseY, delta);
        super.extractRenderState(g, mouseX, mouseY, delta);
        String notice = app.notice();
        if (!notice.isEmpty()) {
            int most = panelWidth - side - 16, wide = Math.min(most, font.width(notice) + 24);
            Hud.notice(g, font, notice, app.noticeGood(), left + panelWidth - 8 - wide / 2, top + 7, most);
        }
    }
    @Override public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        Page page = page();
        boolean outside = !page.inView(click.x(), click.y());
        page.hideMoving(outside);
        boolean used = super.mouseClicked(click, doubled);
        if (!used) { setFocused(null); used = page.click(click, doubled); }
        return used;
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        page().scrollBy(vertical);
        return true;
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if (page().key(event)) return true;
        boolean used = super.keyPressed(event);
        if (getFocused() instanceof AbstractWidget widget) page().reveal(widget);
        return used;
    }
    @Override public void onClose() { Mc.show(minecraft, parent); }
    @Override public boolean isPauseScreen() { return false; }

    /** A menu entry. */
    private final class Item extends AbstractWidget {
        private final Tab value;
        Item(int x, int y, int w, int h, Tab value) { super(x, y, w, h, Component.literal(value.label)); this.value = value; }
        @Override public void onClick(MouseButtonEvent click, boolean doubled) { select(value); }
        @Override public boolean keyPressed(KeyEvent event) {
            if (!event.isSelection()) return false;
            select(value);
            return true;
        }
        @Override protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output) { defaultButtonNarrationText(output); }
        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            boolean chosen = value == tab;
            if (chosen || isHoveredOrFocused()) SkyScopeUi.box(g, getX(), getY(), width, height, 4, chosen ? SkyScopeUi.SELECTED : SkyScopeUi.RAISED);
            if (chosen) SkyScopeUi.box(g, getX(), getY() + 3, 2, height - 6, 1, SkyScopeUi.SKY);
            g.text(font, value.label, getX() + 8, getY() + (height - 8) / 2, chosen ? SkyScopeUi.TEXT : SkyScopeUi.MUTED, false);
        }
    }
}
