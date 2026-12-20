package dev.skyscope.ui;

import dev.skyscope.flips.Coins;
import dev.skyscope.flips.FlipInbox;
import dev.skyscope.flips.FlipOpportunity;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/** Flips to open now, and every flip seen since the game started. */
final class FlipsPage extends Page {
    static final int ROW = 27;
    private static final List<FlipInbox.Sort> SORTS = List.of(FlipInbox.Sort.QUALITY, FlipInbox.Sort.NET_PROFIT, FlipInbox.Sort.ROI, FlipInbox.Sort.FASTEST_SALE, FlipInbox.Sort.LOWEST_RISK, FlipInbox.Sort.NEWEST);
    private String query = "", selectedId = "";
    private boolean seen;
    private Widgets.Field search;
    private List<FlipOpportunity> rows = List.of();
    private long listedRevision = -1, listedAt;
    private int listWidth;

    FlipsPage(SkyScopeScreen screen, App app, Font font) { super(screen, app, font); }
    @Override String title() { return seen ? "Flips you have seen" : "Live flips"; }
    @Override String subtitle() { return rows.size() + (seen ? " since you started the game" : " ready to open") + "  ·  double-click a flip to open it"; }

    @Override void build() {
        int sort = Math.min(96, w / 4), view = Math.min(70, w / 4);
        String kept = query;
        search = fixed(new Widgets.Field(font, x, y + HEAD, w - sort - view - 8, 18, "Search flips", "Search", 60));
        search.setValue(kept);
        search.setResponder(value -> { query = value; listedRevision = -1; scroll = 0; });
        fixed(new Widgets.Choice(x + w - sort - view - 4, y + HEAD, sort, "Sort", () -> sortName(app.inbox.sort()), () -> {
            app.inbox.setSort(SORTS.get((SORTS.indexOf(app.inbox.sort()) + 1) % SORTS.size())); scroll = 0;
        }));
        fixed(new Widgets.Choice(x + w - view, y + HEAD, view, "Show", () -> seen ? "Seen" : "Live", () -> { seen = !seen; listedRevision = -1; scroll = 0; }));
        boolean wide = w >= 380;
        listWidth = wide ? w * 54 / 100 : w;
        viewY = y + HEAD + 24; viewH = h - HEAD - 24 - (wide ? 0 : 24);
        int actionsX = wide ? x + listWidth + 12 : x, actionsW = wide ? w - listWidth - 12 : w, by = y + h - 20;
        if (wide) {
            int half = (actionsW - 4) / 2;
            fixed(new Widgets.Push(actionsX, by - 44, actionsW, 20, "Open auction", Widgets.Style.PRIMARY, () -> app.open(selected())));
            fixed(new Widgets.Push(actionsX, by - 20, half, 18, "Copy", Widgets.Style.PLAIN, () -> app.copy(selected())));
            fixed(new Widgets.Push(actionsX + half + 4, by - 20, actionsW - half - 4, 18, "Dismiss", Widgets.Style.PLAIN, this::dismiss));
            fixed(new Widgets.Push(actionsX, by + 2, half, 18, "Hide item", Widgets.Style.DANGER, () -> app.hide(selected())));
            fixed(new Widgets.Push(actionsX + half + 4, by + 2, actionsW - half - 4, 18, () -> app.inbox.paused() ? "Resume" : "Pause", Widgets.Style.PLAIN, this::pause));
        } else {
            int each = (actionsW - 12) / 4;
            fixed(new Widgets.Push(actionsX, by, each, 18, "Open", Widgets.Style.PRIMARY, () -> app.open(selected())));
            fixed(new Widgets.Push(actionsX + each + 4, by, each, 18, "Copy", Widgets.Style.PLAIN, () -> app.copy(selected())));
            fixed(new Widgets.Push(actionsX + (each + 4) * 2, by, each, 18, "Hide", Widgets.Style.DANGER, () -> app.hide(selected())));
            fixed(new Widgets.Push(actionsX + (each + 4) * 3, by, actionsW - (each + 4) * 3, 18, () -> app.inbox.paused() ? "Resume" : "Pause", Widgets.Style.PLAIN, this::pause));
        }
        refresh();
    }
    static String sortName(FlipInbox.Sort sort) {
        return switch (sort) { case QUALITY -> "Best first"; case NET_PROFIT -> "Profit"; case ROI -> "Return %"; case FASTEST_SALE -> "Sells fast"; case LOWEST_RISK -> "Low risk"; case NEWEST -> "Newest"; };
    }
    private void pause() { app.setPaused(!app.inbox.paused()); }
    private void dismiss() {
        FlipOpportunity flip = selected();
        if (flip == null) return;
        int at = rows.indexOf(flip);
        if (!app.inbox.dismiss(flip.auctionId())) { app.notice("This flip is not in the live list any more", false); return; }
        refresh();
        if (!rows.isEmpty()) selectedId = rows.get(Math.clamp(at, 0, rows.size() - 1)).auctionId();
    }
    private void refresh() {
        long now = System.currentTimeMillis(), revision = app.inbox.revision();
        if (revision == listedRevision && now - listedAt < 1_000) return;
        listedRevision = revision; listedAt = now;
        String needle = query.strip().toLowerCase(Locale.ROOT);
        rows = (seen ? app.inbox.sortedHistory() : app.inbox.top()).stream()
                .filter(flip -> needle.isEmpty() || flip.itemName().toLowerCase(Locale.ROOT).contains(needle) || flip.itemTag().toLowerCase(Locale.ROOT).contains(needle))
                .limit(200).toList();
        contentHeight = rows.size() * ROW;
    }
    private FlipOpportunity selected() {
        for (FlipOpportunity flip : rows) if (flip.auctionId().equals(selectedId)) return flip;
        return rows.isEmpty() ? null : rows.getFirst();
    }
    @Override void tick() { refresh(); }

