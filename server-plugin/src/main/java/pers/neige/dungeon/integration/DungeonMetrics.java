package pers.neige.dungeon.integration;

import lombok.NonNull;
import lombok.val;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

public final class DungeonMetrics {
    private static final int SERVICE_ID = 36357;

    private DungeonMetrics() {}

    public static @Nullable AutoCloseable start(@NonNull JavaPlugin plugin, @NonNull Plugin items) {
        try {
            // 仅从已启用的 NeigeItems 运行包加载，沿用它的 bStats 共享配置。
            val type = items.getClass().getClassLoader().loadClass("pers.neige.neigeitems.libs.bstats.bukkit.Metrics");
            val shutdown = type.getMethod("shutdown");
            val metrics = type.getConstructor(JavaPlugin.class, int.class).newInstance(plugin, SERVICE_ID);
            return () -> shutdown.invoke(metrics);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            plugin.getLogger().warning("未能启动 NeigeDungeon bStats 统计，已跳过 " + error.getClass().getSimpleName());
            return null;
        }
    }
}
