package pers.neige.dungeon.platform;

import java.util.Random;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import pers.neige.dungeon.config.Template;

@RequiredArgsConstructor
public final class VoidGenerator extends ChunkGenerator {
    private final @NonNull Template template;

    @Override public @NonNull Location getFixedSpawnLocation(@NonNull World world, @NonNull Random random) {
        return template.spawn(world);
    }

    @Override public void generateNoise(@NonNull WorldInfo world, @NonNull Random random, int x, int z,
                                        @NonNull ChunkData data) {
        if (template.terrain().empty() && template.area().contains(x, z)) {
            data.setRegion(0, template.y() - 1, 0, 16, template.y(), 16, Material.STONE_BRICKS);
        }
    }
}
