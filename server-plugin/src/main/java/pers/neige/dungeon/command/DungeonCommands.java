package pers.neige.dungeon.command;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.stream.Stream;
import lombok.NonNull;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pers.neige.colonel.arguments.impl.StringArgument;
import pers.neige.colonel.context.Context;
import pers.neige.colonel.node.impl.RootNode;
import pers.neige.colonel.reader.StringReader;
import pers.neige.dungeon.NeigeDungeonPlugin;
import pers.neige.dungeon.api.ChallengeStatus;
import pers.neige.dungeon.integration.neigeitems.Messages;
import pers.neige.dungeon.runtime.Challenges;
import pers.neige.dungeon.runtime.DungeonEditor;
import pers.neige.dungeon.runtime.DungeonService;
import pers.neige.dungeon.runtime.challenge.Recovery;
import pers.neige.dungeon.runtime.party.TeamMenu;

/** 使用 Colonel 同一棵树解析和补全，按节点 ID 检查已有权限，缩写没有独立授权。 */
public final class DungeonCommands {
    private final @NonNull RootNode<CommandSender, Void> root = new RootNode<>("neigedungeon");
    private final @NonNull NeigeDungeonPlugin plugin;
    private final @NonNull DungeonService api;
    private final @NonNull Challenges games;
    private final @NonNull DungeonEditor editor;
    private final @NonNull TeamMenu menu;
    private final @NonNull Messages messages;
    private final @NonNull CommandHelp help;

    public DungeonCommands(@NonNull NeigeDungeonPlugin plugin, @NonNull DungeonService api, @NonNull Challenges games, @NonNull DungeonEditor editor,
                           @NonNull TeamMenu menu) {
        this.plugin = plugin;
        this.api = api;
        this.games = games;
        this.editor = editor;
        this.menu = menu;
        messages = games.messages;
        help = new CommandHelp(messages);
    }

    public void register() {
        val pages = root.thenLiteral("help", "h");
        for (val group : List.of("team", "edit", "import", "admin", "debug"))
            pages.thenLiteral(group).setNullExecutor(c -> help.show(c.getSource(), group));
        root.thenLiteral("status", "st").setNullExecutor(c -> status(c.getSource()));
        val screen = root.thenLiteral("menu", "m");
        screen.setNullExecutor(c -> menu.open(player(c)));
        screen.thenArgument("button", word()).setNullExecutor(c -> menu.click(player(c), c.getLastArgument(String.class)));
        root.thenLiteral("chat", "c").thenArgument("message", tail())
                .setNullExecutor(c -> games.parties.chat(player(c), c.getLastArgument(String.class)));
        root.thenLiteral("trigger").thenArgument("key", word())
                .setNullExecutor(c -> games.trigger(player(c), c.getLastArgument(String.class)));
        val start = root.thenLiteral("start", "s").thenArgument("template", word())
                .setTaber((c, s) -> match(games.templates(), s));
        start.setNullExecutor(c -> games.start(player(c), c.getLastArgument(String.class)));
        start.thenArgument("parameters", tail()).setTaber((c, s) -> games.arguments(args(c)))
                .setNullExecutor(c -> games.start(player(c), c.getArgument("template", String.class),
                        c.getLastArgument(String.class).split(" +")));
        val revive = root.thenLiteral("revive", "rv");
        revive.setNullExecutor(c -> {
            if (!games.revive(player(c), false)) messages.send(c.getSource(), "revive-denied");
        });
        revive.thenArgument("player", word()).setTaber((c, s) -> CommandHelp.admin(c.getSource()) ? online(c, s) : List.of())
                .setNullExecutor(c -> {
                    val p = Bukkit.getPlayerExact(c.getLastArgument(String.class));
                    if (p == null || !games.revive(p, true)) messages.send(c.getSource(), "revive-denied");
                });
        root.thenLiteral("leave", "l").setNullExecutor(c -> {
            if (!api.leave(player(c))) messages.send(c.getSource(), "leave-failed");
        });
        root.thenLiteral("recover").setNullExecutor(c -> {
            val p = player(c);
            if (games.busy(p.getUniqueId()) || !Recovery.pending(p)) messages.send(p, "nothing");
            else api.recover(p);
        });
        team();
        editing();
        admin();
        val command = plugin.getCommand("neigedungeon");
        command.setExecutor((sender, ignored, label, args) -> {
            val c = root.parseExecuteContext(StringReader.of(String.join(" ", args).trim(), ' ', '\\'), sender);
            val id = c.size() == 0 ? "help" : c.get(0).getNode().getId();
            if (!CommandHelp.allowed(sender, id) || id.equals("revive") && c.size() > 1 && !CommandHelp.admin(sender))
                messages.send(sender, "denied");
            else if (!c.isExecutable() || c.getInput().canRead() || c.lastNode().getExecutor() == null)
                help.show(sender, id);
            else if (!(sender instanceof Player) && requiresPlayer(id, c.size())) messages.send(sender, "player-only");
            else {
                try {
                    c.execute();
                } catch (IllegalArgumentException e) {
                    messages.send(sender, "error", e.getMessage());
                }
            }
            return true;
        });
        command.setTabCompleter((sender, ignored, label, args) -> {
            val c = root.parseTabContext(StringReader.of(String.join(" ", args), ' ', '\\'), sender);
            if (c == null) return List.of();
            if (c.size() == 0) return c.tab().stream().filter(name ->
                    CommandHelp.allowed(sender, root.getLiteralNodes().get(name).getId())).sorted().toList();
            val id = c.get(0).getNode().getId();
            if (!CommandHelp.allowed(sender, id) || !(sender instanceof Player) && requiresPlayer(id, 2)) return List.of();
            if (id.equals("help")) return c.tab().stream().filter(name -> CommandHelp.allowed(sender, name)).toList();
            if (id.equals("edit")) {
                if (c.size() == 1) return c.tab().stream().filter(name -> CommandHelp.editor((Player) sender, name)).toList();
                if (!CommandHelp.editor((Player) sender, c.get(1).getNode().getId())) return List.of();
            }
            return c.tab();
        });
    }

