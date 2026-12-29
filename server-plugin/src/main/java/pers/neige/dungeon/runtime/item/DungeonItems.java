package pers.neige.dungeon.runtime.item;

import java.util.BitSet;
import java.util.List;
import java.util.Objects;
import lombok.NonNull;
import lombok.val;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.entity.Player;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;
import pers.neige.dungeon.integration.neigeitems.Messages;
import pers.neige.engine.data.ItemMatcher;
import pers.neige.engine.utils.condition.item.ItemSource;

/** 在玩法物品条件之外，独立校验副本实例和来源。 */
public final class DungeonItems {
    private static final @NonNull NamespacedKey SOURCE = new NamespacedKey("neigedungeon", "source");

    static @Nullable String source(@Nullable ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(SOURCE, PersistentDataType.STRING);
    }

    public static boolean bound(@Nullable ItemStack item) {
        return source(item) != null;
    }

    public static boolean bundle(@Nullable ItemStack item) {
        return item != null && item.getType().name().endsWith("BUNDLE");
    }

    public static boolean localAmmo(@NonNull Player player) {
        for (val item : player.getInventory().getContents()) {
            if (item != null && switch (item.getType()) {
                case ARROW, SPECTRAL_ARROW, TIPPED_ARROW, FIREWORK_ROCKET -> bound(item);
                default -> false;
            }) return true;
        }
        return false;
    }

    static @NonNull ItemStack tag(@NonNull ItemStack item, @Nullable String identity) {
        val copy = item.clone();
        if (identity != null) {
            val meta = copy.getItemMeta();
            meta.getPersistentDataContainer().set(SOURCE, PersistentDataType.STRING, identity);
            if (!copy.setItemMeta(meta)) throw new IllegalStateException("无法写入局内物品标记");
        }
        return copy;
    }

    public static boolean test(@Nullable ItemStack stack, @NonNull ItemMatcher matcher) {
        return stack != null && !stack.getType().isAir() && matcher.matches(new ItemSource.ItemStackSource(stack));
    }

    public static boolean matches(@Nullable ItemStack stack, @NonNull ItemMatcher matcher, int amount, @Nullable String identity) {
        return stack != null && stack.getAmount() >= amount && test(stack, matcher) && Objects.equals(identity, source(stack));
    }

    public static boolean matches(@NonNull ItemStack stack, ItemRules.@NonNull Delivery matcher, int amount,
                                  @Nullable String identity, @NonNull BitSet hits) {
        return stack.getAmount() >= amount && !stack.getType().isAir()
                && matcher.test(hits) && Objects.equals(identity, source(stack));
    }

    public static void clean(@NonNull Player p, @NonNull String instance) {
        val prefix = instance + "/";
        val inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            val tag = source(inv.getItem(i));
            if (tag != null && tag.startsWith(prefix)) inv.setItem(i, null);
        }
        val cursor = source(p.getItemOnCursor());
        if (cursor != null && cursor.startsWith(prefix)) p.setItemOnCursor(null);
        if (p.getOpenInventory().getTopInventory() instanceof CraftingInventory grid) {
            val matrix = grid.getMatrix();
            boolean changed = false;
            for (int i = 0; i < matrix.length; i++) {
                val tag = source(matrix[i]);
                if (tag != null && tag.startsWith(prefix)) {
                    matrix[i] = null;
                    changed = true;
                }
            }
            if (changed) grid.setMatrix(matrix);
        }
    }

    public static @NonNull List<Block> blocks(@NonNull Block block) {
        if (!(block.getState() instanceof Container chest)) throw new IllegalStateException("容器已失效");
        if (chest.getInventory() instanceof DoubleChestInventory pair) {
            return List.of(pair.getLeftSide().getLocation().getBlock(), pair.getRightSide().getLocation().getBlock());
        }
        return List.of(block);
    }

    /** 先在独立副本合栈，整箱放得下才写回。 */
    public static boolean give(@NonNull Messages messages, @NonNull Player player, ItemStack @NonNull [] loot, @Nullable String identity) {
        val inv = player.getInventory();
        val slots = inv.getStorageContents();
        boolean any = false;
        for (val original : loot) {
            if (original == null || original.getType().isAir()) continue;
            if (bound(original)) throw new IllegalStateException("不允许重发已有局内标记的物品");
            any = true;
            val stack = tag(original, identity);
            int left = stack.getAmount();
            for (int pass = 0; pass < 2 && left > 0; pass++) {
                for (int i = 0; i < slots.length && left > 0; i++) {
                    val current = slots[i];
                    boolean empty = current == null || current.getType().isAir();
                    if (pass == 0 ? empty || !current.isSimilar(stack) : !empty) continue;
                    int size = empty ? 0 : current.getAmount();
                    int add = Math.min(left, Math.min(inv.getMaxStackSize(), stack.getMaxStackSize()) - size);
                    if (add <= 0) continue;
                    slots[i] = stack.clone();
                    slots[i].setAmount(size + add);
                    left -= add;
                }
            }
            if (left > 0) {
                messages.send(player, "full-inventory");
                return false;
            }
        }
        if (any) inv.setStorageContents(slots);
        return any;
    }

    public static @Nullable Block anchor(@NonNull Inventory inventory) {
        val at = inventory instanceof DoubleChestInventory pair ? pair.getLeftSide().getLocation() : inventory.getLocation();
        return at == null ? null : at.getBlock();
    }
}
