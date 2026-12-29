package pers.neige.dungeon.platform;

import lombok.NonNull;

import ca.spottedleaf.concurrentutil.executor.PrioritisedExecutor;
import ca.spottedleaf.moonrise.patches.chunk_system.scheduling.ChunkTaskScheduler;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftWorld;

import java.lang.reflect.Field;

final class ModernQueues {
    private static final Field MAIN;
    static {
        try {
            MAIN = ChunkTaskScheduler.class.getDeclaredField("mainThreadExecutor");
            MAIN.setAccessible(true);
        } catch (ReflectiveOperationException ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    private final @NonNull ChunkTaskScheduler scheduler;
    private final @NonNull PrioritisedExecutor[] queues;

    ModernQueues(@NonNull World world) throws IllegalAccessException {
        scheduler = ((CraftWorld) world).getHandle().moonrise$getChunkTaskScheduler();
        queues = new PrioritisedExecutor[]{scheduler.parallelGenExecutor, scheduler.loadExecutor, scheduler.ioExecutor,
                scheduler.compressionExecutor, scheduler.saveExecutor, (PrioritisedExecutor) MAIN.get(scheduler)};
    }

    boolean idle() {
        for (var queue : queues) {
            if (queue.getTotalTasksExecuted() != queue.getTotalTasksScheduled()) return false;
        }
        return true;
    }

    public boolean stopped() {
        return scheduler.hasShutdown() && !scheduler.parallelGenExecutor.isActive() && !scheduler.loadExecutor.isActive()
                && !scheduler.ioExecutor.isActive() && !scheduler.saveExecutor.isActive() && !scheduler.compressionExecutor.isActive();
    }
}
