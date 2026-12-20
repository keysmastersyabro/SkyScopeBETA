package dev.skyscope.ui;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/** One page of the SkyScope window: a heading, optional fixed controls and one scrolling area. */
abstract class Page {
    static final int HEAD = 30;
    final SkyScopeScreen screen; final App app; final Font font;
    int x, y, w, h, viewY, viewH, scroll, contentHeight;
    private record Placed(AbstractWidget widget, int baseY) {}
    private final List<AbstractWidget> fixed = new ArrayList<>();
    private final List<Placed> moving = new ArrayList<>();

    Page(SkyScopeScreen screen, App app, Font font) { this.screen = screen; this.app = app; this.font = font; }
    abstract String title();
    abstract String subtitle();
    /** Adds the controls for the current size. Typed text must be kept in fields of the page, not in the controls. */
    abstract void build();
    /** Draws inside the scrolling area; {@code top} already includes the scroll position. */
    abstract void content(GuiGraphicsExtractor g, int top, int mouseX, int mouseY);
    void over(GuiGraphicsExtractor g, int mouseX, int mouseY) {}
    boolean click(MouseButtonEvent click, boolean doubled) { return false; }
    boolean key(KeyEvent event) { return false; }
    void tick() {}

    final void layout(int x, int y, int w, int h) {
        this.x = x; this.y = y; this.w = w; this.h = h;
        viewY = y + HEAD; viewH = h - HEAD; contentHeight = 0;
        fixed.clear(); moving.clear();
        build();
        scroll = SkyScopeUi.scroll(scroll, contentHeight, viewH);
    }
    final <T extends AbstractWidget> T fixed(T widget) { fixed.add(widget); screen.include(widget); return widget; }
    /** Adds a control to the scrolling area. Its y counts from the top of the content. */
    final <T extends AbstractWidget> T moving(T widget) { moving.add(new Placed(widget, widget.getY())); screen.include(widget); return widget; }
    final void rebuild() { screen.rebuild(); }
    final boolean inView(double mouseX, double mouseY) { return mouseX >= x && mouseX < x + w && mouseY >= viewY && mouseY < viewY + viewH; }
    final void scrollBy(double lines) { scroll = SkyScopeUi.scroll(scroll - (int) Math.round(lines * 18), contentHeight, viewH); }
    /** Controls scrolled out of sight must not react to the mouse. */
    final void hideMoving(boolean hide) { for (Placed placed : moving) placed.widget.visible = !hide && shown(placed); }
    private boolean shown(Placed placed) {
        int top = placed.baseY - scroll;
        return top + placed.widget.getHeight() > -6 && top < viewH + 6;
    }
    final void reveal(AbstractWidget widget) {
        for (Placed placed : moving) if (placed.widget == widget) {
            if (placed.baseY - scroll < 4) scroll = SkyScopeUi.scroll(placed.baseY - 12, contentHeight, viewH);
            else if (placed.baseY + widget.getHeight() - scroll > viewH - 4) scroll = SkyScopeUi.scroll(placed.baseY + widget.getHeight() + 12 - viewH, contentHeight, viewH);
        }
    }

    final void extract(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.text(font, title(), x, y + 2, SkyScopeUi.TEXT, true);
        SkyScopeUi.text(g, font, subtitle(), x, y + 14, w, SkyScopeUi.DIM);
        scroll = SkyScopeUi.scroll(scroll, contentHeight, viewH);
        boolean inside = inView(mouseX, mouseY);
        int seenX = inside ? mouseX : -1_000, seenY = inside ? mouseY : -1_000;
        g.enableScissor(x - 2, viewY, x + w + 2, viewY + viewH);
        content(g, viewY - scroll, seenX, seenY);
        for (Placed placed : moving) {
            placed.widget.setY(viewY + placed.baseY - scroll);
            placed.widget.visible = shown(placed);
            placed.widget.extractRenderState(g, seenX, seenY, delta);
        }
        g.disableScissor();
        SkyScopeUi.scrollbar(g, x + w + 3, viewY, viewH, scroll, contentHeight);
        for (AbstractWidget widget : fixed) widget.extractRenderState(g, mouseX, mouseY, delta);
        over(g, mouseX, mouseY);
    }
}
