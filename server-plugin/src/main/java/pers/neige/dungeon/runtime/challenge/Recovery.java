package pers.neige.dungeon.runtime.challenge;

import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;
import pers.neige.dungeon.integration.neigeitems.Messages;
import pers.neige.dungeon.runtime.item.DungeonItems;

/** 两项记录随玩家背包一同保存。成功开场即销掉退票凭据，返程确认后才销掉坐标。 */
public final class Recovery {
    private static final @NonNull NamespacedKey ORIGIN = new NamespacedKey("neigedungeon", "origin");
    private static final @NonNull NamespacedKey REFUND = new NamespacedKey("neigedungeon", "refund");

    public static boolean pending(@NonNull Player p) {
        return returning(p) || p.getPersistentDataContainer().has(REFUND, PersistentDataType.TAG_CONTAINER);
    }

    public static boolean returning(@NonNull Player p) {
        return p.getPersistentDataContainer().has(ORIGIN, PersistentDataType.STRING);
    }

    public static boolean begin(@NonNull Player p, @NonNull UUID id, @NonNull PlayPolicy policy) {
        if (pending(p)) return false;
        val at = p.getLocation();
        val data = p.getPersistentDataContainer();
        val origin = id + ":" + p.getGameMode().name() + ":" + at.getWorld().getUID() + ":" + at.getX()
                + ":" + at.getY() + ":" + at.getZ() + ":" + at.getYaw() + ":" + at.getPitch();
        if (!policy.tickets(p, true)) return false;
        data.set(ORIGIN, PersistentDataType.STRING, origin);
        return true;
    }

    public static boolean matches(@NonNull Player p, @NonNull UUID id) {
        val origin = p.getPersistentDataContainer().get(ORIGIN, PersistentDataType.STRING);
        return origin != null && origin.startsWith(id + ":");
    }

    public static void clean(@NonNull Player p) {
        val origin = p.getPersistentDataContainer().get(ORIGIN, PersistentDataType.STRING);
        if (origin != null) DungeonItems.clean(p, origin.substring(0, origin.indexOf(':')));
    }

    static @NonNull PersistentDataContainer encode(@NonNull Player p, @NonNull java.util.Collection<ItemStack> stacks) {
        val data = p.getPersistentDataContainer().getAdapterContext().newPersistentDataContainer();
        int index = 0;
        for (val item : stacks) data.set(new NamespacedKey("neigedungeon", "slot" + index++),
                PersistentDataType.BYTE_ARRAY, item.serializeAsBytes());
        return data;
    }

    static void receipt(@NonNull Player p, @NonNull PersistentDataContainer receipt) {
        p.getPersistentDataContainer().set(REFUND, PersistentDataType.TAG_CONTAINER, receipt);
    }

    public static @Nullable Location origin(@NonNull Player p) {
        val value = p.getPersistentDataContainer().get(ORIGIN, PersistentDataType.STRING);
        if (value == null) return null;
        val parts = value.split(":");
        val world = Bukkit.getWorld(UUID.fromString(parts[2]));
        return world == null ? null : new Location(world, Double.parseDouble(parts[3]), Double.parseDouble(parts[4]),
                Double.parseDouble(parts[5]), Float.parseFloat(parts[6]), Float.parseFloat(parts[7]));
    }

    public static boolean mode(@NonNull Player p) {
        val value = p.getPersistentDataContainer().get(ORIGIN, PersistentDataType.STRING);
        if (value == null) return false;
        val mode = GameMode.valueOf(value.split(":")[1]);
        if (p.getGameMode() != mode) p.setGameMode(mode);
        return p.getGameMode() == mode;
    }

    public static void commit(@NonNull Player p) {
        p.getPersistentDataContainer().remove(REFUND);
    }

    public static long cooldown(@NonNull Player p, @NonNull String template) {
        val key = new NamespacedKey("neigedungeon", "cooldown/" + template);
        val until = p.getPersistentDataContainer().getOrDefault(key, PersistentDataType.LONG, 0L);
        return Math.max(0, until - System.currentTimeMillis() + 999) / 1000;
    }

    public static void admitted(@NonNull Player p, @NonNull String template, long millis) {
        commit(p);
        if (millis > 0) p.getPersistentDataContainer().set(new NamespacedKey("neigedungeon", "cooldown/" + template),
                PersistentDataType.LONG, System.currentTimeMillis() + millis);
    }

    public static void arrived(@NonNull Player p) {
        p.getPersistentDataContainer().remove(ORIGIN);
    }

    public static void refund(@NonNull Player p, @NonNull Messages messages) {
        val data = p.getPersistentDataContainer();
        if (returning(p) || !data.has(REFUND, PersistentDataType.TAG_CONTAINER)) return;
        val items = new java.util.ArrayList<ItemStack>();
        val paid = data.get(REFUND, PersistentDataType.TAG_CONTAINER);
        for (val key : paid.getKeys()) items.add(ItemStack.deserializeBytes(paid.get(key, PersistentDataType.BYTE_ARRAY)));
        val remaining = p.getInventory().addItem(items.toArray(ItemStack[]::new));
        if (remaining.isEmpty()) {
            commit(p);
            messages.send(p, "refunded");
        } else {
            receipt(p, encode(p, remaining.values()));
            messages.send(p, "refund-pending");
        }
    }
}
