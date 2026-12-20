package dev.skyscope.flips;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Market prices of every item, downloaded as one table. Looking up an item never sends anything. */
public final class PriceBook {
    /** What the game stores inside an item. */
    public interface Tags { String text(String key); Map<String, Integer> levels(String key); }
    /** 0 = not known. {@code sales} is the number of sales in the last {@code days}. */
    public record Auction(long lowestBin, long median, int sales, int days) {
        public double perDay() { return days <= 0 ? 0 : (double) sales / days; }
    }
    public record Bazaar(double buy, double sell) {}
    /** {@code similar} has the same stars and recombobulator; null when the item has neither or too few sales. */
    public record Prices(Auction auction, Auction similar, Bazaar bazaar) {}
    public static final PriceBook EMPTY = new PriceBook(0, Map.of(), Map.of());
    static final long MAXIMUM_AGE = 3 * 3_600_000L;
    static final int SIMILAR_SALES = 3;
    private static final Pattern LEVEL = Pattern.compile("^\\[Lvl (\\d{1,3})].*");
    private static final Gson GSON = new Gson();
    private static final class Document { int version; long at; Map<String, double[]> auction, bazaar; }

    private final long at;
    private final Map<String, double[]> auction, bazaar;
    private PriceBook(long at, Map<String, double[]> auction, Map<String, double[]> bazaar) { this.at = at; this.auction = auction; this.bazaar = bazaar; }

    public static PriceBook parse(String json, long now) {
        Document d = GSON.fromJson(json, Document.class);
        if (d == null || d.version != 1 || d.auction == null || d.bazaar == null) throw new IllegalArgumentException("price_table_invalid");
        d.auction.values().removeIf(v -> v == null || v.length < 4);
        d.bazaar.values().removeIf(v -> v == null || v.length < 2);
        // The arrival time, not the server's: a wrong PC clock must not make every price look old.
        return new PriceBook(now, d.auction, d.bazaar);
    }
    public int size() { return auction.size(); }
    public boolean usable(long now) { return size() > 0 && now - at < MAXIMUM_AGE; }

    public Prices find(String id, String name, Tags tags) {
        List<String> keys = keys(id, name, tags);
        if (keys.isEmpty()) return null;
        String family = keys.getFirst();
        double[] b = bazaar.get(family.startsWith("ENCHANTED_BOOK:") ? "ENCHANTMENT_" + family.substring(15).replace(':', '_') : family);
        Auction all = auction(family), similar = keys.size() < 2 ? null : auction(keys.get(1));
        if (similar != null && similar.sales() < SIMILAR_SALES) similar = null;
        if (all == null && b == null) return null;
        return new Prices(all, similar, b == null ? null : new Bazaar(b[0], b[1]));
    }
    private Auction auction(String key) {
        double[] v = auction.get(key);
        return v == null || v[0] <= 0 && v[1] <= 0 ? null : new Auction((long) v[0], (long) v[1], (int) v[2], (int) v[3]);
    }

    /** The item's family and, with stars or a recombobulator, its variant. The server's key.js does the same. */
    static List<String> keys(String rawId, String rawName, Tags tags) {
        String id = rawId == null ? "" : rawId.toUpperCase(Locale.ROOT), name = TradeChat.strip(rawName);
        switch (id) {
            case "", "UNKNOWN", "ATTRIBUTE_SHARD" -> { return List.of(); }
            case "PET" -> {
                var level = LEVEL.matcher(name);
                try {
                    JsonObject pet = JsonParser.parseString(tags.text("petInfo")).getAsJsonObject();
                    if (level.matches()) return List.of(("PET:" + pet.get("type").getAsString() + ":" + pet.get("tier").getAsString() + ":" + petLevel(Integer.parseInt(level.group(1)))).toUpperCase(Locale.ROOT));
                } catch (RuntimeException noPet) { /* an unreadable pet has no price */ }
                return List.of();
            }
            case "ENCHANTED_BOOK" -> { return single(id, tags.levels("enchantments")); }
            case "RUNE", "UNIQUE_RUNE" -> { return single(id, tags.levels("runes")); }
            case "POTION" -> { return tags.text("potion").isEmpty() || whole(tags, "potion_level") == 0 ? List.of() : List.of("POTION:" + tags.text("potion").toUpperCase(Locale.ROOT) + ":" + whole(tags, "potion_level")); }
            case "NEW_YEAR_CAKE" -> { return whole(tags, "new_years_cake") == 0 ? List.of() : List.of(id + ":" + whole(tags, "new_years_cake")); }
            case "ABICASE" -> { return tags.text("model").isEmpty() ? List.of() : List.of(id + ":" + tags.text("model").toUpperCase(Locale.ROOT)); }
            default -> {
                int stars = stars(tags); boolean recombobulated = recombobulated(tags);
                return stars == 0 && !recombobulated ? List.of(id) : List.of(id, id + "|" + (recombobulated ? "r" : "") + (stars > 0 ? stars : ""));
            }
        }
    }
    public static int stars(Tags tags) { return Math.min(10, Math.max(whole(tags, "upgrade_level"), whole(tags, "dungeon_item_level"))); }
    public static boolean recombobulated(Tags tags) { return whole(tags, "rarity_upgrades") > 0; }
    private static List<String> single(String id, Map<String, Integer> levels) {
        if (levels.size() != 1) return List.of();
        var only = levels.entrySet().iterator().next();
        return only.getValue() <= 0 ? List.of() : List.of(id + ":" + only.getKey().toUpperCase(Locale.ROOT) + ":" + only.getValue());
    }
    private static int whole(Tags tags, String key) { try { return Math.max(0, Integer.parseInt(tags.text(key))); } catch (NumberFormatException none) { return 0; } }
    private static int petLevel(int n) { return n >= 200 ? 200 : n > 100 ? 101 : n == 100 ? 100 : n >= 80 ? 80 : n >= 50 ? 50 : 1; }
}
