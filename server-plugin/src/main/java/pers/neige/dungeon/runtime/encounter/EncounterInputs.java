package pers.neige.dungeon.runtime.encounter;

import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.jetbrains.annotations.Nullable;
import pers.neige.dungeon.api.event.DungeonTriggerEvent;
import pers.neige.dungeon.runtime.Challenges;
import pers.neige.dungeon.runtime.item.DungeonItems;

/** 只接收本局成员的输入，下一剧情刻在结局和时限检查后提交。 */
@RequiredArgsConstructor
public final class EncounterInputs {
    private record Click(@NonNull String id, int slot, @Nullable ItemStack held) {}
    private record Change(@NonNull UUID actor, @NonNull Cancellable event, @NonNull BlockData before) {}
    private record Drop(@NonNull UUID actor, @NonNull Item item, @NonNull ItemStack original, long start) {}
    private final @NonNull Encounter game;
    private final @NonNull java.util.function.BooleanSupplier accepting;
    private final @NonNull Map<Block, String> placed = new HashMap<>();
    private final @NonNull Set<String> armed = new HashSet<>(), delivered = new HashSet<>();
    private final @NonNull Map<UUID, Click> clicks = new LinkedHashMap<>();
    private final @NonNull Map<String, List<Block>> containers = new HashMap<>();
    private final @NonNull Map<UUID, Inventory> claims = new LinkedHashMap<>();
    private final @NonNull Set<String> emptied = new HashSet<>();
    private final @NonNull Map<UUID, String> commands = new LinkedHashMap<>();
    private final @NonNull Map<String, Change> changes = new LinkedHashMap<>();
    private final @NonNull Map<String, BlockData> originals = new HashMap<>();
    private final @NonNull Map<UUID, Drop> drops = new LinkedHashMap<>();
    private long tick;
    private @Nullable RuntimeException failure;

    public boolean registered(@NonNull Block block) {
        return placed.containsKey(block);
    }

    void protectContainers() {
        game.plan.devices.forEach((id, device) -> {
            if (!device.type().equals("container")) return;
            val halves = DungeonItems.blocks(device.at().center(game.world).getBlock());
            containers.put(id, halves);
            for (val half : halves) placed.put(half, id);
        });
    }

    @Nullable String container(@NonNull Inventory inventory) {
        if (containers.isEmpty()) return null;
        val block = DungeonItems.anchor(inventory);
        val id = block == null ? null : placed.get(block);
        return id != null && containers.containsKey(id) ? id : null;
    }

    boolean mayOpen(@NonNull String id, @NonNull Player player) {
        return armed.contains(id) && containers.get(id).stream().anyMatch(b -> near(player, b));
    }

    void claim(@NonNull Player player, @NonNull Inventory inventory) {
        claims.putIfAbsent(player.getUniqueId(), inventory);
    }

    private void take(@NonNull Player actor, @NonNull Inventory inventory) {
        val id = container(inventory);
        if (id == null || !mayOpen(id, actor) || actor.getOpenInventory().getTopInventory() != inventory) return;
        val device = game.plan.devices.get(id);
        if (!device.script().accepts(game, actor) || !mayOpen(id, actor)
                || actor.getOpenInventory().getTopInventory() != inventory) return;
        for (val half : containers.get(id)) {
            if (!device.accepts(half) || !DungeonItems.blocks(half).equals(containers.get(id)))
                throw new IllegalStateException("interactions." + id + " 原箱已变化");
        }
        if (!DungeonItems.give(game.messages, actor, inventory.getContents(), identity(id))) return;
        emptied.add(id);
        inventory.clear();
        for (val viewer : List.copyOf(inventory.getViewers())) viewer.closeInventory();
        spent(id, actor);
        device.script().effect().run(game, actor);
    }

    private @Nullable String identity(@Nullable String source) {
        return source != null && game.plan.local.contains(source) ? game.dungeonId() + "/" + source : null;
    }

