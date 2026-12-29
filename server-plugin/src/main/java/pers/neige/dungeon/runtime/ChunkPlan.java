package pers.neige.dungeon.runtime;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Set;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import pers.neige.dungeon.common.Area;
import pers.neige.dungeon.platform.WorldAccess;

/** 模板只读的持票区和邻区并集。每个实例单独记录未发布位。 */
@Getter
public final class ChunkPlan {
    public record Cell(int x, int z, int distance) {}

    private final @NonNull Area core;
    private final @NonNull Set<Long> selection;
    private final @NonNull List<Cell> tickets, neighbors;
    private final int radius;
    @Getter(lombok.AccessLevel.NONE) private final @NonNull BitSet required = new BitSet();

    public ChunkPlan(@NonNull Area area, @NonNull Area core, @NonNull Set<Long> selection) {
        this.core = core;
        this.selection = Set.copyOf(selection);
        radius = Math.max(2, core.minX() - area.minX() + WorldAccess.LIGHT_BORDER);
        val levels = new byte[(core.maxX() - core.minX() + 1 + 2 * radius) * (core.maxZ() - core.minZ() + 1 + 2 * radius)];
        Arrays.fill(levels, Byte.MAX_VALUE);
        val active = new ArrayList<Cell>();
        core.each((x, z) -> {
            if (!contains(x, z)) return;
            active.add(new Cell(x, z, 0));
            for (int dz = -radius; dz <= radius; dz++) for (int dx = -radius; dx <= radius; dx++) {
                int i = index(x + dx, z + dz);
                levels[i] = (byte) Math.min(levels[i], Math.max(Math.abs(dx), Math.abs(dz)));
            }
        });
        val outer = new ArrayList<Cell>();
        for (int z = core.minZ() - radius; z <= core.maxZ() + radius; z++) {
            for (int x = core.minX() - radius; x <= core.maxX() + radius; x++) {
                int i = index(x, z);
                if (levels[i] > radius) continue;
                required.set(i);
                if (levels[i] > 0 && (!core.equals(area) || !selection.isEmpty())) outer.add(new Cell(x, z, levels[i]));
            }
        }
        tickets = List.copyOf(active);
        neighbors = List.copyOf(outer);
    }

    public boolean contains(int x, int z) {
        return core.contains(x, z) && (selection.isEmpty() || selection.contains(Area.key(x, z)));
    }

    int index(int x, int z) {
        if (core.distance(x, z) > radius) return -1;
        return (z - core.minZ() + radius) * (core.maxX() - core.minX() + 1 + 2 * radius) + x - core.minX() + radius;
    }

    public int cost() { return required.cardinality(); }

    @NonNull BitSet pending() { return (BitSet) required.clone(); }
}
