package pers.neige.dungeon.runtime.party;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import pers.neige.dungeon.api.event.DungeonTeamEvent;
import pers.neige.dungeon.api.event.DungeonTeamEvent.Kind;
import pers.neige.dungeon.integration.neigeitems.Messages;
import pers.neige.dungeon.runtime.Challenges;
import pers.neige.dungeon.runtime.challenge.Launch;

/** 单服在线队伍。只保存 UUID，成员顺序固定为队长在先。 */
@RequiredArgsConstructor
public final class Parties {
    private final @NonNull Predicate<UUID> busy;
    private final @NonNull Messages messages;
    private final @NonNull Map<UUID, Party> parties = new HashMap<>();
    private final @NonNull Map<UUID, Invite> invitations = new HashMap<>();

    private final class Party {
        final @NonNull UUID id = UUID.randomUUID();
        @NonNull UUID leader;
        final @NonNull Set<UUID> members = new LinkedHashSet<>();
        @Nullable Proposal proposal;
        int limit = Integer.MAX_VALUE;
        boolean listed;
        long revision;

        void notice(@NonNull Kind kind, @NonNull UUID player) {
            revision++;
            Bukkit.getPluginManager().callEvent(new DungeonTeamEvent(kind, id, leader, player, List.copyOf(members)));
        }

        Party(@NonNull UUID leader) {
            this.leader = leader;
            members.add(leader);
        }

        void tell(@NonNull String key, Object @NonNull ... args) {
            for (val id : List.copyOf(members)) {
                val player = Bukkit.getPlayer(id);
                if (player != null) messages.send(player, key, args);
            }
        }
    }

    private record Invite(@NonNull Party party, long start) {}

    public @Nullable UUID teamId(@NonNull UUID player) {
        val team = parties.get(player);
        return team == null ? null : team.id;
    }

    public @NonNull List<UUID> rosterForRead(@NonNull UUID player) {
        val team = parties.get(player);
        return team == null ? List.of(player) : List.copyOf(team.members);
    }
    private final @NonNull Map<UUID, Invite> applications = new HashMap<>();
    private long serial;
    public record Proposal(@NonNull Launch launch, @NonNull String confirmation, long start) {}

    public record View(@Nullable UUID leader, @NonNull List<UUID> members, @Nullable UUID inviting, long revision, boolean listed,
                @Nullable Object group, @Nullable Object invitation, @Nullable Proposal proposed) {}

    public @NonNull View view(@NonNull UUID id) {
        val party = parties.get(id);
        val invite = invitations.get(id);
        if (invite != null && System.nanoTime() - invite.start >= 60_000_000_000L) invitations.remove(id);
        val valid = invitations.get(id);
        if (party != null && party.proposal != null && System.nanoTime() - party.proposal.start >= 60_000_000_000L) {
            party.proposal = null;
        }
        return new View(party == null ? null : party.leader, party == null ? List.of() : List.copyOf(party.members),
                valid == null ? null : valid.party.leader, party == null ? 0 : party.revision, party != null && party.listed, party, valid,
                party == null ? null : party.proposal);
    }

    @NonNull List<Player> browse(@NonNull Player viewer) {
        return parties.values().stream().distinct().filter(p -> p.listed && p.members.size() < p.limit && !busy.test(p.leader))
                .map(p -> Bukkit.getPlayer(p.leader)).filter(p -> p != null && viewer.canSee(p) && p.canSee(viewer))
                .sorted(java.util.Comparator.comparing(Player::getName)).toList();
    }

    @NonNull List<Player> requests(@NonNull Player leader) {
        val party = parties.get(leader.getUniqueId());
        applications.values().removeIf(i -> System.nanoTime() - i.start >= 60_000_000_000L);
        return applications.entrySet().stream().filter(e -> e.getValue().party == party)
                .map(e -> Bukkit.getPlayer(e.getKey())).filter(p -> p != null && leader.canSee(p) && p.canSee(leader))
                .sorted(java.util.Comparator.comparing(Player::getName)).toList();
    }

    @NonNull String listing(@NonNull Player p) {
        val party = parties.get(p.getUniqueId());
        return messages.get("listing", p.getName(), party.members.size(), party.limit == Integer.MAX_VALUE ? "∞" : party.limit);
    }

    public void propose(@NonNull Player player, @NonNull Launch launch) {
        val party = parties.get(player.getUniqueId());
        if (party == null || busy.test(party.leader)) {
            messages.send(player, "locked");
            return;
        }
        val key = launch.parameters().isEmpty() ? launch.template() : launch.template() + "@" + ++serial;
        party.proposal = new Proposal(launch, key, System.nanoTime());
        party.tell("proposed", player.getName(), key);
        if (!launch.parameters().isEmpty()) party.tell("parameters", launch.parameters());
    }

    public void clearProposals() {
        for (val party : parties.values()) party.proposal = null;
    }