    private static boolean requiresPlayer(@NonNull String id, int count) {
        return switch (id) {
            case "menu", "team", "chat", "start", "trigger", "enter", "save-region", "recover", "leave", "edit", "import" -> true;
            case "revive" -> count == 1;
            default -> false;
        };
    }

    private void team() {
        val team = root.thenLiteral("team", "t");
        team.setNullExecutor(c -> games.team(player(c), new String[]{"team", "info"}));
        team.thenLiteral("help", "h").setNullExecutor(c -> help.show(c.getSource(), "team"));
        team.thenLiteral("menu").setNullExecutor(c -> menu.open(player(c)));
        for (val id : List.of("info", "list", "public", "private", "create", "invite", "accept", "decline", "apply",
                "approve", "reject", "kick", "transfer", "confirm", "leave", "disband")) {
            val op = team.thenLiteral(id);
            if (List.of("info", "list", "public", "private", "create", "leave", "disband").contains(id))
                op.setNullExecutor(c -> games.team(player(c), new String[]{"team", id}));
            if (List.of("private", "create", "leave", "disband").contains(id)) continue;
            val argument = op.thenArgument("value", word()).setNullExecutor(c ->
                    games.team(player(c), new String[]{"team", id, c.getLastArgument(String.class)}));
            if (id.equals("confirm")) argument.setTaber((c, s) -> {
                val uuid = player(c).getUniqueId();
                val view = games.parties.view(uuid);
                return uuid.equals(view.leader()) && view.proposed() != null
                        ? match(List.of(view.proposed().confirmation()), s) : List.of();
            });
            else if (!id.equals("public")) argument.setTaber(DungeonCommands::online);
        }
    }

    private void editing() {
        for (val id : List.of("edit", "import")) {
            val node = id.equals("edit") ? root.thenLiteral(id, "e") : root.thenLiteral(id);
            node.thenLiteral("help").setNullExecutor(c -> help.show(c.getSource(), id));
            val options = id.equals("edit") ? DungeonEditor.COMMANDS : List.of("scan", "preview", "report", "cancel");
            for (val op : options) {
                val leaf = node.thenLiteral(op);
                boolean fixed = List.of("info", "cancel", "undo", "check", "pos1", "pos2", "spawn", "finish").contains(op);
                if (fixed || List.of("report", "panel", "publish").contains(op))
                    leaf.setNullExecutor(c -> editor.command(player(c), new String[]{id, op}));
                if (fixed) continue;
                boolean single = List.of("open", "report", "scan", "region", "device", "block",
                        "delete", "rollback", "publish", "panel").contains(op);
                leaf.thenArgument("arguments", single ? word() : tail()).setTaber((c, s) -> {
                    if (op.equals("open")) return match(games.templates().stream().filter(games::editable).toList(), s);
                    if (op.equals("panel") && !DungeonEditor.can(player(c), "script")) return List.of();
                    return id.equals("edit") ? editor.suggest(player(c), args(c)) : List.of();
                }).setNullExecutor(c -> editor.command(player(c), args(c)));
            }
        }
    }

