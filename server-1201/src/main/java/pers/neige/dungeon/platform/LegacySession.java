package pers.neige.dungeon.platform;

import lombok.NonNull;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.MinecraftKey;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.WorldServer;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.entity.ai.village.VillageSiege;
import net.minecraft.world.entity.npc.MobSpawnerCat;
import net.minecraft.world.entity.npc.MobSpawnerTrader;
import net.minecraft.world.level.EnumGamemode;
import net.minecraft.world.level.ForcedChunk;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.WorldSettings;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.dimension.WorldDimension;
import net.minecraft.world.level.levelgen.ChunkProviderFlat;
import net.minecraft.world.level.levelgen.MobSpawnerPatrol;
import net.minecraft.world.level.levelgen.MobSpawnerPhantom;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.GeneratorSettingsFlat;
import net.minecraft.world.level.levelgen.flat.WorldGenFlatLayerInfo;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.Convertable;
import net.minecraft.world.level.storage.WorldDataServer;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.craftbukkit.v1_20_R1.CraftServer;
import org.bukkit.event.world.WorldLoadEvent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

// Paper 117 only, new flat NORMAL worlds only. No existing saves, upgrade or dimension aliases.
final class LegacySession {
    private final @NonNull Path root;
    private final @NonNull String name;
    private Convertable.@org.jetbrains.annotations.Nullable ConversionSession session;

    LegacySession(@NonNull Path root, @NonNull String name) {
        this.root = root;
        this.name = name;
    }

    void open() throws IOException {
        try {
            session = Convertable.b(root).validateAndCreateAccess(name, WorldDimension.b);
        } catch (Exception error) {
            throw new IOException("无法取得新副本会话锁", error);
        }
        var uuid = UUID.randomUUID();
        byte[] bytes = ByteBuffer.allocate(16).putLong(uuid.getMostSignificantBits())
                .putLong(uuid.getLeastSignificantBits()).array();
        Files.write(root.resolve(name).resolve("uid.dat"), bytes, StandardOpenOption.CREATE_NEW);
    }

    void closeUnused() {
        try {
            if (session != null) session.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @NonNull World createWorld(@NonNull WorldCreator creator, @NonNull WorldAccess access) throws Exception {
        CraftServer craft = (CraftServer) Bukkit.getServer();
        var server = craft.getServer();
        if (!name.equals(creator.name()) || !session.a().equals(name) || craft.getWorld(creator.key()) != null
                || creator.environment() != World.Environment.NORMAL || server.options.has("forceUpgrade")) {
            throw new IllegalStateException("invalid-session");
        }
        var loader = server.worldLoader;
        var settings = new WorldSettings(name, EnumGamemode.a(craft.getDefaultGameMode().getValue()),
                creator.hardcore(), EnumDifficulty.b, false, new GameRules(), loader.b());
        var options = new WorldOptions(creator.seed(), creator.generateStructures(), false);
        var dimensions = flat(server)
                .a(loader.d().d(Registries.aI));
        var data = new WorldDataServer(settings, options, dimensions.d(), dimensions.a().add(loader.c().d()));
        data.customDimensions = dimensions.c();
        data.checkName(name);
        data.a(server.getServerModName(), server.K().a());
        var stem = dimensions.c().a(WorldDimension.b);
        var key = ResourceKey.a(Registries.aH, new MinecraftKey(creator.key().getNamespace(), creator.key().getKey()));
        var level = new WorldServer(server, server.as, session, data, key, stem, server.H.create(11), data.C(),
                BiomeManager.a(options.b()), List.of(new MobSpawnerPhantom(), new MobSpawnerPatrol(),
                new MobSpawnerCat(), new VillageSiege(), new MobSpawnerTrader(data)), true, server.D().H(),
                creator.environment(), creator.generator(), null);
        session = null; // WorldServer now owns the lock, closed by CraftServer.unloadWorld.
        if (craft.getWorld(name) != level.getWorld()) throw new IllegalStateException("registration");
        server.addLevel(level);
        access.attach(level.getWorld());
        server.initWorld(level, data, data, options);
        level.b(true, true);
        level.keepSpawnInMemory = false;
        if (!level.getWorld().getKeepSpawnInMemory()
                && level.s().a(ForcedChunk::b, "chunks") == null) {
            level.b(level.K.s() != EnumDifficulty.a && server.u.a().w, server.W());
        } else {
            server.prepareLevels(level.k().a.D, level);
        }
        craft.getPluginManager().callEvent(new WorldLoadEvent(level.getWorld()));
        return level.getWorld();
    }

    private static net.minecraft.world.level.levelgen.@NonNull WorldDimensions flat(@NonNull DedicatedServer server) {
        var registries = server.worldLoader.c();
        var settings = new GeneratorSettingsFlat(Optional.empty(), GeneratorSettingsFlat.a(registries.b(Registries.ap)),
                GeneratorSettingsFlat.b(registries.b(Registries.ay)));
        settings.e().add(new WorldGenFlatLayerInfo(1, Blocks.a));
        settings.g();
        var preset = registries.d(Registries.aF).a(WorldPresets.b);
        return preset.a().a(registries, new ChunkProviderFlat(settings));
    }
}
