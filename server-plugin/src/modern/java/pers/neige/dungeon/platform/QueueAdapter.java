package pers.neige.dungeon.platform;

import lombok.NonNull;
import ca.spottedleaf.moonrise.common.PlatformHooks;
import ca.spottedleaf.moonrise.patches.chunk_system.scheduling.NewChunkHolder;
import ca.spottedleaf.moonrise.patches.chunk_system.scheduling.task.ChunkFullTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.chunk.ImposterProtoChunk;

final class QueueAdapter extends FullQueue {
    private final @NonNull Terrain terrain;
    private final @NonNull ServerLevel world;

    QueueAdapter(@NonNull ServerLevel world, @NonNull Terrain terrain) throws ReflectiveOperationException {
        this.world = world;
        this.terrain = terrain;
        install(world, world.moonrise$getChunkTaskScheduler(), ChunkFullTask.class, true);
    }

    @Override boolean terrainOnly(@NonNull Object proto) {
        if (!(proto instanceof ImposterProtoChunk wrapped) || wrapped.getWrapped().getLevel() != world) return false;
        var pos = wrapped.getPos();
        if (!terrain.simple(pos.x(), pos.z())) return false;
        for (var section : wrapped.getWrapped().getSections()) if (section.maybeHas(PoiTypes::hasPoi)) return false;
        return true;
    }

    @Override boolean eligible(@NonNull Object target, @NonNull Object proto) {
        if(!(proto instanceof ImposterProtoChunk wrapped) || wrapped.getWrapped().getLevel()!=world) return false;
        var pos=wrapped.getPos();
        var holder=(NewChunkHolder)target;
        var poi=holder.getPoiChunk();
        if(poi==null || holder!=world.moonrise$getChunkTaskScheduler().chunkHolderManager.getChunkHolder(pos.x(),pos.z())) return false;
        for(int i=poi.minSection;i<=poi.maxSection;i++) if(poi.getSection(i)!=null) return false;
        return true;
    }

    @Override @NonNull Object attach(@NonNull Object target, @NonNull Object proto) {
        var holder=(NewChunkHolder)target;
        holder.getPoiChunk().load();
        var wrapped=(ImposterProtoChunk)proto;
        var chunk=wrapped.getWrapped();
        chunk.moonrise$setChunkHolder(holder);
        chunk.setFullStatus(holder::getChunkStatus);
        var hooks=PlatformHooks.get();
        try {
            hooks.setCurrentlyLoading(holder.vanillaChunkHolder,chunk);
            world.moonrise$getChunkTaskScheduler().chunkHolderManager.fullTaskLoadEntityChunk(chunk.getPos().x(),chunk.getPos().z());
            chunk.runPostLoad();
            chunk.setLoaded(true);
            if (!chunk.getBlockEntities().isEmpty()) chunk.registerAllBlockEntitiesAfterLevelLoad();
            chunk.registerTickContainerInLevel(world);
            chunk.setUnsavedListener(world.getChunkSource().chunkMap.worldGenContext.unsavedListener());
            hooks.chunkFullStatusComplete(chunk,wrapped);
        } finally {
            hooks.setCurrentlyLoading(holder.vanillaChunkHolder,null);
        }
        return chunk;
    }

}
