package pers.neige.dungeon.platform;

import lombok.NonNull;

import io.papermc.paper.configuration.Configurations;
import io.papermc.paper.configuration.PaperConfigurations;
import io.papermc.paper.configuration.WorldConfiguration;
import io.papermc.paper.configuration.type.fallback.ArrowDespawnRate;
import org.spigotmc.SpigotWorldConfig;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

// For the disposable, stock preset only. Constructors own mutable defaults, never copy a live world graph.
final class WorldPreset {
    private final Configurations.@NonNull ContextKey<?> spigot;
    private final @NonNull Part root;
    private final int missingEntityLimit;
    private final @NonNull Field owner;
    private final @NonNull SpigotWorldConfig placeholder;

    WorldPreset(@NonNull WorldConfiguration reference) throws ReflectiveOperationException {
        Field key = PaperConfigurations.class.getDeclaredField("SPIGOT_WORLD_CONFIG_CONTEXT_KEY");
        key.setAccessible(true);
        spigot = (Configurations.ContextKey<?>) key.get(null);
        root = new Part(reference);
        missingEntityLimit = reference.chunks.entityPerChunkSaveLimit.defaultReturnValue();
        owner = WorldConfiguration.class.getDeclaredField("spigotConfig");
        owner.setAccessible(true);
        placeholder = (SpigotWorldConfig) owner.get(reference);
    }

    @NonNull WorldConfiguration create(Configurations.@NonNull ContextMap context) throws ReflectiveOperationException {
        Supplier<?> supplier = (Supplier<?>) context.require(spigot);
        Object key = context.require(Configurations.WORLD_KEY);
        return instantiate((SpigotWorldConfig) supplier.get(), key);
    }

    @NonNull WorldConfiguration prepare(@NonNull Object key) throws ReflectiveOperationException {
        // ArrowDespawnRate.def uses Map.of, so a null owner cannot be passed. The retired reference
        // is carried as an opaque value, never accessed for settings or published in the new level.
        return instantiate(placeholder, key);
    }

    private @NonNull WorldConfiguration instantiate(@NonNull SpigotWorldConfig current, @NonNull Object key) throws ReflectiveOperationException {
        var config = (WorldConfiguration) root.instantiate(current, key);
        // The map produced by Configurate can use a different miss value than the Java initializer.
        config.chunks.entityPerChunkSaveLimit.defaultReturnValue(missingEntityLimit);
        return config;
    }

    @NonNull WorldConfiguration bind(@NonNull WorldConfiguration detached, Configurations.@NonNull ContextMap context) throws IllegalAccessException {
        var current = (SpigotWorldConfig) ((Supplier<?>) context.require(spigot)).get();
        if (owner.get(detached) != placeholder || current == placeholder) throw new IllegalStateException("owner");
        owner.set(detached, current);
        var spawning = detached.entities.spawning;
        spawning.creativeArrowDespawnRate = ArrowDespawnRate.def(current);
        spawning.nonPlayerArrowDespawnRate = ArrowDespawnRate.def(current);
        return detached;
    }

    private record Child(Field field, Part part) {}
    private record Setting(Field field, Object value) {}

    private static final class Part {
        private final @NonNull Constructor<?> constructor;
        private final @NonNull List<Child> children = new ArrayList<>();
        private final @NonNull List<Setting> settings = new ArrayList<>();
        private final @NonNull List<Field> lists = new ArrayList<>();
        private final @NonNull List<Method> hooks = new ArrayList<>();

        Part(@NonNull Object source) throws ReflectiveOperationException {
            Class<?> type = source.getClass();
            constructor = type.getDeclaredConstructors()[0];
            constructor.setAccessible(true);
            for (Field f : type.getFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                Class<?> kind = f.getType();
                if (WorldConfiguration.class.getSuperclass().isAssignableFrom(kind)) {
                    children.add(new Child(f, new Part(f.get(source))));
                } else if (kind.isPrimitive() || kind.isEnum() || kind == String.class) {
                    settings.add(new Setting(f, f.get(source)));
                } else if (List.class.isAssignableFrom(kind) || f.getName().equals("doorBreakingDifficulty")) {
                    lists.add(f);
                }
            }
            for (Method m : type.getDeclaredMethods()) {
                // 277 Chunks.postProcess mutates the global PLAYER_TICKET_DELAYED. Keep the server value.
                if ((type == WorldConfiguration.FeatureSeeds.class && m.getName().equals("postProcess"))
                        || m.getName().equals("precomputeDespawnDistances")) {
                    m.setAccessible(true);
                    hooks.add(m);
                }
            }
        }

        @SuppressWarnings("unchecked")
        @NonNull Object instantiate(Object @NonNull ... args) throws ReflectiveOperationException {
            Object target = constructor.newInstance(args);
            for (Setting setting : settings) setting.field.set(target, setting.value);
            for (Child child : children) child.field.set(target, child.part.instantiate(target));
            for (Field f : lists) {
                Object value = f.get(target);
                if (value instanceof Map<?, ?> map) {
                    ((Map<Object, List<?>>) map).replaceAll((k, list) -> new ArrayList<>(list));
                } else {
                    f.set(target, new ArrayList<>((List<?>) value));
                }
            }
            for (Method hook : hooks) hook.invoke(target);
            return target;
        }
    }
}
