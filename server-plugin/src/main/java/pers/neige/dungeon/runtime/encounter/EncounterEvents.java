package pers.neige.dungeon.runtime.encounter;

import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import pers.neige.dungeon.runtime.item.DungeonItems;

/** 只接收当前实例世界的事件。已被其它插件拒绝的点击不推进关卡。 */
@lombok.RequiredArgsConstructor
public final class EncounterEvents implements Listener {
    private final @NonNull Map<World, Encounter> games;

    @EventHandler(priority = EventPriority.HIGHEST)
    public void click(@NonNull PlayerInteractEvent event) {
        val block = event.getClickedBlock();
        if (block == null || event.getAction() != Action.RIGHT_CLICK_BLOCK && event.getAction() != Action.LEFT_CLICK_BLOCK) return;
        val game = games.get(block.getWorld());
        if (game != null && game.inputs.click(event.getPlayer(), block, event.getAction(),
                event.getHand() == EquipmentSlot.HAND && event.useInteractedBlock() != Event.Result.DENY
                        && event.useItemInHand() != Event.Result.DENY)) event.setCancelled(true);
        else if (game != null && DungeonItems.bound(event.getItem())
                && !game.inputs.placing(block.getRelative(event.getBlockFace()), event.getItem())) event.setUseItemInHand(Event.Result.DENY);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void open(@NonNull InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player p)) return;
        val game = games.get(p.getWorld());
        if (game == null) return;
        val id = game.inputs.container(event.getInventory());
        if (id != null ? !game.inputs.mayOpen(id, p) : !game.plan.local.isEmpty()) event.setCancelled(true);
    }

    // 配方书可以直接填入合成格，不一定产生拖拽或普通点击。
    @EventHandler(priority = EventPriority.HIGHEST)
    public void prepare(@NonNull PrepareItemCraftEvent event) {
        val game = games.get(event.getView().getPlayer().getWorld());
        if (game != null && !game.plan.local.isEmpty()
                && java.util.Arrays.stream(event.getInventory().getMatrix()).anyMatch(DungeonItems::bound))
            event.getInventory().setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void inventory(@NonNull InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        val game = games.get(p.getWorld());
        if (game == null) return;
        val top = event.getView().getTopInventory();
        val id = game.inputs.container(top);
        if (id != null) {
            if (!event.isCancelled() && event.getRawSlot() >= 0 && event.getRawSlot() < top.getSize()
                    && event.getClick() == org.bukkit.event.inventory.ClickType.LEFT
                    && event.getCurrentItem() != null && !event.getCurrentItem().getType().isAir()
                    && p.getItemOnCursor().getType().isAir() && game.inputs.mayOpen(id, p)) game.inputs.claim(p, top);
            event.setCancelled(true);
            return;
        }
        if (game.plan.local.isEmpty()) return;
        if (event instanceof CraftItemEvent craft
                && java.util.Arrays.stream(craft.getInventory().getMatrix()).anyMatch(DungeonItems::bound)) {
            event.setCancelled(true);
            return;
        }
        boolean bound = DungeonItems.bound(event.getCurrentItem()) || DungeonItems.bound(event.getCursor())
                || event.getHotbarButton() >= 0 && DungeonItems.bound(p.getInventory().getItem(event.getHotbarButton()))
                || event.getClick() == org.bukkit.event.inventory.ClickType.SWAP_OFFHAND && DungeonItems.bound(p.getInventory().getItemInOffHand());
        if (bound && (top.getType() != InventoryType.CRAFTING || event.getRawSlot() < top.getSize()
                || DungeonItems.bundle(event.getCurrentItem()) || DungeonItems.bundle(event.getCursor())
                || !switch (event.getAction()) {
                    case PICKUP_ALL, PICKUP_HALF, PICKUP_ONE, PICKUP_SOME, PLACE_ALL, PLACE_ONE, PLACE_SOME,
                            SWAP_WITH_CURSOR, HOTBAR_SWAP -> true;
                    default -> false;
                })) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void drag(@NonNull InventoryDragEvent event) {
        val game = games.get(event.getWhoClicked().getWorld());
        if (game != null && (game.inputs.container(event.getInventory()) != null || DungeonItems.bound(event.getOldCursor())))
            event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void transfer(@NonNull InventoryMoveItemEvent event) {
        if (games.isEmpty()) return;
        for (val inventory : java.util.List.of(event.getSource(), event.getDestination())) {
            val at = inventory.getLocation();
            val game = at == null ? null : games.get(at.getWorld());
            if (game != null && (game.inputs.container(inventory) != null || DungeonItems.bound(event.getItem())))
                event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void consume(@NonNull PlayerItemConsumeEvent event) {
        if (games.containsKey(event.getPlayer().getWorld()) && DungeonItems.bound(event.getItem())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void at(@NonNull org.bukkit.event.player.PlayerInteractAtEntityEvent event) {
        entity(event);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void entity(@NonNull PlayerInteractEntityEvent event) {
        val game = games.get(event.getRightClicked().getWorld());
        if (game != null && (game.interact(event)
                || DungeonItems.bound(event.getPlayer().getInventory().getItem(event.getHand())))) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void shoot(@NonNull org.bukkit.event.entity.EntityShootBowEvent event) {
        if (games.containsKey(event.getEntity().getWorld())
                && (DungeonItems.bound(event.getBow()) || DungeonItems.bound(event.getConsumable()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void restrictDrop(@NonNull PlayerDropItemEvent event) {
        if (!DungeonItems.bound(event.getItemDrop().getItemStack())) return;
        val game = games.get(event.getPlayer().getWorld());
        if (game == null || !game.inputs.acceptsDrop(event)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drops(@NonNull EntityDeathEvent event) {
        val game = games.get(event.getEntity().getWorld());
        if (game == null || !game.combat.owns(event.getEntity().getUniqueId())) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void death(@NonNull EntityDeathEvent event) {
        val game = games.get(event.getEntity().getWorld());
        if (game != null) game.combat.died(event.getEntity());
    }

    @EventHandler(ignoreCancelled = true)
    public void portal(@NonNull org.bukkit.event.entity.EntityPortalEvent event) {
        if (event.getEntity() instanceof org.bukkit.entity.Item item && DungeonItems.bound(item.getItemStack()))
            event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void teleport(@NonNull EntityTeleportEvent event) {
        val game = games.get(event.getFrom().getWorld());
        if (game != null && game.combat.owns(event.getEntity().getUniqueId()) && event.getTo() != null
                && event.getTo().getWorld() != event.getFrom().getWorld()) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void transform(@NonNull EntityTransformEvent event) {
        val game = games.get(event.getEntity().getWorld());
        if (game != null && game.combat.owns(event.getEntity().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void broken(@NonNull BlockBreakEvent event) {
        val block = event.getBlock();
        val game = games.get(block.getWorld());
        if (game == null) return;
        if (!game.inputs.change(event.getPlayer(), block, block.getBlockData(), null, event)) {
            event.setCancelled(true);
            return;
        }
        event.setDropItems(false);
        event.setExpToDrop(0);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void placed(@NonNull BlockPlaceEvent event) {
        val block = event.getBlockPlaced();
        val game = games.get(block.getWorld());
        if (game != null && (!event.canBuild() || event.getHand() != EquipmentSlot.HAND || event instanceof BlockMultiPlaceEvent
                || !game.inputs.change(event.getPlayer(), block, event.getBlockReplacedState().getBlockData(),
                        event.getItemInHand(), event))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void dropped(@NonNull PlayerDropItemEvent event) {
        val game = games.get(event.getPlayer().getWorld());
        if (game != null) game.inputs.drop(event);
    }

    @EventHandler(ignoreCancelled = true)
    public void merge(@NonNull ItemMergeEvent event) {
        val game = games.get(event.getEntity().getWorld());
        if (game != null && (game.inputs.tracked(event.getEntity()) || game.inputs.tracked(event.getTarget())))
            event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void pickup(@NonNull EntityPickupItemEvent event) {
        val game = games.get(event.getItem().getWorld());
        if (game == null) return;
        if (game.inputs.tracked(event.getItem()) || DungeonItems.bound(event.getItem().getItemStack())
                && (!(event.getEntity() instanceof Player player) || !game.eligible(player)
                || !player.getUniqueId().equals(event.getItem().getOwner()))) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void collect(@NonNull InventoryPickupItemEvent event) {
        val game = games.get(event.getItem().getWorld());
        if (game != null && (game.inputs.tracked(event.getItem()) || DungeonItems.bound(event.getItem().getItemStack()))) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void blast(@NonNull EntityExplodeEvent event) {
        if (games.containsKey(event.getLocation().getWorld())) event.blockList().clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void blast(@NonNull BlockExplodeEvent event) {
        if (games.containsKey(event.getBlock().getWorld())) event.blockList().clear();
    }
}