    public boolean same(@NonNull Player a, @NonNull Player b) {
        val party = parties.get(a.getUniqueId());
        return a != b && party != null && party == parties.get(b.getUniqueId());
    }

    public void chat(@NonNull Player player, @NonNull String text) {
        val party = parties.get(player.getUniqueId());
        if (party == null) messages.send(player, "no-team");
        else party.tell("chat", player.getName(), text.replace("§", ""));
    }

    public @NonNull List<UUID> roster(@NonNull UUID id) {
        val party = parties.get(id);
        if (party == null) return List.of(id);
        return party.leader.equals(id) ? List.copyOf(party.members) : List.of();
    }

    public void lock(@NonNull UUID leader) {
        val party = parties.get(leader);
        if (party != null) {
            party.revision++;
            party.proposal = null;
            invitations.values().removeIf(invite -> invite.party == party);
            applications.values().removeIf(invite -> invite.party == party);
        }
        invitations.remove(leader);
        applications.remove(leader);
    }

    public void depart(@NonNull UUID id, @NonNull UUID successor) {
        val party = parties.get(id);
        if (party != null && party.leader.equals(id) && party.members.contains(successor)) {
            lock(id);
            party.leader = successor;
            val members = List.copyOf(party.members);
            party.members.clear();
            party.members.add(successor);
            party.members.addAll(members);
            val next = Bukkit.getPlayer(successor);
            party.tell("transferred", next == null ? messages.get("offline") : next.getName());
            quit(id);
            party.notice(Kind.TRANSFERRED, successor);
            return;
        }
        quit(id);
    }

    public void quit(@NonNull UUID id) {
        remove(id, Kind.LEFT);
    }

    private void remove(@NonNull UUID id, @NonNull Kind reason) {
        invitations.remove(id);
        applications.remove(id);
        val party = parties.get(id);
        if (party == null) return;
        if (party.leader.equals(id)) {
            lock(id);
            for (val member : party.members) parties.remove(member);
            party.tell("disbanded");
            party.notice(Kind.DISBANDED, id);
        } else {
            parties.remove(id);
            party.members.remove(id);
            party.proposal = null;
            party.tell("departed");
            party.notice(reason, id);
        }
    }

