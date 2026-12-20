package dev.skyscope.ui;

import dev.skyscope.flips.Coins;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.input.KeyEvent;

/** Linking, connection state and the keys. */
final class AccountPage extends FormPage {
    private String code = "", shown = "";
    private Widgets.Field field;
    AccountPage(SkyScopeScreen screen, App app, Font font) { super(screen, app, font); }
    @Override String title() { return "Account"; }
    @Override String subtitle() { return app.linked() ? "This computer is linked to your SkyScope account" : "Link this computer to get flips"; }
    private String state() { return app.linked() + "|" + app.account.status() + "|" + app.feedLabel() + "|" + app.feed.status().accepted(); }
    @Override void rows() {
        shown = state();
        var account = app.account.status();
        var feed = app.feed.status();
        field = null;
        if (!app.linked()) {
            section("Link your account");
            note("1. Sign in at skyscope.dev and open Minecraft.", SkyScopeUi.TEXT);
            note("2. Press “Get a code” and type the six digits here.", SkyScopeUi.TEXT);
            field = field("Code", "Valid for 10 minutes", "123456", code, 6, value -> code = value);
            button("", "", () -> "Link", Widgets.Style.PRIMARY, this::link);
            if (!account.lastError().isBlank()) note(account.lastError(), SkyScopeUi.ROSE);
        }
        section("Connection");
        info("Feed", app.feedLabel(), app.feedColor());
        if (app.linked()) info("Filter profile", account.profile().isBlank() ? "Default" : account.profile(), SkyScopeUi.TEXT);
        info("Flips this session", Coins.full(feed.accepted()) + " shown, " + Coins.full(feed.received()) + " received", SkyScopeUi.TEXT);
        if (!feed.lastError().isBlank() && !"LIVE".equals(feed.state()) && app.linked()) note("Last problem: " + feed.lastError(), SkyScopeUi.AMBER);
        buttons(new String[]{"Reconnect", "Refresh filters"}, new Runnable[]{
                () -> { if (!app.linked()) { app.notice("Link your account first", false); return; } app.feed.forceReconnect(); app.notice("Reconnecting", true); },
                () -> { if (!app.linked()) { app.notice("Link your account first", false); return; } app.account.refresh(); app.notice("Loading your filters", true); }});
        section("Keys");
        info("Open this window", key("key.skyscope.dashboard"), SkyScopeUi.TEXT);
        info("Open the next flip", key("key.skyscope.next_flip"), SkyScopeUi.TEXT);
        info("Open the newest flip", key("key.skyscope.open_newest"), SkyScopeUi.TEXT);
        info("Show the flip list", key("key.skyscope.flip_alert"), SkyScopeUi.TEXT);
        note("Change these, and more, in Options, Controls, Key Binds.", SkyScopeUi.DIM);
        section("Advanced");
        button("Hypixel API key", "Optional", () -> "Open", Widgets.Style.PLAIN, () -> Mc.show(Minecraft.getInstance(), new ApiKeyScreen(screen, app.playerApi, app.linked())));
        info("Version", FabricLoader.getInstance().getModContainer("skyscope").map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("unknown"), SkyScopeUi.MUTED);
    }
    private static String key(String name) {
        var mapping = net.minecraft.client.KeyMapping.get(name);
        return mapping == null || mapping.isUnbound() ? "Not set" : mapping.getTranslatedKeyMessage().getString();
    }
    private void link() {
        if (!code.matches("[0-9]{6}")) { app.notice("The code has six digits", false); return; }
        app.notice("Linking your account", true);
        app.account.link(code, message -> Minecraft.getInstance().execute(() -> app.notice(message, app.linked())));
        code = "";
        if (field != null) field.setValue("");
    }
    @Override void tick() { if (!shown.equals(state()) && (field == null || app.linked())) rebuild(); }
    @Override boolean key(KeyEvent event) {
        if (field == null || !field.isFocused() || !event.isConfirmation()) return false;
        link();
        return true;
    }
}
