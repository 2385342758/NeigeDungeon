# Configuration and messages

Paths below start in `plugins/NeigeDungeon/`. Back up the files you plan to edit. After changes, run `/nd reload` and check the result in the console.

| File | Purpose |
| --- | --- |
| [config.yml](../../../../../server-plugin/src/main/resources/config.yml) | Shared notices, labels and dispatch limits |
| [item-conditions/example.yml](../../../../../server-plugin/src/main/resources/item-conditions/example.yml) | Named rules for this plugin only. See [item matching](assets.md) |
| [dungeons/demo.yml](../../../../../server-plugin/src/main/resources/dungeons/demo.yml) | Map ID, source, bounds, spawn, ticking area and reserves |
| [encounters/demo.yml](../../../../../server-plugin/src/main/resources/encounters/demo.yml) | One challenge. `template: demo` refers to the map. `challenge` sets party size, time, exit and rewards |
| [encounters/zenith.yml](../../../../../server-plugin/src/main/resources/encounters/zenith.yml) | Another encounter on the same map, with its own `policy`, events, gate, checkpoint and hints |

Map and encounter IDs may coincide. Copy an encounter to `encounters/hard.yml` and keep its `template` to reuse the map. Change the challenge, ticket or waves. Put `entry-condition: "player.hasPermission('neigedungeon.hard')"` inside its `policy` to restrict this variant. Use `/nd start hard`. The admin command `/nd create demo` only claims a map.

## Messages

Merge fields under the existing keys. Keep one copy of each top-level key. The following example changes the queue notice and silences the preparation notice.

```yaml
# 全局前缀。
prefix: '&8[&bTrial&8] &r'
# 对每位接收者分别执行。
actions:
  # 当前队伍的排队位置。
  queue:
    - 'tell-or-print: <prefix>&f<template> &7Queue position &e<position>'
    - 'actionbar: &b/nd leave &7to cancel'
  # 不发送准备提示。
  preparing: []
# 菜单只使用文本。
menu:
  # 页码从 1 开始。
  menu-title: 'Parties · Page {0}'
  # 占位符为玩法名。
  play: '&bPlay {0}'
```

- Every notice gets a new NeigeItems action context. Use the names in the default file. `started` provides `<seconds>`, `<x>`, `<y>`, `<z>`. `missing-ticket` supplies `<name>`, `<amount>`, `<item>`. `chat` supplies `<name>` and `<message>`. Keep player text out of scripts and privileged commands. `tell-or-print-no-color` keeps color codes literal.
- `menu` is text only. See [party screens](operations.md) for the layout. Keep `nd-copy` in `actions.save-region` for clipboard export and `nd-controls` in `actions.edit-controls` for editor suggestions. Buttons are rechecked when used.
- A notice may run more than once. Keep rewards under `challenge.reward-actions` and instance actions such as `nd-wave` in encounter scripts. Removing a notice restores the default. An empty list is silent. Empty menu labels, unknown fields and invalid actions fail reload.
- `dispatch.batch-size` and `dispatch.interval-ticks` control [admissions](extensions.md). Set both to zero for no limit. `dispatch.reserve-chunk-limit` covers all [reserved worlds](scale.md), including neighbor chunks. Zero leaves the per-map limits in effect.
