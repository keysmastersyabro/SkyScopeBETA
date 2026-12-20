package dev.skyscope.flips;

/** Local-time countdown to the next auction snapshot, carried forward by the feed's cadence. */
public final class SnapshotClock {
    private long nextAt, cadence = 60_000;
    /** Server times are turned into a remaining duration first, so a wrong PC clock does not matter. */
    public synchronized void update(long predictedAt, long serverTime, long cadenceMillis, long now) {
        long remaining = predictedAt - serverTime;
        if (predictedAt <= 0 || serverTime <= 0 || remaining < -300_000 || remaining > 300_000) return;
        cadence = cadenceMillis >= 10_000 && cadenceMillis <= 600_000 ? cadenceMillis : 60_000;
        nextAt = now + remaining;
    }
    /** Milliseconds until the next snapshot, or -1 while unknown or when the feed has been silent for 10 minutes. */
    public synchronized long remaining(long now) {
        if (nextAt == 0 || now - nextAt > 600_000) return -1;
        long left = nextAt - now;
        return left >= 0 ? left : cadence - Math.floorMod(-left, cadence);
    }
    public synchronized void clear() { nextAt = 0; }
}
