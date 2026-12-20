package dev.skyscope.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The few Minecraft calls that differ between supported versions. Every other source file is identical in all of them. */
public final class Mc {
    private Mc() {}
    public static Screen screen(Minecraft client) { return client.screen; }
    public static void show(Minecraft client, Screen screen) { client.setScreen(screen); }
    /** Prints a line only this player sees. Ignored while no world is open. */
    public static void chat(Component line) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && client.gui != null) client.gui.getChat().addClientSystemMessage(line);
    }
    static void clearChat() { Minecraft.getInstance().gui.getChat().clearMessages(true); }
    static boolean isBed(ItemStack stack) { return stack.getItem() == Items.RED_BED; }
    static boolean isGreenButton(ItemStack stack) {
        return stack.getItem() == Items.LIME_TERRACOTTA || stack.getItem() == Items.GREEN_TERRACOTTA
                || stack.getItem() == Items.LIME_WOOL || stack.getItem() == Items.GREEN_WOOL;
    }
}
