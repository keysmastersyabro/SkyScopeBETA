package dev.skyscope.ui;

import dev.skyscope.flips.Coins;
import dev.skyscope.flips.FlipPreset;
import dev.skyscope.flips.FlipSettings;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;

/** Which flips reach the player. Typed values are kept until Save or Undo, also when the window changes size. */
final class FiltersPage extends FormPage {
    private static final String PROFIT = "profit", RETURN = "return", BUDGET = "budget", CONFIDENCE = "confidence", RISK = "risk", SAMPLES = "samples",
            DAILY = "daily", SWINGS = "swings", HOURS = "hours", AGE = "age", REPEAT = "repeat", CATEGORIES = "categories", RARITIES = "rarities";
    private final Map<String, String> typed = new HashMap<>();
    private final Map<String, Widgets.Field> fields = new HashMap<>();
    private FlipSettings loaded;
    private boolean active, dirty;

    FiltersPage(SkyScopeScreen screen, App app, Font font) { super(screen, app, font); load(); }
    @Override String title() { return "Filters"; }
    @Override String subtitle() { return "Only flips that pass all of these reach you. They sync with your account"; }
    @Override int footer() { return 24; }

    private void load() {
        FlipSettings s = loaded = app.inbox.settings();
        dirty = false; active = s.allowActiveMarketBootstrap();
        typed.put(PROFIT, Coins.compact(s.minimumNetProfit())); typed.put(RETURN, number(s.minimumRoiPercent()));
        typed.put(BUDGET, s.maximumPurchasePrice() == 0 ? "" : Coins.compact(s.maximumPurchasePrice()));
        typed.put(CONFIDENCE, "" + s.minimumConfidencePercent()); typed.put(RISK, "" + s.maximumRiskPercent()); typed.put(SAMPLES, "" + s.minimumSoldSamples());
        typed.put(DAILY, number(s.minimumSalesPerDay())); typed.put(SWINGS, number(s.maximumVolatilityPercent()));
        typed.put(HOURS, s.maximumEstimatedSellHours() == 0 ? "" : number(s.maximumEstimatedSellHours()));
        typed.put(AGE, "" + s.maximumAgeSeconds()); typed.put(REPEAT, "" + s.perItemCooldownSeconds());
        typed.put(CATEGORIES, String.join(", ", s.categories())); typed.put(RARITIES, String.join(", ", s.rarities()));
    }
    private void add(String key, String label, String hint, String placeholder) {
        fields.put(key, field(label, hint, placeholder, typed.get(key), 200, value -> { typed.put(key, value); dirty = true; check(key); }));
        check(key);
    }
    @Override void rows() {
        fields.clear();
        section("Quick setup");
        note("Fills in the numbers below. Your item lists stay as they are.", SkyScopeUi.DIM);
        buttons(new String[]{"Careful", "Balanced", "More flips", "Default"}, new Runnable[]{
                () -> preset(FlipPreset.BEGINNER.settings()), () -> preset(FlipPreset.BALANCED.settings()),
                () -> preset(FlipPreset.AGGRESSIVE.settings()), () -> preset(FlipSettings.defaults())});
        section("Profit");
        add(PROFIT, "Lowest profit", "After fees. Type 250k or 1.5m", "0");
        add(RETURN, "Lowest return %", "Profit compared with the price", "0");
        add(BUDGET, "Highest price", "Leave empty for no limit", "No limit");
        section("Safety");
        add(CONFIDENCE, "Lowest confidence %", "How sure SkyScope is of the price", "0");
        add(RISK, "Highest risk %", "100 allows everything", "100");
        add(SAMPLES, "Fewest sales in 7 days", "", "1");
        add(DAILY, "Fewest sales a day", "", "0");
        add(HOURS, "Longest time to sell", "In hours. Leave empty for no limit", "No limit");
        add(SWINGS, "Largest price swings %", "Skips items with unstable prices", "120");
        toggle("Allow prices from open listings", "For items with no recent sales. Less reliable", () -> active, value -> { active = value; dirty = true; });
        section("More");
        add(RARITIES, "Only these rarities", "Separate with commas. Empty means all", "All");
        add(CATEGORIES, "Only these categories", "Separate with commas. Empty means all", "All");
        add(AGE, "Remove flips after", "Seconds", "120");
        add(REPEAT, "Same item again after", "Seconds. 0 shows every one", "0");
        int half = (w - 4) / 2, by = y + h - 18;
        var save = fixed(new Widgets.Push(x, by, half, 18, () -> dirty ? "Save" : "Saved", Widgets.Style.PRIMARY, this::save));
        var undo = fixed(new Widgets.Push(x + half + 4, by, w - half - 4, 18, "Undo changes", Widgets.Style.PLAIN, () -> { load(); rebuild(); }));
        save.active = undo.active = dirty;
        saveButton = save; undoButton = undo;
    }
    private Widgets.Push saveButton, undoButton;

