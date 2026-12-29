package pers.neige.dungeon.platform;

import lombok.NonNull;
import org.jetbrains.annotations.Nullable;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.spigotmc.SpigotConfig;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

// Only the generated world defaults from this blank test server, never the whole server configuration.
class WorldSpigot extends YamlConfiguration {
    private boolean skipped;

    static @NonNull Map<String, Object> capture(@NonNull ConfigurationSection source) {
        Map<String, Object> values = new LinkedHashMap<>();
        source.getConfigurationSection("world-settings.default").getValues(true).forEach((key, value) -> {
            if (value instanceof ConfigurationSection) return;
            if (!(value instanceof Number || value instanceof Boolean || value instanceof String)) {
                throw new IllegalStateException("unsupported-spigot-setting");
            }
            values.put("world-settings.default." + key, value);
        });
        if (values.isEmpty()) throw new IllegalStateException("empty-spigot-defaults");
        return Map.copyOf(values);
    }

    private @Nullable YamlConfiguration previous;

    WorldSpigot(@Nullable YamlConfiguration previous, @NonNull Map<String, Object> values) {
        this.previous = previous;
        values.forEach(this::set);
    }

    @Override public void save(@NonNull File file) {
        if (previous == null || SpigotConfig.config != this || !file.getName().equals("spigot.yml")) {
            throw new IllegalStateException("unexpected-spigot-save");
        }
        SpigotConfig.config = previous;
        previous = null;
        skipped = true;
    }

    boolean skipped() {
        return skipped;
    }

    // Prepared in isolation. Only use scalar lookup during the stock SpigotWorldConfig constructor.
    static final class Prepared extends WorldSpigot {
        private final @NonNull Map<String, Object> settings, initialDefaults;
        private boolean reading;

        Prepared(@NonNull Map<String, Object> settings, @NonNull Map<String, Object> defaults) {
            super(null, settings);
            this.settings = settings;
            this.initialDefaults = defaults;
            defaults.forEach(this::addDefault);
        }

        @NonNull WorldSpigot activate(@NonNull YamlConfiguration previous) {
            super.previous = previous;
            reading = true;
            return this;
        }

        @Override public void addDefault(@NonNull String path, @Nullable Object value) {
            if (!reading || !java.util.Objects.equals(value, initialDefaults.get(path))) super.addDefault(path, value);
        }

        @Override protected @Nullable Object getDefault(@NonNull String path) {
            return reading ? initialDefaults.get(path) : super.getDefault(path);
        }

        @Override public @Nullable Object get(@NonNull String path, @Nullable Object def) {
            return reading ? settings.getOrDefault(path, def) : super.get(path, def);
        }

        @Override public void save(@NonNull File file) {
            reading = false;
            super.save(file);
        }
    }
}
