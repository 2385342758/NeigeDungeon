# Map templates and chunk loading

## Bring your own terrain

1. Generate and save a normal overworld on the exact target build. Shut it down and take a separate offline copy. Only import terrain you are authorized to use.
2. Place the required `r.<regionX>.<regionZ>.mca` files in `plugins/NeigeDungeon/templates/vault/region/`. Coordinates are absolute. Terrain is neither shifted nor scaled.
3. Save the [map example](../../../../../examples/vault.yml) as `dungeons/vault.yml`. Set chunk bounds and the spawn block. The file stem is the map ID. Use 1–48 lowercase letters, digits, underscores and hyphens, starting with a letter or digit.
4. Run `/nd reload` and wait for success. Try `/nd create vault`, `/nd enter <UUID>`, `/nd leave` and `/nd destroy <UUID>`. To let players start a game, add an [encounter](challenges.md) referencing `template: vault`.

Both ends of each range are inclusive. Floor block coordinates divided by 16 to get chunk coordinates. Block X = −1 belongs to chunk −1. Use the block at the player's feet for spawn. Provide solid ground below, clear feet and head space, and a safe boundary for combat and sight lines.

## Sources and limits

- `terrain: platform` creates stone bricks one block below spawn height across the rectangle. The [demo](../../../../../server-plugin/src/main/resources/dungeons/demo.yml) is 2×2 chunks.
- `terrain: region` imports FULL terrain and block entities. It omits standalone entities, POI, player data, world metadata and other dimensions. Spawn creatures and displays through encounter rules. Containers are instantiated separately for each world.
- Embedded gzip, zlib and uncompressed chunks are supported. External MCC, LZ4, missing chunks, mismatched positions and other data versions are rejected. The read footprint, including padding, must fit within 1,024 chunks, 8 MiB uncompressed per chunk and 256 MiB total. Object memory adds to those figures.

## Delivery and ticking

`immediate-delivery: true` checks readiness after publication, then again at tick end if needed. Later ticks still check pending worlds. Set it to `false` for periodic checks only. Every path verifies terrain and tickets.

`entity-ticking-inset` is 0, 1 or 2. Each dimension must exceed twice the inset. For an 8×8 rectangle from −4 to 3 on both axes, the guaranteed entity-ticking area changes as follows.

| Inset | Range | Entity-ticking chunks | Target terrain |
| --- | --- | ---: | ---: |
| 0 | −4 to 3 | 64 | 64 |
| 1 | −3 to 2 | 36 | 64 |
| 2 | −2 to 1 | 16 | 64 |

The first ring beyond the tickets guarantees block ticking and the next guarantees loading. At inset 2, 26.3 retains an extra lighting ring. Players and other plugins can expand these ranges. With no tickets and saving disabled, a chunk can unload and lose changes. Keep 0 for roaming mobs or remote devices. See [sparse tickets and reserves](scale.md) for narrow routes.

## Performance options

Three switches default to `true`. On a shared server, test the two experimental switches separately with other world managers before enabling them in production.

- `preload-border` reads two additional FULL rings from region files. An 8×8 map requires 12×12 chunks even when inset. Players can see and modify the border. Leave a buffer.
- `experimental-config-swap` prepares independent world settings and briefly swaps global configuration references during construction. Another thread may see the temporary references. Avoid concurrent server configuration reloads or plugins depending on reference identity. Restart after changing server defaults. If defaults cannot be verified, normal initialization is used.
- `experimental-main-queue` simplifies publication of eligible pure terrain in region instances. Complex chunks with block entities, scheduled ticks or POI retain Paper processing. Queue restoration errors are reported. Publication and entity registration stay on the main thread.

Changes apply to new claims after a successful reload. Existing instances retain their rules.
