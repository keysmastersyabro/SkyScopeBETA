package dev.skyscope.flips;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** The player's own buys and sales, kept on this computer. Profit counts only items both bought and sold here. */
public final class ProfitLedger {
    static final int MAXIMUM = 2_000;
    private static final long DUPLICATE_MILLIS = 3_000;

    /** One item: bought, then sold. {@code paid} is 0 when the purchase was not seen. */
    public record Trade(String item, String auctionId, int count, long paid, long target, long boughtAt,
                        long soldFor, long soldAt) {
        public boolean sold() { return soldAt > 0; }
        public boolean counted() { return sold() && paid > 0; }
        /** Estimated: sale price minus Hypixel's listing fee and claim tax minus what was paid. */
        public long profit() { return counted() ? AuctionTaxCalculator.netProfit(soldFor, paid, false) : 0; }
        public double roi() { return counted() ? profit() * 100.0 / paid : 0; }
    }
    public record Summary(int sold, long profit, long spent, long best, int holding, long holdingCost) {
        public double roi() { return spent <= 0 ? 0 : profit * 100.0 / spent; }
    }
    private static final class Document { int version = 1; List<Trade> trades = new ArrayList<>(); }

    private final Path path;
    private final List<Trade> trades = new ArrayList<>();
    private long sessionStart;
    private volatile long revision;

    public ProfitLedger(Path path, long now) {
        this.path = path; this.sessionStart = now;
        Document saved = path == null ? null : JsonFile.read(path, Document.class);
        if (saved != null && saved.trades != null)
            for (Trade trade : saved.trades) if (trade != null && trade.item() != null && (trade.paid() > 0 || trade.sold())) trades.add(trade);
    }
    public long revision() { return revision; }
    public synchronized long sessionStart() { return sessionStart; }
    public synchronized void resetSession(long now) { sessionStart = now; revision++; }
    public synchronized void clear() { trades.clear(); changed(); }

    public synchronized Trade bought(String item, int count, long paid, FlipOpportunity flip, long now) {
        if (paid <= 0) return null;
        for (Trade t : trades) if (!t.sold() && t.paid() == paid && now - t.boughtAt() < DUPLICATE_MILLIS
                && same(t.item(), item)) return null;
        Trade trade = new Trade(TradeChat.strip(item), flip == null ? "" : flip.auctionId(), count, paid,
                flip == null ? 0 : flip.effectiveWorth(), now, 0, 0);
        trades.add(trade);
        while (trades.size() > MAXIMUM) trades.removeFirst();
        changed();
        return trade;
    }
    /** Closes the oldest unsold purchase of the same item; an unknown item is stored without a profit. */
    public synchronized Trade sold(String item, int count, long coins, long now) {
        if (coins <= 0) return null;
        for (Trade t : trades) if (t.sold() && t.soldFor() == coins && now - t.soldAt() < DUPLICATE_MILLIS
                && same(t.item(), item)) return null;
        int open = -1;
        for (int i = 0; i < trades.size() && open < 0; i++)
            if (!trades.get(i).sold() && trades.get(i).count() == count && same(trades.get(i).item(), item)) open = i;
        Trade result;
        if (open < 0) {
            result = new Trade(TradeChat.strip(item), "", count, 0, 0, 0, coins, now);
            trades.add(result);
            while (trades.size() > MAXIMUM) trades.removeFirst();
        } else {
            Trade t = trades.get(open);
            result = new Trade(t.item(), t.auctionId(), t.count(), t.paid(), t.target(), t.boughtAt(), coins, now);
            trades.set(open, result);
        }
        changed();
        return result;
    }
    /** Takes an item the player kept or used out of the list without touching the totals. */
    public synchronized boolean remove(Trade trade) {
        boolean removed = trades.remove(trade);
        if (removed) changed();
        return removed;
    }
    /** The newest unsold purchase of this item: what it cost and what SkyScope expected it to sell for. */
    public synchronized Trade holding(String item) {
        for (Trade t : trades.reversed()) if (!t.sold() && same(t.item(), item)) return t;
        return null;
    }
    public synchronized List<Trade> newestFirst() {
        return trades.stream().sorted(java.util.Comparator.comparingLong(
                (Trade t) -> Math.max(t.boughtAt(), t.soldAt())).reversed()).toList();
    }
    public Summary session() { return since(sessionStart()); }
    public synchronized Summary since(long time) {
        int sold = 0, holding = 0; long profit = 0, spent = 0, best = 0, cost = 0;
        for (Trade t : trades) {
            if (t.counted() && t.soldAt() >= time) { sold++; profit += t.profit(); spent += t.paid(); best = Math.max(best, t.profit()); }
            if (!t.sold()) { holding++; cost += t.paid(); }
        }
        return new Summary(sold, profit, spent, best, holding, cost);
    }
    /** The cheapest price that still returns what was paid after fees. */
    public static long breakEven(long paid) {
        if (paid <= 0) return 0;
        long low = paid, high = paid + paid / 10 + 1_000;
        while (low < high) {
            long middle = low + (high - low) / 2;
            if (AuctionTaxCalculator.netProfit(middle, paid, false) >= 0) high = middle; else low = middle + 1;
        }
        return low;
    }
    private static boolean same(String a, String b) { return TradeChat.key(a).equals(TradeChat.key(b)); }
    private void changed() {
        revision++;
        if (path == null) return;
        Document document = new Document(); document.trades.addAll(trades);
        JsonFile.saveSoon(path, document);
    }
}
