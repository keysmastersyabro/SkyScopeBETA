package dev.skyscope.ui;

import dev.skyscope.hosted.PlayerApiPreApi;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** Masked entry for the player's own Hypixel developer key. Paste with Ctrl+V. */
public final class ApiKeyScreen extends Screen {
    private final Screen parent;
    private final PlayerApiPreApi api;
    private final boolean linked;
    private Widgets.Field input;
    private String message = "";
    public ApiKeyScreen(Screen parent, PlayerApiPreApi api, boolean linked) {
        super(Component.literal("Hypixel API key"));
        this.parent = parent; this.api = api; this.linked = linked;
    }
    private int left, top, panelWidth;
    @Override protected void init() {
        String typed = input == null ? "" : input.getValue();
        panelWidth = Math.min(400, width - 12); left = (width - panelWidth) / 2; top = Math.max(4, height / 2 - 96);
        int x = left + 14, w = panelWidth - 28, q = (w - 12) / 4, by = top + 136;
        input = new Widgets.Field(font, x, top + 110, w, 20, "Hypixel API key", api.hasKey() ? api.maskedKey() : "Paste your key (Ctrl+V)", 128);
        input.addFormatter((text, offset) -> FormattedCharSequence.forward("*".repeat(text.length()), Style.EMPTY));
        input.setValue(typed);
        addRenderableWidget(input);
        addRenderableWidget(new Widgets.Push(x, by, q, 18, "Save", Widgets.Style.PRIMARY, this::save));
        addRenderableWidget(new Widgets.Push(x + q + 4, by, q, 18, "Test", Widgets.Style.PLAIN, this::validate));
        addRenderableWidget(new Widgets.Push(x + 2 * (q + 4), by, q, 18, "Remove", Widgets.Style.DANGER, () -> { api.clearKey(); input.setValue(""); message = api.lastMessage(); }));
        addRenderableWidget(new Widgets.Push(x + 3 * (q + 4), by, w - 3 * (q + 4), 18, "Back", Widgets.Style.PLAIN, this::onClose));
        setInitialFocus(input);
    }
    private boolean save() {
        if (input.getValue().isBlank()) { message = api.hasKey() ? message : "Paste a key first."; return api.hasKey(); }
        if (api.setKey(input.getValue())) { input.setValue(""); message = api.lastMessage(); return true; }
        message = "That is not a Hypixel key (expected 8-4-4-4-12 hexadecimal). Nothing was saved.";
        return false;
    }
    private void validate() {
        if (!save() && !api.hasKey()) return;
        message = "Testing...";
        var client = minecraft;
        api.validateAsync(client.getUser().getProfileId().toString(), result -> client.execute(() -> message = switch (result) {
            case VALID -> "Valid: Hypixel accepted the key. PreAPI is on.";
            case INVALID -> "Invalid: Hypixel rejected the key (403). Create a new one at developer.hypixel.net.";
            case RATE_LIMITED -> "Rate limited: wait a little and test again.";
            case NO_KEY -> "Enter a key first.";
            case ERROR -> "Could not complete the test: " + api.lastMessage();
        }));
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        SkyScopeUi.bordered(g, left, top, panelWidth, 190, 8, SkyScopeUi.PANEL, SkyScopeUi.LINE);
        int x = left + 14, w = panelWidth - 28, y = top + 12;
        g.text(font, "Hypixel API key (optional)", x, y, SkyScopeUi.TEXT, true);
        y = wrap(g, "Your own key stays on this computer, encrypted, and is only sent to Hypixel. It finds listings early; the auction IDs go to SkyScope and flips reach everyone.", x, y + 16, w, SkyScopeUi.MUTED);
        y = wrap(g, "Status: " + api.statusText() + (api.hasKey() ? " (" + api.maskedKey() + ")" : ""), x, y + 5, w, SkyScopeUi.SKY);
        if (!linked) wrap(g, "Link your account first so finds can be shared.", x, y + 2, w, SkyScopeUi.AMBER);
        if (!message.isEmpty()) wrap(g, message, x, top + 162, w, SkyScopeUi.TEXT);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }
    private int wrap(GuiGraphicsExtractor g, String text, int x, int y, int w, int color) {
        for (var line : font.split(Component.literal(text), w)) { g.text(font, line, x, y, color, false); y += 10; }
        return y;
    }
    @Override public void onClose() { Mc.show(minecraft, parent); }
    @Override public boolean isPauseScreen() { return false; }
}
