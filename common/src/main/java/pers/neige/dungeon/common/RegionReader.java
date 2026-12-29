package pers.neige.dungeon.common;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** 仅在预热线程读取离线 Anvil 地形。拒绝外部块、重叠扇区和超限解压。 */
public final class RegionReader {
    private RegionReader() {}

    @FunctionalInterface
    public interface Visitor {
        void read(int x, int z, byte @NonNull [] bytes) throws IOException;
    }

    /** 指纹覆盖同一区域内每块的压缩格式、长度和原始负载。校验缓存时仍检查扇区，但不解压。 */
    public static @NonNull String visit(@NonNull Path directory, @NonNull Area area, @Nullable Visitor visitor) throws IOException {
        final MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
        long remaining = 256L << 20;
        for (int rz = area.minZ() >> 5; rz <= area.maxZ() >> 5; rz++) {
            for (int rx = area.minX() >> 5; rx <= area.maxX() >> 5; rx++) {
                val path = directory.resolve(Area.file(rx, rz));
                if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("缺少地形 " + path);
                try (val file = new RandomAccessFile(path.toFile(), "r")) {
                    long size = file.length();
                    if (size < 8192) throw new IOException("区域头不完整 " + path);
                    val header = java.nio.ByteBuffer.allocate(4096);
                    file.readFully(header.array());
                    val prefix = java.nio.ByteBuffer.allocate(5);
                    val used = new java.util.BitSet();
                    for (int slot = 0; slot < 1024; slot++) {
                        int x = rx * 32 + slot % 32, z = rz * 32 + slot / 32;
                        if (!area.contains(x, z)) continue;
                        try {
                            int entry = header.getInt(slot * 4), offset = entry >>> 8, sectors = entry & 255;
                            if (offset < 2 || sectors == 0 || (offset + sectors) * 4096L > size
                                    || used.nextSetBit(offset) >= 0 && used.nextSetBit(offset) < offset + sectors) {
                                throw new IOException("区块不存在或扇区无效");
                            }
                            used.set(offset, offset + sectors);
                            file.seek(offset * 4096L);
                            file.readFully(prefix.array());
                            int length = prefix.getInt(0);
                            if (length <= 1 || length + 4L > sectors * 4096L) throw new IOException("区块长度无效");
                            int format = prefix.get(4) & 255;
                            val body = new byte[length - 1];
                            file.readFully(body);
                            digest.update(prefix.array());
                            digest.update(body);
                            if (visitor == null) continue;
                            val source = new ByteArrayInputStream(body);
                            try (val decoded = switch (format) {
                                case 1 -> new GZIPInputStream(source);
                                case 2 -> new InflaterInputStream(source);
                                case 3 -> source;
                                default -> throw new IOException("不支持的压缩或外部区块 " + format);
                            }) {
                                val bytes = decoded.readNBytes((8 << 20) + 1);
                                if (bytes.length == 0 || bytes.length > 8 << 20 || (remaining -= bytes.length) < 0) {
                                    throw new IOException("NBT 为空或超过容量限制");
                                }
                                visitor.read(x, z, bytes);
                            }
                        } catch (IOException | RuntimeException error) {
                            throw new IOException(path + " [" + x + "," + z + "] " + error.getMessage(), error);
                        }
                    }
                }
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
