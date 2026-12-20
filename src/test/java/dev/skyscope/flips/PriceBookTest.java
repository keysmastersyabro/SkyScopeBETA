package dev.skyscope.flips;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.*;
import java.io.InputStreamReader;
import java.util.*;
import org.junit.jupiter.api.Test;

final class PriceBookTest {
    private static final String TABLE = "{\"version\":1,\"at\":5,\"auction\":{\"HELMET\":[65,72,84,7],\"HELMET|r6\":[110,125,6,14],\"HELMET|5\":[90,95,2,14],\"NONE\":[0,0,0,14],\"BAD\":[1]},\"bazaar\":{\"DIAMOND\":[1.5,1.2,9],\"ENCHANTMENT_ULTIMATE_WISE_5\":[8,7,1]}}";
    private static PriceBook.Tags tags(JsonObject m) {
        return new PriceBook.Tags() {
            @Override public String text(String key) { return m.has(key) ? m.get(key).getAsString() : ""; }
            @Override public Map<String, Integer> levels(String key) {
                Map<String, Integer> all = new HashMap<>();
                if (m.has(key)) JsonParser.parseString(m.get(key).getAsString()).getAsJsonObject().entrySet().forEach(e -> all.put(e.getKey(), e.getValue().getAsInt()));
                return all;
            }
        };
    }
    private static PriceBook.Tags tags(String json) { return tags(JsonParser.parseString(json).getAsJsonObject()); }

    @Test void theModAndTheServerNameItemsTheSameWay() throws Exception {
        try (var in = new InputStreamReader(getClass().getResourceAsStream("/price-vectors.json"))) {
            for (JsonElement e : JsonParser.parseReader(in).getAsJsonArray()) {
                JsonObject v = e.getAsJsonObject(); List<String> wanted = new ArrayList<>();
                if (!v.get("key").isJsonNull()) v.getAsJsonArray("key").forEach(k -> { if (!k.isJsonNull()) wanted.add(k.getAsString()); });
                assertEquals(wanted, PriceBook.keys(v.get("id").getAsString(), v.get("name").getAsString(), tags(v.getAsJsonObject("m"))), v.toString());
            }
        }
    }
    @Test void looksUpFamilyVariantAndBazaar() {
        PriceBook book = PriceBook.parse(TABLE, 1_000);
        var starred = book.find("HELMET", "", tags("{\"upgrade_level\":6,\"rarity_upgrades\":1}"));
        assertEquals(72, starred.auction().median()); assertEquals(12, starred.auction().perDay()); assertEquals(125, starred.similar().median());
        assertNull(book.find("HELMET", "", tags("{\"upgrade_level\":5}")).similar(), "two sales are not a price");
        assertNull(book.find("NONE", "", tags("{}"))); assertNull(book.find("BAD", "", tags("{}"))); assertNull(book.find("OTHER", "", tags("{}")));
        assertEquals(1.2, book.find("DIAMOND", "", tags("{}")).bazaar().sell());
        assertEquals(8, book.find("ENCHANTED_BOOK", "", tags("{\"enchantments\":\"{\\\"ultimate_wise\\\":5}\"}")).bazaar().buy());
    }
    @Test void oldOrBrokenTablesAreNotUsed() {
        PriceBook book = PriceBook.parse(TABLE, 1_000);
        assertTrue(book.usable(1_000 + PriceBook.MAXIMUM_AGE - 1)); assertFalse(book.usable(1_000 + PriceBook.MAXIMUM_AGE)); assertFalse(PriceBook.EMPTY.usable(0));
        for (String bad : List.of("", "{}", "{\"version\":2,\"auction\":{},\"bazaar\":{}}")) assertThrows(IllegalArgumentException.class, () -> PriceBook.parse(bad, 0));
    }
}
