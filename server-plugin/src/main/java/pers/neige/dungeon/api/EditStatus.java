package pers.neige.dungeon.api;

import java.util.UUID;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;

/** 编辑者专属世界、待办状态和最近一次发布前的备份编号。 */
public record EditStatus(@NonNull UUID instance, @NonNull String encounter, @NonNull Phase phase,
                         int changes, @Nullable UUID backup, @Nullable String error) {
    public enum Phase { OPENING, EDITING, SAVING, READING, CLOSING }
}
