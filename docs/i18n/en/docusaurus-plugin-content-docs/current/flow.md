# Parameters, actions and timelines

## Hold the altar

Use the [watch encounter](../../../../../examples/echo/encounters/watch.yml) on the standard [Echo Chamber map](recipes.md).

| Command | Objective |
| --- | --- |
| `/nd start watch` | Clear the guards and hold three checks for six XP each |
| `/nd start watch difficulty=hard rounds=2` | Defeat guards and elites and hold two checks for 12 XP each |
| `/nd start watch rounds=1 practice=true` | Finish and return without a completion reward |

Every 100 story ticks the script samples both altars near spawn. One eligible person in either area suffices. Overlap counts once. An empty sample fails immediately. After enough checks, any remaining guards postpone success to the next check. The 120-second limit still applies.

## Launch parameters

Declare `parameters` in an encounter with `events`. Pass each declared key at most once as `key=value`. Missing keys require a `default`. The party screen's direct start uses defaults.

- `enum` requires unique ID-like `values` and a valid string default if supplied.
- `integer` requires inclusive `min` and `max` bounds and accepts decimal 32-bit integers.
- `boolean` accepts only `true` and `false`.
- Reserved `map` must be an enum of loaded maps with matching bounds, ticking coverage and ticket lists. Otherwise `template` determines the map. Verify safe space and every route on each option. The editor previews the base map.

Members can propose a run. Leaders use the exact `/nd team confirm watch@number` shown in chat. A new proposal, leader change, roster change, expiry or successful publication invalidates the old confirmation. The same immutable values pass through confirmation, queueing and dispatch. Limits, prices and cooldowns use the encounter ID.

To offer two layouts, install a second map as `dungeons/mirror.yml` with matching coverage. Set `parameters.map.values` to `[ruins, mirror]` in the watch encounter. Test `/nd start watch map=mirror` and visit the spawn, devices and exit on both maps.

Read `startParams.get('rounds')`, `mapId` and `templateId` in NeigeItems contexts. External readers can use `param_difficulty` or `%neigedungeon_param_difficulty%`. Never turn a parameter into executable source.

## Groups and targets

Define `groups.<id>` and call it with `nd-call: id`. Both branches compile on load. Forward references work. Missing groups, recursion and calls deeper than 16 levels are rejected. Use a side-effect-free `condition` with `actions` and optional `else-actions`.

For example, add `nd-call: explain` to the opening actions of the watch encounter. The following group checks each participant separately.

```yaml
# 在已有 groups 中合并同级条目。
groups:
  # 按本次开本参数提示奖励。
  explain:
    # 逐一选择在场且存活的成员。
    target: all
    # 按顺序检查两项条件。
    condition:
      - "player != null"
      - "startParams.get('practice') == true"
    # 演练模式的提示。
    actions: ["tell: Practice runs grant no completion XP."]
    # 正常模式的提示。
    else-actions: ["tell: This run counts for rewards."]
```

A condition accepts a single expression or a nonempty list. The first failed check stops the list. Expressions must return a boolean or NeigeItems action result. An exception ends the run as a content error. A one-shot event is consumed if either branch executes. A false condition without a failure branch leaves another chance. Block breaking and placement allow only a success branch.

| Target | Executor |
| --- | --- |
| `inherit` | Caller, possibly absent. Default |
| `instance` | Once with no player. Player-dependent external variables are empty |
| `self` | Current executor only if still present, living and eligible |
| `all` | Each eligible online member of this world in roster order |
| `region west,east` | Each eligible member with feet in either region, once even on overlap |

Use `/nd debug group <player> <group>` to preview candidates. Conditions read the current snapshot. `memberCount` changes after individual exits, so `areaCounts.get('altar') == memberCount` checks the whole current roster. Missing numbers read as null. `nd-add` starts an unset number at zero.

An `all` group that calls an `instance` group once per player runs that group twice for two players. Put shared counters in an outer `instance` group and call `all` from there for personal messages.

## Timelines and outcomes

`nd-timeline: defense` starts without resetting an existing timer. `nd-stop: defense` stops it and `nd-restart: defense` starts at zero with a new executor. Each task remembers the starting player's UUID. An absent, dead or spectator player yields no executor.

A one-shot timeline with keys 1, 2 and 4 runs on those ticks. With `cycle: true` each key is an independent interval. Tick 4 runs 1, 2 and 4 in order. New timers start no earlier than the next story tick. Replacing a task discards remaining old nodes. Reconnect waits, full-party knockdowns and deferred completion pause story time while the challenge clock continues. Nested and per-player actions count toward 4,096 actions per instance per tick. An overrun ends the run as a content error.

`nd-end: success` requests normal success. `nd-end: no-reward` skips XP and reward actions. `nd-end: failure` requests `FAILED`. The first outcome stops remaining actions and timers. These paths bypass the normal exit and wave check. Guard each outcome explicitly and retain exit coordinates. Use `finish-condition: "false"` for scripted-only success. Both successful outcomes pass a cancellable completion check. Cancellation produces `ABORTED`. Read `script_outcome` for intent and the `RESULT` event for the final decision. Chest grants and external effects are not reversed.