    void disarm(@NonNull String id) {
        spent(id, null);
        clicks.values().removeIf(click -> click.id.equals(id));
        claims.values().removeIf(view -> id.equals(container(view)));
    }

    boolean active() {
        return accepting.getAsBoolean() && !game.ending();
    }

    private void spent(@NonNull String id, @Nullable Player actor) {
        if (armed.remove(id)) game.signal(DungeonTriggerEvent.Kind.DISARMED, id, actor);
    }

    private void enable(@NonNull String id) {
        if (armed.add(id)) game.signal(DungeonTriggerEvent.Kind.ARMED, id, null);
    }

    void arm(@NonNull String id) {
        val device = game.plan.devices.get(id);
        val block = device.at().center(game.world).getBlock();
        if (placed.containsKey(block)) {
            if (!device.type().equals("chest") && !originals.containsKey(id) && !emptied.contains(id)) enable(id);
            return;
        }
        if (!device.accepts(block) || game.protectedBlock(block) || device.generated() && game.occupied(BoundingBox.of(block)))
            throw new IllegalStateException("interactions." + id + ".at 不符合目标");
        placed.put(block, id);
        if (device.generated()) block.setType(device.material(), false);
        enable(id);
    }

    void restore(@NonNull String id) {
        val before = originals.get(id);
        if (before == null) return;
        val device = game.plan.devices.get(id);
        val block = device.at().center(game.world).getBlock();
        if (device.type().equals("break") ? !block.isEmpty() || game.occupied(BoundingBox.of(block))
                : !block.getBlockData().equals(device.material().createBlockData()))
            throw new IllegalStateException("interactions." + id + " 无法安全还原");
        block.setBlockData(before, false);
        originals.remove(id);
    }

    private boolean near(@Nullable Player actor, @NonNull Block block) {
        return accepting.getAsBoolean() && game.eligible(actor) && !game.ending()
                && block.getLocation().add(0.5, 0.5, 0.5).distanceSquared(actor.getEyeLocation()) <= 36;
    }

    boolean click(@NonNull Player actor, @NonNull Block block, @NonNull Action action, boolean allowed) {
        val id = placed.get(block);
        if (id == null) return game.protectedBlock(block);
        val device = game.plan.devices.get(id);
        if (device.type().equals("container")) return !allowed || action != Action.RIGHT_CLICK_BLOCK || !mayOpen(id, actor);
        if (device.type().equals("break") || device.type().equals("place")) return false;
        if (allowed && near(actor, block) && armed.contains(id) && block.getType() == device.material()
                && (action == Action.LEFT_CLICK_BLOCK) == device.type().equals("left")) {
            val inv = actor.getInventory();
            val held = device.item() == null ? null : inv.getItemInMainHand().clone();
            if (held == null || DungeonItems.matches(held, device.item(), device.amount(), identity(game.plan.sources.get(id))))
                clicks.putIfAbsent(actor.getUniqueId(), new Click(id, inv.getHeldItemSlot(), held));
        }
        return true;
    }

    private void use(@Nullable Player actor, @NonNull Click click) {
        val device = game.plan.devices.get(click.id);
        val block = device.at().center(game.world).getBlock();
        if (!armed.contains(click.id) || !near(actor, block) || block.getType() != device.material()) return;
        val inv = actor.getInventory();
        if (click.held != null && (click.slot != inv.getHeldItemSlot() || !click.held.equals(inv.getItemInMainHand()))) return;
        if (!device.script().accepts(game, actor) || !active() || !game.accepts(click.id, actor)
                || !near(actor, block) || !armed.contains(click.id)
                || block.getType() != device.material()) return;
        if (device.type().equals("chest")) {
            if (!DungeonItems.give(game.messages, actor, new ItemStack[]{new ItemStack(device.loot(), device.amount())}, identity(click.id))) return;
        } else if (click.held != null) {
            if (click.slot != inv.getHeldItemSlot() || !click.held.equals(inv.getItemInMainHand())) return;
            if (device.consume()) {
                val rest = click.held.clone();
                rest.setAmount(rest.getAmount() - device.amount());
                inv.setItemInMainHand(rest.getAmount() == 0 ? null : rest);
            }
        }
        spent(click.id, actor);
        device.script().effect().run(game, actor);
    }

