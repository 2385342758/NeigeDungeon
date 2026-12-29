package pers.neige.dungeon.platform;

import io.papermc.paper.configuration.GlobalConfiguration;
import net.minecraft.world.level.chunk.storage.RegionFile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.bukkit.WorldCreator;
import org.jetbrains.annotations.Nullable;
import pers.neige.dungeon.common.Area;

/** 仅管理本次排他创建的目录。注册成功后区域文件由 Paper 关闭。 */
public abstract class WorldFiles {
    final @NonNull WorldCreator creator;
    final @NonNull Terrain terrain;
    final @NonNull Map<Long, RegionFile> regions = new LinkedHashMap<>();
    final @NonNull Set<Long> reads = ConcurrentHashMap.newKeySet();
    final @NonNull AtomicInteger assembled = new AtomicInteger();
    @Getter final @NonNull Path directory;
    private final @NonNull String name;
    private final @NonNull Path marker;
    private boolean owned;
    boolean installed;
    @Nullable FullQueue queue;

    public final int fastFull() { return queue == null ? 0 : queue.skipped; }
    public final int offThreadChecks() { return queue == null ? 0 : queue.checkedOffThread.get(); }

    public final boolean covered(@NonNull Area area) {
        for (int z = area.minZ(); z <= area.maxZ(); z++) for (int x = area.minX(); x <= area.maxX(); x++) {
            if (!reads.contains(Area.key(x, z))) return false;
        }
        return true;
    }

    WorldFiles(@NonNull WorldCreator creator, @NonNull Terrain terrain, @NonNull Path directory) {
        this.creator = creator;
        this.terrain = terrain;
        this.directory = directory.toAbsolutePath().normalize();
        this.name = creator.name();
        marker = this.directory.resolve(".neigedungeon");
        if (!name.matches("nd_[a-f0-9]{32}") || !name.equals(this.directory.getFileName().toString())) {
            throw new IllegalArgumentException("实例路径不匹配");
        }
        if (!terrain.empty() && terrain.regions.size() + 8 >= GlobalConfiguration.get().misc.regionFileCacheSize) {
            throw new IllegalStateException("Paper 区域文件缓存过小");
        }
    }

    public final int reads() { return reads.size(); }
    public final boolean covered(@NonNull Set<Long> chunks) { return reads.containsAll(chunks); }
    public final int assembled() { return assembled.get(); }

    abstract void open() throws IOException;
    abstract void closeUnused();
    abstract @NonNull RegionFile region(@NonNull Path path) throws IOException;

    public final void prepare() throws IOException {
        Files.createDirectories(directory.getParent());
        Files.createDirectory(directory);
        Files.writeString(marker, name, StandardOpenOption.CREATE_NEW);
        owned = true;
        Files.createDirectory(directory.resolve("data"));
        open();
        if (!terrain.empty()) {
            val dir = Files.createDirectory(directory.resolve("region"));
            for (long key : terrain.regions) {
                regions.put(key, region(dir.resolve(Area.file((int) key, (int) (key >> 32)))));
            }
        }
    }

    public final void cleanup() throws IOException {
        if (!owned) return;
        closeUnused();
        if (!installed) for (val region : regions.values()) region.close();
        if (!Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS) || !Files.readString(marker).equals(name)
                || !directory.toRealPath().equals(directory.getParent().toRealPath().resolve(name))) {
            throw new IOException("无法确认临时目录的所有权 " + directory);
        }
        val root = directory.toRealPath();
        try (val paths = Files.walk(directory)) {
            val files = paths.sorted(Comparator.reverseOrder()).toList();
            for (val file : files) {
                if (Files.isSymbolicLink(file) || !file.toRealPath().startsWith(root)) {
                    throw new IOException("实例目录含外部路径 " + file);
                }
            }
            // 先清理内容，遇到占用时保留所有权标记供重试。
            for (val file : files) if (!file.equals(directory) && !file.equals(marker)) Files.delete(file);
        }
        Files.delete(marker);
        Files.delete(directory);
        owned = false;
    }
}
