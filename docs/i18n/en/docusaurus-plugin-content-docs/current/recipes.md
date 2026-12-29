# Examples and terrain downloads

## Install Echo Chamber

The `EchoChamber` ZIP under [Releases](https://github.com/Neige7/NeigeDungeon/releases) includes the standard terrain, the `ruins` map and two encounters, `echo` and `watch`. Stop Paper, back up, extract into a temporary folder and merge its `NeigeDungeon/` directory into the backend's `plugins/`. Compare files before replacing custom content. Start Paper and wait for the templates to load.

For a source install, download one terrain file from the matching row. Put `r.0.0.mca` in `plugins/NeigeDungeon/templates/ruins/region/` and the [map definition](../../../../../examples/echo/dungeons/ruins.yml) in `dungeons/`. Put the chosen files below in `encounters/` and run `/nd reload`. Each map has 8×8 playable chunks and two outer rings.

| Paper | Standard terrain | Vault with a double chest |
| --- | --- | --- |
| 1.20.1 #117 | [ruins](../../../../../examples/terrain/1.20.1/ruins/r.0.0.mca) | [vault](../../../../../examples/terrain/1.20.1/vault/r.0.0.mca) |
| 26.3 #277 | [ruins](../../../../../examples/terrain/26.3/ruins/r.0.0.mca) | [vault](../../../../../examples/terrain/26.3/vault/r.0.0.mca) |

## Choose an encounter

| File | Try it | Additional requirements |
| --- | --- | --- |
| [echo.yml](../../../../../examples/echo/encounters/echo.yml) | Bring two plain paper and at least six food points per player. Run `/nd s echo` for the [three chambers](encounters.md) | None |
| [watch.yml](../../../../../examples/echo/encounters/watch.yml) | `/nd s watch difficulty=hard rounds=2` to [hold the altar](flow.md) | None |
| [siege.yml](../../../../../examples/echo/encounters/siege.yml) | `/nd s siege` for [waves, devices and deliveries](combat.md) | Guard and captain |
| [guide.yml](../../../../../examples/echo/encounters/guide.yml) | `/nd s guide` to [meet the guide](extensions.md) | Guard, optional [projection layout](../../../../../examples/neigeengine/gui/dungeon-guide.yml) |
| [vault.yml](../../../../../examples/echo/encounters/vault.yml) | `/nd s vault` to [loot a shared chest](assets.md) | Vault terrain, guard and two [tickets](../../../../../examples/neigeitems/Items/echo-pass.yml) per player |
| [studio.yml](../../../../../examples/echo/encounters/studio.yml) | `/nd edit open studio` to [edit a draft](studio.md) | Guard and editor permissions |
| [relay.yml](../../../../../examples/scale/encounters/relay.yml) | `/nd s relay` to [inspect reserves](scale.md) | Guard and [corridor map definition](../../../../../examples/scale/dungeons/ruins.yml) |

Install the [guard](../../../../../examples/neigemobs/mobs/echo-guard.yml) and [captain](../../../../../examples/neigemobs/mobs/echo-captain.yml) under `plugins/NeigeMobs/mobs/`, tickets under `plugins/NeigeItems/Items/` and the projection under `plugins/NeigeEngine/gui/`. Load definitions in those plugins first, then reload NeigeDungeon.

**Separate the vault and corridor maps.** All examples refer to `ruins`. To run the vault alongside the standard version, copy the map definition to `dungeons/treasury.yml`, put the vault terrain in `templates/treasury/region/` and change the vault encounter to `template: treasury`. Do the same for the corridor, preserving `reserve-for.relay`. Other encounters may extend beyond its seven chunks.