    // 破坏和放置由服务端提交，取消事件和没有实际生效的事件都不算成功。
    boolean change(@NonNull Player actor, @NonNull Block block, @NonNull BlockData before, @Nullable ItemStack hand,
                   @NonNull Cancellable event) {
        val id = placed.get(block);
        if (id == null || !armed.contains(id) || !near(actor, block) || changes.containsKey(id)) return false;
        val device = game.plan.devices.get(id);
        if (!device.type().equals(hand == null ? "break" : "place") || block.getType() != device.material()
                || hand != null && (!before.getMaterial().isAir() || !DungeonItems.matches(hand, device.item(), 1,
                identity(game.plan.sources.get(id))))) return false;
        try {
            if (!device.script().test().check(game, actor)) return false;
        } catch (RuntimeException | LinkageError error) {
            failure = new IllegalStateException("interactions." + id + ".condition 执行失败", error);
            return false;
        }
        if (!near(actor, block) || event.isCancelled()) return false;
        changes.put(id, new Change(actor.getUniqueId(), event, before));
        return true;
    }

    private void commit(@NonNull String id, @NonNull Change change) {
        val actor = Bukkit.getPlayer(change.actor);
        if (change.event.isCancelled() || change.event instanceof org.bukkit.event.block.BlockPlaceEvent placed && !placed.canBuild()
                || !game.eligible(actor) || game.ending() || !armed.contains(id)) return;
        val device = game.plan.devices.get(id);
        val block = device.at().center(game.world).getBlock();
        if (device.type().equals("break") ? !block.isEmpty() : block.getType() != device.material()) return;
        originals.put(id, change.before);
        spent(id, actor);
        device.script().effect().run(game, actor);
    }

    public void command(@NonNull Player player, @NonNull String id) {
        if (accepting.getAsBoolean() && game.eligible(player) && !game.ending() && EncounterPlan.id(id))
            commands.putIfAbsent(player.getUniqueId(), "command " + id);
    }

    boolean acceptsDrop(@NonNull PlayerDropItemEvent event) {
        if (game.ending() || game.plan.deliveries.isEmpty() || !accepting.getAsBoolean() || !game.eligible(event.getPlayer())) return false;
        val item = event.getItemDrop();
        val stack = item.getItemStack();
        BitSet hits = null;
        for (val entry : game.plan.deliveries.entrySet()) {
            val goal = entry.getValue();
            if (delivered.contains(entry.getKey()) || stack.getAmount() < goal.amount()) continue;
            if (hits == null) hits = game.plan.items.matchDeliveries(stack);
            if (DungeonItems.matches(stack, goal.item(), goal.amount(), identity(goal.source()), hits)) {
                return true;
            }
        }
        return false;
    }

    void drop(@NonNull PlayerDropItemEvent event) {
        if (!acceptsDrop(event)) return;
        val item = event.getItemDrop();
        if (DungeonItems.bound(item.getItemStack())) item.setOwner(event.getPlayer().getUniqueId());
        drops.putIfAbsent(item.getUniqueId(), new Drop(event.getPlayer().getUniqueId(), item, item.getItemStack().clone(), tick));
    }

    public boolean placing(@NonNull Block block, @NonNull ItemStack stack) {
        val id = placed.get(block);
        if (id == null || !armed.contains(id)) return false;
        val device = game.plan.devices.get(id);
        return device.type().equals("place") && stack.getType() == device.material()
                && DungeonItems.matches(stack, device.item(), 1, identity(game.plan.sources.get(id)));
    }

