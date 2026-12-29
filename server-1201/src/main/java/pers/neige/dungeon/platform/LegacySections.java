package pers.neige.dungeon.platform;

import lombok.NonNull;

import ca.spottedleaf.starlight.common.light.SWMRNibbleArray;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.level.WorldServer;
import net.minecraft.util.DataBits;
import net.minecraft.world.level.ChunkCoordIntPair;
import net.minecraft.world.level.biome.BiomeBase;
import net.minecraft.world.level.block.state.IBlockData;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.chunk.DataPaletteBlock.d;
import net.minecraft.world.level.chunk.storage.ChunkRegionLoader;
import net.minecraft.world.level.levelgen.HeightMap;
import net.minecraft.world.ticks.LevelChunkTicks;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/** 只收录同版本的无结构、无方块实体、无待执行刻的 FULL 区块。 */
final class LegacySections {
    private final @NonNull ChunkCoordIntPair pos;
    private final long inhabited;
    private final @NonNull Section[] sections;
    private final SWMRNibbleArray.SaveState @NonNull [] block,sky;
    private final @NonNull EnumMap<HeightMap.Type,long[]> heights=new EnumMap<>(HeightMap.Type.class);

    private record Section(Palette<IBlockData> blocks,Palette<Holder<BiomeBase>> biomes) {}

    // 117 的原生 palette.copy 会沿用旧扩容回调。用配置、条目和复制的位存储重建回调。
    private static final class Palette<T> {
        private static final Field DATA,CONFIG,BITS,VALUES,PRESETS;
        private static final Constructor<?> NEW;
        static {
            try {
                DATA=DataPaletteBlock.class.getDeclaredField("d");
                PRESETS=DataPaletteBlock.class.getDeclaredField("presetValues");
                CONFIG=DATA.getType().getDeclaredField("a");
                BITS=DATA.getType().getDeclaredField("b");
                VALUES=DATA.getType().getDeclaredField("c");
                for(var field:new Field[]{DATA,CONFIG,BITS,VALUES,PRESETS}) field.setAccessible(true);
                NEW=DataPaletteBlock.class.getConstructor(Registry.class,DataPaletteBlock.d.class,
                        CONFIG.getType(),DataBits.class,List.class,Object.class,Object[].class);
            } catch(ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
        final @NonNull Registry<T> registry;
        final DataPaletteBlock.@NonNull d strategy;
        final @NonNull Object config;
        final @NonNull DataBits bits;
        final @NonNull List<T> entries;

        @SuppressWarnings("unchecked")
        Palette(@NonNull DataPaletteBlock<T> container,DataPaletteBlock.@NonNull d strategy) throws ReflectiveOperationException {
            if(PRESETS.get(container)!=null) throw new IllegalArgumentException("unsupported-presets");
            this.registry=container.c;
            this.strategy=strategy;
            var data=DATA.get(container);
            config=CONFIG.get(data);
            bits=((DataBits)BITS.get(data)).d();
            var palette=(DataPalette<T>)VALUES.get(data);
            if(palette.b()>256) throw new IllegalArgumentException("unsupported-palette");
            var list=new ArrayList<T>(palette.b());
            for(int i=0;i<palette.b();i++) list.add(palette.a(i));
            entries=List.copyOf(list);
        }

        @SuppressWarnings("unchecked")
        @NonNull DataPaletteBlock<T> create() throws ReflectiveOperationException {
            if(entries.size()==1) return new DataPaletteBlock<>(registry,entries.get(0),strategy,null);
            return (DataPaletteBlock<T>)NEW.newInstance(registry,strategy,config,bits.d(),entries,null,null);
        }
    }

    LegacySections(@NonNull WorldServer level, @NonNull NBTTagCompound tag) throws ReflectiveOperationException {
        pos=ChunkRegionLoader.getChunkCoordinate(tag);
        var structures=tag.p("structures");
        if(tag.c("UpgradeData")!=null || tag.c("blending_data")!=null || tag.p("ChunkBukkitValues").f()!=0 ||
                structures.p("starts").f()!=0 || structures.p("References").f()!=0 ||
                !tag.c("entities",10).isEmpty() || !tag.c("block_entities",10).isEmpty() ||
                !tag.c("block_ticks",10).isEmpty() || !tag.c("fluid_ticks",10).isEmpty())
            throw new IllegalArgumentException("unsupported-legacy-chunk");
        var post=tag.c("PostProcessing",9);
        for(int i=0;i<post.size();i++) if(!post.b(i).isEmpty()) throw new IllegalArgumentException("postprocessing");
        var proto=ChunkRegionLoader.loadChunk(level,level.k().a.m(),pos,tag,true).protoChunk;
        if(!(proto instanceof ProtoChunkExtension full) || !full.C().v())
            throw new IllegalArgumentException("incomplete-legacy-chunk");
        var chunk=full.C();
        inhabited=tag.i("InhabitedTime");
        sections=new Section[chunk.d().length];
        for(int i=0;i<sections.length;i++) {
            var s=chunk.d()[i];
            sections[i]=new Section(new Palette<>(s.h(),d.d),
                    new Palette<>((DataPaletteBlock<Holder<BiomeBase>>)s.i(),d.e));
        }
        block=freeze(chunk.getBlockNibbles());
        sky=freeze(chunk.getSkyNibbles());
        chunk.h.forEach((type,map)->heights.put(type,map.a().clone()));
    }

    private static SWMRNibbleArray.SaveState[] freeze(SWMRNibbleArray[] src) {
        var states=new SWMRNibbleArray.SaveState[src.length];
        for(int i=0;i<src.length;i++) states[i]=src[i].getSaveState();
        return states;
    }

    private static SWMRNibbleArray[] copy(SWMRNibbleArray.SaveState[] src) {
        var arrays=new SWMRNibbleArray[src.length];
        for(int i=0;i<src.length;i++) {
            var s=src[i];
            arrays[i]=s==null ? new SWMRNibbleArray(null,0)
                    : new SWMRNibbleArray(s.data==null ? null : s.data.clone(),s.state);
        }
        return arrays;
    }

    @NonNull ProtoChunkExtension materialize(@NonNull WorldServer world) throws ReflectiveOperationException {
        if(world.ak()!=sections.length) throw new IllegalArgumentException("world-height");
        var fresh=new ChunkSection[sections.length];
        for(int i=0;i<fresh.length;i++) {
            var s=sections[i];
            fresh[i]=new ChunkSection(s.blocks.create(),s.biomes.create());
        }
        var chunk=new Chunk(world,pos,ChunkConverter.a,new LevelChunkTicks<>(),new LevelChunkTicks<>(),
                inhabited,fresh,null,null);
        chunk.setBlockNibbles(copy(block));
        chunk.setSkyNibbles(copy(sky));
        heights.forEach((type,data)->chunk.a(type,data.clone()));
        chunk.b(true);
        return new ProtoChunkExtension(chunk,false);
    }
}
