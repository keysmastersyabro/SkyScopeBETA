package dev.skyscope.hosted;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Test;

final class PriceClientTest {
    @Test void downloadsOnlyWhenWantedKeepsTheAgeAndSurvivesErrors() throws Exception {
        List<String> asked = new ArrayList<>(); int[] status = {200}; String[] token = {""}; boolean[] wanted = {false};
        var packed = new ByteArrayOutputStream();
        try (var zip = new GZIPOutputStream(packed)) { zip.write("{\"version\":1,\"at\":1,\"auction\":{\"A\":[1,2,3,7]},\"bazaar\":{}}".getBytes()); }
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", x -> {
            String known = x.getRequestHeaders().getFirst("If-None-Match");
            asked.add(x.getRequestURI() + " " + x.getRequestHeaders().getFirst("Authorization") + " " + known);
            x.getResponseHeaders().add("ETag", "\"one\""); x.getResponseHeaders().add("Content-Encoding", "gzip");
            int code = status[0] == 200 && "\"one\"".equals(known) ? 304 : status[0];
            x.sendResponseHeaders(code, code == 200 ? packed.size() : -1);
            if (code == 200) x.getResponseBody().write(packed.toByteArray());
            x.close();
        });
        server.start();
        long minute = 60_000, start = 1_000_000_000L;
        try (var client = new PriceClient(() -> token[0], () -> wanted[0], "test", URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/prices"))) {
            wanted[0] = true; client.poll(start); token[0] = "device"; wanted[0] = false; client.poll(start);
            assertTrue(asked.isEmpty(), "nothing is asked before linking or when prices are off");
            wanted[0] = true; client.poll(start);
            assertEquals(List.of("/v1/prices Bearer device null"), asked); assertEquals(1, client.book().size());
            client.poll(start + minute); assertEquals(1, asked.size(), "not again within three minutes");
            for (int i = 1; i <= 70; i++) client.poll(start + i * 3 * minute);
            assertEquals(71, asked.size()); assertFalse(client.book().usable(start + 210 * minute), "an unchanged table gets old");
            status[0] = 500; client.poll(start + 300 * minute); client.poll(start + 300 * minute + 1_000);
            assertEquals(72, asked.size(), "waits after an error"); assertEquals(1, client.book().size());
        } finally { server.stop(0); }
    }
}
