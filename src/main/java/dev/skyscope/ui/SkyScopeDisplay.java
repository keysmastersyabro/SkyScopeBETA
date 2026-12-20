package dev.skyscope.ui;

import dev.skyscope.flips.FlipTier;
import net.minecraft.client.Minecraft;

/** What the mod entry point needs from the package-private screens. */
public final class SkyScopeDisplay {
    private SkyScopeDisplay() {}
    public static void register(App app) { Hud.register(app); AuctionHelper.register(app); }
    public static void editHud(App app) { Minecraft client = Minecraft.getInstance(); client.execute(() -> Mc.show(client, new HudEditorScreen(null, app))); }
    public static void openApiKey(App app) { Minecraft client = Minecraft.getInstance(); client.execute(() -> Mc.show(client, new ApiKeyScreen(null, app.playerApi, app.linked()))); }
    public static void testSound(App app) { FlipSounds.play(app.ui.get().sound(FlipTier.GREAT), app.ui.get().volumePercent); }
}
