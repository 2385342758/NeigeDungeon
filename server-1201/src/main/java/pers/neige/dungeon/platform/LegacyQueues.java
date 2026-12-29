package pers.neige.dungeon.platform;

import lombok.NonNull;

import ca.spottedleaf.concurrentutil.executor.standard.PrioritisedExecutor;
import ca.spottedleaf.concurrentutil.executor.standard.PrioritisedThreadPool.PrioritisedPoolExecutor;
import io.papermc.paper.chunk.system.scheduling.ChunkTaskScheduler;
import io.papermc.paper.chunk.system.scheduling.queue.RadiusAwarePrioritisedExecutor;
import net.minecraft.server.level.WorldServer;
import org.bukkit.World;
import org.bukkit.craftbukkit.v1_20_R1.CraftWorld;

import java.lang.reflect.Field;

// Paper 117. The radius executor can alias the parallel executor. I/O threads are server-wide.
final class LegacyQueues {
    private static final Field MAIN, RADIUS, SELECTED;
    static {
        try {
            MAIN = ChunkTaskScheduler.class.getDeclaredField("mainThreadExecutor");
            RADIUS = ChunkTaskScheduler.class.getDeclaredField("radiusAwareGenExecutor");
            SELECTED = RadiusAwarePrioritisedExecutor.class.getDeclaredField("selectedQueue");
            for (Field field : new Field[]{MAIN, RADIUS, SELECTED}) field.setAccessible(true);
        } catch (ReflectiveOperationException ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    private final @NonNull WorldServer level;
    private final @NonNull ChunkTaskScheduler scheduler;
    private final @NonNull PrioritisedPoolExecutor radius;
    private final @NonNull PrioritisedExecutor[] queues;

    LegacyQueues(@NonNull World world) throws IllegalAccessException {
        level = ((CraftWorld) world).getHandle();
        scheduler = level.chunkTaskScheduler;
        radius = (PrioritisedPoolExecutor) RADIUS.get(scheduler);
        queues = new PrioritisedExecutor[]{scheduler.parallelGenExecutor, scheduler.loadExecutor, radius,
                (PrioritisedExecutor) MAIN.get(scheduler)};
    }

    boolean idle() {
        for (var queue : queues) {
            if (queue.getTotalTasksExecuted() != queue.getTotalTasksScheduled()) return false;
        }
        return extraBusy() == 0;
    }

    private int ioBusy() {
        return (level.chunkDataControllerNew.hasTasks() ? 16 : 0)
                | (level.entityDataControllerNew.hasTasks() ? 32 : 0)
                | (level.poiDataControllerNew.hasTasks() ? 64 : 0);
    }

    public int extraBusy() {
        int mask = ioBusy();
        // The dependency tree can have work that has not yet reached the backing queue.
        synchronized (scheduler.radiusAwareScheduler) {
            try {
                return SELECTED.getInt(scheduler.radiusAwareScheduler) == -1 ? mask : mask | 128;
            } catch (IllegalAccessException ex) {
                throw new IllegalStateException(ex);
            }
        }
    }

    public boolean stopped() {
        return !scheduler.parallelGenExecutor.isActive() && !scheduler.loadExecutor.isActive() && !radius.isActive()
                && ioBusy() == 0 && level.n().a(level.ac()) == null;
    }
}
