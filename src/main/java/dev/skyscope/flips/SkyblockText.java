package dev.skyscope.flips;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads what Hypixel already shows this player: the sidebar and their own Manage Auctions menu. */
public final class SkyblockText {
    private static final Pattern PURSE = Pattern.compile("^(?:Purse|Piggy): ([0-9][0-9,]*)(?:\\.[0-9]+)?(?: .*)?$");
    /** The player's own auctions. {@code seenAt} 0 = the menu was not opened yet, so nothing is known. */
    public record Listings(int active, int sold, int expired, long seenAt) {
        public static final Listings UNKNOWN = new Listings(0, 0, 0, 0);
        public boolean known() { return seenAt > 0; }
        public Listings listed() { return known() ? new Listings(active + 1, sold, expired, seenAt) : this; }
        public Listings soldOne() { return known() ? new Listings(Math.max(0, active - 1), sold + 1, expired, seenAt) : this; }
        public Listings cancelled() { return known() ? new Listings(Math.max(0, active - 1), sold, expired, seenAt) : this; }
    }
    public enum Auction { NONE, ACTIVE, SOLD, EXPIRED }
    private SkyblockText() {}

    /** Coins in the purse, or -1 when this is not the purse line. */
    public static long purse(String line) {
        // The sidebar hides an emoji in the middle of each line to make every line unique.
        Matcher m = PURSE.matcher(TradeChat.strip(line).replaceAll("[^\\x20-\\x7e]", ""));
        if (!m.matches()) return -1;
        try { return Long.parseLong(m.group(1).replace(",", "")); } catch (NumberFormatException tooLong) { return -1; }
    }
    public static boolean isSkyblock(String sidebarTitle) {
        return TradeChat.strip(sidebarTitle).toUpperCase(Locale.ROOT).replaceAll("[^A-Z ]", "").startsWith("SKYBLOCK");
    }
    /** The state of one item in the Manage Auctions menu, from its tooltip. */
    public static Auction auction(List<String> tooltip) {
        boolean auction = false;
        for (String raw : tooltip) {
            String line = TradeChat.strip(raw);
            if (line.startsWith("Seller: ")) auction = true;
            if (line.startsWith("Ends in: ") || line.startsWith("Can buy in: ") || line.startsWith("Starts in: ")) return Auction.ACTIVE;
            if (line.equals("Status: Sold!")) return Auction.SOLD;
            if (line.equals("Status: Expired!") || line.equals("Status: Ended!")) {
                for (String other : tooltip) if (TradeChat.strip(other).startsWith("Buyer: ") || TradeChat.strip(other).startsWith("Sold for: ")) return Auction.SOLD;
                return Auction.EXPIRED;
            }
        }
        return auction ? Auction.ACTIVE : Auction.NONE;
    }
}
