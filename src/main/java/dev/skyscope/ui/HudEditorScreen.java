package dev.skyscope.ui;

import dev.skyscope.flips.FlipOpportunity;
import java.time.Instant;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Drag the overlay panels where you want them; the mouse wheel changes their size. */
final class HudEditorScreen extends Screen {
    private final Screen parent;
    private final App app;
    private final List<FlipOpportunity> samples = List.of(sample("Sample Great Flip", 4_000_000, 11_900_000), sample("Sample Flip", 900_000, 2_300_000));
    private int dragging;
    private double grabX, grabY;

    HudEditorScreen(Screen parent, App app) { super(Component.literal("Move the SkyScope HUD")); this.parent = parent; this.app = app; }
    private static FlipOpportunity sample(String name, long price, long worth) {
        long fees = worth / 50, profit = worth - fees - price;
        return new FlipOpportunity("", name, "", price, worth, worth, profit, profit * 100.0 / price, "", "", Instant.now(), 80, 20, fees, 20, 4, 10);
    }
    @Override protected void init() {
        int middle = width / 2, y = height - 30;
        addRenderableWidget(new Widgets.Push(middle - 84, y, 80, 20, "Done", Widgets.Style.PRIMARY, this::onClose));
        addRenderableWidget(new Widgets.Push(middle + 4, y, 80, 20, "Reset", Widgets.Style.PLAIN, () -> {
            UiSettings fresh = new UiSettings(), now = app.ui.get();
            now.statsX = fresh.statsX; now.statsY = fresh.statsY; now.flipsX = fresh.flipsX; now.flipsY = fresh.flipsY; now.hudScalePercent = fresh.hudScalePercent;
            app.ui.changed();
        }));
    }
    private Hud.Box box(boolean stats) {
        UiSettings options = app.ui.get();
        return stats ? Hud.box(options, true, Hud.STATS_WIDTH, Hud.statsHeight(options), width, height)
                : Hud.box(options, false, Hud.FLIPS_WIDTH, Hud.flipsHeight(samples.size()), width, height);
    }
    @Override public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (super.mouseClicked(click, doubled)) return true;
        for (int panel = 1; panel <= 2; panel++) {
            Hud.Box box = box(panel == 1);
            if (!box.contains(click.x(), click.y())) continue;
            dragging = panel; grabX = click.x() - box.x(); grabY = click.y() - box.y();
            return true;
        }
        return false;
    }
    @Override public boolean mouseDragged(MouseButtonEvent click, double dx, double dy) {
        if (dragging == 0) return super.mouseDragged(click, dx, dy);
        boolean stats = dragging == 1;
        Hud.Box box = box(stats);
        UiSettings options = app.ui.get();
        double x = part(click.x() - grabX, width - box.width()), y = part(click.y() - grabY, height - box.height());
        if (stats) { options.statsX = x; options.statsY = y; } else { options.flipsX = x; options.flipsY = y; }
        return true;
    }
    static double part(double at, int screenMinusPanel) { return screenMinusPanel <= 8 ? 0 : Math.clamp((at - 4) / (screenMinusPanel - 8), 0, 1); }
    @Override public boolean mouseReleased(MouseButtonEvent click) {
        if (dragging != 0) { dragging = 0; app.ui.changed(); }
        return super.mouseReleased(click);
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        UiSettings options = app.ui.get();
        options.hudScalePercent = Math.clamp(options.hudScalePercent + (int) Math.signum(vertical) * 5, 50, 200);
        app.ui.changed();
        return true;
    }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { g.fill(0, 0, width, height, 0x70060910); }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        Hud.stats(g, font, app, box(true));
        Hud.flips(g, font, app, box(false), samples, null);
        for (int panel = 1; panel <= 2; panel++) {
            Hud.Box box = box(panel == 1);
            g.outline(box.x() - 2, box.y() - 2, box.width() + 4, box.height() + 4, dragging == panel || box.contains(mouseX, mouseY) ? SkyScopeUi.SKY : 0xFF3A4761);
        }
        SkyScopeUi.center(g, font, "Drag a panel to move it. Scroll to change the size (" + app.ui.get().hudScalePercent + "%).", width / 2, height - 44, SkyScopeUi.TEXT);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }
    @Override public void onClose() { app.ui.changed(); Mc.show(minecraft, parent); }
    @Override public boolean isPauseScreen() { return false; }
}
