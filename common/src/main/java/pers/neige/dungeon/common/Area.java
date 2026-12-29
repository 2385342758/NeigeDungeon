package pers.neige.dungeon.common;

import java.util.function.BiConsumer;
import lombok.NonNull;

/** 坐标按区块计，边界均包含在内。 */
public record Area(int minX, int minZ, int maxX, int maxZ) {
    public Area {
        if (minX < -1_874_990 || minZ < -1_874_990 || maxX > 1_874_990 || maxZ > 1_874_990
                || minX > maxX || minZ > maxZ || (maxX - minX + 1L) * (maxZ - minZ + 1L) > 1024) {
            throw new IllegalArgumentException("区块范围无效或超过 1024 块");
        }
    }

    public int count() {
        return (maxX - minX + 1) * (maxZ - minZ + 1);
    }

    public boolean contains(int x, int z) {
        return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    /** 区块与矩形相隔的圈数，矩形内部为 0。 */
    public int distance(int x, int z) {
        return Math.max(0, Math.max(Math.max(minX - x, x - maxX), Math.max(minZ - z, z - maxZ)));
    }

    public void each(@NonNull BiConsumer<Integer, Integer> consumer) {
        for (int z = minZ; z <= maxZ; z++) {
            for (int x = minX; x <= maxX; x++) consumer.accept(x, z);
        }
    }

    public static long key(int x, int z) {
        return Integer.toUnsignedLong(x) | ((long) z << 32);
    }

    public static @NonNull String file(int rx, int rz) {
        return "r." + rx + "." + rz + ".mca";
    }
}
