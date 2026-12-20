package dev.skyscope.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The few Minecraft calls that differ between supported versions. Every other source file is identical in all of them. */
public final class Mc {
    private Mc() {}
    public static Screen screen(Minecraft client) { return client.gui.screen(); }
    public static void show(Minecraft client, Screen screen) { client.gui.setScreen(screen); }
    /** Prints a line only this player sees. Ignored while no world is open. */
    public static void chat(Component line) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && client.gui != null) client.gui.hud.getChat().addClientSystemMessage(line);
    }
    static void clearChat() { Minecraft.getInstance().gui.hud.getChat().clearMessages(true); }
    static boolean isBed(ItemStack stack) { return stack.getItem() == Items.BED.pick(DyeColor.RED); }
    static boolean isGreenButton(ItemStack stack) {
        return stack.getItem() == Items.DYED_TERRACOTTA.pick(DyeColor.LIME) || stack.getItem() == Items.DYED_TERRACOTTA.pick(DyeColor.GREEN)
                || stack.getItem() == Items.WOOL.pick(DyeColor.LIME) || stack.getItem() == Items.WOOL.pick(DyeColor.GREEN);
    }
}
