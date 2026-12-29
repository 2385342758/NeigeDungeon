package pers.neige.dungeon.runtime.editor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import pers.neige.dungeon.integration.neigeitems.Messages;
import pers.neige.dungeon.runtime.DungeonEditor;
import pers.neige.dungeon.runtime.encounter.EncounterPlan;
import static pers.neige.dungeon.runtime.editor.OfflineImport.put;

/** 只提供明确的编辑操作，修改后仍交给完整的关卡编译器校验。 */
public final class EditNodes {
    static final @NonNull List<String> TABLES = List.of("waves", "doors", "interactions", "events", "groups",
            "regions", "checkpoints", "numbers", "timelines", "displays", "blocks", "deliveries", "entity-zones");
    private static final @NonNull List<String> TYPES = List.of("wave", "pack", "door", "interaction", "event",
            "group", "checkpoint", "number", "step", "display", "zone", "delivery");
    private static final @NonNull Set<String> INTS = Set.of("amount", "health", "threshold", "min-players",
            "max-players", "timeout-seconds", "reward-experience", "minimum");
    private static final @NonNull Set<String> FLAGS = Set.of("once", "consume", "cycle", "local", "npc", "remove");
    private static final @NonNull Set<String> TEXT = Set.of("type", "name", "provider", "target", "material",
            "rule", "source", "loot", "trigger", "content", "gui", "region", "wave");

    private EditNodes() {}

    public static @NonNull List<String> suggest(@NonNull YamlConfiguration yaml, String @NonNull [] args) {
        if (args.length < 3) return List.of();
        val op = args[1];
        val last = args[args.length - 1];
        List<String> options = switch (op) {
            case "add" -> args.length == 3 ? TYPES : List.of();
            case "select" -> List.of("corners", "position", "wave", "device", "block", "off");
            case "panel" -> TABLES;
            case "condition", "action", "else", "delete", "set", "wave", "device" -> {
                if (args.length == 4 && (op.equals("action") || op.equals("else"))) yield List.of("add", "remove", "move");
                if (args.length == 4 && op.equals("wave")) yield List.of("add", "remove");
                if (args.length != 3) yield List.of();
                val keys = new ArrayList<String>();
                if (op.equals("condition")) keys.addAll(List.of("entry", "finish"));
                if (op.equals("action")) keys.add("reward");
                for (val key : yaml.getKeys(true)) {
                    if (op.equals("wave") && pack(key)) keys.add(key.substring(6));
                    if (op.equals("device") && key.matches("interactions[.][a-z0-9_-]+")) keys.add(key.substring(13));
                    if (op.equals("delete") && removable(key)) keys.add(key);
                    if (op.equals("set") && scalar(key)) keys.add(key);
                    if (List.of("condition", "action", "else").contains(op) && script(key)) keys.add(key);
                }
                yield keys;
            }
            default -> List.of();
        };
        return options.stream().filter(it -> it.startsWith(last)).limit(80).toList();
    }

