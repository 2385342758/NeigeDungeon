package pers.neige.dungeon.api;

import java.util.List;
import java.util.UUID;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;

/** 主线程查询的只读快照。成员按入场顺序排列，首位为队长。 */
public record ChallengeStatus(@NonNull UUID id, @NonNull String template, @NonNull List<UUID> members,
                              @NonNull Phase phase, @Nullable Result result) {
    public ChallengeStatus {
        members = List.copyOf(members);
    }

    public enum Phase { PREPARING, ENTERING, RUNNING, SETTLING, RETURNING, CLOSING, QUEUED }
    public enum Result { COMPLETE, TIMEOUT, LEFT, DISCONNECTED, DEATH, ENTRY_FAILED, ABORTED, CONTENT_ERROR, FAILED }
}
