package dev.skyscope.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Plays the chosen alert sound through the game's normal UI sound channel. */
final class FlipSounds {
    private FlipSounds() {}
    static void play(UiSettings.Sound sound, int volumePercent) {
        if (sound == null || sound == UiSettings.Sound.OFF || volumePercent <= 0) return;
        SoundEvent event = switch (sound) {
            case PLING -> SoundEvents.NOTE_BLOCK_PLING.value();
            case BELL -> SoundEvents.NOTE_BLOCK_BELL.value();
            case CHIME -> SoundEvents.NOTE_BLOCK_CHIME.value();
            case LEVEL_UP -> SoundEvents.PLAYER_LEVELUP;
            case FANFARE -> SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
            default -> SoundEvents.EXPERIENCE_ORB_PICKUP;
        };
        float pitch = switch (sound) { case PLING -> 1.6f; case ORB -> 1.1f; case LEVEL_UP -> 1.3f; default -> 1f; };
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volumePercent / 100f));
    }
    static String name(UiSettings.Sound sound) {
        return switch (sound) { case OFF -> "Off"; case PLING -> "Pling"; case BELL -> "Bell"; case CHIME -> "Chime"; case ORB -> "Orb"; case LEVEL_UP -> "Level up"; case FANFARE -> "Fanfare"; };
    }
}
