package dev.skyscope.ui;

import dev.skyscope.flips.FlipOpportunity;
import dev.skyscope.flips.FlipTier;

/**
 * Display, sound and helper preferences. A plain mutable object on purpose: a setting added in a later version is
 * missing from older files and simply keeps its default here.
 */
public final class UiSettings {
    public enum Sound { OFF, PLING, BELL, CHIME, ORB, LEVEL_UP, FANFARE;
        public Sound next() { return values()[(ordinal() + 1) % values().length]; } }

    public boolean hudStats = true, hudFlips = true, hudSkyblockOnly = true;
    public boolean hudTimer = true, hudProfit = true, hudPurse = true, hudListings = true;
    public int hudFlipCount = 4, hudFlipSeconds = 45, hudScalePercent = 100, hudOpacityPercent = 80;
    /** Position inside the free screen area: 0 = left/top, 1 = right/bottom. It survives any window size. A negative flipsX means "under the status panel", clear of the SkyBlock sidebar. */
    public double statsX = 0, statsY = 0.02, flipsX = -1, flipsY = 0;

    public boolean sounds = true;
    public int volumePercent = 60;
    public Sound soundNormal = Sound.ORB, soundGood = Sound.PLING, soundGreat = Sound.LEVEL_UP, soundInsane = Sound.FANFARE;
    public Sound soundSold = Sound.CHIME;
    public long tierGood = 1_000_000, tierGreat = 5_000_000, tierInsane = 25_000_000;
    public FlipTier alertFrom = FlipTier.NORMAL;
    public boolean quietUnaffordable = false;
    public int chatBurst = 5;
    public boolean chatCountdown = false;

    public boolean chatTrades = true;
    public boolean itemPrices = true, itemPricesExact = false;

    public boolean auctionPanel = true, relistHelper = true;
    public int relistUndercutPercent = 1;

    public UiSettings validated() {
        hudFlipCount = Math.clamp(hudFlipCount, 1, 8); hudFlipSeconds = Math.clamp(hudFlipSeconds, 10, 180);
        hudScalePercent = Math.clamp(hudScalePercent, 50, 200); hudOpacityPercent = Math.clamp(hudOpacityPercent, 0, 100);
        statsX = unit(statsX, 0); statsY = unit(statsY, 0.02); flipsX = flipsX < 0 ? -1 : unit(flipsX, -1); flipsY = unit(flipsY, 0);
        volumePercent = Math.clamp(volumePercent, 0, 100);
        soundNormal = or(soundNormal, Sound.ORB); soundGood = or(soundGood, Sound.PLING);
        soundGreat = or(soundGreat, Sound.LEVEL_UP); soundInsane = or(soundInsane, Sound.FANFARE);
        soundSold = or(soundSold, Sound.CHIME);
        tierGood = Math.max(1, tierGood); tierGreat = Math.max(tierGood, tierGreat); tierInsane = Math.max(tierGreat, tierInsane);
        alertFrom = or(alertFrom, FlipTier.NORMAL);
        chatBurst = Math.clamp(chatBurst, 0, 20); relistUndercutPercent = Math.clamp(relistUndercutPercent, 0, 20);
        return this;
    }
    public FlipTier tier(long netProfit) { return FlipTier.of(netProfit, tierGood, tierGreat, tierInsane); }
    public FlipTier tier(FlipOpportunity flip) { return tier(flip.netProfit()); }
    public Sound sound(FlipTier tier) {
        return switch (tier) { case NORMAL -> soundNormal; case GOOD -> soundGood; case GREAT -> soundGreat; case INSANE -> soundInsane; };
    }
    private static double unit(double value, double fallback) { return Double.isFinite(value) ? Math.clamp(value, 0, 1) : fallback; }
    private static <T> T or(T value, T fallback) { return value == null ? fallback : value; }
}
