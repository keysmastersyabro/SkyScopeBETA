package dev.skyscope.hosted;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import dev.skyscope.flips.FlipSettings;
import dev.skyscope.telemetry.ProviderEndpoint;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;

/** Revocable device-token linking and revisioned account filter synchronization. */
public final class AccountSyncClient implements AutoCloseable {
    private static final Gson GSON=new Gson();
    private final BackendSettingsManager backend;
    private final DeviceCredentialStore credentials;
    private final String clientVersion;
    private final Consumer<FlipSettings> apply;
    private final Supplier<FlipSettings> current;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private final ScheduledExecutorService scheduler=Executors.newSingleThreadScheduledExecutor(r->{var t=new Thread(r,"skyscope-account-sync");t.setDaemon(true);return t;});
    private volatile String token="";
    private volatile long revision;
    private volatile String state="UNLINKED",profile="",lastError="";
    private volatile String lastApplied="";
    /** Filters as the server last sent them, including website-only fields this mod does not know. */
    private volatile JsonObject serverFilters=new JsonObject();
    public record Status(String state,String profile,long revision,String lastError){}
    public AccountSyncClient(BackendSettingsManager backend, Path path, Supplier<FlipSettings> current,
                             Consumer<FlipSettings> apply) {
        this(backend, path, current, apply, "unknown");
    }
    public AccountSyncClient(BackendSettingsManager backend, Path path, Supplier<FlipSettings> current,
                             Consumer<FlipSettings> apply, String clientVersion) {
        this.backend = backend; this.current = current; this.apply = apply;
        this.clientVersion = clientVersion == null ? "unknown" : clientVersion;
        this.credentials = new DeviceCredentialStore(path);
        load();
    }
    public void start(){scheduler.scheduleWithFixedDelay(this::poll,2,5,TimeUnit.SECONDS);}
    public Status status(){return new Status(state,profile,revision,lastError);}
    /** Device token is consumed only by authenticated SkyScope transports; never render it. */
    public String deviceToken(){return token;}
    public synchronized void replaceDeviceToken(String replacement) {
        if (replacement == null || replacement.isBlank()) throw new IllegalArgumentException("credential_invalid");
        credentials.save(replacement, revision);
        token = replacement;
        state = "LINKED"; lastError = "";
    }
    /** Request an immediate profile poll after the backend-match mode changes. */
    public void refresh(){lastApplied="";scheduler.execute(this::poll);}
    public void link(String code,Consumer<String> result){scheduler.execute(()->{
        try{
            var mc=Minecraft.getInstance();String uuid=mc.getUser().getProfileId().toString(),name=mc.getUser().getName();
            JsonObject body=new JsonObject();body.addProperty("code",code);body.addProperty("minecraftUuid",uuid);body.addProperty("minecraftName",name);body.addProperty("clientVersion",clientVersion);
            var response=http.send(HttpRequest.newBuilder(api("/v1/account/link")).timeout(Duration.ofSeconds(10)).header("content-type","application/json").POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body))).build(),HttpResponse.BodyHandlers.ofString());
            if(response.statusCode()!=200){state=token.isBlank()?"UNLINKED":"LINKED";result.accept(linkFailure(response.statusCode()));return;}
            JsonObject linked=GSON.fromJson(response.body(),JsonObject.class);
            if(linked==null||!linked.has("deviceToken"))throw new IllegalStateException("link_response_invalid");
            replaceDeviceToken(linked.get("deviceToken").getAsString());
            result.accept("Minecraft linked. Account filters will sync automatically.");
            poll();
        }catch(Exception e){lastError=category(e,"link_failed");state="ERROR";result.accept("Could not reach SkyScope. Check your internet connection and try the code again.");}
    });}
    static String linkFailure(int status) {
        return switch (status) {
            case 400, 404, 410 -> "That code is wrong or has expired. Get a new one on the SkyScope website (codes last 10 minutes).";
            case 429 -> "Too many tries. Wait a few minutes, then use a new code.";
            default -> "SkyScope could not link right now (error " + status + "). Try again in a minute.";
        };
    }
    private void poll(){if(token.isBlank())return;try{
        var response=http.send(HttpRequest.newBuilder(api("/v1/account/config")).timeout(Duration.ofSeconds(8)).header("Authorization","Bearer "+token).header("X-SkyScope-Version",clientVersion).GET().build(),HttpResponse.BodyHandlers.ofString());
        if(response.statusCode()==401){token="";save();state="REVOKED";return;}if(response.statusCode()!=200)throw new IllegalStateException("sync HTTP "+response.statusCode());
        JsonObject p=GSON.fromJson(response.body(),JsonObject.class).getAsJsonObject("profile");long next=p.get("revision").getAsLong();
        serverFilters=p.has("filters")&&p.get("filters").isJsonObject()?p.getAsJsonObject("filters"):new JsonObject();
        FlipSettings server=fromAccountProfile(serverFilters,current.get().validated());
        profile=p.get("name").getAsString();
        // Backend-match mode makes the account profile authoritative. When it is off,
        // leave the local filter file alone and never overwrite the server profile.
        if(!backend.settings().matchBackendFilters()){
            revision=next;
            lastApplied=GSON.toJson(current.get().validated());
            state="LINKED";lastError="";save();return;
        }
        String local=GSON.toJson(current.get().validated());
        // A local edit made since the last sync is the player's latest intent: upload it on top of
        // whatever revision the server has now, instead of letting a newer server copy (or a
        // rejected upload) silently overwrite what they just saved in-game.
        // First poll after a restart with an unchanged server revision: the local file is the newest copy
        // (an edit saved shortly before quitting may not have been uploaded yet). Keep it and upload it if it
        // differs, instead of replacing every local value with the older server copy.
        if(lastApplied.isBlank()&&next==revision)lastApplied=GSON.toJson(server);
        boolean pendingLocal=!lastApplied.isBlank()&&!local.equals(lastApplied);
        if(pendingLocal){revision=next;push(local);}
        else if(next>revision||lastApplied.isBlank()){
            apply.accept(server);revision=next;lastApplied=GSON.toJson(server);save();
        }
        state="SYNCED";lastError="";
    }catch(Exception e){state="RETRYING";lastError=category(e,"sync_failed");}}
    private void push(String local)throws Exception{
        JsonObject body=new JsonObject();body.addProperty("revision",revision);body.add("filters",uploadFilters(serverFilters,GSON.fromJson(local,JsonObject.class)));
        var response=http.send(HttpRequest.newBuilder(api("/v1/account/config")).timeout(Duration.ofSeconds(8)).header("Authorization","Bearer "+token).header("content-type","application/json").PUT(HttpRequest.BodyPublishers.ofString(GSON.toJson(body))).build(),HttpResponse.BodyHandlers.ofString());
        // Someone else changed the profile first: keep the local edit pending; the next poll
        // (five seconds) learns the new revision and uploads it again.
        if(response.statusCode()==409){lastError="profile_changed_retrying";return;}if(response.statusCode()!=200)throw new IllegalStateException("push HTTP "+response.statusCode());
        JsonObject p=GSON.fromJson(response.body(),JsonObject.class).getAsJsonObject("profile");revision=p.get("revision").getAsLong();lastApplied=local;save();
    }
    /**
     * The server replaces the whole filter document, so anything left out is erased. Sending only this mod's own
     * fields deleted the item lists picked on the website; unknown fields are now sent back unchanged.
     */
    static JsonObject uploadFilters(JsonObject server, JsonObject local) {
        JsonObject merged = server == null ? new JsonObject() : server.deepCopy();
        local.entrySet().forEach(e -> merged.add(e.getKey(), e.getValue()));
        return merged;
    }
    /**
     * Builds the local settings from an account profile. The account API stores only the delivery filters;
     * mod-only settings (sale fee, queue size, duplicate window, exact matching, high-competition toggle)
     * are not in it. They used to be read as 0/false, which set the sale fee to 0%, shrank the queue to 5 and
     * turned both toggles off on every sync. A field missing from the profile now keeps the local value.
     */
    static FlipSettings fromAccountProfile(JsonObject p, FlipSettings local) {
        if (p == null) return local.validated();
        return new FlipSettings(FlipSettings.CURRENT_VERSION,
                whole(p, "minimumNetProfit", local.minimumNetProfit()),
                number(p, "minimumRoiPercent", local.minimumRoiPercent()),
                whole(p, "maximumPurchasePrice", local.maximumPurchasePrice()),
                whole(p, "minimumEstimatedWorth", local.minimumEstimatedWorth()),
                (int) whole(p, "maximumAgeSeconds", local.maximumAgeSeconds()),
                number(p, "saleFeeRate", local.saleFeeRate()),
                (int) whole(p, "queueSize", local.queueSize()),
                (int) whole(p, "duplicateWindowSeconds", local.duplicateWindowSeconds()),
                (int) whole(p, "perItemCooldownSeconds", local.perItemCooldownSeconds()),
                (int) whole(p, "minimumConfidencePercent", local.minimumConfidencePercent()),
                (int) whole(p, "maximumRiskPercent", local.maximumRiskPercent()),
                (int) whole(p, "minimumSoldSamples", local.minimumSoldSamples()),
                number(p, "minimumSalesPerDay", local.minimumSalesPerDay()),
                number(p, "maximumVolatilityPercent", local.maximumVolatilityPercent()),
                flag(p, "exactMatchingOnly", local.exactMatchingOnly()),
                flag(p, "blockHighCompetition", local.blockHighCompetition()),
                words(p, "includeKeywords", local.includeKeywords()),
                words(p, "excludeKeywords", local.excludeKeywords()),
                flag(p, "allowActiveMarketBootstrap", local.allowActiveMarketBootstrap()),
                number(p, "maximumEstimatedSellHours", local.maximumEstimatedSellHours()),
                words(p, "categories", local.categories()),
                words(p, "rarities", local.rarities())).validated();
    }
    private static boolean has(JsonObject p, String key) { return p.has(key) && p.get(key).isJsonPrimitive(); }
    private static long whole(JsonObject p, String key, long fallback) {
        try { return has(p, key) ? Math.round(p.get(key).getAsDouble()) : fallback; } catch (RuntimeException bad) { return fallback; }
    }
    private static double number(JsonObject p, String key, double fallback) {
        try { return has(p, key) ? p.get(key).getAsDouble() : fallback; } catch (RuntimeException bad) { return fallback; }
    }
    private static boolean flag(JsonObject p, String key, boolean fallback) {
        try { return has(p, key) ? p.get(key).getAsBoolean() : fallback; } catch (RuntimeException bad) { return fallback; }
    }
    private static java.util.List<String> words(JsonObject p, String key, java.util.List<String> fallback) {
        if (!p.has(key) || !p.get(key).isJsonArray()) return fallback;
        java.util.List<String> out = new java.util.ArrayList<>();
        p.getAsJsonArray(key).forEach(v -> { if (v.isJsonPrimitive()) out.add(v.getAsString()); });
        return out;
    }
    // A restart must not discard a saved blacklist edit awaiting its next five-second sync.
    // A newer remote revision remains authoritative (including remote removals).
    static FlipSettings restoreLocalBlacklist(FlipSettings server, FlipSettings local) {
        FlipSettings result = server;
        for (String value : server.excludeKeywords()) result = result.withoutExcludedKeyword(value);
        for (String value : local.excludeKeywords()) result = result.withExcludedKeyword(value);
        return result;
    }
    private URI api(String route){return ProviderEndpoint.account(backend.settings().endpoint(),route);}
    private void load(){
        DeviceCredentialStore.Loaded loaded = credentials.load();
        token = loaded.deviceToken(); revision = loaded.revision();
        if (!loaded.error().isBlank()) { state = "CREDENTIAL_ERROR"; lastError = loaded.error(); }
        else if (!token.isBlank()) state = "LINKED";
    }
    private synchronized void save(){
        try { credentials.save(token, revision); }
        catch (Exception error) { state = "CREDENTIAL_ERROR"; lastError = "credential_save_failed"; }
    }
    private static String category(Exception error,String fallback){
        String message=error.getMessage();
        return message!=null&&message.matches("[a-z0-9_ ]{3,64}")?message.replace(' ','_'):fallback;
    }
    @Override public void close(){scheduler.shutdownNow();}
}
