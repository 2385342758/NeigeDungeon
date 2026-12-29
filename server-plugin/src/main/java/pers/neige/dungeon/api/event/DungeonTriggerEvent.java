package pers.neige.dungeon.api.event;

import java.util.UUID;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.Nullable;
import pers.neige.dungeon.api.ChallengeStatus;

/** 只读剧情通知。id 是事件、机关或显示的配置名。 */
@Getter
@RequiredArgsConstructor
public final class DungeonTriggerEvent extends Event {
    public enum Kind { MATCHED, OTHERWISE, ARMED, DISARMED, SHOWN, REFRESHED, HIDDEN }
    private static final @NonNull HandlerList HANDLERS = new HandlerList();
    private final @NonNull Kind kind;
    private final @NonNull ChallengeStatus challenge;
    private final @NonNull String id;
    private final @Nullable UUID playerId;

    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    public static @NonNull HandlerList getHandlerList() { return HANDLERS; }
}