    public static void panel(@NonNull Player player, @NonNull String game, @NonNull YamlConfiguration yaml,
                      String @NonNull [] args, @NonNull Messages messages) {
        if (args.length == 2) {
            messages.send(player, "edit-panel", game, yaml.getString("template"));
            if (DungeonEditor.can(player, "script")) {
                val row = Component.text(messages.get("edit-existing") + "  ", NamedTextColor.GRAY).toBuilder();
                for (int i = 0; i < TABLES.size(); i++) {
                    val table = TABLES.get(i);
                    val node = yaml.getConfigurationSection(table);
                    if (node != null && !node.getKeys(false).isEmpty())
                        row.append(button(messages.get("edit-" + table) + " " + node.getKeys(false).size(), "panel " + table));
                }
                messages.send(player, "edit-controls", row.build());
                messages.send(player, "edit-controls", Component.text(messages.get("edit-new") + "  ", NamedTextColor.GRAY)
                        .append(button(messages.get("edit-waves"), "add wave "))
                        .append(button(messages.get("edit-events"), "add event "))
                        .append(button(messages.get("edit-interactions"), "add interaction "))
                        .append(button(messages.get("edit-doors"), "add door ")));
                messages.send(player, "edit-controls", Component.text(messages.get("edit-rules") + "  ", NamedTextColor.GRAY)
                        .append(button(messages.get("edit-entry"), "condition entry "))
                        .append(button(messages.get("edit-finish"), "condition finish "))
                        .append(button(messages.get("edit-reward"), "action reward add ")));
            }
            if (DungeonEditor.can(player, "layout"))
                messages.send(player, "edit-controls", Component.text(messages.get("edit-pick") + "  ", NamedTextColor.GRAY)
                        .append(button(messages.get("edit-corners"), "select corners"))
                        .append(button(messages.get("edit-position"), "select position"))
                        .append(button(messages.get("edit-blocks"), "select block "))
                        .append(button(messages.get("edit-off"), "select off")));
            messages.send(player, "edit-controls", Component.text(messages.get("edit-draft") + "  ", NamedTextColor.GRAY)
                    .append(button(messages.get("edit-info"), "info"))
                    .append(button(messages.get("edit-check"), "check"))
                    .append(button(messages.get("edit-undo"), "undo"))
                    .append(button(messages.get("edit-cancel"), "cancel")));
            return;
        }
        val key = args[2];
        if (!TABLES.contains(key) && !removable(key)) throw new IllegalArgumentException("请选择分类或已有对象");
        val node = yaml.getConfigurationSection(key);
        if (node == null) {
            if (!yaml.contains(key)) throw new IllegalArgumentException("对象不存在");
            messages.send(player, "edit-field", key, yaml.get(key));
        } else {
            messages.send(player, "edit-object", key);
            for (val name : node.getKeys(false)) {
                val path = key + "." + name;
                if (name.equals("packs") && node.isConfigurationSection(name)) {
                    for (val part : EncounterPlan.section(node, name).getKeys(false))
                        link(messages, player, part, "panel " + path + "." + part);
                } else if (TABLES.contains(key) || removable(path)) link(messages, player, name, "panel " + path);
                else if (name.equals("actions") || name.equals("else-actions")) {
                    val list = node.getStringList(name);
                    val prefix = name.equals("actions") ? "action " : "else ";
                    for (int i = 0; i < list.size(); i++) {
                        val line = (i + 1) + " " + list.get(i);
                        link(messages, player, name + " " + line, prefix + key + " " + line);
                    }
                    link(messages, player, "+ " + name, prefix + key + " add ");
                } else if (name.equals("condition")) link(messages, player, messages.get("edit-condition") + " " + node.get(name), "condition " + key + " ");
                else if (scalar(path)) link(messages, player, name + " " + node.get(name), "set " + path + " ");
                else messages.send(player, "edit-field", name, node.get(name));
            }
        }
        if (!TABLES.contains(key)) link(messages, player, messages.get("edit-delete") + " " + key, "delete " + key);
    }

    private static void link(@NonNull Messages messages, @NonNull Player player, @NonNull String label, @NonNull String op) {
        messages.send(player, "edit-controls", button(label, op));
    }

    private static @NonNull Component button(@NonNull String label, @NonNull String op) {
        val command = "/nd edit " + op;
        return Component.text("[" + label + "]  ", NamedTextColor.AQUA)
                .hoverEvent(Component.text(command, NamedTextColor.GRAY)).clickEvent(ClickEvent.suggestCommand(command));
    }

    private static boolean script(@NonNull String key) {
        return key.matches("((events|interactions|groups|deliveries|entity-zones)[.][a-z0-9_-]+|timelines[.][a-z0-9_-]+[.][0-9]+)");
    }

    public static boolean pack(@NonNull String key) {
        return key.matches("waves[.][a-z0-9_-]+([.]packs[.][a-z0-9_-]+)?");
    }

    private static boolean removable(@NonNull String key) {
        return pack(key) || script(key) || key.matches("(regions|doors|numbers|timelines|checkpoints|displays|blocks)[.][a-z0-9_-]+");
    }

    private static boolean scalar(@NonNull String key) {
        if (key.matches("(deliveries|interactions)[.][a-z0-9_-]+[.]item-condition[.]material")) return true;
        int dot = key.lastIndexOf('.');
        if (dot < 0) return false;
        val name = key.substring(dot + 1);
        val parent = key.substring(0, dot);
        return (parent.equals("challenge") || removable(parent)) && (INTS.contains(name) || FLAGS.contains(name) || TEXT.contains(name));
    }

    private static @NonNull String rest(String @NonNull [] args, int start) {
        if (args.length <= start) throw new IllegalArgumentException("缺少参数");
        return String.join(" ", Arrays.copyOfRange(args, start, args.length));
    }

