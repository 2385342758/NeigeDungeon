package pers.neige.dungeon.api.event;

import java.util.UUID;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.Nullable;
import pers.neige.dungeon.api.ChallengeStatus;

/** 主线程可取消检查点。准入尚未扣票，主动离开可以否决，拒绝通关将终止且不发奖。 */
@Getter
@RequiredArgsConstructor
public final class DungeonCheckEvent extends Event implements Cancellable {
    public enum Kind { ADMISSION, ENTRY, LEAVE, COMPLETE }

    private static final @NonNull HandlerList HANDLERS = new HandlerList();
    private final @NonNull Kind kind;
    private final @NonNull ChallengeStatus challenge;
    private final @Nullable UUID teamId;
    private final @NonNull UUID playerId;
    @Setter private boolean cancelled;
    private int delayTicks;

    /** 多个监听器只取最大值。延迟期间仍可超时或被终止。 */
    public void defer(int ticks) {
        if (kind != Kind.COMPLETE || ticks < 0 || ticks > 200) throw new IllegalArgumentException("COMPLETE 允许延迟 0 至 200 刻");
        delayTicks = Math.max(delayTicks, ticks);
    }

    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    public static @NonNull HandlerList getHandlerList() { return HANDLERS; }
}