    boolean tracked(@NonNull Item item) {
        return drops.containsKey(item.getUniqueId());
    }

    private boolean intact(@NonNull Drop drop) {
        return drop.item.isValid() && drop.item.getWorld() == game.world && drop.original.equals(drop.item.getItemStack());
    }

    private void land(@NonNull Drop drop) {
        val actor = Bukkit.getPlayer(drop.actor);
        if (!game.eligible(actor) || !intact(drop)) return;
        BitSet hits = null;
        for (val entry : game.plan.deliveries.entrySet()) {
            val id = entry.getKey();
            val goal = entry.getValue();
            if (delivered.contains(id) || drop.original.getAmount() < goal.amount()
                    || !goal.area().contains(drop.item.getLocation())) continue;
            if (hits == null) hits = game.plan.items.matchDeliveries(drop.original);
            if (!DungeonItems.matches(drop.original, goal.item(), goal.amount(), identity(goal.source()), hits)) continue;
            if (!goal.script().accepts(game, actor) || game.ending() || !game.eligible(actor) || !intact(drop)
                    || !goal.area().contains(drop.item.getLocation())) return;
            delivered.add(id);
            val rest = drop.original.clone();
            rest.setAmount(rest.getAmount() - goal.amount());
            if (rest.getAmount() == 0) drop.item.remove();
            else drop.item.setItemStack(rest);
            goal.script().effect().run(game, actor);
            return;
        }
    }

    void advance(long now) {
        tick = now;
        if (failure != null) throw failure;
        if (changes.isEmpty() && clicks.isEmpty() && claims.isEmpty() && commands.isEmpty() && drops.isEmpty()) return;
        // 前一条动作可能停用机关或使队员退出，取消的输入不能在重新启用后执行。
        for (val id : List.copyOf(changes.keySet())) {
            if (game.ending()) return;
            val change = changes.remove(id);
            if (change != null) commit(id, change);
        }
        for (val id : List.copyOf(clicks.keySet())) {
            if (game.ending()) return;
            val click = clicks.remove(id);
            if (click != null) use(Bukkit.getPlayer(id), click);
        }
        for (val id : List.copyOf(claims.keySet())) {
            if (game.ending()) return;
            val inventory = claims.remove(id);
            val player = Bukkit.getPlayer(id);
            if (inventory != null && player != null) take(player, inventory);
        }
        for (val id : List.copyOf(commands.keySet())) {
            if (game.ending()) return;
            val key = commands.remove(id);
            if (key == null) continue;
            val player = Bukkit.getPlayer(id);
            if (game.eligible(player) && Challenges.allowed(player, "trigger")) game.fire(key, player);
        }
        for (val id : List.copyOf(drops.keySet())) {
            if (game.ending()) return;
            val drop = drops.get(id);
            if (drop == null) continue;
            if (!intact(drop) || now - drop.start > 40) drops.remove(id);
            else if (now > drop.start && drop.item.isOnGround()) land(drops.remove(id));
        }
    }

    public void release(@NonNull Player player) {
        val id = player.getUniqueId();
        clicks.remove(id);
        claims.remove(id);
        commands.remove(id);
        changes.values().removeIf(change -> change.actor.equals(id));
        for (val drop : List.copyOf(drops.values())) {
            if (!drop.actor.equals(id)) continue;
            drops.remove(drop.item.getUniqueId());
            if (!intact(drop)) continue;
            int slot = player.getInventory().firstEmpty();
            if (slot < 0) continue;
            drop.item.remove();
            player.getInventory().setItem(slot, drop.original);
        }
    }

    void stop() {
        for (val id : game.members) {
            val player = Bukkit.getPlayer(id);
            if (player != null) release(player);
        }
        changes.clear();
        claims.clear();
        commands.clear();
        clicks.clear();
        drops.clear();
    }
}
