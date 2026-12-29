# 全局配置和指令

在 `plugins/NeigeDungeon/` 下按用途选文件，修改后执行 `/nd reload`。当前只读取下列格式，不导入或改写其他版本的文件。副本的[物品条件](assets.md#物品匹配)和 NeigeEngine 分别重载，即使同名也互不影响。

|想修改的内容|文件|与其他配置的关系|
|---|---|---|
|全服提示、队伍菜单文字、调度和预算|[config.yml](../server-plugin/src/main/resources/config.yml)|所有玩法共用|
|多个玩法共用的物品条件|[item-conditions/example.yml](../server-plugin/src/main/resources/item-conditions/example.yml)|每个顶层键为一个条件名，由玩法内的 `rule` 引用。`this` 只指本条 `item-condition`|
|地形来源、区块边界、出生点、预备池和走刻范围|[dungeons/demo.yml](../server-plugin/src/main/resources/dungeons/demo.yml)|地图名为 `demo`。使用 `terrain: region` 时读取 `templates/demo/region/`|
|人数、时限、终点和奖励|[encounters/demo.yml](../server-plugin/src/main/resources/encounters/demo.yml) 的 `challenge`|用 `template: demo` 引用地图，执行 `/nd start demo`|
|门票、排队、复活、断线和关卡流程|[encounters/zenith.yml](../server-plugin/src/main/resources/encounters/zenith.yml) 的 `policy`、`events` 等|同样引用 `demo`，执行 `/nd start zenith`，可独立调整规则|

地图和玩法可同名。想增加困难版时，复制一份玩法为 `encounters/hard.yml`，保留 `template`，按需修改 `challenge`、`policy` 和波次。用 `/nd start hard` 进入。管理员的 `/nd create demo` 只创建地图。备份、编辑与发布时把玩法文件作为一个整体处理。

若只限制困难版，把 `entry-condition: "player.hasPermission('neigedungeon.hard')"` 写进它的 `policy`。玩法权限统一使用 [NeigeItems Condition](operations.md#策略按玩法隔离)。命令和编辑权限仍按 Bukkit 节点分配。

## 先玩一局

按[安装说明](getting-started.md)准备 NeigeItems、开源 NeigeEngine 及其数据库前置和 NeigeDungeon，等待模板预热完成。执行 `/nd s demo`，向东走八格，到 (8, 65, 0) 通关。石砖平台无需额外地形文件，默认每人获得 5 点经验。

新服首次启用时还会安装[点灯试炼](../server-plugin/src/main/resources/encounters/zenith.yml)。已有服可在确认没有同名玩法且 demo 仍为原版平台后把这一份文件放入 `encounters/`。示例不扣门票，允许一至四人参与。

1. 输入 `/nd s zenith`。队员可输入 `/nd trigger hint` 获取自己当前的目标。
2. 向东走两格，踏上 (2, 65, 0) 脚下的海晶灯。任一成员触发就会为全队开启铁门，复活检查点更新到 (4, 65, 0)。
3. 穿过门，踏上 (8, 65, 0) 脚下的金块。绕过门直接抵达终点时，`finish-condition` 会拦住结算。
4. 结束后回到原位置和模式。若要试用门票，先在 NeigeItems 创建纸质的 `zenith-pass`，确认 `item-conditions/example.yml` 中有对应条件，再启用示例的整段 `policy.ticket`。只想检测纸张材质时省略 `rule`，保留 `item-condition.material`。

## 命令帮助

直接输入 `/nd` 查看当前权限下的帮助。方括号标注参数，圆括号标注缩写，输入时都不需要括号。比如帮助里的 `/nd start(s) [玩法]` 可以写成 `/nd start demo` 或 `/nd s demo`。带空格的队伍聊天、开本参数和编辑动作保留各自的参数规则。

| 入口 | 可以查看或执行的内容 |
| --- | --- |
| `/nd help`、`/nd h` | 个人状态、组队、挑战和有权打开的分组 |
| `/nd st`、`/nd m` | 查看状态、打开菜单 |
| `/nd t help`、`/nd h team` | 邀请、申请、批准、移交、确认、公开招募和解散 |
| `/nd c 消息`、`/nd rv`、`/nd l` | 队聊、自助复活、离开或取消排队 |
| `/nd e help`、`/nd h edit` | 仅列出当前编辑者具有权限的查询、布局、脚本和发布操作 |
| `/nd import help` | 需要查看及地形权限，列出扫描、报告、预览和取消读取 |
| `/nd h admin` | 实例、预备池、名单、终止和重载。管理缩写含 `/nd ls` 与 `/nd r` |
| `/nd debug help` | 外部组件、变量和动作组预览 |

命令与 Tab 补全共用 Colonel 节点树，缩写沿用完整命令的权限。离开和补偿入口始终保留。管理员权限与编辑权限分开，详见[权限表](commands.md)和[制作角色](studio.md#权限)。

## 修改提示

`actions` 下每项都是独立的动作列表。示例只列改动字段，合并到已有配置时请替换同名项，避免重复写顶层键。

```yaml
# 全局前缀，动作中使用 <prefix> 引用。
prefix: '&8[&b试炼&8] &r'
# 提示按接收者分别执行，动作顺序从上至下。
actions:
  # 资格不符，name 是未满足条件的成员。
  ineligible:
    - 'tell-or-print: <prefix>&c<name> 暂时无法参加本次试炼。'
  # 排队反馈，position 是当前在同玩法中的名次。
  queue:
    - 'tell-or-print: <prefix>&f<template> &7排队第 &e<position> &7位。'
    - 'actionbar: &b/nd leave &7取消排队'
  # 胜利提示可写多行。
  complete:
    - 'tell-or-print: <prefix>&a试炼通过！'
    - 'actionbar: &e即将送你返回出发地'
  # 客户端无法显示引擎界面时提示可用的指令。
  menu-unavailable:
    - 'tell-or-print: <prefix>&7组队请用 &b/nd team help&7，开本请用 &b/nd start 玩法名&7。'
  # 隐藏准备提示，不影响开场提示。
  preparing: []
# 标题、按钮、状态栏和编辑标签只读取文本。
menu:
  # 页码从 1 开始。
  menu-title: '组队大厅 · 第 {0} 页'
  # {0} 是玩法名。
  play: '&b前往 {0}'
```

- 参考默认动作中写出的命名参数。比如 `started` 有 `<seconds>`、`<x>`、`<y>`、`<z>`，`missing-ticket` 有 `<name>`、`<amount>`、`<item>`，`chat` 有 `<name>`、`<message>`。这些值由本次动作上下文提供。不要将玩家输入放进有权限的命令、脚本或表达式。
- `tell-or-print` 支持颜色。队伍聊天默认使用 `tell-or-print-no-color`，避免把玩家输入的 & 代码当作颜色。
- `actions.save-region` 的 `nd-copy` 在消息上附带服务器计算的区块名单。保留 `actions.edit-controls` 中的 `nd-controls` 即可展示编辑按钮。点击只填入建议，真正修改时仍检查会话和权限。
- `menu` 控制页签、成员名册、按钮等文字。布局和固定动作见[组队界面](operations.md#组队界面)。不能显示界面时只执行 `actions.menu-unavailable`。
- `actions` 用于提示。同一条提示可能发给全队或因查询多次执行，奖励应留在 `challenge.reward-actions`。关卡内的 `nd-wave`、`nd-set` 等动作需要当前实例，不能用于全局通知。菜单渲染不会执行提示动作。
- 删除一项恢复内置默认值。写空列表可静默，空字符串不是有效菜单标签。配置结构、字段或顶层动作名校验失败时，执行 `/nd reload` 保留上一批可用设置。脚本运行结果和外部插件行为仍需在实际触发时核对。

## 全局调度

`dispatch.batch-size` 与 `dispatch.interval-ticks` 配对控制[批量开本](extensions.md)。二者都填 0 时不限额。`dispatch.reserve-chunk-limit` 限制[预备世界的预计加载区块总数](scale.md)，含邻区。默认 0 表示按各地图自己的预备数量运行。