    @Override void content(GuiGraphicsExtractor g, int top, int mouseX, int mouseY) {
        refresh();
        if (rows.isEmpty()) { empty(g); return; }
        Instant now = Instant.now();
        FlipOpportunity chosen = selected();
        for (int i = Math.max(0, scroll / ROW); i < rows.size(); i++) {
            int at = top + i * ROW;
            if (at > viewY + viewH) break;
            FlipOpportunity flip = rows.get(i);
            boolean hover = mouseX >= x && mouseX < x + listWidth && mouseY >= at && mouseY < at + ROW - 2;
            int color = SkyScopeUi.tier(app.ui.get().tier(flip));
            SkyScopeUi.box(g, x, at, listWidth, ROW - 3, 4, flip == chosen ? SkyScopeUi.SELECTED : hover ? SkyScopeUi.RAISED_HOVER : SkyScopeUi.RAISED);
            g.fill(x, at + 4, x + 2, at + ROW - 7, color);
            String profit = flip.hasPricing() ? Coins.signed(flip.netProfit()) : "?";
            SkyScopeUi.right(g, font, profit, x + listWidth - 7, at + 4, color);
            boolean opened = app.next.opened(flip.auctionId());
            SkyScopeUi.text(g, font, flip.itemName(), x + 8, at + 4, listWidth - 22 - font.width(profit), opened ? SkyScopeUi.MUTED : SkyScopeUi.TEXT);
            String age = (opened ? "opened, " : "") + Coins.duration(flip.ageMillis(now)) + " ago";
            SkyScopeUi.right(g, font, age, x + listWidth - 7, at + 14, SkyScopeUi.DIM);
            SkyScopeUi.text(g, font, Coins.compact(flip.purchasePrice()) + " → " + Coins.compact(flip.effectiveWorth()) + "  " + Coins.percent(flip.roiPercent()),
                    x + 8, at + 14, listWidth - 22 - font.width(age), SkyScopeUi.MUTED);
        }
    }
    private void empty(GuiGraphicsExtractor g) {
        int middle = x + listWidth / 2, at = viewY + viewH / 2 - 18;
        String head, body;
        long until = app.untilNextFlips();
        if (!query.isBlank()) { head = "Nothing matches “" + query + "”"; body = "Try a shorter word"; }
        else if (!app.linked()) { head = "Your account is not linked"; body = "Open the Account page to link it"; }
        else if (app.inbox.paused()) { head = "Alerts are paused"; body = "Press Resume to get flips again"; }
        else if (seen) { head = "No flips seen yet"; body = until < 0 ? "Waiting for the feed" : "Next flips in " + (until + 999) / 1_000 + "s"; }
        else {
            head = "No open flips right now";
            var rejected = app.feed.whyRejections();
            body = until >= 0 ? "Next flips in " + (until + 999) / 1_000 + "s" : "Waiting for the feed";
            if (!rejected.isEmpty()) SkyScopeUi.center(g, font, SkyScopeUi.fit(font, "Last one filtered out: " + rejected.getFirst().itemName() + ", " + rejected.getFirst().reason(), listWidth - 12), middle, at + 34, SkyScopeUi.DIM);
        }
        SkyScopeUi.center(g, font, SkyScopeUi.fit(font, head, listWidth - 8), middle, at, SkyScopeUi.TEXT);
        SkyScopeUi.center(g, font, SkyScopeUi.fit(font, body, listWidth - 8), middle, at + 14, SkyScopeUi.MUTED);
    }
    @Override void over(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (listWidth == w) return;
        int dx = x + listWidth + 12, dw = w - listWidth - 12, bottom = y + h - 70;
        FlipOpportunity flip = selected();
        SkyScopeUi.box(g, dx, viewY, dw, bottom - viewY, 5, SkyScopeUi.SIDE);
        if (flip == null) { SkyScopeUi.center(g, font, "Pick a flip", dx + dw / 2, (viewY + bottom) / 2 - 4, SkyScopeUi.DIM); return; }
        int color = SkyScopeUi.tier(app.ui.get().tier(flip)), at = viewY + 9;
        var name = font.split(net.minecraft.network.chat.Component.literal(flip.itemName()), dw - 20);
        for (int i = 0; i < Math.min(2, name.size()); i++) { g.text(font, name.get(i), dx + 10, at, SkyScopeUi.TEXT, false); at += 10; }
        at += 5;
        g.pose().pushMatrix(); g.pose().translate(dx + 10, at); g.pose().scale(2f);
        g.text(font, flip.hasPricing() ? Coins.signed(flip.netProfit()) : "No price", 0, 0, color, false);
        g.pose().popMatrix();
        SkyScopeUi.right(g, font, Coins.percent(flip.roiPercent()), dx + dw - 10, at + 8, SkyScopeUi.MUTED);
        at += 24;
        String[][] facts = {{"Buy for", Coins.full(flip.purchasePrice())}, {"Sells for", Coins.full(flip.effectiveWorth())}, {"Fees", Coins.full(flip.estimatedFees())},
                {"Confidence", flip.confidencePercent() + "%"}, {"Risk", flip.riskPercent() + "%"},
                {"Sales", flip.soldSamples() + " in 7 days"}, {"Usually sells in", flip.estimatedSellHours() > 0 ? "~" + ChatFlipNotifier.hours(flip.estimatedSellHours()) : "unknown"},
                {"Found", Coins.duration(flip.ageMillis(Instant.now())) + " ago"}};
        for (String[] fact : facts) {
            if (at + 10 > bottom) break;
            g.text(font, fact[0], dx + 10, at, SkyScopeUi.MUTED, false);
            SkyScopeUi.right(g, font, fact[1], dx + dw - 10, at, SkyScopeUi.TEXT);
            at += 12;
        }
    }
    @Override boolean click(MouseButtonEvent click, boolean doubled) {
        if (click.button() != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT || !inView(click.x(), click.y()) || click.x() >= x + listWidth) return false;
        int index = (int) (click.y() - viewY + scroll) / ROW;
        if (index < 0 || index >= rows.size()) return false;
        FlipOpportunity flip = rows.get(index);
        boolean same = flip.auctionId().equals(selectedId);
        selectedId = flip.auctionId();
        if (doubled && same) app.open(flip);
        return true;
    }
    @Override boolean key(KeyEvent event) {
        boolean typing = search.isFocused();
        if (event.isUp() || event.isDown()) {
            if (rows.isEmpty()) return true;
            int at = Math.clamp(rows.indexOf(selected()) + (event.isDown() ? 1 : -1), 0, rows.size() - 1);
            selectedId = rows.get(at).auctionId();
            if (at * ROW < scroll) scroll = at * ROW;
            else if ((at + 1) * ROW > scroll + viewH) scroll = (at + 1) * ROW - viewH;
            return true;
        }
        if (event.isConfirmation() && (typing || screen.getFocused() == null)) { app.open(selected()); return true; }
        return false;
    }
}
