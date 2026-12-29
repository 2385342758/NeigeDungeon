package pers.neige.dungeon.platform;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import net.minecraft.nbt.NBTCompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.level.WorldServer;
import org.jetbrains.annotations.Nullable;
import org.bukkit.World;
import org.bukkit.craftbukkit.v1_20_R1.CraftWorld;
import net.minecraft.world.level.chunk.storage.ChunkRegionLoader;
import pers.neige.dungeon.common.Area;
import pers.neige.dungeon.common.RegionReader;

/** 只读原件。I/O 线程只向本次请求交付深复制的 NBT。 */
public final class Terrain {
    @lombok.Getter private @Nullable String fingerprint;
    final @NonNull Set<Long> regions = new HashSet<>();
    private final @NonNull Map<Long, NBTTagCompound> chunks = new HashMap<>();
    private volatile @NonNull Map<Long, LegacySections> snapshots = Map.of();
    private volatile boolean warmed;

    boolean warmed() { return warmed; }

    public boolean empty() { return chunks.isEmpty(); }

    /** 仅在主线程提取编辑世界已加载的区块，文件压缩和写盘交给工作线程。 */
    public static byte @NonNull [] capture(@NonNull World world, int x, int z) throws IOException {
        val level = ((CraftWorld) world).getHandle();
        val chunk = level.getChunkIfLoaded(x, z);
        if (chunk == null) throw new IOException("编辑区块未就绪 " + x + "," + z);
        val bytes = new ByteArrayOutputStream();
        NBTCompressedStreamTools.a(ChunkRegionLoader.a(level, chunk), (java.io.DataOutput) new DataOutputStream(bytes));
        return bytes.toByteArray();
    }

    public byte @NonNull [] original(long key) throws IOException {
        val tag = chunks.get(key);
        if (tag == null) throw new IOException("原图缺少区块 " + key);
        val bytes = new ByteArrayOutputStream();
        NBTCompressedStreamTools.a(tag, (java.io.DataOutput) new DataOutputStream(bytes));
        return bytes.toByteArray();
    }

    public void load(@NonNull Path path, @NonNull Area area, int version) throws IOException {
        fingerprint = RegionReader.visit(path, area, (x, z, bytes) -> {
            val tag = NBTCompressedStreamTools.a((DataInput) new DataInputStream(new ByteArrayInputStream(bytes)));
            if (tag.h("DataVersion") != version || tag.c("xPos") == null || tag.c("zPos") == null
                    || tag.h("xPos") != x || tag.h("zPos") != z || !"minecraft:full".equals(tag.l("Status"))
                    || tag.c("sections", 10).isEmpty()) {
                throw new IOException("需要 1.20.1 同坐标 FULL 区块，DataVersion=" + version);
            }
            regions.add(Area.key(x >> 5, z >> 5));
            chunks.put(Area.key(x, z), tag);
        });
    }

    synchronized void warm(@NonNull WorldServer level) {
        if (warmed) return;
        val ready = new HashMap<Long, LegacySections>();
        chunks.forEach((key, tag) -> {
            try {
                ready.put(key, new LegacySections(level, tag.h()));
            } catch (IllegalArgumentException | ReflectiveOperationException ignored) {
                // 箱子、计划刻、结构等使用 Paper 原生反序列化。
            }
        });
        snapshots = Map.copyOf(ready);
        warmed = true;
    }

    boolean has(int x, int z) { return chunks.containsKey(Area.key(x, z)); }
    boolean simple(int x, int z) { return snapshots.containsKey(Area.key(x, z)); }

    @Nullable NBTTagCompound copy(long key) {
        val tag = chunks.get(key);
        return tag == null ? null : tag.h();
    }

    @Nullable LegacySections snapshot(long key) { return snapshots.get(key); }
}