    private void admin() {
        root.thenLiteral("reload", "r").setNullExecutor(c ->
                report(c.getSource(), api.reload(), v -> messages.send(c.getSource(), "reloaded", api.templates())));
        root.thenLiteral("list", "ls").setNullExecutor(c -> {
            val sender = c.getSource();
            val states = api.states();
            messages.send(sender, "instances", states.size());
            states.forEach((id, state) -> messages.send(sender, "instance", id, state, games.owns(id) ? messages.get("challenge") : ""));
            for (val q : games.queue()) messages.send(sender, "queued", q.id(), q.template(), games.position(q));
        });
        root.thenLiteral("create").thenArgument("map", word()).setTaber((c, s) -> match(api.templates(), s))
                .setNullExecutor(c -> report(c.getSource(), api.create(c.getLastArgument(String.class)),
                        d -> messages.send(c.getSource(), "ready", d.id(), d.chunks())));
        root.thenLiteral("pool").thenArgument("map", word()).setTaber((c, s) -> match(api.templates(), s))
                .setNullExecutor(c -> pool(c.getSource(), c.getLastArgument(String.class)));
        root.thenLiteral("save-region").setNullExecutor(c -> {
            val chunks = api.loadedChunks(player(c).getWorld());
            messages.send(c.getSource(), "save-region", chunks.size(), "# 需要保持实体走刻的区块。\nticket-chunks: " + chunks);
        });
        for (val op : List.of("enter", "destroy", "abort"))
            root.thenLiteral(op).thenArgument("uuid", word()).setTaber((c, s) -> {
                val ids = switch (op) {
                    case "enter" -> api.active().stream().map(d -> d.id()).filter(id -> !games.owns(id));
                    case "abort" -> Stream.concat(api.states().keySet().stream().filter(games::owns),
                            games.queue().stream().map(ChallengeStatus::id));
                    default -> api.states().keySet().stream().filter(id -> !games.owns(id));
                };
                return match(ids.map(UUID::toString).toList(), s);
            }).setNullExecutor(c -> instance(c.getSource(), op, c.getLastArgument(String.class)));
        val debug = root.thenLiteral("debug");
        debug.thenLiteral("help").setNullExecutor(c -> help.show(c.getSource(), "debug"));
        debug.thenLiteral("components").setNullExecutor(c -> games.debug(c.getSource(), args(c)));
        for (val op : List.of("group", "variable")) {
            val child = debug.thenLiteral(op);
            if (op.equals("variable")) child.setNullExecutor(c -> games.debug(c.getSource(), args(c)));
            child.thenArgument("player", word()).setTaber(DungeonCommands::online).thenArgument("key", word())
                    .setNullExecutor(c -> games.debug(c.getSource(), args(c)));
        }
    }

    private void instance(@NonNull CommandSender sender, @NonNull String op, @NonNull String text) {
        final UUID id;
        try {
            id = UUID.fromString(text);
            if (!id.toString().equalsIgnoreCase(text)) throw new IllegalArgumentException();
        } catch (IllegalArgumentException e) {
            messages.send(sender, "bad-id");
            return;
        }
        switch (op) {
            case "abort" -> messages.send(sender, games.abort(id) ? "abort-success" : "abort-missing");
            case "destroy" -> report(sender, api.destroy(id), v -> messages.send(sender, "destroyed", id));
            case "enter" -> {
                if (!api.enter((Player) sender, id)) messages.send(sender, "enter-failed");
            }
        }
    }

    private void pool(@NonNull CommandSender sender, @NonNull String name) {
        val s = api.pool(name);
        messages.send(sender, "pool", name, s.ready(), s.target(), s.preparing(), s.chunksPerWorld(), s.failures(),
                s.hits(), s.pendingClaims(), s.coldClaims(), s.delivered(),
                s.delivered() == 0 ? messages.get("no-sample") : s.waitNanos() / s.delivered() / 1000 / 1000.0 + " ms");
    }

    private void status(@NonNull CommandSender sender) {
        messages.send(sender, "status", plugin.getDescription().getVersion(), Bukkit.getVersion());
        if (sender instanceof Player p) {
            val state = api.challenge(p.getUniqueId());
            if (state == null) messages.send(p, "available", games.templates());
            else messages.send(p, "progress", state.template(), state.id(), state.phase(), state.result() == null ? "" : state.result());
            games.describe(p);
        }
        if (CommandHelp.admin(sender)) messages.send(sender, "overview", api.templates(), api.active().size());
    }

    private <T> void report(@NonNull CommandSender sender, @NonNull CompletableFuture<T> result, @NonNull Consumer<T> success) {
        result.whenComplete((value, error) -> {
            if (error == null) success.accept(value);
            else {
                while (error instanceof CompletionException && error.getCause() != null) error = error.getCause();
                messages.send(sender, "error", error.getMessage());
            }
        });
    }

    private static String @NonNull [] args(@NonNull Context<CommandSender, Void> c) {
        val args = c.getInput().getString().split(" ", -1);
        for (int i = 0; i < Math.min(2, c.size()); i++) args[i] = c.get(i).getNode().getId();
        return args;
    }

    private static @NonNull Player player(@NonNull Context<CommandSender, Void> c) {
        return (Player) c.getSource();
    }

    private static @NonNull List<String> online(@NonNull Context<CommandSender, Void> c, @NonNull String prefix) {
        return match(Bukkit.getOnlinePlayers().stream().filter(p -> !(c.getSource() instanceof Player viewer)
                || viewer.canSee(p) && (viewer != p || !c.get(0).getNode().getId().equals("team"))).map(Player::getName).toList(), prefix);
    }

    private static @NonNull List<String> match(@NonNull Collection<String> values, @NonNull String prefix) {
        return values.stream().filter(s -> s.regionMatches(true, 0, prefix, 0, prefix.length())).toList();
    }

    private static @NonNull StringArgument<CommandSender, Void> word() {
        return new StringArgument<>(1, Integer.MAX_VALUE, false);
    }

    private static @NonNull StringArgument<CommandSender, Void> tail() {
        return new StringArgument<>(1, Integer.MAX_VALUE, true);
    }
}