    public void command(@NonNull Player player, String @NonNull [] args) {
        val id = player.getUniqueId();
        val party = parties.get(id);
        val op = args.length > 1 ? args[1] : "info";
        if (op.equals("list") && args.length <= 3) {
            val filter = args.length == 3 ? args[2].toLowerCase(java.util.Locale.ROOT) : "";
            val found = browse(player).stream().filter(p -> p.getName().toLowerCase(java.util.Locale.ROOT).startsWith(filter)).toList();
            messages.send(player, "directory", found.size());
            found.stream().limit(12).forEach(p -> {
                val entry = parties.get(p.getUniqueId());
                if (entry != null) messages.send(player, "listing", p.getName(), entry.members.size(),
                        entry.limit == Integer.MAX_VALUE ? "∞" : entry.limit);
            });
        } else if (op.equals("info") && args.length == 3) {
            val leader = Bukkit.getPlayerExact(args[2]);
            if (leader == null || !browse(player).contains(leader)) messages.send(player, "unavailable", args[2]);
            else messages.send(player, "members", roster(leader.getUniqueId()).stream().map(Bukkit::getPlayer)
                    .filter(p -> p != null && player.canSee(p)).map(Player::getName).toList());
        } else if (op.equals("info")) {
            if (party == null) messages.send(player, "no-team");
            else messages.send(player, "members", party.members.stream().map(Bukkit::getPlayer)
                    .map(p -> p == null ? messages.get("offline") : p.getName()).toList());
        } else if (busy.test(id) || party != null && busy.test(party.leader)) {
            messages.send(player, "locked");
        } else if (op.equals("create") && args.length == 2) {
            if (party != null) {
                messages.send(player, "in-team");
                return;
            }
            lock(id);
            val created = new Party(id);
            parties.put(id, created);
            messages.send(player, "created");
            created.notice(Kind.CREATED, id);
        } else if ((op.equals("public") || op.equals("private")) && party != null && party.leader.equals(id)
                && (args.length == 2 || op.equals("public") && args.length == 3)) {
            if (args.length == 3) {
                if (!args[2].matches("[1-9][0-9]{0,3}") || Integer.parseInt(args[2]) < party.members.size()) {
                    messages.send(player, "bad-limit");
                    return;
                }
                party.limit = Integer.parseInt(args[2]);
            }
            party.listed = op.equals("public");
            if (!party.listed) applications.values().removeIf(i -> i.party == party);
            party.tell(party.listed ? "listed" : "unlisted");
            party.notice(party.listed ? Kind.LISTED : Kind.UNLISTED, id);
        } else if (op.equals("kick") && args.length == 3 && party != null && party.leader.equals(id)) {
            val other = Bukkit.getPlayerExact(args[2]);
            if (other == null || !same(player, other) || busy.test(other.getUniqueId())) {
                messages.send(player, "unavailable", args[2]);
                return;
            }
            remove(other.getUniqueId(), Kind.KICKED);
            messages.send(other, "kicked");
        } else if (op.equals("transfer") && args.length == 3 && party != null && party.leader.equals(id)) {
            val other = Bukkit.getPlayerExact(args[2]);
            if (other == null || !same(player, other) || !Challenges.allowed(other, "team")) {
                messages.send(player, "unavailable", args[2]);
                return;
            }
            lock(id);
            val members = List.copyOf(party.members);
            party.leader = other.getUniqueId();
            party.members.clear();
            party.members.add(party.leader);
            party.members.addAll(members);
            party.tell("transferred", other.getName());
            party.notice(Kind.TRANSFERRED, party.leader);
        } else if (op.equals("apply") && args.length == 3 && party == null) {
            val leader = Bukkit.getPlayerExact(args[2]);
            val group = leader == null ? null : parties.get(leader.getUniqueId());
            if (group == null || !player.canSee(leader) || !leader.canSee(player)
                    || !group.leader.equals(leader.getUniqueId()) || busy.test(group.leader)
                    || group.members.size() >= group.limit || !Challenges.allowed(leader, "team")) {
                messages.send(player, "unavailable", args[2]);
                return;
            }
            applications.put(id, new Invite(group, System.nanoTime()));
            messages.send(leader, "applied", player.getName());
            messages.send(player, "applying", leader.getName());
            group.notice(Kind.APPLIED, id);
        } else if ((op.equals("approve") || op.equals("reject")) && args.length == 3 && party != null && party.leader.equals(id)) {
            val other = Bukkit.getPlayerExact(args[2]);
            val request = other == null ? null : applications.get(other.getUniqueId());
            if (request == null || request.party != party || System.nanoTime() - request.start >= 60_000_000_000L
                    || busy.test(other.getUniqueId()) || parties.containsKey(other.getUniqueId())
                    || !player.canSee(other) || !other.canSee(player) || !Challenges.allowed(other, "team")) {
                messages.send(player, "expired");
                return;
            }
            if (op.equals("reject")) {
                applications.remove(other.getUniqueId());
                messages.send(other, "rejected");
                party.notice(Kind.REJECTED, other.getUniqueId());
            } else add(other, party);
        } else if (op.equals("invite") && args.length == 3) {
            val other = Bukkit.getPlayerExact(args[2]);
            if (party == null || !party.leader.equals(id)) {
                messages.send(player, "leader-only");
            } else if (other == null || !player.canSee(other) || !other.canSee(player) || party.members.size() >= party.limit
                    || !Challenges.allowed(other, "team") || parties.containsKey(other.getUniqueId())
                    || busy.test(other.getUniqueId())) {
                messages.send(player, "unavailable", args[2]);
            } else {
                invitations.put(other.getUniqueId(), new Invite(party, System.nanoTime()));
                messages.send(other, "invited", player.getName());
                messages.send(player, "sent", other.getName());
                party.notice(Kind.INVITED, other.getUniqueId());
            }
        } else if ((op.equals("accept") || op.equals("decline")) && args.length == 3) {
            val invite = invitations.get(id);
            val leader = Bukkit.getPlayerExact(args[2]);
            if (party != null || invite == null || leader == null || !leader.getUniqueId().equals(invite.party.leader)
                    || parties.get(leader.getUniqueId()) != invite.party || busy.test(leader.getUniqueId())
                    || !leader.canSee(player) || !player.canSee(leader) || !Challenges.allowed(leader, "team")
                    || System.nanoTime() - invite.start >= 60_000_000_000L) {
                messages.send(player, "expired");
                return;
            }
            if (op.equals("decline")) {
                invitations.remove(id);
                messages.send(leader, "declined", player.getName());
                invite.party.notice(Kind.DECLINED, id);
            } else add(player, invite.party);
        } else if (op.equals("leave") && args.length == 2 && party != null && !party.leader.equals(id)) {
            quit(id);
            messages.send(player, "quit-team");
        } else if (op.equals("disband") && args.length == 2 && party != null && party.leader.equals(id)) {
            quit(id);
        } else {
            messages.send(player, "team-help");
        }
    }

    private void add(@NonNull Player player, @NonNull Party party) {
        val id = player.getUniqueId();
        if (party.members.size() >= party.limit) {
            messages.send(player, "team-full");
            messages.send(Bukkit.getPlayer(party.leader), "team-full");
            return;
        }
        lock(id);
        parties.put(id, party);
        party.members.add(id);
        party.proposal = null;
        party.tell("joined", player.getName());
        party.notice(Kind.JOINED, id);
    }
}
