package pers.neige.dungeon.platform;

import java.nio.file.Path;
import lombok.NonNull;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftWorld;

/** 仅在专属实例通过卸载事件、真正进入 close 时丢弃维度数据。 */
final class InstanceStorage extends SavedDataStorage {
    private boolean discard, closing, discarded;

    InstanceStorage(@NonNull Path data, @NonNull MinecraftServer server) {
        super(data, server.getFixerUpper(), server.registryAccess());
    }

    boolean unload(@NonNull World world) {
        if (!Bukkit.isPrimaryThread() || Bukkit.isTickingWorlds() || discard || discarded || hasPendingWrites()
                || world.isAutoSave() || !world.getPlayers().isEmpty() || !world.getName().startsWith("nd_")
                || ((CraftWorld) world).getHandle().getDataStorage() != this) {
            throw new IllegalStateException("临时维度当前不能卸载");
        }
        discard = true;
        try {
            if (!Bukkit.unloadWorld(world, false)) return false;
            if (!discarded) throw new IllegalStateException("维度存储未关闭");
            return true;
        } finally {
            discard = false;
        }
    }

    @Override public void close() {
        closing = true;
        try {
            super.close();
        } finally {
            closing = false;
        }
    }

    @Override public void saveAndJoin() {
        if (discard && closing && !hasPendingWrites()) discarded = true;
        else super.saveAndJoin();
    }
}
