# Commands and permissions

Use `/neigedungeon` or `/nd`. Run `/nd` for help filtered by permission. Parentheses in help indicate aliases and square brackets mark arguments. Omit the brackets when typing. Completion uses the same permission checks as execution.

## Player commands

`neigedungeon.use` and the individual permissions below default to enabled. The table omits the `neigedungeon.` prefix. Additional encounter conditions apply to every member.

| Command | Permission | Effect |
| --- | --- | --- |
| `/nd help` or `/nd h` | Basic help | Try `help team`, `edit`, `import`, `admin` or `debug` |
| `/nd status` or `/nd st` | `use` | Version and progress. Admins see maps and counts |
| `/nd menu` or `/nd m` | `menu` | [Party screen](operations.md) with NeigeEngine |
| `/nd team help` or `/nd t help` | `team` | Invites, applications, proposals and [recruiting](extensions.md) |
| `/nd chat <text>` or `/nd c <text>` | `chat` | Send a message to online members |
| `/nd start <encounter> [key=value ...]` or `/nd s` with arguments | `start` | Start solo, lead a run or send a proposal with [parameters](flow.md) |
| `/nd trigger <key>` | `trigger` | Submit an exact keyword defined in your encounter |
| `/nd revive` or `/nd rv` | `revive` | Spend a revive within the rescue window |
| `/nd leave` or `/nd l` | Self | Cancel the party queue, leave according to policy, or exit a manually claimed map |
| `/nd recover` | Self | Retry an outstanding return or refund after leaving |

Leaving and recovery remain available if an entry permission is revoked.

## Administration

`neigedungeon.admin` defaults to operators. Editing has [separate permissions](studio.md).

| Command | Effect |
| --- | --- |
| `/nd reload` or `/nd r` | Validate configuration and terrain before publishing |
| `/nd list` or `/nd ls` | View world states, reserves, request IDs and queue positions |
| `/nd abort <UUID>` | Cancel a queued request or end a preparing or running challenge |
| `/nd revive <player>` | Rescue an eligible player without charging them a revive |
| `/nd pool <map>` | Inspect ready and pending slots, budgets and delivery statistics |
| `/nd save-region` | Copy currently loaded in-bounds chunks from a claimed world |
| `/nd create <map>` | Claim an independent map and return its UUID |
| `/nd enter <UUID>` | Enter a manual instance, without joining someone else's challenge |
| `/nd destroy <UUID>` | Cancel creation or close an empty manual instance |
| `/nd debug help` | Inspect components, variables and group targets |

For map-only testing, use `create`, `enter`, `leave` and `destroy` in that order. Keep the returned UUID. These operations do not run encounters or rewards.
