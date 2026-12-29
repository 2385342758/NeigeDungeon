package pers.neige.dungeon.integration.neigeitems;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.NonNull;
import lombok.val;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import pers.neige.dungeon.config.PluginConfig;

/** 菜单只取文本。提示在发布前编译，每个接收者拥有独立的动作上下文。 */
public final class Messages {
    public interface Notice {
        void run(@NonNull CommandSender sender, @NonNull Map<String, Object> values);
    }

    public interface Compiler {
        @NonNull Notice notice(@NonNull String key, @NonNull List<?> actions);
    }

    private static final @NonNull Pattern TOKEN = Pattern.compile("\\{(\\d{1,3})}");
    private @NonNull PluginConfig config = PluginConfig.DEFAULTS;
    private @NonNull Map<String, Notice> actions = Map.of();

    public @NonNull Runnable prepare(@NonNull PluginConfig next, @NonNull Compiler compiler) {
        if (!actions.isEmpty() && config.actions().equals(PluginConfig.DEFAULTS.actions())
                && next.actions().equals(config.actions())) return () -> config = next;
        val compiled = new HashMap<String, Notice>();
        for (val entry : next.actions().entrySet()) {
            val key = entry.getKey();
            val lines = entry.getValue();
            try {
                // 只复用本管理器的内置文本动作。外部动作和复合定义仍需重新校验注册关系。
                val reuse = actions.containsKey(key) && lines.equals(config.actions().get(key))
                        && lines.stream().allMatch(line -> line instanceof String text && text.startsWith("tell-or-print: "));
                compiled.put(key, reuse ? actions.get(key) : compiler.notice(key, lines));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("config.yml actions." + key + " " + e.getMessage(), e);
            }
        }
        return () -> {
            config = next;
            actions = Map.copyOf(compiled);
        };
    }

    public @NonNull String get(@NonNull String key, Object @NonNull ... args) {
        return TOKEN.matcher(color(config.menu().get(key))).replaceAll(m -> {
            int i = Integer.parseInt(m.group(1));
            return Matcher.quoteReplacement(i < args.length ? String.valueOf(args[i]) : m.group());
        });
    }

    public void send(@NonNull CommandSender sender, @NonNull String key, Object @NonNull ... args) {
        val values = new HashMap<String, Object>();
        values.put("prefix", color(config.prefix()));
        val keys = parameters(key);
        for (int i = 0; i < keys.size(); i++) values.put(keys.get(i), String.valueOf(args[i]));
        if (key.equals("save-region")) values.put("clipboard", args[1]);
        if (key.equals("edit-controls")) values.put("controls", args[0]);
        try {
            actions.get(key).run(sender, values);
        } catch (RuntimeException | LinkageError e) {
            Bukkit.getLogger().log(Level.WARNING, "[NeigeDungeon] actions." + key + " 执行失败", e);
        }
    }

    public static void copy(@NonNull CommandSender sender, @NonNull String text, @NonNull Map<String, Object> values) {
        sender.sendMessage(LegacyComponentSerializer.legacySection().deserialize(color(text))
                .clickEvent(ClickEvent.copyToClipboard((String) values.get("clipboard"))));
    }

    private static @NonNull String color(@NonNull String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    private static @NonNull List<String> parameters(@NonNull String key) {
        return switch (key) {
            case "available", "unknown", "reloaded" -> List.of("templates");
            case "size" -> List.of("min", "max");
            case "unavailable", "ineligible", "pending", "rejoined", "invited", "sent", "joined", "declined",
                    "transferred", "applied", "applying", "edit-new" -> List.of("name");
            case "missing-ticket" -> List.of("name", "amount", "item");
            case "cooldown" -> List.of("name", "seconds");
            case "queue" -> List.of("template", "position");
            case "preparing" -> List.of("template", "size");
            case "started" -> List.of("seconds", "x", "y", "z");
            case "encounter", "wipe", "seat" -> List.of("seconds");
            case "down" -> List.of("remaining");
            case "revived" -> List.of("name", "remaining");
            case "lives" -> List.of("remaining", "down", "offline");
            case "entry-failed", "content-error", "unconfirmed", "destroyed" -> List.of("id");
            case "parameters" -> List.of("parameters");
            case "invalid-parameters", "error", "edit-error" -> List.of("reason");
            case "chat" -> List.of("name", "message");
            case "members" -> List.of("members");
            case "listing" -> List.of("name", "size", "limit");
            case "directory", "save-region", "instances" -> List.of("count");
            case "proposed" -> List.of("name", "code");
            case "status" -> List.of("version", "server");
            case "progress" -> List.of("template", "id", "phase", "result");
            case "overview" -> List.of("templates", "count");
            case "pool" -> List.of("map", "ready", "target", "preparing", "chunks", "failures",
                    "hits", "pending", "cold", "delivered", "average");
            case "instance" -> List.of("id", "state", "kind");
            case "queued" -> List.of("id", "template", "position");
            case "ready" -> List.of("id", "chunks");
            case "inactive" -> List.of("template");
            case "debug-batch" -> List.of("waiting", "remaining");
            case "debug-component" -> List.of("key", "description");
            case "debug-value", "edit-field" -> List.of("key", "value");
            case "debug-group" -> List.of("preview");
            case "edit-position" -> List.of("position");
            case "import-report" -> List.of("page", "pages");
            case "import-line" -> List.of("line");
            case "edit-status" -> List.of("name", "phase", "changes", "id", "backup", "error");
            case "edit-backup" -> List.of("backup");
            case "edit-open", "edit-panel" -> List.of("name", "map");
            case "edit-select" -> List.of("mode");
            case "edit-point", "edit-updated" -> List.of("operation", "position");
            case "edit-object" -> List.of("key");
            default -> List.of();
        };
    }
}
