# Server API

Compile against the matching Paper plugin with `compileOnly` and declare `depend: [NeigeDungeon]` in your plugin descriptor. Import `pers.neige.dungeon.NeigeDungeonPlugin` and `pers.neige.dungeon.Dungeon`. Read-only snapshots are under `api`, Bukkit events under `api.event` and the service and provider registry under `runtime`.

## Claim a manual world

Call on the Paper main thread after `templates()` contains the map ID. The following belongs inside a JavaPlugin method with a player argument.

```java
var api = JavaPlugin.getPlugin(NeigeDungeonPlugin.class).dungeons();
var playerId = player.getUniqueId();
api.create("demo").whenComplete((dungeon, error) -> {
    if (error != null) {
        getLogger().log(Level.WARNING, "Could not claim dungeon", error);
        return;
    }
    var online = Bukkit.getPlayer(playerId);
    if (online == null || !api.enter(online, dungeon.id())) {
        api.destroy(dungeon.id());
        return;
    }
    // Retain dungeon.id() for this party and release it after everyone leaves.
});
```

Creation, delivery, entry, exit and closure use the main thread for publication. Never block it on `get()` or `join()`. The caller of a manual claim owns member transport, gameplay and cleanup. Call `leave` for each participant before `destroy`. Handle failures and release world and entity references after closing. An occupied world cannot be destroyed.

## Observe managed runs

- `templates()` and `Dungeon.template()` identify maps. `challenge(playerId)` returns a snapshot or null. Its `template()` is the encounter ID. The queued request UUID changes to the instance UUID on dispatch.
- `active()` lists claimed, enterable instances. `states()` also includes preparation, cleanup and unclaimed reserves. Managed runs cannot be taken over through `enter` or `destroy`. `leave` observes the encounter's exit policy.
- `pool(mapId)` returns a `DungeonService.PoolStatus`. `loadedChunks(world)` lists loaded coordinates inside map bounds. See [pool counters](scale.md), [events and provider contracts](authoring.md).
- `edit(playerId)` reports the editor snapshot. `importReport(playerId)` exposes the most recent inventory or preview for that editor's connection.

## Lifecycle boundaries

A worker prepares a new directory and region files. The legacy build prepares the session lock and world ID. The modern build prepares dimension data. The main thread constructs and registers worlds and fires Paper events. Terrain state is isolated. Paper 1.20.1 copies in-memory NBT and recreates mutable palettes, storage, lighting and heightmaps. Paper 26.3 hands independent streams to Moonrise.

The entity-ticking area uses level-31 plugin tickets. Delivery verifies the target terrain, required ticking states and each ticket. Players still teleport synchronously, with cancellation and destination checks. Disabling saving does not keep chunks loaded.

Closure waits for background work and chunk queues. Paper's final barrier stays in place. Only temporary dimensions managed by the plugin are eligible for discarding saved data on 26.3 after unload approval. A cancelled unload or unresolved directory ownership needs inspection. Never delete active directories or use another world manager to reopen a temporary instance.
