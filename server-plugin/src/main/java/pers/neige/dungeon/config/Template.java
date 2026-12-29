package pers.neige.dungeon.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;

import pers.neige.dungeon.runtime.ChunkPlan;
import pers.neige.dungeon.common.Area;
import pers.neige.dungeon.common.RegionReader;
import pers.neige.dungeon.runtime.encounter.EncounterPlan;
import pers.neige.dungeon.runtime.item.ItemRules;
import pers.neige.dungeon.platform.Terrain;
import pers.neige.engine.data.ItemCondition;

/** 配置、坐标和只读地形一起发布。活动实例继续持有原来的版本。 */
public record Template(@NonNull String id, @NonNull Area area, int x, int y, int z, @NonNull Map<String, Integer> reserves,
                @NonNull Terrain terrain, boolean configSwap, boolean mainQueue, boolean border,
                boolean immediateDelivery, @NonNull ChunkPlan ticking) {
    private static final @NonNull Set<String> FLAGS = Set.of("experimental-config-swap", "experimental-main-queue",
            "preload-border", "immediate-delivery");
    private static final @NonNull Set<String> KEYS = Set.of("terrain", "min-x", "min-z", "max-x", "max-z",
            "spawn-x", "spawn-y", "spawn-z", "reserve");

    public @NonNull Location spawn(@NonNull World world) {
        return new Location(world, x + 0.5, y, z + 0.5);
    }

    public @NonNull Area stored() {
        return border ? new Area(area.minX() - 2, area.minZ() - 2, area.maxX() + 2, area.maxZ() + 2) : area;
    }

    public @NonNull Template edition(@NonNull String name, @NonNull Terrain content) {
        return new Template(name, area, x, y, z, Map.of(), content, configSwap, mainQueue, border, immediateDelivery, ticking);
    }

    public boolean contains(int cx, int cz) {
        return ticking.getSelection().isEmpty() ? area.contains(cx, cz) : ticking.contains(cx, cz);
    }

    public int targets() {
        return ticking.getSelection().isEmpty() ? area.count() : ticking.getSelection().size();
    }

    /** 只有预备位数量和所属玩法可以变化。已领取的实例始终保留自己的模板。 */
    public boolean compatible(@NonNull Template old) {
        return id.equals(old.id) && terrain == old.terrain && area.equals(old.area) && x == old.x && y == old.y && z == old.z
                && configSwap == old.configSwap && mainQueue == old.mainQueue && border == old.border
                && immediateDelivery == old.immediateDelivery && ticking.getCore().equals(old.ticking.getCore())
                && ticking.getSelection().equals(old.ticking.getSelection());
    }

    /** 玩法原文和编译结果必须一起进入编辑历史、发布或回滚。 */
    public record Draft(@NonNull String text, @NonNull ItemRules items) {}

    public record Catalog(@NonNull Map<String, Template> maps, @NonNull Map<String, YamlConfiguration> encounters,
                   @NonNull PluginConfig config, @NonNull Map<String, ItemCondition> items,
                   @NonNull Map<String, Draft> sources, @NonNull Map<String, String> failures) {}

    public static @NonNull Catalog load(@NonNull Path root, int version, @NonNull Map<String, Template> previous) throws Exception {
        val result = new LinkedHashMap<String, Template>();
        val sources = new LinkedHashMap<String, String>();
        val failures = new LinkedHashMap<String, String>();
        val encounters = sections(root.resolve("encounters"), sources, failures);
        if (!Files.isDirectory(root.resolve("dungeons"), LinkOption.NOFOLLOW_LINKS)) throw new IOException("缺少地图目录 dungeons");
        for (val entry : sections(root.resolve("dungeons"), null, null).entrySet()) {
            val id = entry.getKey();
            val yaml = entry.getValue();
            try {
                result.put(id, read(root, id, yaml, version, previous.get(id)));
            } catch (Exception e) {
                throw new IOException("dungeons/" + id + ".yml " + e.getMessage(), e);
            }
        }
        val config = PluginConfig.load(root);
        int limit = config.chunkLimit();
        long cost = result.values().stream().mapToLong(t -> (long) t.ticking.cost() * t.reserves.values().stream()
                .mapToInt(Integer::intValue).sum()).sum();
        if (limit < 0 || limit > 0 && cost > limit)
            throw new IOException("config.yml dispatch 预备需要 " + cost + " 个区块，reserve-chunk-limit 为 " + limit);
        val named = ItemRules.load(root);
        val drafts = new LinkedHashMap<String, Draft>();
        encounters.forEach((id, yaml) -> {
            try {
                drafts.put(id, new Draft(sources.get(id), new ItemRules(yaml, named)));
            } catch (IllegalArgumentException e) {
                failures.put(id, "encounters/" + id + ".yml " + e.getMessage());
            }
        });
        encounters.keySet().retainAll(drafts.keySet());
        return new Catalog(Map.copyOf(result), Map.copyOf(encounters), config, named, Map.copyOf(drafts), Map.copyOf(failures));
    }

    private static @NonNull Map<String, Integer> reserves(@NonNull ConfigurationSection yaml) throws IOException {
        val result = new LinkedHashMap<String, Integer>();
        int shared = yaml.isBoolean("reserve") ? (yaml.getBoolean("reserve") ? 1 : 0) : yaml.getInt("reserve", -1);
        if (!yaml.isBoolean("reserve") && !yaml.isInt("reserve") || shared < 0 || shared > 16)
            throw new IOException("reserve 需要布尔值或 0 至 16 的整数");
        if (shared > 0) result.put("", shared);
        if (yaml.contains("reserve-for")) {
            val section = yaml.getConfigurationSection("reserve-for");
            if (section == null) throw new IOException("reserve-for 需要玩法 ID 与预备数量");
            for (val id : section.getKeys(false)) {
                if (!EncounterPlan.id(id) || !section.isInt(id) || section.getInt(id) <= 0 || section.getInt(id) > 16)
                    throw new IOException("reserve-for." + id + " 需要合法玩法和 1 至 16 的整数");
                result.put(id, section.getInt(id));
            }
        }
        if (result.values().stream().mapToLong(Integer::longValue).sum() > 16)
            throw new IOException("reserve 和 reserve-for 合计不能超过 16 份");
        return Map.copyOf(result);
    }

    private static @NonNull Map<String, YamlConfiguration> sections(@NonNull Path folder, @Nullable Map<String, String> sources,
                                                                 @Nullable Map<String, String> failures) throws IOException {
        val entries = new LinkedHashMap<String, YamlConfiguration>();
        if (Files.exists(folder, LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) throw new IOException(folder + " 需要普通目录");
            try (val files = Files.list(folder)) {
                for (val path : files.filter(p -> p.toString().endsWith(".yml")).sorted().toList()) {
                    val id = path.getFileName().toString().replaceFirst("\\.yml$", "");
                    if (!id.matches("[a-z0-9][a-z0-9_-]{0,47}") || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                        throw new IOException(path + " 无效文件名");
                    val yaml = new YamlConfiguration();
                    try {
                        val source = Files.readString(path);
                        yaml.loadFromString(source);
                        if (sources != null) sources.put(id, source);
                    } catch (InvalidConfigurationException e) {
                        if (failures == null) throw new IOException(path + " " + e.getMessage(), e);
                        failures.put(id, path + " " + e.getMessage());
                        continue;
                    }
                    entries.put(id, yaml);
                }
            }
        }
        return entries;
    }

    private static @NonNull Template read(@NonNull Path root, @NonNull String id, @NonNull YamlConfiguration yaml, int version,
                                         @Nullable Template previous)
            throws IOException {
        for (val key : yaml.getKeys(false)) {
            if (FLAGS.contains(key)) {
                if (!yaml.isBoolean(key)) throw new IOException(key + " 需要布尔值");
            } else if (key.equals("reserve-for") || key.equals("ticket-chunks")) {
                continue;
            } else if (key.equals("entity-ticking-inset")) {
                if (!yaml.isInt(key)) throw new IOException(key + " 需要整数");
            } else if (!KEYS.contains(key)) throw new IOException("未知配置项 " + key);
        }
        for (val key : KEYS) {
            if (key.equals("terrain") || key.equals("reserve")) continue;
            if (!yaml.isInt(key)) throw new IOException(key + " 需要整数");
        }
        val area = new Area(yaml.getInt("min-x"), yaml.getInt("min-z"), yaml.getInt("max-x"), yaml.getInt("max-z"));
        int inset = yaml.getInt("entity-ticking-inset", 0);
        if (inset < 0 || inset > 2 || area.maxX() - area.minX() < 2 * inset || area.maxZ() - area.minZ() < 2 * inset) {
            throw new IOException("entity-ticking-inset 只允许 0、1、2，且内缩后至少保留一个区块");
        }
        val ticking = inset == 0 ? area : new Area(area.minX() + inset, area.minZ() + inset,
                area.maxX() - inset, area.maxZ() - inset);
        int x = yaml.getInt("spawn-x"), y = yaml.getInt("spawn-y"), z = yaml.getInt("spawn-z");
        if (!area.contains(x >> 4, z >> 4) || y < -63 || y > 318) throw new IOException("spawn-x/y/z 超出范围");
        val pools = reserves(yaml);
        val selection = new LinkedHashSet<Long>();
        if (yaml.contains("ticket-chunks")) {
            val chunks = yaml.getList("ticket-chunks");
            if (inset != 0 || chunks == null || chunks.isEmpty() || chunks.size() > area.count())
                throw new IOException("ticket-chunks 需要非空区块名单，不能同时内缩走刻区");
            for (val row : chunks) {
                if (!(row instanceof List<?> pair) || pair.size() != 2 || !(pair.get(0) instanceof Integer cx)
                        || !(pair.get(1) instanceof Integer cz) || !area.contains(cx, cz) || !selection.add(Area.key(cx, cz)))
                    throw new IOException("ticket-chunks[" + selection.size() + "] 需要范围内不重复的 [区块X, 区块Z]");
            }
            if (!selection.contains(Area.key(x >> 4, z >> 4))) throw new IOException("ticket-chunks 必须包含地图出生区块");
        }
        Terrain terrain = new Terrain();
        boolean border = yaml.getBoolean("preload-border", true);
        switch (yaml.getString("terrain", "")) {
            case "region" -> {
                val dir = root.resolve("templates").resolve(id).resolve("region");
                if (!dir.toRealPath().equals(root.toRealPath().resolve("templates").resolve(id).resolve("region"))) {
                    throw new IOException("模板目录不允许符号链接");
                }
                val source = border ? new Area(area.minX() - 2, area.minZ() - 2, area.maxX() + 2, area.maxZ() + 2) : area;
                if (previous != null && source.equals(previous.stored()) && previous.terrain.getFingerprint() != null
                        && previous.terrain.getFingerprint().equals(RegionReader.visit(dir, source, null))) {
                    terrain = previous.terrain;
                } else terrain.load(dir, source, version);
            }
            case "platform" -> {
                if (previous != null && previous.terrain.empty()) terrain = previous.terrain;
            }
            default -> throw new IOException("terrain 只允许 platform 或 region");
        }
        return new Template(id, area, x, y, z, pools, terrain,
                yaml.getBoolean("experimental-config-swap", true), yaml.getBoolean("experimental-main-queue", true), border,
                yaml.getBoolean("immediate-delivery", true), new ChunkPlan(area, ticking, selection));
    }
}
