package pers.neige.dungeon.config;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;

/** 在加载线程读取 config.yml，不改写管理员已有的配置。 */
public record PluginConfig(@NonNull String prefix, @NonNull Map<String, String> menu, @NonNull Map<String, List<?>> actions,
                           int batchSize, int interval, int chunkLimit) {
    private static final @NonNull Set<String> DISPATCH = Set.of("batch-size", "interval-ticks", "reserve-chunk-limit");
    public static final @NonNull PluginConfig DEFAULTS = defaults();

    private static @NonNull YamlConfiguration resource(@NonNull String name) throws Exception {
        try (val reader = new InputStreamReader(PluginConfig.class.getResourceAsStream(name), StandardCharsets.UTF_8)) {
            val yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }

    private static @NonNull PluginConfig defaults() {
        try {
            return parse(resource("/config.yml"), null);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static @NonNull YamlConfiguration file(@NonNull Path path) throws Exception {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException(path + " 需要普通文件");
        val yaml = new YamlConfiguration();
        yaml.loadFromString(Files.readString(path));
        return yaml;
    }

    public static @NonNull PluginConfig load(@NonNull Path root) throws IOException {
        val path = root.resolve("config.yml");
        try {
            return parse(file(path), DEFAULTS);
        } catch (Exception e) {
            throw new IOException("config.yml " + e.getMessage(), e);
        }
    }

    private static void check(@NonNull ConfigurationSection section, @NonNull Set<String> allowed) {
        for (val key : section.getKeys(false)) {
            if (!allowed.contains(key)) throw new IllegalArgumentException("未知字段 " + section.getCurrentPath() + "." + key);
        }
    }

    private static @NonNull PluginConfig parse(@NonNull YamlConfiguration yaml, @Nullable PluginConfig defaults) {
        check(yaml, Set.of("prefix", "menu", "actions", "dispatch"));
        if (yaml.contains("prefix") && !yaml.isString("prefix")) throw new IllegalArgumentException("prefix 需要文本");
        for (val key : yaml.getKeys(false)) {
            if (!key.equals("prefix") && !yaml.isConfigurationSection(key)) throw new IllegalArgumentException(key + " 需要配置段");
        }
        val labels = new LinkedHashMap<String, String>();
        val notices = new LinkedHashMap<String, List<?>>();
        if (defaults != null) {
            labels.putAll(defaults.menu);
            notices.putAll(defaults.actions);
        }
        val menu = yaml.getConfigurationSection("menu");
        if (menu != null) {
            if (defaults != null) check(menu, labels.keySet());
            for (val key : menu.getKeys(false)) {
                if (!menu.isString(key) || menu.getString(key).isBlank()) throw new IllegalArgumentException("menu." + key + " 需要文本");
                labels.put(key, menu.getString(key));
            }
        }
        val actions = yaml.getConfigurationSection("actions");
        if (actions != null) {
            if (defaults != null) check(actions, notices.keySet());
            for (val key : actions.getKeys(false)) {
                val list = actions.getList(key);
                if (list == null || list.stream().anyMatch(line -> !(line instanceof String s && !s.isBlank() || line instanceof Map<?, ?>)))
                    throw new IllegalArgumentException("actions." + key + " 需要 NeigeItems 动作列表");
                notices.put(key, List.copyOf(list));
            }
        }
        val dispatch = yaml.getConfigurationSection("dispatch");
        if (dispatch != null) {
            check(dispatch, DISPATCH);
            for (val key : dispatch.getKeys(false)) {
                if (!dispatch.isInt(key)) throw new IllegalArgumentException("dispatch." + key + " 需要整数");
            }
        }
        int size = yaml.getInt("dispatch.batch-size"), interval = yaml.getInt("dispatch.interval-ticks");
        if ((size != 0 || interval != 0) && (size < 1 || size > 64 || interval < 1 || interval > 72000))
            throw new IllegalArgumentException("dispatch.batch-size 需 1..64，interval-ticks 需 1..72000，或同时为 0");
        val prefix = yaml.getString("prefix", defaults == null ? "" : defaults.prefix);
        return new PluginConfig(prefix, Map.copyOf(labels), Map.copyOf(notices), size, interval, yaml.getInt("dispatch.reserve-chunk-limit"));
    }
}
