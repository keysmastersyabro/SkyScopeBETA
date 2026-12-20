package dev.skyscope.flips;

/** How big a flip is, by estimated net profit. Drives colour, sound and which alerts are shown. */
public enum FlipTier {
    NORMAL("Normal"), GOOD("Good"), GREAT("Great"), INSANE("Insane");
    private final String label;
    FlipTier(String label) { this.label = label; }
    public String label() { return label; }
    public static FlipTier of(long netProfit, long good, long great, long insane) {
        if (netProfit >= insane) return INSANE;
        if (netProfit >= great) return GREAT;
        return netProfit >= good ? GOOD : NORMAL;
    }
}
