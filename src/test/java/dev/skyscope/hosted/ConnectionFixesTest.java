package dev.skyscope.hosted;

import static org.junit.jupiter.api.Assertions.*;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.lang.reflect.Proxy;
import java.net.http.WebSocket;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

class ConnectionFixesTest {
    @Test void aSecondMessageWaitsUntilTheFirstIsSent() {
        var sent = new ArrayList<String>(); var pending = new ArrayList<CompletableFuture<WebSocket>>();
        WebSocket socket = (WebSocket) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{WebSocket.class}, (proxy, method, args) -> {
            if (!method.getName().equals("sendText")) return null;
            sent.add(args[0].toString()); var future = new CompletableFuture<WebSocket>(); pending.add(future); return future;
        });
        var queue = new HostedFlipClient.SendQueue();
        assertTrue(queue.send(socket, "a")); assertTrue(queue.send(socket, "b"));
        assertEquals(java.util.List.of("a"), sent);
        pending.getFirst().completeExceptionally(new java.io.IOException("lost"));
        assertEquals(java.util.List.of("a", "b"), sent, "one failed message must not block the rest");
        pending.get(1).complete(socket);
        assertEquals(0, queue.waiting());
    }
    @Test void aWrongComputerClockIsMeasured() {
        var clock = new HostedFlipClient.ClockOffset();
        clock.sample(1_000_000, 1_300_080); clock.sample(1_010_000, 1_310_020);
        assertEquals(300_020, clock.millis());
        var good = new HostedFlipClient.ClockOffset();
        good.sample(1_000_000, 1_000_050); assertEquals(0, good.millis());
        var replay = new HostedFlipClient.ClockOffset();
        replay.fallback(1_000_000, 1_020_000); assertEquals(0, replay.millis(), "a replayed flip is not a clock error");
    }
    @Test void reconnectsSlowDownAndSpreadOut() {
        assertEquals(1_000, HostedFlipClient.reconnectDelayMillis(1, 60, 1, 0)); assertEquals(8_000, HostedFlipClient.reconnectDelayMillis(1, 60, 4, 0));
        assertEquals(60_000, HostedFlipClient.reconnectDelayMillis(1, 60, 500, 0)); assertEquals(75_000, HostedFlipClient.reconnectDelayMillis(1, 60, 500, 1));
    }
    @Test void websiteOnlyFiltersSurviveAnUpload() {
        JsonObject server = JsonParser.parseString("{\"includedItems\":[\"HYPERION\"],\"minimumNetProfit\":1}").getAsJsonObject();
        JsonObject merged = AccountSyncClient.uploadFilters(server, JsonParser.parseString("{\"minimumNetProfit\":5}").getAsJsonObject());
        assertEquals("HYPERION", merged.getAsJsonArray("includedItems").get(0).getAsString()); assertEquals(5, merged.get("minimumNetProfit").getAsInt());
        assertEquals(1, server.get("minimumNetProfit").getAsInt());
        assertEquals(1, AccountSyncClient.uploadFilters(null, JsonParser.parseString("{\"a\":1}").getAsJsonObject()).size());
    }
}
