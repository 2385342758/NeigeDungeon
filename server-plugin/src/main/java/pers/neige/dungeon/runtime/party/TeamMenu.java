package pers.neige.dungeon.runtime.party;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;
import pers.neige.dungeon.api.ChallengeStatus;
import pers.neige.dungeon.integration.neigeitems.Messages;
import pers.neige.dungeon.runtime.Challenges;
import pers.neige.neigeitems.utils.pagination.Pager;

/** 所有按钮只引用这次打开时服务端登记的操作，不从客户端读取玩家名、玩法或提议参数。 */
@RequiredArgsConstructor
public final class TeamMenu {
    private final @NonNull Plugin plugin;
    private final @NonNull Challenges games;

    public void open(@NonNull Player player) {
        open(player, null, 1);
    }

    private void open(@NonNull Player player, @Nullable Tab tab, int page) {
        if (!Challenges.allowed(player, "menu")) {
            games.messages.send(player, "denied");
            return;
        }
        if (TeamScreen.ready(player)) {
            val window = new Window(player);
            window.render(tab, page);
            if (TeamScreen.show(window)) return;
        }
        games.messages.send(player, "menu-unavailable");
    }

    public void click(@NonNull Player player, @NonNull String key) {
        val window = TeamScreen.current(player);
        if (window == null || window.owner != player || window.used) return;
        val action = window.buttons.get(key);
        if (action == null) return;
        window.used = true;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || TeamScreen.current(player) != window) return;
            val id = player.getUniqueId();
            if (!TeamScreen.ready(player) || window.revision != games.getMenuRevision()
                    || !Challenges.allowed(player, "menu") || !Objects.equals(games.status(id), window.status)
                    || !games.parties.view(id).equals(window.party)) {
                TeamScreen.close(player);
                games.messages.send(player, "stale");
                return;
            }
            action.run();
        });
    }

    private enum Tab { DUNGEONS, PLAYERS, REQUESTS, MEMBERS, PROPOSAL }

    final class Window {
        final @NonNull Player owner;
        final @NonNull Map<String, String> labels = new HashMap<>();
        private final @NonNull Map<String, Runnable> buttons = new HashMap<>();
        private final @NonNull Messages text = games.messages;
        private final long revision = games.getMenuRevision();
        private final Parties.@NonNull View party;
        private final @Nullable ChallengeStatus status;
        private final boolean leader;
        private boolean used;
        private int pages = 1;

        Window(@NonNull Player owner) {
            this.owner = owner;
            val id = owner.getUniqueId();
            party = games.parties.view(id);
            status = games.status(id);
            leader = id.equals(party.leader());
        }

        private void render(@Nullable Tab requested, int page) {
            val team = Challenges.allowed(owner, "team");
            val start = Challenges.allowed(owner, "start");
            val proposal = leader && team && start && party.proposed() != null;
            val members = party.members();
            labels.put("heading", text.get("menu-title", page));
            labels.put("roster", members.isEmpty() ? text.get("solo") : text.get("menu-team", members.size()));
            if (members.isEmpty()) labels.put("name-1", owner.getName());
            int i = 0;
            for (val member : slice(members, page)) {
                val other = Bukkit.getPlayer(member);
                labels.put("name-" + ++i, text.get(member.equals(party.leader()) ? "captain" : "member",
                        other == null ? text.get("offline") : other.getName()));
            }
            if (status != null) {
                labels.put("section", status.template() + "  /  " + status.phase().name());
                labels.put("description", games.details(owner.getUniqueId()));
                if (status.phase() == ChallengeStatus.Phase.QUEUED) {
                    button("confirm", text.get("cancel"), () -> {
                        TeamScreen.close(owner);
                        games.abort(status.id());
                    });
                } else if (games.respawn(owner) != null && Challenges.allowed(owner, "revive")) {
                    button("confirm", text.get("revive"), () -> {
                        TeamScreen.close(owner);
                        if (!games.revive(owner, false)) text.send(owner, "revive-denied");
                    });
                }
            } else {
                if (team) teamControls(proposal);
                val tab = requested != null ? requested : proposal ? Tab.PROPOSAL : Tab.DUNGEONS;
                if (start) tab("trials", "trials", Tab.DUNGEONS, tab);
                if (team && (leader || party.leader() == null))
                    tab("players", leader ? "recruit" : "browse", Tab.PLAYERS, tab);
                if (team && leader) {
                    tab("requests", "requests", Tab.REQUESTS, tab);
                    tab("members", "manage-team", Tab.MEMBERS, tab);
                }
                list(tab, page, team, start, proposal);
                if (!labels.containsKey("entry-1") && !labels.containsKey("confirm"))
                    labels.put("description", text.get("empty-list"));
            }
            if (page > 1) button("previous", text.get("previous"), () -> open(owner, requested, page - 1));
            if (page < pages) button("next", text.get("next"), () -> open(owner, requested, page + 1));
            labels.put("page", page + " / " + pages);
            button("refresh", text.get("refresh"), () -> open(owner));
        }

        private void teamControls(boolean proposal) {
            if (party.leader() == null) {
                team("primary", text.get("create"), "create", null);
                val inviter = party.inviting() == null ? null : Bukkit.getPlayer(party.inviting());
                if (inviter != null) {
                    team("secondary", text.get("accept", inviter.getName()), "accept", inviter);
                    team("third", text.get("decline"), "decline", inviter);
                }
            } else {
                if (leader) {
                    val op = party.listed() ? "private" : "public";
                    team("primary", text.get(op), op, null);
                    if (proposal) button("third", text.get("show-offer"), () -> open(owner, Tab.PROPOSAL, 1));
                }
                val op = leader ? "disband" : "leave";
                team("secondary", text.get(op), op, null);
            }
        }

        private void list(@NonNull Tab tab, int page, boolean team, boolean start, boolean proposal) {
            int i = 0;
            switch (tab) {
                case DUNGEONS -> {
                    if (!start) return;
                    labels.put("section", text.get("section"));
                    for (val name : slice(games.templates(), page)) {
                        val policy = games.policy(name);
                        val price = policy.price() == null ? text.get("free") : text.get("price", policy.price(), policy.amount());
                        val play = text.get(leader || party.leader() == null ? "play" : "propose", name);
                        button("entry-" + ++i, play + "    " + price, () -> {
                            TeamScreen.close(owner);
                            if (Challenges.allowed(owner, "start")) games.start(owner, name);
                            else text.send(owner, "denied");
                        });
                    }
                }
                case PLAYERS -> {
                    if (!team || !leader && party.leader() != null) return;
                    labels.put("section", text.get(leader ? "recruit" : "browse"));
                    val list = leader ? Bukkit.getOnlinePlayers().stream().filter(other -> other != owner
                            && owner.canSee(other) && other.canSee(owner) && !games.busy(other.getUniqueId())
                            && games.parties.view(other.getUniqueId()).leader() == null)
                            .sorted(Comparator.comparing(Player::getName)).toList() : games.parties.browse(owner);
                    for (val other : slice(list, page)) {
                        team("entry-" + ++i, leader ? text.get("invite", other.getName()) : games.parties.listing(other),
                                leader ? "invite" : "apply", other);
                    }
                }
                case REQUESTS, MEMBERS -> {
                    if (!leader || !team) return;
                    val requests = tab == Tab.REQUESTS;
                    labels.put("section", text.get(requests ? "requests" : "manage-team"));
                    val list = requests ? games.parties.requests(owner) : party.members().stream().skip(1)
                            .map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
                    for (val other : slice(list, page)) {
                        val key = "entry-" + ++i;
                        team(key, text.get(requests ? "decide" : "manage", other.getName()),
                                requests ? "approve" : "transfer", other);
                        buttons.put(key + "-right", operation(requests ? "reject" : "kick", other));
                    }
                }
                case PROPOSAL -> {
                    if (!proposal) return;
                    val offer = party.proposed();
                    val launch = offer.launch();
                    labels.put("section", text.get("show-offer"));
                    for (val arg : slice(new ArrayList<>(launch.parameters().entrySet()), page))
                        labels.put("param-" + ++i, arg.toString());
                    button("confirm", text.get("confirm", launch.template()), () -> {
                        TeamScreen.close(owner);
                        if (Challenges.allowed(owner, "start") && Challenges.allowed(owner, "team"))
                            games.team(owner, new String[]{"team", "confirm", offer.confirmation()});
                        else text.send(owner, "denied");
                    });
                }
            }
        }

        private <T> @NonNull List<T> slice(@NonNull List<T> values, int page) {
            val pager = Pager.fromImmutableList(values, 4, false);
            pages = Math.max(pages, pager.getTotalPages());
            return page <= pager.getTotalPages() && pager.goToPage(page) ? pager.getCurrentPageElements() : List.of();
        }

        private void tab(@NonNull String id, @NonNull String label, @NonNull Tab target, @NonNull Tab current) {
            button(id, (current == target ? "§b" : "§7") + text.get(label), () -> open(owner, target, 1));
        }

        private void button(@NonNull String key, @NonNull String label, @NonNull Runnable action) {
            labels.put(key, label);
            buttons.put(key, action);
        }

        private void team(@NonNull String key, @NonNull String label, @NonNull String op, @Nullable Player target) {
            button(key, label, operation(op, target));
        }

        private @NonNull Runnable operation(@NonNull String op, @Nullable Player target) {
            val expected = target == null ? null : games.parties.view(target.getUniqueId());
            return () -> {
                if (!Challenges.allowed(owner, "team") || target != null && (Bukkit.getPlayerExact(target.getName()) != target
                        || !expected.equals(games.parties.view(target.getUniqueId())))) {
                    TeamScreen.close(owner);
                    text.send(owner, "stale");
                    return;
                }
                games.team(owner, target == null ? new String[]{"team", op} : new String[]{"team", op, target.getName()});
                if (TeamScreen.current(owner) == this) open(owner);
            };
        }
    }
}
