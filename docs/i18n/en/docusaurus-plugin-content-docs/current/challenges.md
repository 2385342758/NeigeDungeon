# Solo and party challenges

The minimum playable file contains `template` and `challenge`. A map by itself only supports manual claims. To try a second route on the [Echo Chamber map](recipes.md), save this as `encounters/sprint.yml` and run `/nd reload`.

```yaml
# 共用回声石室地图。
template: ruins
# 由入口向东走八格。
challenge:
  # 最少人数。
  min-players: 1
  # 最多人数。
  max-players: 4
  # 全员入场后的时限。
  timeout-seconds: 60
  # 终点脚部方块 X。
  finish-x: 212
  # 终点脚部方块 Y。
  finish-y: 66
  # 终点脚部方块 Z。
  finish-z: 204
  # 每名合格成员的经验点数。
  reward-experience: 3
  # 额外的 NeigeItems 奖励。
  reward-actions:
    - 'delay: 3'
    - 'give-exp: 7'
```

Use `/nd start sprint` alone or as leader. Steve can run `/nd team create`, `/nd team invite Alex` and wait for Alex to run `/nd team accept Steve`. Check `/nd team info`. Either living member can reach the exit. The exit must be inside the map and distinct from spawn. Verify a walkable path yourself.

## Run lifecycle

| Phase | What happens |
| --- | --- |
| `QUEUED` | Capacity is unavailable. The ID is a request ID. No map or charge yet |
| `PREPARING` | Membership is locked. The instance ID replaces the queue ID. Wait for safe delivery |
| `ENTERING` | Paper teleports members in order on the main thread. Cancellation, redirection or lost eligibility aborts group entry and returns members already inside |
| `RUNNING` | All players arrived. Every 20 server ticks count as one second. Timeout wins a tie with the exit |
| `SETTLING` | `COMPLETE` is fixed. Wait for rewards without blocking the main thread |
| `RETURNING` | Restore players and retry interrupted returns. Use the primary spawn if the origin is unavailable |
| `CLOSING` | Wait for unregistration, queue shutdown and directory cleanup. Retried unloads never repeat settlement |

An encounter with `events` also requires `finish-condition` and no unfinished registered waves for a normal exit. [Scripted endings](flow.md) can decide the outcome separately. Failures include `TIMEOUT`, `LEFT`, `DISCONNECTED`, `DEATH`, `ENTRY_FAILED`, `CONTENT_ERROR`, `ABORTED` and `FAILED`. See [refund and recovery rules](operations.md).

## Rewards

Only eligible living members receive rewards. Each gets vanilla XP first, then an independent NeigeItems action context with the player as caster, `dungeonId` as a UUID string, `templateId` as encounter ID and `mapId` as map ID. The example gives ten XP in total. Set `reward-actions: []` for vanilla XP only.

Actions run with their configured privileges. NeigeDungeon never grants temporary operator status. Keep untrusted input out of scripts. If a reward fails, stops or waits longer than 600 ticks, use the instance ID to audit partial effects. No automatic replay or cross-restart reward ledger is provided.
