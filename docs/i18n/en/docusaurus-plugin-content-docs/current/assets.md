# Items, tickets and checkpoints

## Play the double chest vault

Use the [vault terrain, guard and ticket files](recipes.md). The standard ruins lack the original double chest. Each participant needs two genuine `echo-pass` items in storage. Start `/nd start vault` alone or in a pair.

1. Open either half at (203, 66, 205) or (204, 66, 205). With an empty cursor, left-click a nonempty slot. The shared claim contains three emeralds and four amethyst shards. It cannot be claimed again if the owner leaves.
2. Drop at least two of those emeralds in one stack inside X 207–211, Y 66, Z 202–204. Two are consumed and the checkpoint activates. The spare stays marked. Personal items cannot substitute.
3. Defeat the guard. `/nd trigger field` selects death-location revival. After delivery and the kill, `/nd trigger rescue` restores checkpoint mode and raises downed teammates once. It is spent even when nobody needs it.
4. Gather the active party at X 207–209, Y 66–68, Z 203–204 and use `/nd trigger finish`. Living members still present receive nine XP.

## Item matching

`policy.ticket`, `policy.blocked-items`, hand interactions and deliveries use NeigeEngine syntax. NeigeDungeon owns its registry under `plugins/NeigeDungeon/item-conditions/`. Top-level names must be unique across all files and subfolders. The engine's own registry is separate. Edit the [bundled example](../../../../../server-plugin/src/main/resources/item-conditions/example.yml) or create your own file and run `/nd reload`.

```yaml
# 放在 item-conditions/tickets.yml 中。
echo-pass:
  # 读取 NeigeItems 自定义数据。
  nbt:
    # 用反引号访问物品编号。
    'NeigeItems`id': 'equals: echo-pass'
```

In the encounter, require both this named rule and paper material.

```yaml
# 玩法策略。
policy:
  # 每人扣除的门票。
  ticket:
    # 展示名称。
    name: Echo pass
    # 允许多个储物格合计。
    amount: 2
    # 当前规则的物品条件。
    item-condition:
      # 要求纸张。
      material: PAPER
    # 同时要求已注册的门票编号。
    rule: 'this && echo-pass'
```

`rule` supports `!`, `&&`, `||` and parentheses. `this` refers only to this entry's inline condition. With only an inline clause, omit `rule`. With only a named rule, omit the inline clause. Material alone accepts renamed items. The [echo ticket](../../../../../examples/echo/encounters/echo.yml) checks that `minecraft:custom_name` is absent.

`item-condition.amount` checks an individual stack. Outer `amount` is the required quantity. Tickets can span stacks. Hand interactions and deliveries require one sufficient stack. Only delivery targets share a per-encounter matching index. Each ticket, blocklist or held-item check evaluates its own matcher.

## Sources and restrictions

- `type: container` binds an original `CHEST`, `TRAPPED_CHEST` or `BARREL`. Either half identifies the whole chest. Capacity and the claim are rechecked on click. `local` defaults to true for original containers and false for generated `chest` rewards.
- Local stacks carry `neigedungeon:source` with the instance UUID and source name. Require `source` in matching devices or deliveries. Without a source, tickets and objectives reject local stacks. Tracked items are removed on exit and recovery. Avoid third-party storage or item transformations that discard metadata.
- Local items require `policy.game-mode` set to `SURVIVAL` or `ADVENTURE`. Return restores the original mode. `blocked-items` restricts use, consumption and entity interaction. `blocked-projectiles` lists Bukkit entity types. `blocked-commands` uses lowercase roots without slashes. Include aliases. Dungeon exit commands remain available.
- With `continue-on-leave: true`, a departing leader can yield leadership to the next member. Leavers no longer count for occupancy or rewards. The last departure still ends the run.

## Checkpoints

Declare `checkpoints.shrine` as an absolute feet position. `nd-checkpoint: shrine` activates it for the party and rejoins. `nd-teleport: shrine` moves the executor. Use an `all` group to move eligible members.

`nd-revive-at: spawn`, `checkpoint` and `death` select future revival rules. An unsafe or unloaded death point falls back to the checkpoint, then spawn. `nd-revive: all` and `nd-revive: self` bypass the personal cost but still require a valid, online, respawned member within the rescue window. See [refunds and recovery](operations.md).
