package pers.neige.dungeon.runtime.editor;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import pers.neige.dungeon.common.Area;
import pers.neige.dungeon.config.Template;
import pers.neige.dungeon.runtime.item.ItemRules;
import pers.neige.dungeon.platform.Terrain;
import pers.neige.dungeon.runtime.ChunkPlan;
import pers.neige.dungeon.runtime.encounter.EncounterPlan;

/** 只访问 imports 下指定离线副本的地形与玩法白名单。旧 YAML 不交给 Bukkit 或脚本引擎。 */
public record OfflineImport(@NonNull List<String> report, @Nullable Template map, Template.@Nullable Draft draft) {
    private static final @NonNull Pattern REGION = Pattern.compile("r\\.(-?[0-9]{1,6})\\.(-?[0-9]{1,6})\\.mca");
    private static final @NonNull Pattern UNSAFE = Pattern.compile("(?i)kether|jexl|(?:^|[^a-z])(op|console|command|js|eval|sudo|runop|scriptengine)(?:[^a-z]|$)");

    private static @NonNull Path directory(@NonNull Path path) throws IOException {
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS) || !path.toRealPath().equals(path))
            throw new IOException("需要普通离线目录 " + path.getFileName());
        return path;
    }

    public static @NonNull OfflineImport read(@NonNull Path root, String @NonNull [] args, int version) {
        try {
            val folder = directory(directory(root.toRealPath().resolve("imports")).resolve(args[2]));
            val lines = new ArrayList<String>();
            val preview = args[1].equals("preview");
            Template map = null;
            val region = folder.resolve("region");
            if (preview || Files.exists(region, LinkOption.NOFOLLOW_LINKS)) lines.add(bounds(directory(region)));
            if (preview) {
                TerrainFiles.available(root.toRealPath(), args[3], args[4], true);
                val area = new Area(number(args, 5), number(args, 6), number(args, 7), number(args, 8));
                val terrain = new Terrain();
                map = new Template(args[3], area, number(args, 9), number(args, 10), number(args, 11),
                        Map.of(), terrain, true, true, true, true, new ChunkPlan(area, area, java.util.Set.of()));
                EncounterPlan.point(map, List.of(map.x(), map.y(), map.z()), false);
                terrain.load(region, map.stored(), version);
                lines.add("已映射 地形 " + map.id() + " 目标 " + area.count() + " 区块，含外围 " + map.stored().count());
            }
            val yaml = new YamlConfiguration();
            if (map != null) {
                put(yaml, "template", map.id(), "同版本离线地形。");
                put(yaml, "finish-condition", "true", "走到出口即可通过，可改为 NeigeItems 条件。");
                put(yaml, "challenge.timeout-seconds", 300, "挑战时限，以秒为单位。");
                yaml.setComments("challenge", List.of("从入口前往出口，默认不发奖励。"));
                for (int i = 0; i < 3; i++) put(yaml, "challenge.finish-" + "xyz".charAt(i), number(args, 12 + i), "出口脚部方块坐标。");
                put(yaml, "events.begin.trigger", "start", "成员到齐时触发。");
                yaml.setComments("events", List.of("新关卡事件，未导入旧脚本。"));
                yaml.setComments("events.begin", List.of("开场事件。"));
                put(yaml, "events.begin.actions", List.of("nd-broadcast: 请前往出口。"), "由 NeigeItems 执行的开场提示。");
            }
            val files = new ArrayList<Path>();
            for (val name : List.of("option.yml", "monster.yml", "obstacle.yml")) {
                val path = folder.resolve(name);
                if (Files.exists(path, LinkOption.NOFOLLOW_LINKS)) files.add(path);
            }
            for (val name : List.of("interact", "interct", "task", "actionscript", "kethers", "hologram")) {
                val path = folder.resolve(name);
                if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) continue;
                try (val entries = Files.list(directory(path))) {
                    files.addAll(entries.filter(f -> f.toString().endsWith(".yml")).limit(129).sorted().toList());
                }
            }
            if (files.size() > 128) throw new IOException("单次最多盘点 128 份玩法文件");
            val options = new LoaderOptions();
            options.setAllowDuplicateKeys(false);
            options.setMaxAliasesForCollections(0);
            options.setNestingDepthLimit(24);
            options.setCodePointLimit(262144);
            val reader = new Yaml(new SafeConstructor(options));
            long remaining = 2 << 20;
            for (val path : files) {
                val name = folder.relativize(path).toString().replace('\\', '/');
                if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || !path.toRealPath().equals(path)
                        || Files.size(path) > 262144 || (remaining -= Files.size(path)) < 0)
                    throw new IOException("玩法文件无效或超限 " + name);
                final Object content;
                try {
                    content = reader.load(Files.readString(path));
                } catch (RuntimeException invalid) {
                    lines.add("拒绝 " + name + " 旧 YAML 格式不安全或无法解析");
                    continue;
                }
                if (!(content instanceof Map<?, ?> fields)) {
                    lines.add("拒绝 " + name + " 根节点需要映射");
                    continue;
                }
                for (val field : fields.entrySet()) {
                    if (name.equals("option.yml") && "dungeon-area".equals(field.getKey()) && field.getValue() instanceof List<?> areas) {
                        for (int i = 0; i < areas.size(); i++) {
                            if (areas.get(i) instanceof Map<?, ?> box) {
                                for (val entry : box.entrySet()) area(lines, yaml, map, entry, i);
                            } else lines.add("拒绝 option.yml/dungeon-area[" + i + "] 区域格式无效");
                        }
                    } else describe(lines, name + "/" + label(field.getKey()), field.getValue());
                }
            }
            if (lines.isEmpty()) lines.add("没有可盘点的地形或玩法内容");
            return new OfflineImport(List.copyOf(lines), map, map == null ? null :
                    new Template.Draft(yaml.saveToString(), new ItemRules(yaml, Map.of())));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void put(@NonNull YamlConfiguration yaml, @NonNull String key, @NonNull Object value, @NonNull String comment) {
        yaml.set(key, value);
        if (yaml.getComments(key).isEmpty()) yaml.setComments(key, List.of(comment));
    }

    private static int number(String @NonNull [] args, int i) {
        return Integer.parseInt(args[i]);
    }

    private static @NonNull String label(@Nullable Object key) {
        return key instanceof String s && s.matches("[\\p{L}0-9_-]{1,64}") ? s : "(无效名称)";
    }

    private static void area(@NonNull List<String> lines, @NonNull YamlConfiguration yaml, @Nullable Template map,
                             Map.@NonNull Entry<?, ?> entry, int i) {
        val id = label(entry.getKey());
        val path = "option.yml/dungeon-area[" + i + "]/" + id;
        if (!EncounterPlan.id(id) || yaml.contains("regions." + id) || !(entry.getValue() instanceof String text)
                || !text.matches("-?\\d+(,-?\\d+){2}/-?\\d+(,-?\\d+){2}")) {
            lines.add("拒绝 " + path + " 名称重复或格式无效");
            return;
        }
        try {
            val points = Arrays.stream(text.split("/")).map(p -> Arrays.stream(p.split(",")).map(Integer::valueOf).toList()).toList();
            for (val point : points) {
                if (map != null) EncounterPlan.point(map, point, false);
                if (point.get(1) < -63 || point.get(1) > 318) throw new IllegalArgumentException();
            }
            put(yaml, "regions." + id, points, "从旧地图转换的两个含端点角点。");
            yaml.setComments("regions", List.of("已转换的区域，发布前检查范围。"));
            lines.add("已映射 " + path + " → regions." + id);
        } catch (IllegalArgumentException e) {
            lines.add("拒绝 " + path + " 坐标越界");
        }
    }

    private static void describe(@NonNull List<String> lines, @NonNull String path, @Nullable Object value) {
        if (lines.size() >= 4096 || path.length() > 384) throw new IllegalArgumentException("盘点条目或层级超限");
        if (value instanceof List<?> list && !list.isEmpty()) {
            for (int i = 0; i < list.size(); i++) describe(lines, path + "[" + i + "]", list.get(i));
        } else if (value instanceof Map<?, ?> fields && !fields.isEmpty()) {
            fields.forEach((name, child) -> describe(lines, path + "/" + label(name), child));
        } else if (path.startsWith("kethers/") || UNSAFE.matcher(path).find()
                || value instanceof String text && UNSAFE.matcher(text).find()) {
            lines.add("拒绝 " + path + " 外部脚本或特权操作");
        } else {
            val target = path.startsWith("monster") ? "waves 与开源 NeigeMobs" : path.startsWith("obstacle") ? "regions 与 doors"
                    : path.startsWith("inter") ? "interactions" : path.startsWith("task") ? "timelines"
                    : path.startsWith("hologram") ? "displays" : path.contains("reward") ? "challenge.reward-actions"
                    : path.contains("condition") ? "policy.entry-condition 准入条件" : "NeigeItems 事件与动作组";
            lines.add("需手改 " + path + " → " + target);
        }
    }

    private static @NonNull String bounds(@NonNull Path dir) throws IOException {
        int count = 0, minX = Integer.MAX_VALUE, minZ = minX, maxX = Integer.MIN_VALUE, maxZ = maxX;
        try (val files = Files.list(dir)) {
            val paths = files.filter(p -> p.toString().endsWith(".mca")).limit(257).toList();
            if (paths.size() > 256) throw new IOException("单次最多扫描 256 个区域文件");
            for (val file : paths) {
                val key = REGION.matcher(file.getFileName().toString());
                if (!key.matches() || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                        || !file.toRealPath().equals(file)) throw new IOException("非法区域文件 " + file.getFileName());
                int rx = Integer.parseInt(key.group(1)), rz = Integer.parseInt(key.group(2));
                try (val in = new DataInputStream(new java.io.BufferedInputStream(Files.newInputStream(file)))) {
                    for (int i = 0; i < 1024; i++) {
                        if (in.readInt() == 0) continue;
                        int x = rx * 32 + i % 32, z = rz * 32 + i / 32;
                        minX = Math.min(minX, x);
                        minZ = Math.min(minZ, z);
                        maxX = Math.max(maxX, x);
                        maxZ = Math.max(maxZ, z);
                        count++;
                    }
                }
            }
        }
        if (count == 0) throw new IOException("没有区块记录");
        return "区块索引 " + count + "，范围 [" + minX + "," + minZ + "] 到 [" + maxX + "," + maxZ + "]，预览时校验所选范围";
    }
}
