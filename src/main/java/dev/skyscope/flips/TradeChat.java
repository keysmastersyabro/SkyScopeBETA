package dev.skyscope.flips;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the auction lines Hypixel prints in the player's own chat. Nothing is looked up or sent. */
public final class TradeChat {
    public enum Kind { BOUGHT, SOLD, LISTED, CANCELLED }
    public record Event(Kind kind, String item, long coins, int count, String player) {}
    private static final String COINS = "([0-9][0-9,]*)";
    private static final Pattern BOUGHT = Pattern.compile("^You purchased (?:([0-9]{1,3})x )?(.+) for " + COINS + " coins!?$");
    private static final Pattern SOLD = Pattern.compile("^\\[Auction] (.+?) bought (?:([0-9]{1,3})x )?(.+) for " + COINS + " coins.*$");
    private static final Pattern LISTED = Pattern.compile("^(?:BIN )?Auction started for (.+?)!?$");
    private static final Pattern CANCELLED = Pattern.compile("^You cancell?ed your auction for (.+?)!?$");
    private TradeChat() {}

    public static String strip(String value) {
        return value == null ? "" : value.replaceAll("(?i)§[0-9a-fk-orx]", "").replace('\u00a0', ' ').strip();
    }
    /** The same item is printed with or without colours and decorations, depending on the message. */
    public static String key(String item) {
        return strip(item).replaceAll("[^\\p{L}\\p{N}' \\[\\]-]", "").replace('’', '\'')
                .replaceAll("\\s+", " ").strip().toLowerCase(java.util.Locale.ROOT);
    }
    /** Anchored at the start of the line, so text typed by another player can never look like a trade. */
    public static Event parse(String raw, String ownName) {
        String line = strip(raw);
        if (line.isEmpty() || line.length() > 300) return null;
        Matcher m = BOUGHT.matcher(line);
        if (m.matches()) return event(Kind.BOUGHT, m.group(2), m.group(3), m.group(1), "");
        m = SOLD.matcher(line);
        if (m.matches()) {
            String buyer = m.group(1).replaceAll("^\\[[^]]*] ", "");
            // Hypixel also sends this line to the buyer; the player's own purchase is not a sale.
            if (ownName != null && buyer.equalsIgnoreCase(ownName)) return null;
            return event(Kind.SOLD, m.group(3), m.group(4), m.group(2), buyer);
        }
        m = LISTED.matcher(line);
        if (m.matches()) return new Event(Kind.LISTED, m.group(1).strip(), 0, 1, "");
        m = CANCELLED.matcher(line);
        return m.matches() ? new Event(Kind.CANCELLED, m.group(1).strip(), 0, 1, "") : null;
    }
    private static Event event(Kind kind, String item, String coins, String count, String player) {
        try {
            return new Event(kind, item.strip(), Long.parseLong(coins.replace(",", "")),
                    count == null ? 1 : Math.max(1, Integer.parseInt(count)), player);
        } catch (NumberFormatException tooLarge) { return null; }
    }
}