    private void preset(FlipSettings value) { app.applyPreset(value); load(); rebuild(); app.notice("Filters changed", true); }
    private boolean check(String key) {
        boolean ok = true;
        try {
            switch (key) {
                case PROFIT, BUDGET -> Coins.parse(typed.get(key));
                case CATEGORIES, RARITIES -> { }
                default -> decimal(typed.get(key));
            }
        } catch (NumberFormatException bad) { ok = false; }
        Widgets.Field field = fields.get(key);
        if (field != null) field.wrong = !ok;
        return ok;
    }
    private void save() {
        for (String key : typed.keySet()) if (!check(key)) {
            app.notice("Use a number like 10, 250k or 1.5m in the red field", false);
            Widgets.Field field = fields.get(key);
            if (field != null) { reveal(field); screen.focus(field); }
            return;
        }
        FlipSettings old = app.inbox.settings();
        app.applyFilters(new FlipSettings(FlipSettings.CURRENT_VERSION, Coins.parse(typed.get(PROFIT)), decimal(typed.get(RETURN)), Coins.parse(typed.get(BUDGET)),
                old.minimumEstimatedWorth(), whole(AGE, 120), old.saleFeeRate(), old.queueSize(), old.duplicateWindowSeconds(), whole(REPEAT, 0),
                whole(CONFIDENCE, 0), whole(RISK, 100), whole(SAMPLES, 1), decimal(typed.get(DAILY)), typed.get(SWINGS).isBlank() ? 120 : decimal(typed.get(SWINGS)),
                old.exactMatchingOnly(), old.blockHighCompetition(), old.includeKeywords(), old.excludeKeywords(), active, decimal(typed.get(HOURS)),
                words(typed.get(CATEGORIES)), words(typed.get(RARITIES))));
        load(); rebuild();
        app.notice("Filters saved", true);
    }
    private int whole(String key, int empty) { return typed.get(key).isBlank() ? empty : (int) Math.min(1_000_000, Math.round(decimal(typed.get(key)))); }
    static double decimal(String value) {
        String text = value.strip().replace(',', '.').replace("%", "");
        if (text.isEmpty()) return 0;
        if (!text.matches("[0-9]{1,9}(?:\\.[0-9]*)?|\\.[0-9]+")) throw new NumberFormatException("not a number");
        return Double.parseDouble(text);
    }
    private static String number(double value) { return value == Math.rint(value) ? Long.toString(Math.round(value)) : Double.toString(value); }
    private static List<String> words(String value) { return Arrays.stream(value.toLowerCase(Locale.ROOT).split(",")).map(String::strip).filter(word -> !word.isEmpty()).toList(); }

    @Override void tick() {
        saveButton.active = undoButton.active = dirty;
        // Changed on the website or with a command while this page is open.
        if (!dirty && !app.inbox.settings().equals(loaded)) { load(); rebuild(); }
    }
    @Override void content(GuiGraphicsExtractor g, int top, int mouseX, int mouseY) { super.content(g, top, mouseX, mouseY); saveButton.active = undoButton.active = dirty; }
    @Override boolean key(KeyEvent event) {
        if (!dirty || !event.isConfirmation() || !(screen.getFocused() instanceof Widgets.Field)) return false;
        save();
        return true;
    }
}
