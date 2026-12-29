package pers.neige.dungeon.platform;

import ca.spottedleaf.moonrise.patches.nbt_rw.FastNBTParser;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftWorld;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import pers.neige.dungeon.common.Area;
import pers.neige.dungeon.common.RegionReader;

/** 保存解压后的只读字节。每次读取有独立游标，交由 Moonrise 原生解码。 */
public final class Terrain {
    @lombok.Getter private @Nullable String fingerprint;
    final @NonNull Set<Long> regions = new HashSet<>();
    private final @NonNull Map<Long, byte[]> chunks = new HashMap<>();
    private final @NonNull Set<Long> simple = new HashSet<>();

    boolean simple(int x, int z) { return simple.contains(Area.key(x, z)); }

    public boolean empty() { return chunks.isEmpty(); }

    /** 仅在主线程提取编辑世界已加载的区块，文件压缩和写盘交给工作线程。 */
    public static byte @NonNull [] capture(@NonNull World world, int x, int z) throws IOException {
        val level = ((CraftWorld) world).getHandle();
        val chunk = level.getChunkIfLoaded(x, z);
        if (chunk == null) throw new IOException("编辑区块未就绪 " + x + "," + z);
        val bytes = new ByteArrayOutputStream();
        net.minecraft.nbt.NbtIo.write(SerializableChunkData.copyOf(level, chunk).write(), new DataOutputStream(bytes));
        return bytes.toByteArray();
    }

    public byte @NonNull [] original(long key) throws IOException {
        val bytes = chunks.get(key);
        if (bytes == null) throw new IOException("原图缺少区块 " + key);
        return bytes.clone();
    }

    public void load(@NonNull Path path, @NonNull Area area, int version) throws IOException {
        fingerprint = RegionReader.visit(path, area, (x, z, bytes) -> {
            val tag = FastNBTParser.nbtIoRead(new DataInputStream(new ByteArrayInputStream(bytes)));
            if (tag.getIntOr("DataVersion", -1) != version || tag.getIntOr("xPos", Integer.MAX_VALUE) != x
                    || tag.getIntOr("zPos", Integer.MAX_VALUE) != z
                    || !"minecraft:full".equals(tag.getStringOr("Status", ""))
                    || tag.getListOrEmpty("sections").isEmpty()) {
                throw new IOException("需要 26.3 同坐标 FULL 区块，DataVersion=" + version);
            }
            regions.add(Area.key(x >> 5, z >> 5));
            chunks.put(Area.key(x, z), bytes);
            if (tag.getListOrEmpty("block_entities").isEmpty() && tag.getListOrEmpty("entities").isEmpty()
                    && tag.getListOrEmpty("block_ticks").isEmpty() && tag.getListOrEmpty("fluid_ticks").isEmpty()
                    && !tag.contains("UpgradeData") && !tag.contains("blending_data")) simple.add(Area.key(x, z));
        });
    }

    boolean has(int x, int z) { return chunks.containsKey(Area.key(x, z)); }

    @Nullable DataInputStream stream(int x, int z) {
        val bytes = chunks.get(Area.key(x, z));
        return bytes == null ? null : new DataInputStream(new ByteArrayInputStream(bytes));
    }
}
