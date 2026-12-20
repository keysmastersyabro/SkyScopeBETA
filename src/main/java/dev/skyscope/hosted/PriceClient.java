package dev.skyscope.hosted;

import dev.skyscope.flips.PriceBook;
import dev.skyscope.telemetry.ProviderEndpoint;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.zip.GZIPInputStream;

/** Downloads the price table every few minutes while prices are shown. It never says which items the player has. */
public final class PriceClient implements AutoCloseable {
    private static final int MAXIMUM_BYTES = 16 * 1024 * 1024;
    private static final long REFRESH = TimeUnit.MINUTES.toMillis(3), RETRY = TimeUnit.SECONDS.toMillis(30);
    private final Supplier<String> token;
    private final BooleanSupplier wanted;
    private final String version;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> { var t = new Thread(r, "skyscope-prices"); t.setDaemon(true); return t; });
    private volatile PriceBook book = PriceBook.EMPTY;
    private String etag = "", usedToken = "";
    private long nextAt;
    private int failures;

    private final URI address;

    public PriceClient(Supplier<String> token, BooleanSupplier wanted, String version) { this(token, wanted, version, ProviderEndpoint.prices()); }
    PriceClient(Supplier<String> token, BooleanSupplier wanted, String version, URI address) { this.token = token; this.wanted = wanted; this.version = version; this.address = address; }
    public void start() { scheduler.scheduleWithFixedDelay(this::poll, 2, 2, TimeUnit.SECONDS); }
    public PriceBook book() { return book; }
    /** For tests only. */
    public void use(PriceBook value) { book = value; }

    private void poll() { poll(System.currentTimeMillis()); }
    void poll(long now) {
        String device = token.get();
        if (!device.equals(usedToken)) { usedToken = device; nextAt = 0; failures = 0; }
        if (device.isBlank() || !wanted.getAsBoolean() || now < nextAt && nextAt - now <= REFRESH * 4) return;
        try {
            var request = HttpRequest.newBuilder(address).timeout(Duration.ofSeconds(20)).header("Authorization", "Bearer " + device)
                    .header("X-SkyScope-Version", version).header("Accept-Encoding", "gzip");
            if (!etag.isEmpty()) request.header("If-None-Match", etag);
            var response = http.send(request.GET().build(), HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() == 200) {
                byte[] body = unpack(response.body(), response.headers().firstValue("Content-Encoding").orElse("").equalsIgnoreCase("gzip"));
                book = PriceBook.parse(new String(body, StandardCharsets.UTF_8), now);
                etag = response.headers().firstValue("ETag").orElse("");
            } else if (response.statusCode() != 304) throw new IllegalStateException("prices HTTP " + response.statusCode());
            // 304: nothing new, and the prices here keep their age, so a stuck server cannot make old prices look fresh.
            failures = 0; nextAt = now + REFRESH;
        } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
        catch (Exception error) { nextAt = now + Math.min(REFRESH * 4, RETRY << Math.min(5, failures++)); }
    }
    static byte[] unpack(byte[] raw, boolean gzip) throws java.io.IOException {
        if (!gzip) return raw;
        try (var in = new GZIPInputStream(new ByteArrayInputStream(raw))) {
            byte[] out = in.readNBytes(MAXIMUM_BYTES + 1);
            if (out.length > MAXIMUM_BYTES) throw new java.io.IOException("price_table_too_large");
            return out;
        }
    }
    @Override public void close() { scheduler.shutdownNow(); }
}