    private static boolean flag(@NonNull String value) {
        if (!Set.of("true", "false").contains(value)) throw new IllegalArgumentException("需要 true 或 false");
        return Boolean.parseBoolean(value);
    }

    /** 返回是否改动了待编译的物品规则。 */
    public static boolean edit(@NonNull YamlConfiguration yaml, @NonNull List<Integer> xyz, String @NonNull [] args) {
        if (args.length < 3) throw new IllegalArgumentException("请选择对象，详见 /nd edit panel");
        val key = args[2];
        switch (args[1]) {
            case "add" -> {
                add(yaml, xyz, args);
                return key.equals("delivery") || key.equals("interaction") && args.length > 4 && args[4].equals("place");
            }
            case "delete" -> {
                if (args.length != 3 || !removable(key) || !yaml.contains(key)) throw new IllegalArgumentException("对象不存在");
                val item = yaml.contains(key + ".item-condition") || yaml.contains(key + ".rule");
                yaml.set(key, null);
                return item;
            }
            case "set" -> {
                val value = rest(args, 3);
                if (key.matches("(numbers|doors)[.][a-z0-9_-]+") && yaml.contains(key)) {
                    yaml.set(key, key.startsWith("numbers.") ? Integer.valueOf(value) : value);
                    return false;
                }
                int dot = key.lastIndexOf('.');
                if (!scalar(key) || !yaml.isConfigurationSection(key.substring(0, dot)))
                    throw new IllegalArgumentException("仅能设置已有对象的指定字段");
                val name = key.substring(dot + 1);
                if (value.equals("clear")) yaml.set(key, null);
                else put(yaml, key, INTS.contains(name) ? Integer.valueOf(value) : FLAGS.contains(name) ? flag(value) : value, "编辑器设置的 " + name + "。");
                return name.equals("rule") || key.endsWith(".item-condition.material");
            }
            case "condition" -> {
                if (!key.equals("entry") && !key.equals("finish") && !(script(key) && yaml.isConfigurationSection(key)))
                    throw new IllegalArgumentException("需要 entry、finish 或脚本节点");
                val path = key.equals("entry") || key.equals("finish") ? key + "-condition" : key + ".condition";
                val value = rest(args, 3);
                if (value.equals("clear") && key.equals("finish")) yaml.set(path, "true");
                else if (value.equals("clear")) yaml.set(path, null);
                else put(yaml, path, value, "执行前检查的 NeigeItems 条件。");
            }
            case "action", "else" -> {
                boolean branch = args[1].equals("else");
                boolean reward = !branch && key.equals("reward");
                if (args.length < 4 || !(reward || script(key) && yaml.isConfigurationSection(key)))
                    throw new IllegalArgumentException("需要已有脚本节点和行操作");
                val path = reward ? "challenge.reward-actions" : key + (branch ? ".else-actions" : ".actions");
                val actions = new ArrayList<Object>(yaml.getList(path, List.of()));
                switch (args[3]) {
                    case "add" -> actions.add(rest(args, 4));
                    case "remove" -> actions.remove(Integer.parseInt(rest(args, 4)) - 1);
                    case "move" -> {
                        if (args.length != 6) throw new IllegalArgumentException("move <原行> <目标行>");
                        val from = Integer.parseInt(args[4]) - 1;
                        actions.add(Integer.parseInt(args[5]) - 1, actions.remove(from));
                    }
                    default -> actions.set(Integer.parseInt(args[3]) - 1, rest(args, 4));
                }
                if (actions.isEmpty() && (branch || reward)) yaml.set(path, null);
                else put(yaml, path, actions, "由 NeigeItems 按顺序执行。");
            }
            default -> throw new IllegalArgumentException("可用操作 " + DungeonEditor.COMMANDS);
        }
        return false;
    }

