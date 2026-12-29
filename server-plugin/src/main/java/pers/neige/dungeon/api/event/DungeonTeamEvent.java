package pers.neige.dungeon.api.event;

import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 已提交的队伍变更。解散时 members 是解散前的名单。 */
@Getter
@RequiredArgsConstructor
public final class DungeonTeamEvent extends Event {
    public enum Kind { CREATED, LISTED, UNLISTED, INVITED, APPLIED, REJECTED, DECLINED, JOINED, LEFT, KICKED, TRANSFERRED, DISBANDED }
    private static final @NonNull HandlerList HANDLERS = new HandlerList();
    private final @NonNull Kind kind;
    private final @NonNull UUID teamId;
    private final @NonNull UUID leader;
    private final @NonNull UUID playerId;
    private final @NonNull List<UUID> members;

    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    public static @NonNull HandlerList getHandlerList() { return HANDLERS; }
}
