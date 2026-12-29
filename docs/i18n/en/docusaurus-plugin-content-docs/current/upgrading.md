# Installation, upgrades and rollback

See the [1.0.0 release note](../../migrations/1.0.0.md) and [version index](../../../../../server-plugin/src/main/resources/migrations/index.yml). The first public release requires no manual migration. Check the [supported build](compatibility-1201.md) and dependencies first.

## Encounter scripts in 1.0.1

[No manual migration is required](../../migrations/1.0.1.md). The full NeigeItems 1.22.3 plugin provides Nashorn 15.11.10. No separate installation is needed. After restarting, play an existing scripted encounter on a test server and check script effects, settlement and return.

## Replace a JAR

1. Pause new starts and let players finish or leave. Use `/nd list` to distinguish runs, queued requests and idle reserves. Finish returns and audit uncertain rewards by instance ID.
2. Stop Paper cleanly. Back up worlds, player data, `plugins/NeigeDungeon/`, related plugin configuration and databases. Retain original terrain, `revisions/` and matching JARs together.
3. Install one matching NeigeDungeon JAR. Extract examples separately and merge files deliberately. Check NeigeEngine's `gui/` directory independently if you customized layouts.
4. Restart and wait for templates. Check `/nd st`, `/nd pool <map>` and `/nd list`. Test entry, settlement, return, inventory and cleanup as a normal player. Check paid encounters before opening to everyone.

## Roll back

For a single encounter, load a historical draft in the [editor](studio.md), validate and publish again. For a plugin rollback or interrupted upgrade, stop the server and restore code, worlds, players, configuration and databases from the same backup. Never open terrain on another game version. Audit third-party rewards separately.

Use `/nd reload` for ordinary configuration changes. A failed reload keeps the current configuration. Successful reload preserves claimed runs and cancels queued requests. Avoid hot-unloading the plugin.
