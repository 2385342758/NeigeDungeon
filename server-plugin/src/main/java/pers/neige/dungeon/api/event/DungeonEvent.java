package pers.neige.dungeon.api.event;

import java.util.UUID;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.Nullable;
import pers.neige.dungeon.api.ChallengeStatus;

/** 主线程只读通知。整局事件的 playerId 为空。事件不持有玩家、世界或模板引用。 */
@Getter
@RequiredArgsConstructor
public final class DungeonEvent extends Event {
    public enum Kind { STARTED, DOWNED, REVIVED, REJOINED, RESULT, SETTLED, UNCONFIRMED, RETURNED, CLOSED }

    private static final @NonNull HandlerList HANDLERS = new HandlerList();
    private final @NonNull Kind kind;
    private final @NonNull ChallengeStatus challenge;
    private final @Nullable UUID teamId;
    private final @Nullable UUID playerId;

    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    public static @NonNull HandlerList getHandlerList() { return HANDLERS; }
}
