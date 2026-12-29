package pers.neige.dungeon.platform;

import io.papermc.paper.configuration.PaperConfigurations;
import io.papermc.paper.configuration.WorldConfiguration;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;
import org.spigotmc.SpigotConfig;
import org.spongepowered.configurate.CommentedConfigurationNode;
import org.spongepowered.configurate.ConfigurationNode;

/** 仅供独立 Paper 实验服主动启用。全局引用在原生世界构造期间有短暂的可见性窗口。 */
public final class ConfigSwap extends PaperConfigurations {
    private final @NonNull Object server;
    private final @NonNull Field manager;
    private final @NonNull PaperConfigurations original;
    private final @NonNull YamlConfiguration global = SpigotConfig.config;
    private final @NonNull Map<String, Object> settings;
    private final @NonNull Map<String, Object> defaults;
    private final @NonNull Thread main = Thread.currentThread();
    private volatile @Nullable WorldPreset preset;
    private @Nullable Prepared active;
    private boolean disabled;

    public ConfigSwap() throws ReflectiveOperationException {
        super(Path.of("config"));
        server = Bukkit.getServer().getClass().getMethod("getServer").invoke(Bukkit.getServer());
        manager = server.getClass().getField("paperConfigurations");
        manager.setAccessible(true);
        original = (PaperConfigurations) manager.get(server);
        settings = WorldSpigot.capture(global);
        defaults = WorldSpigot.capture(global.getDefaults());
    }

    /** 跟随服务端的实际配置目录。无法确认时只停用跨重载复用。 */
    public static @Nullable Path defaultsFile() {
        try {
            val server = Bukkit.getServer().getClass().getMethod("getServer").invoke(Bukkit.getServer());
            val handle = server.getClass().getField("paperConfigurations");
            handle.setAccessible(true);
            val folder = PaperConfigurations.class.getSuperclass().getDeclaredField("globalFolder");
            folder.setAccessible(true);
            return ((Path) folder.get(handle.get(server))).resolve("paper-world-defaults.yml");
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    public boolean current() throws IllegalAccessException {
        return !disabled && active == null && manager.get(server) == original && original.getClass() == PaperConfigurations.class
                && global == SpigotConfig.config && settings.equals(WorldSpigot.capture(global))
                && defaults.equals(WorldSpigot.capture(global.getDefaults()));
    }

    public final class Prepared {
        private final @NonNull WorldAccess access;
        private final @NonNull Object key;
        private @Nullable WorldConfiguration config;
        private @Nullable WorldSpigot.Prepared yaml;
        private boolean used;

        public Prepared(@NonNull WorldAccess access) {
            this.access = access;
            key = access.configKey();
        }

        public void prepare() {
            val snapshot = preset;
            if (snapshot == null || Thread.currentThread() == main) return;
            try {
                config = snapshot.prepare(key);
                yaml = new WorldSpigot.Prepared(settings, defaults);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("配置后台构造失败", e);
            }
        }

        public @NonNull World create() throws Exception {
            if (Thread.currentThread() != main || Bukkit.isTickingWorlds()) throw new IllegalStateException("非创建时机");
            val creator = access.creator;
            if (disabled || active != null || manager.get(server) != original || original.getClass() != PaperConfigurations.class
                    || global != SpigotConfig.config || global.contains("world-settings." + creator.name())
                    || global.contains("world-settings." + creator.key().asString())
                    || Files.exists(access.directory.resolve("paper-world.yml"))) return access.create();
            active = this;
            manager.set(server, ConfigSwap.this);
            try {
                if (config != null) SpigotConfig.config = yaml.activate(global);
                return access.create();
            } finally {
                if (yaml != null && SpigotConfig.config == yaml) SpigotConfig.config = global;
                if (manager.get(server) == ConfigSwap.this) manager.set(server, original);
                active = null;
                if (manager.get(server) != original || SpigotConfig.config != global) {
                    throw new IllegalStateException("全局配置引用未复原");
                }
            }
        }

        public boolean used() { return used; }
    }

    @Override public @NonNull WorldConfiguration createWorldConfig(@NonNull ContextMap context) {
        val request = active;
        if (Thread.currentThread() != main || request == null
                || !context.require(WORLD_DIRECTORY).toAbsolutePath().normalize().equals(request.access.directory)) {
            return original.createWorldConfig(context);
        }
        try {
            manager.set(server, original);
            if (SpigotConfig.config != global || !request.key.equals(context.require(WORLD_KEY))) {
                throw new IllegalStateException("配置绑定不匹配");
            }
            if (request.config != null && request.yaml.skipped() && preset != null) {
                val ready = preset.bind(request.config, context);
                request.used = true;
                return ready;
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        // 每份新服务端配置的首个实例仍由 Paper 读取。预设无法复现真实配置时保留原路径。
        val stock = original.createWorldConfig(context);
        if (preset == null) {
            try {
                val candidate = new WorldPreset(stock);
                val factory = createWorldObjectMapperFactoryBuilder(context).build();
                val options = createWorldConfigLoaderBuilder(context)
                        .defaultOptions(o -> o.serializers(b -> b.register(this::isConfigType, factory.asTypeSerializer())
                                .registerAnnotatedObjects(factory))).build().defaultOptions();
                ConfigurationNode a = CommentedConfigurationNode.root(options), b = CommentedConfigurationNode.root(options);
                if (!a.set(WorldConfiguration.class, stock).raw().equals(
                        b.set(WorldConfiguration.class, candidate.create(context)).raw())
                        || !settings.equals(WorldSpigot.capture(global)) || !defaults.equals(WorldSpigot.capture(global.getDefaults()))) {
                    throw new IllegalStateException("默认配置不能无损复现");
                }
                preset = candidate;
            } catch (Exception e) {
                disabled = true;
                Bukkit.getLogger().warning("[NeigeDungeon] 本轮停用实验配置替换 " + e.getClass().getSimpleName());
            }
        }
        return stock;
    }
}
