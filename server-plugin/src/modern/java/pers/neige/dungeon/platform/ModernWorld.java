package pers.neige.dungeon.platform;

import lombok.NonNull;

import io.papermc.paper.world.PaperWorldLoader.LoadedWorldData;
import io.papermc.paper.world.saveddata.PaperLevelOverrides;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkLoadCounter;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LevelLoadListener.Stage;
import net.minecraft.util.Util;
import net.minecraft.world.clock.ServerClockManager;
import net.minecraft.world.entity.ai.village.VillageSiege;
import net.minecraft.world.entity.npc.CatSpawner;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTraderSpawner;
import net.minecraft.world.entity.raid.Raids;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.gamerules.GameRuleMap;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.PatrolSpawner;
import net.minecraft.world.level.levelgen.PhantomSpawner;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.saveddata.WanderingTraderData;
import net.minecraft.world.level.saveddata.WeatherData;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.level.timers.TimerQueue;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.util.CraftNamespacedKey;
import org.bukkit.event.world.WorldLoadEvent;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

// Paper 277 only. The worker exclusively created the empty dimension.
final class ModernWorld {
    static @NonNull World create(@NonNull WorldCreator creator, @NonNull Path directory,
                                 @NonNull WorldAccess access) throws Exception {
        var server = ((CraftServer) Bukkit.getServer()).getServer();
        var key = CraftNamespacedKey.toResourceKey(Registries.DIMENSION, creator.key());
        if (!directory.equals(server.storageSource.getDimensionPath(key).toAbsolutePath().normalize())
                || server.options.has("forceUpgrade") || creator.environment() != World.Environment.NORMAL
                || Bukkit.getWorld(creator.key()) != null || server.getLevel(key) != null) {
            throw new IllegalStateException("invalid-dimension");
        }
        var primary = (PrimaryLevelData) server.getWorldData();
        var overrides = PaperLevelOverrides.createFromLiveLevelData(primary).attach(primary, key);
        overrides.setHardcore(creator.hardcore());
        var loaded = new LoadedWorldData(creator.name(), UUID.randomUUID(), null, overrides);
        var registries = server.registryAccess();
        var settings = new FlatLevelGeneratorSettings(Optional.empty(),
                FlatLevelGeneratorSettings.getDefaultBiome(registries.lookupOrThrow(Registries.BIOME)),
                FlatLevelGeneratorSettings.createLakesList(registries.lookupOrThrow(Registries.PLACED_FEATURE)));
        settings.getLayersInfo().add(new FlatLayerInfo(1, Blocks.AIR));
        settings.updateLayers();
        var dimensions = registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                .value().createWorldDimensions().replaceOverworldGenerator(registries, new FlatLevelSource(settings));
        var options = new WorldOptions(creator.seed(), creator.generateStructures(), false);
        Path folder = directory.resolve("data");
        var data = new InstanceStorage(folder, server);
        // Cache only known misses. computeIfAbsent still constructs and marks each world's own data dirty.
        for (var type : List.of(GameRuleMap.TYPE, WeatherData.TYPE, TimerQueue.TYPE, ServerClockManager.TYPE,
                TicketStorage.TYPE, Raids.TYPE, WorldBorder.TYPE, WanderingTraderData.TYPE)) {
            data.cache.put(type, Optional.empty());
        }
        data.set(WorldGenSettings.TYPE, new WorldGenSettings(options, dimensions));
        var level = new ServerLevel(server, Util.backgroundExecutor(), server.storageSource,
                    new WorldGenSettings(options, dimensions), key, dimensions.get(LevelStem.OVERWORLD).orElseThrow(),
                    primary.isDebugWorld(), BiomeManager.obfuscateSeed(options.seed()),
                    List.of(new PhantomSpawner(), new PatrolSpawner(), new CatSpawner(), new VillageSiege(),
                            new WanderingTraderSpawner(data)), true, LevelStem.OVERWORLD,
                    creator.environment(), creator.generator(), null, data, loaded);
        if (Bukkit.getWorld(creator.name()) != level.getWorld()) throw new IllegalStateException("registration");
        server.addLevel(level);
        access.attach(level.getWorld());
        server.initWorld(level, creator);
        level.setSpawnSettings(true);
        prepareEmpty(server, level);
        return level.getWorld();
    }

    // Retain ticket activation, progress, spawn settings, respawn data and the load event.
    private static void prepareEmpty(@NonNull MinecraftServer server, @NonNull ServerLevel level) {
        boolean previous = server.forceTicks;
        server.forceTicks = true;
        try {
            var counter = new ChunkLoadCounter();
            counter.track(level, () -> level.getDataStorage().get(TicketStorage.TYPE).activateAllDeactivatedTickets());
            if (counter.totalChunks() != 0 || counter.pendingChunks() != 0) {
                throw new IllegalStateException("unexpected-tickets");
            }
            var stage = Stage.LOAD_INITIAL_CHUNKS;
            level.levelLoadListener.start(stage, 0);
            level.levelLoadListener.update(stage, 0, 0);
            level.levelLoadListener.finish(stage);
            level.setSpawnSettings(level.isSpawningMonsters());
            server.updateEffectiveRespawnData();
        } finally {
            server.forceTicks = previous;
        }
        new WorldLoadEvent(level.getWorld()).callEvent();
    }
}