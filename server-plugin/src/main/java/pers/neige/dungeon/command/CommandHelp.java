package pers.neige.dungeon.command;

import java.util.List;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pers.neige.dungeon.integration.neigeitems.Messages;
import pers.neige.dungeon.runtime.DungeonEditor;

@RequiredArgsConstructor
final class CommandHelp {
    private final @NonNull Messages messages;
    private static final @NonNull List<String> PLAYER = List.of("menu", "start", "team", "chat", "revive", "trigger");

    static boolean admin(@NonNull CommandSender sender) {
        return sender.hasPermission("neigedungeon.admin");
    }

    static boolean allowed(@NonNull CommandSender sender, @NonNull String id) {
        if (id.equals("help")) return true;
        if (id.equals("edit") || id.equals("import")) return sender instanceof Player p && DungeonEditor.can(p, "view")
                && (id.equals("edit") || DungeonEditor.can(p, "terrain"));
        if (id.equals("leave") || id.equals("recover")) return true;
        return admin(sender) || sender.hasPermission("neigedungeon.use")
                && (id.equals("status") || PLAYER.contains(id) && sender.hasPermission("neigedungeon." + id));
    }

    static boolean editor(@NonNull Player player, @NonNull String id) {
        return switch (id) {
            case "open", "panel", "info", "cancel", "check", "help" -> true;
            case "pos1", "pos2", "spawn", "region", "finish", "device", "wave", "block", "select" -> DungeonEditor.can(player, "layout");
            case "publish" -> DungeonEditor.can(player, "publish");
            case "undo" -> DungeonEditor.can(player, "layout") || DungeonEditor.can(player, "script");
            default -> DungeonEditor.can(player, "script");
        };
    }

    void show(@NonNull CommandSender sender, @NonNull String group) {
        if (!allowed(sender, group)) {
            messages.send(sender, "denied");
            return;
        }
        switch (group) {
            case "team" -> messages.send(sender, "team-help");
            case "edit" -> {
                val p = (Player) sender;
                messages.send(p, "help-view");
                for (val part : List.of("layout", "script", "publish"))
                    if (DungeonEditor.can(p, part)) messages.send(p, "help-" + part);
                if (editor(p, "undo")) messages.send(p, "help-undo");
            }
            case "import" -> messages.send(sender, "help-terrain");
            case "admin" -> messages.send(sender, "help-manage");
            case "debug" -> messages.send(sender, "help-debug");
            default -> {
                messages.send(sender, "help");
                messages.send(sender, "help-console");
                if (allowed(sender, "status")) messages.send(sender, "help-status");
                if (sender instanceof Player) {
                    for (val id : PLAYER) if (allowed(sender, id)) messages.send(sender, "help-" + id);
                    messages.send(sender, "help-safety");
                    if (allowed(sender, "edit")) messages.send(sender, "help-edit");
                    if (allowed(sender, "import")) messages.send(sender, "help-import");
                }
                if (admin(sender)) messages.send(sender, "help-admin");
            }
        }
    }
}
