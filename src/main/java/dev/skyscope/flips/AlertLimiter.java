package dev.skyscope.flips;

/**
 * Keeps one auction snapshot from flooding chat: the first few flips of a burst are printed and the rest are
 * counted, then announced in a single line once the burst is over. The queue itself is not affected.
 */
public final class AlertLimiter {
    static final long BURST_MILLIS = 4_000;
    private long burstStartedAt = Long.MIN_VALUE / 2, heldProfit;
    private int shown, held;
    public record Held(int count, long totalProfit) {}

    /** @param maximum flips printed per burst; 0 means no limit */
    public synchronized boolean allow(long now, int maximum, long netProfit) {
        if (now - burstStartedAt > BURST_MILLIS && held == 0) { burstStartedAt = now; shown = 0; }
        if (maximum <= 0 || shown < maximum) { shown++; return true; }
        held++; heldProfit += netProfit;
        return false;
    }
    /** The summary of held flips, once, after the burst ended; otherwise null. */
    public synchronized Held drain(long now) {
        if (held == 0 || now - burstStartedAt <= BURST_MILLIS) return null;
        Held result = new Held(held, heldProfit);
        held = 0; heldProfit = 0; shown = 0; burstStartedAt = Long.MIN_VALUE / 2;
        return result;
    }
}
