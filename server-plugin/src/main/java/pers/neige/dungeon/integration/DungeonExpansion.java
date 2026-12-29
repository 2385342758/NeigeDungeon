package pers.neige.dungeon.integration;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import me.clip.placeholderapi.PlaceholderAPI;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.Nullable;
import pers.neige.dungeon.NeigeDungeonPlugin;
import pers.neige.dungeon.api.ChallengeStatus;
import pers.neige.dungeon.runtime.DungeonProviders;

/** 只在 PlaceholderAPI 已启用时加载。异步请求不接触 Bukkit 实体或局内集合。 */
@RequiredArgsConstructor
public final class DungeonExpansion extends PlaceholderExpansion {
    private final @NonNull NeigeDungeonPlugin plugin;

    public static @NonNull Runnable install(@NonNull NeigeDungeonPlugin plugin, @NonNull org.bukkit.plugin.Plugin owner) {
        val expansion = new DungeonExpansion(plugin);
        if (!expansion.register()) throw new IllegalStateException("neigedungeon 占位符已注册");
        try {
            plugin.dungeons().providers().variable(owner, "papi", new DungeonProviders.Variable() {
                @Override public boolean supports(@NonNull String key) {
                    int i = key.indexOf('_');
                    return i > 0 && PlaceholderAPI.isRegistered(key.substring(0, i));
                }

                @Override public @NonNull String read(@NonNull org.bukkit.entity.Player player,
                                                     @NonNull ChallengeStatus status, @NonNull String key) {
                    val placeholder = "%" + key + "%";
                    val value = PlaceholderAPI.setPlaceholders(player, placeholder);
                    if (placeholder.equals(value)) throw new IllegalArgumentException("占位符未注册 " + key);
                    return value;
                }
            });
        } catch (RuntimeException | LinkageError e) {
            expansion.unregister();
            throw e;
        }
        return expansion::unregister;
    }

    @Override public @NonNull String getIdentifier() { return "neigedungeon"; }
    @Override public @NonNull String getAuthor() { return "Neige"; }
    @Override public @NonNull String getVersion() { return plugin.getDescription().getVersion(); }
    @Override public boolean persist() { return true; }

    @Override public @Nullable String onRequest(@Nullable OfflinePlayer player, @NonNull String key) {
        if (!Bukkit.isPrimaryThread() || player == null || !plugin.isEnabled()) return "";
        return plugin.dungeons().variable(player.getUniqueId(), key);
    }
}
