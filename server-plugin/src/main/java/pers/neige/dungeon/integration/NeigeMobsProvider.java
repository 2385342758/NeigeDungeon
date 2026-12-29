package pers.neige.dungeon.integration;

import java.util.Set;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;
import pers.neige.dungeon.runtime.DungeonProviders;
import pers.neige.mobs.NeigeMobsPlugin;
import pers.neige.mobs.api.NeigeMobsApi;

/** 只在 NeigeMobs 启用后加载，原版波次无需安装附属。 */
@RequiredArgsConstructor
public final class NeigeMobsProvider implements DungeonProviders.Mob {
    private final @NonNull NeigeMobsApi api;
    private @NonNull String revision = "";
    private @NonNull Set<String> ids = Set.of();

    public static void install(@NonNull DungeonProviders providers, @NonNull Plugin owner) {
        providers.mob(owner, "neigemobs", new NeigeMobsProvider(((NeigeMobsPlugin) owner).getApi()));
    }

    @Override public boolean supports(@NonNull String type) {
        val current = api.revision();
        if (!revision.equals(current)) {
            ids = api.mobIds();
            revision = current;
        }
        return ids.contains(type);
    }

    @Override public @NonNull LivingEntity spawn(@NonNull String type, @NonNull Location at) {
        val instance = api.spawn(type, at);
        if (instance == null) throw new IllegalStateException("NeigeMobs 未能生成 " + type);
        return instance.getMob();
    }
}
