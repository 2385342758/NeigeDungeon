package pers.neige.dungeon.platform;

import lombok.NonNull;
import io.papermc.paper.chunk.system.scheduling.ChunkFullTask;
import io.papermc.paper.chunk.system.scheduling.NewChunkHolder;
import net.minecraft.server.level.WorldServer;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.chunk.ProtoChunkExtension;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

final class QueueAdapter extends FullQueue {
    private final @NonNull Terrain terrain;
    private final @NonNull WorldServer world;
    private final @NonNull Field pending;
    private final @NonNull Object empty;
    private final @NonNull Method load;

    QueueAdapter(@NonNull WorldServer world, @NonNull Terrain terrain) throws ReflectiveOperationException {
        this.world = world;
        this.terrain = terrain;
        pending=NewChunkHolder.class.getDeclaredField("pendingEntityChunk");
        var marker=NewChunkHolder.class.getDeclaredField("EMPTY_ENTITY_CHUNK");
        load=NewChunkHolder.class.getDeclaredMethod("loadInEntityChunk",boolean.class);
        pending.setAccessible(true);
        marker.setAccessible(true);
        load.setAccessible(true);
        empty=marker.get(null);
        install(world, world.chunkTaskScheduler, ChunkFullTask.class, false);
    }

    @Override boolean terrainOnly(@NonNull Object proto) {
        if (!(proto instanceof ProtoChunkExtension wrapped) || wrapped.C().r != world) return false;
        var chunk = wrapped.C();
        var pos = chunk.f();
        if (!terrain.simple(pos.e, pos.f)) return false;
        for (var section : chunk.d()) if (section.a(PoiTypes::b)) return false;
        return true;
    }

    @Override boolean eligible(@NonNull Object target, @NonNull Object proto) {
        if(!(proto instanceof ProtoChunkExtension wrapped) || wrapped.C().r!=world) return false;
        var pos=wrapped.C().f();
        var holder=(NewChunkHolder)target;
        var poi=holder.getPoiChunk();
        if(poi==null || holder!=world.chunkTaskScheduler.chunkHolderManager.getChunkHolder(pos.e,pos.f)) return false;
        for(int i=poi.minSection;i<=poi.maxSection;i++) if(poi.getSection(i)!=null) return false;
        return true;
    }

    @Override @NonNull Object attach(@NonNull Object target, @NonNull Object proto) throws ReflectiveOperationException {
        var holder=(NewChunkHolder)target;
        holder.getPoiChunk().load();
        var chunk=((ProtoChunkExtension)proto).C();
        chunk.setChunkHolder(holder);
        chunk.E();
        // 与 277 的 fullTaskLoadEntityChunk 一样，仍由 holder 加锁并创建本世界的实体切片。
        if(holder.getTicketLevel()<=33 && holder.getEntityChunk()==null &&
                holder.isEntityChunkNBTLoaded() && pending.get(holder)==empty) {
            load.invoke(holder,false);
        } else {
            world.chunkTaskScheduler.chunkHolderManager.getOrCreateEntityChunk(chunk.f().e,chunk.f().f,false);
        }
        chunk.c(true);
        if (!chunk.G().isEmpty()) chunk.J();
        chunk.a(world);
        return chunk;
    }

}
