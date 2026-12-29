package pers.neige.dungeon.platform;

import io.papermc.paper.chunk.system.io.RegionFileIOThread;
import io.papermc.paper.chunk.system.scheduling.GenericDataLoadTask;
import lombok.NonNull;
import net.minecraft.server.level.WorldServer;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

/** 只处理当前世界的原生地形读取，保留 I/O 的 markExecuting、原生阶段转换与完成回调。 */
final class SectionHook {
    private final @NonNull Thread main = Thread.currentThread();
    private final @NonNull WorldServer level;
    private final @NonNull Class<?> terrain;
    private final @NonNull Field read, waiters, callback, outer, world, x, z;
    private final @NonNull Method advance, complete;
    private final @NonNull Constructor<?> result;
    private final @NonNull AtomicInteger built;

    private static @NonNull Field field(@NonNull Class<?> type, @NonNull String name) throws ReflectiveOperationException {
        var f=type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    SectionHook(@NonNull WorldServer level, @NonNull AtomicInteger built) throws ReflectiveOperationException {
        this.level = level;
        this.built = built;
        var generic = GenericDataLoadTask.class;
        var task = Class.forName(RegionFileIOThread.class.getName() + "$ChunkDataTask");
        read=field(task,"inProgressRead");
        waiters=field(read.getType(),"waiters");
        var disk=field(generic,"loadDataFromDiskTask").getType();
        callback=field(disk,"onComplete");
        outer=field(Class.forName(generic.getName()+"$DataLoadCallback"),"this$0");
        terrain=Class.forName(generic.getPackageName()+".ChunkLoadTask$ChunkDataLoadTask");
        world=field(generic,"world");
        x=field(generic,"chunkX");
        z=field(generic,"chunkZ");
        advance=generic.getDeclaredMethod("advanceStage",long.class,long.class);
        advance.setAccessible(true);
        var type=Class.forName(generic.getName()+"$TaskResult");
        result=type.getConstructor(Object.class,Object.class);
        complete=generic.getDeclaredMethod("onComplete",type);
        complete.setAccessible(true);
    }

    @SuppressWarnings("unchecked")
    void bind(@Nullable Object ioTask, int cx, int cz, @NonNull Object tag, @Nullable LegacySections snapshot) {
        if(ioTask==null || snapshot==null) return;
        try {
            var inFlight=read.get(ioTask);
            if(inFlight==null) return;
            Object consumer=((Queue<?>)waiters.get(inFlight)).peek();
            if(consumer==null) return;
            var captured=consumer.getClass().getDeclaredFields();
            if(captured.length!=1 || captured[0].getType()!=callback.getDeclaringClass() ||
                    !captured[0].trySetAccessible()) return;
            Object disk=captured[0].get(consumer);
            var original=(BiConsumer<Object,Throwable>)callback.get(disk);
            if(!outer.getDeclaringClass().isInstance(original)) return;
            Object load=outer.get(original);
            if(load.getClass()!=terrain || world.get(load)!=level ||
                    x.getInt(load)!=cx || z.getInt(load)!=cz) return;
            BiConsumer<Object,Throwable> replacement=(data,problem)->{
                // 取消、其他读取者的数据副本、异常和非预期调用均交给 Paper。
                if(data!=tag || problem!=null || Thread.currentThread()==main) {
                    original.accept(data,problem);
                    return;
                }
                Object proto;
                try {
                    proto=snapshot.materialize(level);
                } catch(Exception e) {
                    original.accept(data,null);
                    return;
                }
                try {
                    if (!(boolean) advance.invoke(load, 1L, 3L)) return;
                    built.incrementAndGet();
                    complete.invoke(load,result.newInstance(proto,null));
                } catch(ReflectiveOperationException e) {
                    throw new IllegalStateException("section-completion",e);
                }
            };
            callback.set(disk,replacement);
        } catch(ReflectiveOperationException | RuntimeException e) {
            // 反射约束不满足时保持原始回调。
        }
    }
}