    private static void add(@NonNull YamlConfiguration yaml, @NonNull List<Integer> xyz, String @NonNull [] args) {
        if (args.length < 4) throw new IllegalArgumentException("add " + TYPES + " <名称> [参数]");
        val type = args[2];
        val id = args[3];
        val parts = id.split("[.]", -1);
        val split = type.equals("pack") || type.equals("step");
        if (parts.length != (split ? 2 : 1) || !Arrays.stream(parts).allMatch(EncounterPlan::id)
                || type.equals("step") && !parts[1].matches("[1-9][0-9]*")) throw new IllegalArgumentException("对象名称无效");
        val path = switch (type) {
            case "pack" -> "waves." + parts[0] + ".packs." + parts[1];
            case "step" -> "timelines." + id;
            case "interaction" -> "interactions." + id;
            case "zone" -> "entity-zones." + id;
            case "delivery" -> "deliveries." + id;
            case "wave", "event", "group", "door", "number", "display", "checkpoint" -> type + "s." + id;
            default -> throw new IllegalArgumentException("可添加 " + TYPES);
        };
        if (yaml.contains(path)) throw new IllegalArgumentException("对象已存在 " + path);
        val value = args.length > 4 ? args[4] : "";
        switch (type) {
            case "wave", "pack" -> {
                if (value.isEmpty()) throw new IllegalArgumentException("需要开源 NeigeMobs 定义 ID");
                put(yaml, path + ".provider", "neigemobs", "开源 NeigeMobs 提供怪物。");
                put(yaml, path + ".type", value, "完整怪物定义 ID。");
                put(yaml, path + ".name", args.length > 5 ? rest(args, 5) : id, "关卡显示名。");
                put(yaml, path + ".positions", List.of(xyz), "波次可用的出生位置。");
            }
            case "door" -> put(yaml, path, rest(args, 4), "同名区域中的门材质或原墙。");
            case "checkpoint" -> put(yaml, path, xyz, "检查点的脚部坐标。");
            case "number" -> put(yaml, path, Integer.parseInt(rest(args, 4)), "每局初始整数。");
            case "display" -> {
                put(yaml, path + ".provider", "neigeengine", "开源 NeigeEngine 或原版文字。");
                put(yaml, path + ".at", xyz, "显示位置。");
                put(yaml, path + ".gui", value, "引擎投影定义。");
                put(yaml, path + ".content", rest(args, 5), "显示文字。");
            }
            case "interaction", "event", "step", "group", "zone", "delivery" -> {
                if (type.equals("zone") || type.equals("delivery")) {
                    put(yaml, path + ".region", value, "判定使用的命名区域。");
                    if (type.equals("zone")) put(yaml, path + ".minimum", Integer.parseInt(rest(args, 5)), "最少实体数量。");
                    else {
                        if (args.length != 7) throw new IllegalArgumentException("delivery <名> <区域> <物品> <数量>");
                        put(yaml, path + ".item-condition.material", args[5], "投递物品材质。");
                        yaml.setComments(path + ".item-condition", List.of("NeigeEngine 投递物品条件。"));
                        put(yaml, path + ".amount", Integer.parseInt(args[6]), "需要投递的数量。");
                    }
                } else if (type.equals("interaction")) {
                    put(yaml, path + ".type", value, "交互类型。");
                    put(yaml, path + ".at", xyz, "机关方块。");
                    if (value.equals("chest")) {
                        put(yaml, path + ".loot", rest(args, 5), "宝箱物品。");
                        put(yaml, path + ".amount", 1, "领取数量。");
                    } else if (!value.equals("switch")) {
                        if (args.length < 6) throw new IllegalArgumentException("需要方块材质");
                        put(yaml, path + ".material", args[5], "匹配的方块。");
                        if (value.equals("place")) {
                            put(yaml, path + ".item-condition.material", args[5], "手持物品材质。");
                            yaml.setComments(path + ".item-condition", List.of("NeigeEngine 放置物品条件。"));
                        }
                        if (value.equals("component")) put(yaml, path + ".provider", rest(args, 6), "组件名称。");
                    }
                } else if (type.equals("event")) {
                    put(yaml, path + ".trigger", rest(args, 4), "触发事件。");
                    if (Set.of("reach", "stay", "below").contains(value)) put(yaml, path + ".threshold", 1, "触发人数。");
                } else if (type.equals("group")) put(yaml, path + ".target", rest(args, 4), "动作执行对象。");
                put(yaml, path + ".actions", List.of("nd-broadcast: " + id), "示例提示，发布前请按玩法调整。");
            }
        }
        val table = path.substring(0, path.indexOf('.'));
        if (yaml.getComments(table).isEmpty()) yaml.setComments(table, List.of("关卡中的 " + table + " 定义。"));
        if (yaml.isConfigurationSection(path)) yaml.setComments(path, List.of("编辑器新建的 " + id + "。"));
        if (split) yaml.setComments(table + "." + parts[0], List.of("编辑器新建的 " + parts[0] + "。"));
        if (type.equals("pack")) yaml.setComments("waves." + parts[0] + ".packs", List.of("混合怪物组。"));
    }
}
