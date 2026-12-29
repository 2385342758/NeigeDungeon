package pers.neige.dungeon;

import java.util.UUID;
import lombok.NonNull;
import org.bukkit.Location;
import org.bukkit.World;

/** 仅在主线程使用。销毁后释放对本对象和世界的引用。 */
public record Dungeon(@NonNull UUID id, @NonNull String template, @NonNull World world, int x, int y, int z,
                      int chunks, int memoryReads, int sectionCopies) {
    public @NonNull Location spawn() {
        return new Location(world, x + 0.5, y, z + 0.5);
    }
}
