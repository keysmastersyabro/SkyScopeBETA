package dev.skyscope.ui;

import dev.skyscope.flips.Coins;
import dev.skyscope.flips.ProfitLedger;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;

/** What the player really earned, read from the buy and sell lines in their own chat. */
final class ProfitPage extends Page {
    private static final int ROW = 25;
    private List<ProfitLedger.Trade> trades = List.of();
    private ProfitLedger.Summary session, today, all;
    private long revision = -1, sureUntil;

    ProfitPage(SkyScopeScreen screen, App app, Font font) { super(screen, app, font); }
    @Override String title() { return "Profit"; }
    @Override String subtitle() { return "Counted from your own buy and sell messages, after auction fees"; }
    @Override void build() {
        viewY = y + HEAD + 62; viewH = h - HEAD - 62 - 24;
        int each = (w - 8) / 3, by = y + h - 18;
        fixed(new Widgets.Push(x, by, each, 18, "New session", Widgets.Style.PLAIN, () -> { app.ledger.resetSession(System.currentTimeMillis()); app.notice("Session profit starts from 0", true); }));
        fixed(new Widgets.Push(x + each + 4, by, each, 18, "Copy summary", Widgets.Style.PLAIN, () -> app.copy(app.sessionText(), "Copied your session summary")));
        fixed(new Widgets.Push(x + (each + 4) * 2, by, w - (each + 4) * 2, 18, () -> System.currentTimeMillis() < sureUntil ? "Click again to delete" : "Delete all", Widgets.Style.DANGER, () -> {
            long now = System.currentTimeMillis();
            if (now < sureUntil) { app.ledger.clear(); sureUntil = 0; app.notice("Profit history deleted", true); } else sureUntil = now + 4_000;
        }));
        revision = -1;
        refresh();
    }
    private void refresh() {
        if (revision == app.ledger.revision() && session != null) return;
        revision = app.ledger.revision();
        trades = app.ledger.newestFirst();
        session = app.ledger.session();
        today = app.ledger.since(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());
        all = app.ledger.since(1);
        contentHeight = trades.size() * ROW;
    }
    @Override void tick() { refresh(); }
    @Override void content(GuiGraphicsExtractor g, int top, int mouseX, int mouseY) {
        refresh();
        if (trades.isEmpty()) {
            SkyScopeUi.center(g, font, "No trades yet", x + w / 2, viewY + viewH / 2 - 12, SkyScopeUi.TEXT);
            SkyScopeUi.center(g, font, SkyScopeUi.fit(font, "Buy a flip and sell it, and it shows up here by itself", w), x + w / 2, viewY + viewH / 2 + 2, SkyScopeUi.MUTED);
            return;
        }
        long now = System.currentTimeMillis();
        for (int i = Math.max(0, scroll / ROW); i < trades.size(); i++) {
            int at = top + i * ROW;
            if (at > viewY + viewH) break;
            ProfitLedger.Trade trade = trades.get(i);
            boolean hover = mouseY >= at && mouseY < at + ROW - 2;
            SkyScopeUi.box(g, x, at, w, ROW - 3, 4, hover ? SkyScopeUi.RAISED_HOVER : SkyScopeUi.RAISED);
            String amount = trade.counted() ? Coins.signed(trade.profit()) : trade.sold() ? Coins.compact(trade.soldFor()) : "not sold";
            int right = x + w - (hover ? 20 : 8);
            if (hover) g.text(font, "×", x + w - 13, at + 7, mouseX >= x + w - 18 ? SkyScopeUi.ROSE : SkyScopeUi.DIM, false);
            SkyScopeUi.right(g, font, amount, right, at + 7, trade.counted() ? SkyScopeUi.profit(trade.profit()) : trade.sold() ? SkyScopeUi.TEXT : SkyScopeUi.AMBER);
            int room = w - 40 - font.width(amount);
            SkyScopeUi.text(g, font, (trade.count() > 1 ? trade.count() + "x " : "") + trade.item(), x + 8, at + 3, room, SkyScopeUi.TEXT);
            String info = trade.counted() ? Coins.compact(trade.paid()) + " → " + Coins.compact(trade.soldFor()) + "  " + Coins.percent(trade.roi()) + ", sold " + Coins.duration(now - trade.soldAt()) + " ago"
                    : trade.sold() ? "Sold " + Coins.duration(now - trade.soldAt()) + " ago, purchase not seen"
                    : "Paid " + Coins.compact(trade.paid()) + (trade.target() > 0 ? ", sells for about " + Coins.compact(trade.target()) : "") + ", " + Coins.duration(now - trade.boughtAt()) + " ago";
            SkyScopeUi.text(g, font, info, x + 8, at + 13, room, SkyScopeUi.DIM);
        }
    }
    @Override void over(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int each = (w - 12) / 3, at = y + HEAD;
        card(g, x, at, each, "This session", session, Coins.duration(System.currentTimeMillis() - app.ledger.sessionStart()));
        card(g, x + each + 6, at, each, "Today", today, "");
        card(g, x + (each + 6) * 2, at, w - (each + 6) * 2, "All time", all, all.holding() > 0 ? all.holding() + " unsold" : "");
    }
    private void card(GuiGraphicsExtractor g, int cx, int cy, int cw, String label, ProfitLedger.Summary s, String note) {
        SkyScopeUi.box(g, cx, cy, cw, 54, 5, SkyScopeUi.SIDE);
        SkyScopeUi.text(g, font, label, cx + 9, cy + 7, cw - 14, SkyScopeUi.MUTED);
        if (!note.isEmpty() && font.width(label) + font.width(note) < cw - 24) SkyScopeUi.right(g, font, note, cx + cw - 9, cy + 7, SkyScopeUi.DIM);
        String value = Coins.signed(s.profit());
        float scale = font.width(value) * 2 <= cw - 18 ? 2f : font.width(value) * 1.5f <= cw - 18 ? 1.5f : 1f;
        g.pose().pushMatrix(); g.pose().translate(cx + 9, cy + 19); g.pose().scale(scale);
        g.text(font, value, 0, 0, SkyScopeUi.profit(s.profit()), false);
        g.pose().popMatrix();
        SkyScopeUi.text(g, font, s.sold() + " sold" + (s.sold() > 0 ? ", " + Coins.percent(s.roi()) + (cw > 125 ? " return" : "") : ""), cx + 9, cy + 39, cw - 14, SkyScopeUi.DIM);
    }
    @Override boolean click(MouseButtonEvent click, boolean doubled) {
        if (!inView(click.x(), click.y()) || click.x() < x + w - 18) return false;
        int index = (int) (click.y() - viewY + scroll) / ROW;
        if (index < 0 || index >= trades.size()) return false;
        app.ledger.remove(trades.get(index));
        refresh();
        return true;
    }
}
