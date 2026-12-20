package dev.skyscope.ui;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/**
 * BED-aware Quick Buy controls for Hypixel's real BIN screens.
 * One physical click maps to at most one ordinary container action after local validation.
 */
public final class QuickBuyOverlay {
    static final int BUY_SLOT = 31;
    static final int CONFIRM_SLOT = 11;
    private static final QuickBuySession SESSION = new QuickBuySession();
    private static int lastClickContainer = -1, lastClickSlot = -1;
    private static Stage lastClickStage = Stage.UNRELATED;
    private static long lastClickNanos;
    static final long CLICK_GUARD_NANOS = 120_000_000L;

    private QuickBuyOverlay() {}

    public static void register(QuickBuySettingsManager settings) {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof ContainerScreen container) || !isAuctionShape(container)) return;

            Bounds bounds = layout(width, height);

            // This transparent target deliberately covers the screen, matching the no-mouse-travel
            // interaction users expect. It is active only for a validated BED/buy/confirm state.
            AbstractWidget clickAnywhere = new AbstractWidget(0, 0, width, height, Component.empty()) {
                @Override protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {}
                @Override protected void updateWidgetNarration(NarrationElementOutput output) {}
                @Override public void onClick(MouseButtonEvent click, boolean fromScreen) {
                    QuickBuyOverlay.click(client, container, settings);
                }
                @Override protected boolean isValidClickButton(MouseButtonInfo mouse) { return mouse.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT; }
            };
            var banner = new Widgets.Push(bounds.x(), bounds.y(), bounds.width(), bounds.height(), () -> action(container).label(),
                    Widgets.Style.PRIMARY, () -> click(client, container, settings));

            Screens.getWidgets(screen).add(clickAnywhere);
            Screens.getWidgets(screen).add(banner);
            updateWidgets(container, banner, clickAnywhere, settings);
            ScreenEvents.afterTick(screen).register(current -> updateWidgets(container, banner, clickAnywhere, settings));
        });
    }

    private static void updateWidgets(ContainerScreen container, AbstractWidget banner, AbstractWidget clickAnywhere,
                                      QuickBuySettingsManager settings) {
        Action current = action(container);
        SESSION.observe(container.getMenu().containerId, current.stage(), System.nanoTime());
        boolean auctionPhase = current.stage() != Stage.UNRELATED;
        boolean enabled = settings.settings().enabled() && auctionPhase;
        boolean clickable = enabled && current.clickable();
        // Off means off: nothing covers Hypixel's menu until the player turns Quick Buy on.
        banner.visible = enabled;
        banner.active = clickable;
        clickAnywhere.visible = enabled;
        clickAnywhere.active = clickable;
    }

    private static void click(Minecraft client, ContainerScreen container, QuickBuySettingsManager settings) {
        if (!settings.settings().enabled() || Mc.screen(client) != container || client.player == null || client.gameMode == null) return;
        Action current = action(container);
        if (!current.clickable()) return;
        if (!allowPhysicalClick(container.getMenu().containerId, current.slot(), current.stage(), System.nanoTime())) return;
        client.gameMode.handleContainerInput(container.getMenu().containerId, current.slot(), 0, ContainerInput.PICKUP, client.player);
        SESSION.clicked(current.stage(), System.nanoTime());
    }

    /** Automatic actions additionally require a validated, session-bound purchase intent. */
    static CompanionClickResult autoClick(Minecraft client, QuickBuySettingsManager settings,
                                          AutoBuyTargetGuard target,
                                          java.util.function.Supplier<String> accountSession) {
        if (!settings.settings().enabled() || !settings.settings().autoBuyEnabled())
            return new CompanionClickResult(false, "DISABLED", "Java Auto Buy is disabled.");
        if (target == null || !target.active())
            return new CompanionClickResult(false, "NO_TARGET", "No accepted purchase target.");
        Screen screen = Mc.screen(client);
        if (!(screen instanceof ContainerScreen container) || !isAuctionShape(container)
                || client.player == null || client.gameMode == null)
            return new CompanionClickResult(false, "UNRELATED", "No validated BIN purchase screen is open.");
        Action current = action(container);
        if (!current.clickable())
            return new CompanionClickResult(false, current.stage().name(), current.label());
        long now = System.nanoTime();
        Object connection = client.getConnection();
        String account = accountSession.get();
        var result = target.click(AuctionPurchaseScreen.read(container, current.slot()),
                AutoBuyTargetGuard.Phase.valueOf(current.stage().name()), connection, account,
                java.time.Instant.now(), now, () -> {
                    if (Mc.screen(client) != container || client.getConnection() != connection
                            || !account.equals(accountSession.get()) || !settings.settings().enabled()
                            || !settings.settings().autoBuyEnabled()) return false;
                    if (!allowPhysicalClick(container.getMenu().containerId, current.slot(), current.stage(), now)) return false;
                    client.gameMode.handleContainerInput(container.getMenu().containerId, current.slot(), 0,
                            ContainerInput.PICKUP, client.player);
                    SESSION.clicked(current.stage(), now);
                    return true;
                });
        return new CompanionClickResult(result == AutoBuyTargetGuard.Result.CLICKED,
                result.name(), current.label());
    }

    static CompanionState autoState(Minecraft client, QuickBuySettingsManager settings) {
        if (!settings.settings().enabled() || !settings.settings().autoBuyEnabled())
            return new CompanionState("DISABLED", "Java Auto Buy is disabled.", false);
        if (!(Mc.screen(client) instanceof ContainerScreen container) || !isAuctionShape(container))
            return new CompanionState("READY_TO_OPEN", "Ready for an accepted flip.", true);
        Action current = action(container);
        return new CompanionState(current.stage().name(), current.label(), current.clickable());
    }

    /** Prevents the overlapping visible banner/full-screen target from sending two packets for one physical click. */
    static synchronized boolean allowPhysicalClick(int containerId, int slot, Stage stage, long nowNanos) {
        boolean sameAction = containerId == lastClickContainer && slot == lastClickSlot && stage == lastClickStage;
        if (sameAction && nowNanos - lastClickNanos >= 0 && nowNanos - lastClickNanos < CLICK_GUARD_NANOS) return false;
        lastClickContainer = containerId; lastClickSlot = slot; lastClickStage = stage; lastClickNanos = nowNanos;
        return true;
    }

    static synchronized void resetClickGuard() {
        lastClickContainer = -1; lastClickSlot = -1; lastClickStage = Stage.UNRELATED; lastClickNanos = 0;
        SESSION.reset();
    }
    public static QuickBuySession.Snapshot sessionStatus() { return SESSION.snapshot(System.nanoTime()); }

    static boolean isAuctionShape(ContainerScreen screen) {
        int size = screen.getMenu().getContainer().getContainerSize();
        String title = screen.getTitle().getString().strip();
        return (title.equals("BIN Auction View") && size == 54)
                || (title.equals("Confirm Purchase") && size == 27);
    }

    static Action action(ContainerScreen screen) {
        ChestMenu menu = screen.getMenu();
        String title = screen.getTitle().getString();
        int size = menu.getContainer().getContainerSize();
        if (title.strip().equals("BIN Auction View") && size == 54) {
            ItemStack stack = menu.getContainer().getItem(BUY_SLOT);
            String name = stack.isEmpty() ? "" : stack.getHoverName().getString();
            return classify(title, size, name, !stack.isEmpty() && Mc.isBed(stack));
        }
        if (title.strip().equals("Confirm Purchase") && size == 27) {
            ItemStack stack = menu.getContainer().getItem(CONFIRM_SLOT);
            String name = stack.isEmpty() ? "" : stack.getHoverName().getString();
            return classify(title, size, name, false, isPositiveConfirmationItem(stack));
        }
        return Action.UNRELATED;
    }

    /** Pure state classifier kept separate so every auction phase can be regression tested. */
    static Action classify(String title, int size, String actionName, boolean redBed,
                           boolean positiveConfirmationItem) {
        String name = actionName == null ? "" : actionName.strip();
        String exactTitle = title == null ? "" : title.strip();
        if (exactTitle.equals("BIN Auction View") && size == 54) {
            if (redBed) return new Action(BUY_SLOT, "BED PHASE: click anywhere to try again", true, Stage.WAITING);
            if (name.equals("Buy Item Right Now"))
                return new Action(BUY_SLOT, "Click anywhere to buy", true, Stage.BUYING);
            if (name.equals("Collect Auction"))
                return new Action(BUY_SLOT, "Already sold", false, Stage.UNAVAILABLE);
            return new Action(BUY_SLOT, "Loading…", false, Stage.LOADING);
        }
        if (exactTitle.equals("Confirm Purchase") && size == 27) {
            if (positiveConfirmationItem && isPositiveConfirmationLabel(name))
                return new Action(CONFIRM_SLOT, "Click anywhere to confirm", true, Stage.CONFIRMING);
            return new Action(CONFIRM_SLOT, "Loading…", false, Stage.LOADING);
        }
        return Action.UNRELATED;
    }

    static Action classify(String title, int size, String actionName, boolean redBed) {
        return classify(title, size, actionName, redBed, false);
    }

    private static boolean isPositiveConfirmationItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return Mc.isGreenButton(stack);
    }

    private static boolean isPositiveConfirmationLabel(String value) {
        String normalized = value == null ? "" : value.replaceAll("§.", "")
                .strip().toLowerCase(java.util.Locale.ROOT);
        return java.util.Set.of("confirm", "confirm purchase", "yes", "green stained clay",
                "green terracotta", "lime stained clay", "lime terracotta").contains(normalized);
    }

    /** A slim bar above the menu, clear of every slot; at the top edge when there is no room above. */
    static Bounds layout(int screenWidth, int screenHeight) {
        int width = Math.max(1, Math.min(240, screenWidth - 8)), height = 20;
        int menuTop = (screenHeight - 222) / 2;
        return new Bounds((screenWidth - width) / 2, Math.clamp(menuTop - height - 4, 2, Math.max(2, screenHeight - height)), width, height);
    }

    enum Stage { WAITING, BUYING, CONFIRMING, LOADING, UNAVAILABLE, UNRELATED }
    record Bounds(int x, int y, int width, int height) {
        boolean contains(int px, int py) { return px >= x && px < x + width && py >= y && py < y + height; }
    }
    record Action(int slot, String label, boolean clickable, Stage stage) {
        private static final Action UNRELATED = new Action(-1, "", false, Stage.UNRELATED);
    }
    record CompanionState(String stage, String message, boolean clickable) {}
    record CompanionClickResult(boolean acted, String stage, String message) {}
}
