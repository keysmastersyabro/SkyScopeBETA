package dev.skyscope.flips;

import java.util.Locale;

/** One way of writing coins everywhere: 950, 12.5k, 3.42M, 1.21B. */
public final class Coins {
    private Coins() {}
    public static String compact(long value) {
        long size = value == Long.MIN_VALUE ? Long.MAX_VALUE : Math.abs(value);
        String text;
        if (size < 1_000) text = Long.toString(size);
        else if (size < 999_950) text = trim(size / 1_000d, 1) + "k";
        else if (size < 999_995_000) text = trim(size / 1_000_000d, 2) + "M";
        else text = trim(size / 1_000_000_000d, 2) + "B";
        return value < 0 ? "-" + text : text;
    }
    public static String signed(long value) { return value > 0 ? "+" + compact(value) : compact(value); }
    public static String full(long value) { return String.format(Locale.ROOT, "%,d", value); }
    public static String percent(double value) {
        return Math.abs(value) >= 100 ? String.format(Locale.ROOT, "%,.0f%%", value) : trim(value, 1) + "%";
    }
    /** "3s", "2m 05s", "1h 20m", "4d". */
    public static String duration(long millis) {
        long s = Math.max(0, millis) / 1_000;
        if (s < 60) return s + "s";
        if (s < 3_600) return s / 60 + "m " + String.format(Locale.ROOT, "%02ds", s % 60);
        if (s < 86_400) return s / 3_600 + "h " + s % 3_600 / 60 + "m";
        return s / 86_400 + "d";
    }
    /** Reads what a player types: 250k, 1.5m, 2b or 1,600,000. Throws NumberFormatException for anything else. */
    public static long parse(String raw) {
        String value = raw == null ? "" : raw.toLowerCase(Locale.ROOT).replace(",", "").strip();
        if (value.isEmpty()) return 0;
        double multiplier = switch (value.charAt(value.length() - 1)) { case 'k' -> 1_000; case 'm' -> 1_000_000; case 'b' -> 1_000_000_000; default -> 1; };
        if (multiplier > 1) value = value.substring(0, value.length() - 1);
        if (!value.matches("[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+")) throw new NumberFormatException("not an amount");
        double parsed = Double.parseDouble(value) * multiplier;
        if (parsed > 1e15) throw new NumberFormatException("too large");
        return Math.round(parsed);
    }
    private static String trim(double value, int digits) {
        String text = String.format(Locale.ROOT, "%." + digits + "f", value);
        return text.indexOf('.') < 0 ? text : text.replaceAll("0+$", "").replaceAll("\\.$", "");
    }
}
