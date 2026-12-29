package pers.neige.dungeon.runtime.editor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.UUID;
import java.util.zip.DeflaterOutputStream;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.dungeon.common.Area;
import pers.neige.dungeon.config.Template;
import pers.neige.dungeon.platform.Terrain;
import pers.neige.dungeon.runtime.encounter.EncounterPlan;

/** 新目录只保存所选区块。先回读验证，再公布地图，最后原子发布玩法。 */
public final class TerrainFiles {
    private TerrainFiles() {}

    public record Result(@Nullable Template map, @Nullable UUID backup) {}

    public static void available(@NonNull Path root, @NonNull String map, @NonNull String game, boolean fresh) throws IOException {
        if (!EncounterPlan.id(map) || !EncounterPlan.id(game)) throw new IOException("地图或关卡 ID 无效");
        for (val folder : fresh ? java.util.List.of("templates", "dungeons", "encounters")
                : java.util.List.of("templates", "dungeons")) {
            val id = folder.equals("templates") || folder.equals("dungeons") ? map : game;
            val parent = root.resolve(folder);
            if (Files.exists(parent, LinkOption.NOFOLLOW_LINKS) && (!Files.isDirectory(parent, LinkOption.NOFOLLOW_LINKS)
                    || !parent.toRealPath().equals(parent))) throw new IOException("目标目录无效 " + folder);
            val path = parent.resolve(folder.equals("templates") ? id : id + ".yml");
            if (Files.exists(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("目标已存在 " + path);
        }
    }

    private static @NonNull String config(@NonNull Template t) {
        val yaml = """
                # 从同版离线副本导入的独立地形。
                terrain: region
                # 最西区块。
                min-x: %d
                # 最北区块。
                min-z: %d
                # 最东区块。
                max-x: %d
                # 最南区块。
                max-z: %d
                # 地图入口方块 X。
                spawn-x: %d
                # 地图入口脚部高度。
                spawn-y: %d
                # 地图入口方块 Z。
                spawn-z: %d
                # 新版本按需创建。
                reserve: false
                # 是否读取外围两圈。
                preload-border: %b
                # 实体走刻内缩圈数。
                entity-ticking-inset: %d
                # 创建时临时切换配置。
                experimental-config-swap: %b
                # 使用实例任务队列。
                experimental-main-queue: %b
                # 区块发布后立即尝试交付。
                immediate-delivery: %b
                """.formatted(t.area().minX(), t.area().minZ(), t.area().maxX(), t.area().maxZ(), t.x(), t.y(), t.z(),
                t.border(), t.ticking().getCore().minX() - t.area().minX(), t.configSwap(), t.mainQueue(), t.immediateDelivery());
        if (t.ticking().getSelection().isEmpty()) return yaml;
        return yaml + "# 按原地图的区块名单持票。\nticket-chunks: " + t.ticking().getTickets().stream()
                .map(c -> java.util.List.of(c.x(), c.z())).toList() + "\n";
    }

    // 同目录硬链接在目标已存在时失败，避免 ATOMIC_MOVE 在部分平台直接覆盖目标。
    private static void create(@NonNull Path target, @NonNull String text, @NonNull ArrayDeque<Path> created) throws IOException {
        val temp = Files.createTempFile(target.getParent(), ".edition-", ".tmp");
        try {
            Files.writeString(temp, text);
            Files.createLink(target, temp);
            created.push(target);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public static @NonNull Result publish(@NonNull EncounterFiles files, @NonNull Template map, int version,
                                    @NonNull Map<Long, byte[]> changes, @Nullable String previous, @NonNull String next) {
        val created = new ArrayDeque<Path>();
        try {
            val root = files.root().toRealPath();
            available(root, map.id(), files.id(), previous == null);
            val folder = EncounterFiles.directory(root, "templates").resolve(map.id());
            created.push(Files.createDirectory(folder));
            val region = Files.createDirectory(folder.resolve("region"));
            created.push(region);
            val area = map.stored();
            for (int z = area.minZ() >> 5; z <= area.maxZ() >> 5; z++) {
                for (int x = area.minX() >> 5; x <= area.maxX() >> 5; x++) {
                    val file = region.resolve(Area.file(x, z));
                    created.push(Files.createFile(file));
                    write(file, x, z, area, map.terrain(), changes);
                }
            }
            val terrain = new Terrain();
            terrain.load(region, area, version);
            val installed = map.edition(map.id(), terrain);
            create(EncounterFiles.directory(root, "dungeons").resolve(map.id() + ".yml"), config(map), created);
            if (previous != null) return new Result(installed, files.publish(previous, next));
            create(EncounterFiles.directory(root, "encounters").resolve(files.id() + ".yml"), next, created);
            return new Result(installed, null);
        } catch (IOException | RuntimeException failure) {
            // 只撤回本次成功新建的条目，目录非空时保留现场。
            for (val path : created) {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException cleanup) {
                    failure.addSuppressed(cleanup);
                }
            }
            if (failure instanceof IOException io) throw new UncheckedIOException(io);
            throw (RuntimeException) failure;
        }
    }

    private static void write(@NonNull Path path, int rx, int rz, @NonNull Area area, @NonNull Terrain terrain,
                              @NonNull Map<Long, byte[]> changes) throws IOException {
        try (val out = new RandomAccessFile(path.toFile(), "rw")) {
            out.write(new byte[8192]);
            int sector = 2;
            for (int slot = 0; slot < 1024; slot++) {
                int x = rx * 32 + slot % 32, z = rz * 32 + slot / 32;
                if (!area.contains(x, z)) continue;
                long key = Area.key(x, z);
                val raw = changes.containsKey(key) ? changes.get(key) : terrain.original(key);
                val data = new ByteArrayOutputStream();
                try (val zip = new DeflaterOutputStream(data)) {
                    zip.write(raw);
                }
                int count = (data.size() + 5 + 4095) / 4096;
                if (count > 255) throw new IOException("区块超出内嵌格式限制 " + x + "," + z);
                out.seek(slot * 4L);
                out.writeInt((sector << 8) | count);
                out.seek(sector * 4096L);
                out.writeInt(data.size() + 1);
                out.writeByte(2);
                out.write(data.toByteArray());
                sector += count;
            }
            out.setLength(sector * 4096L);
        }
    }
}
