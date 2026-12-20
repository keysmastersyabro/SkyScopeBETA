package dev.skyscope.flips;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Small JSON config files: atomic writes, unreadable files kept aside, saves never throw into the game loop. */
public final class JsonFile {
    private static final Logger LOGGER = LoggerFactory.getLogger("skyscope-files");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final long DELAY_MILLIS = 400;
    private static final Map<Path, String> PENDING = new ConcurrentHashMap<>();
    private static final ScheduledExecutorService WRITER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "skyscope-files"); thread.setDaemon(true); return thread;
    });
    private JsonFile() {}

    public static <T> T read(Path path, Class<T> type) {
        try { return GSON.fromJson(Files.readString(path), type); }
        catch (NoSuchFileException missing) { return null; }
        catch (Exception unreadable) {
            LOGGER.warn("Could not read {}; keeping a copy and using defaults: {}", path.getFileName(), unreadable.getClass().getSimpleName());
            try { Files.move(path, path.resolveSibling(path.getFileName() + ".invalid"), StandardCopyOption.REPLACE_EXISTING); }
            catch (Exception ignored) { /* The original stays where it is. */ }
            return null;
        }
    }

    /** Saves shortly afterwards on a background thread. Repeated calls (a dragged slider) become one write. */
    public static void saveSoon(Path path, Object value) {
        boolean scheduled = PENDING.put(path, GSON.toJson(value)) != null;
        if (!scheduled) WRITER.schedule(() -> writePending(path), DELAY_MILLIS, TimeUnit.MILLISECONDS);
    }
    /** Writes everything still waiting. Called when the game closes. */
    public static void flush() { for (Path path : PENDING.keySet()) writePending(path); }

    private static synchronized void writePending(Path path) {
        String json = PENDING.remove(path);
        if (json == null) return;
        try { writeAtomic(path, json); }
        catch (Exception error) { LOGGER.warn("Could not save {}: {}", path.getFileName(), error.toString()); }
    }
    static void writeAtomic(Path path, String json) throws java.io.IOException {
        Files.createDirectories(path.toAbsolutePath().getParent());
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(temp, json, StandardCharsets.UTF_8);
        try { Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
        catch (AtomicMoveNotSupportedException ignored) { Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING); }
    }
}
