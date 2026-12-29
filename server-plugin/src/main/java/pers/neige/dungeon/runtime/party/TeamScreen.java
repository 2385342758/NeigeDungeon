package pers.neige.dungeon.runtime.party;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.Objects;
import lombok.NonNull;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.user.GuiSession;

/** 只在开源 NeigeEngine 启用后加载。快照附在引擎当前会话上，关闭或替换后不再可用。 */
public final class TeamScreen {
    private static final @NonNull String ID = "neigedungeon-party";

    private TeamScreen() {}

    public static void install(@NonNull Plugin dungeon, @NonNull Plugin engine) {
        val api = NeigeEnginePlugin.getInstance().getApi();
        if (api.guiIds().contains(ID)) return;
        val file = engine.getDataFolder().toPath().resolve("gui").resolve(ID + ".yml");
        if (Files.notExists(file, LinkOption.NOFOLLOW_LINKS)) {
            try (val input = Objects.requireNonNull(dungeon.getResource("neigeengine/" + ID + ".yml"))) {
                Files.copy(input, file);
            } catch (IOException e) {
                dungeon.getLogger().warning("无法安装组队界面 " + file + "，请检查引擎目录。");
                return;
            }
            NeigeEnginePlugin.getInstance().guiManager().reload();
        }
        if (!api.guiIds().contains(ID)) dungeon.getLogger().warning("请检查 " + file + " 并重载 NeigeEngine。");
    }

    static boolean ready(@NonNull Player player) {
        val api = NeigeEnginePlugin.getInstance().getApi();
        val link = api.player(player).link();
        return link != null && link.ready() && api.guiIds().contains(ID);
    }

    static boolean show(@NonNull TeamMenu.Window window) {
        val engine = NeigeEnginePlugin.getInstance();
        val view = engine.getApi().player(window.owner);
        view.open(ID);
        if (!(engine.guiManager().findInstance(window.owner, ID) instanceof GuiSession session)) return false;
        session.global.put(ID, window);
        window.labels.forEach(view::setVariable);
        return true;
    }

    static TeamMenu.@Nullable Window current(@NonNull Player player) {
        val active = NeigeEnginePlugin.getInstance().guiManager().findInstance(player, ID);
        return active instanceof GuiSession && active.global.get(ID) instanceof TeamMenu.Window window ? window : null;
    }

    static void close(@NonNull Player player) {
        if (current(player) != null) NeigeEnginePlugin.getInstance().getApi().player(player).close();
    }

    public static void shutdown() {
        for (val player : Bukkit.getOnlinePlayers()) close(player);
    }
}
