package dev.skyscope.ui;

import dev.skyscope.flips.JsonFile;
import java.nio.file.Path;

/** Loads the display settings and saves them shortly after any change. */
public final class UiSettingsManager {
    private final Path path;
    private final UiSettings settings;
    public UiSettingsManager(Path path) {
        this.path = path;
        UiSettings loaded = JsonFile.read(path, UiSettings.class);
        settings = (loaded == null ? new UiSettings() : loaded).validated();
    }
    public UiSettings get() { return settings; }
    public void changed() { JsonFile.saveSoon(path, settings.validated()); }
}
