# 局内物品与玩家规则

[宝库关卡和策略](../examples/echo/encounters/vault.yml) · [门票](../examples/neigeitems/Items/echo-pass.yml) · [守卫](../examples/neigemobs/mobs/echo-guard.yml)

## 在回声石室体验宝库

使用 Paper 1.20.1 #117 或 26.3 #277 的对应构件。服务端需要 NeigeItems、开源 NeigeEngine 及其数据库前置。宝库还使用[开源 NeigeMobs](authoring.md#neigemobs-波次)。无需客户端 Mod。

1. 参考[配置实例](recipes.md)安装同版 `vault` 地形、`ruins.yml` 和 `vault.yml`，另放入上方的门票和守卫定义。普通版地形没有双箱，不能只复制关卡。
2. 确认 `echo-pass` 和 `dungeon:echo_guard` 已注册，再用 `/nd reload` 载入。给每人两张由 NeigeItems 生成的真票，放在普通储物格。单人或两人组队，由本人或队长执行 `/nd start vault`。
3. 打开出生点旁 (203, 66, 205) 与 (204, 66, 205) 组成的双箱。清空鼠标上的物品，左击任意非空箱格。整箱共三枚绿宝石、四片紫水晶。若领取者中途离本，未交付的局内物品会回收，箱子不会补货。请先交付再离开。
4. 把本局箱中的绿宝石一次投出至少两枚，落在 X 207 至 211、Y 66、Z 202 至 204 的祭坛区域内。系统扣两枚并激活检查点。剩余的一枚仍带标记。个人同名物品不计数。
5. 击败守卫。激活后可用 `/nd trigger field` 切换为优先原地复活。完成投递并击杀守卫后，幸存者可用一次 `/nd trigger rescue` 把策略改回检查点并救起倒下的队员。没有倒下者时也会用掉此次事件。
6. 有效成员全部回到 X 207 至 209、Y 66 至 68、Z 203 至 204 后执行 `/nd trigger finish`。每名仍在场的存活者得到 9 点经验。已退场者没有通关奖励。

## 物品匹配

`policy.ticket`、`policy.blocked-items`、`deliveries.<名称>` 和 `interactions.<名称>` 都使用下列写法。语法和物品视图由开源 NeigeEngine 提供，NeigeDungeon 独立管理命名条件。

门票、禁用物品和手持机关只计算本条规则。投递时一叠物品可能对应多个目标，每个玩法只为自己的投递条件建立批量索引。多个目标引用同一个命名条件时共用一份命中结果，各自的 `this` 独立计算。没有投递目标的玩法不建索引。

| 需求 | 写法 |
| --- | --- |
| 只在一个位置生效 | 只写 `item-condition`，填完整条件 |
| 多处共用 | 在 `plugins/NeigeDungeon/item-conditions/` 下定义条件，玩法里只写 `rule: echo-pass` |
| 同时检查共用和本地条件 | 写 `item-condition` 和 `rule: 'this && echo-pass'`。有表达式时，只有显式写入 `this` 才会检查本条内联条件 |

`rule` 支持 `!`、`&&`、`||` 和括号。`this` 是保留字。它只指当前门票、禁用条目、投递目标或机关自己的内联条件。仅限制材质时，同材质的改名物品也会通过。要排除改名物品，参考[回声石室](../examples/echo/encounters/echo.yml)对 `minecraft:custom_name` 的检查。

首次启用时，如果条件目录不存在，插件会安装[默认示例](../server-plugin/src/main/resources/item-conditions/example.yml)。可以分文件、分子目录放置定义，顶层条件名须在整个目录内唯一。例如，在 `plugins/NeigeDungeon/item-conditions/tickets.yml` 写入下列条件。

```yaml
# 匹配 NeigeItems 生成的指定票据。
echo-pass:
  # 使用引擎跨版本的自定义数据视图。
  nbt:
    # 反引号表示嵌套字段。
    'NeigeItems`id': 'equals: echo-pass'
```

然后在玩法里同时要求票据是纸。若不需要验证材质，直接在 `ticket` 里写 `rule: echo-pass` 并省略 `item-condition` 即可。[宝库示例](../examples/echo/encounters/vault.yml)把 NBT 条件直接写在玩法内，可单独使用。

```yaml
# 玩法运营策略。
policy:
  # 每人入场所需票据。
  ticket:
    # 仅在菜单和缺票提示中显示。
    name: 回声通行证
    # 全部匹配储物格合计扣两张。
    amount: 2
    # 逐叠检查材质。
    item-condition:
      # 要求材质为纸。
      material: PAPER
    # 同时验证本条材质和副本目录中的票据编号。
    rule: 'this && echo-pass'
  # 限制物品使用。
  blocked-items:
    # 一条条件可以覆盖多个材质。
    item-condition:
      # 检查 Bukkit 材质名。
      material:
        # 任一项命中即禁止。
        any: [ENDER_PEARL, CHORUS_FRUIT]
```

`item-condition.amount` 检查当前一叠的大小，外层 `amount` 指定任务数量。门票允许合计，手持交互和投递必须单叠足量。

### 重载物品规则

执行 `/nd reload` 即可。后台读取命名条件、编译玩法的物品规则并构建投递索引。主线程完成其余校验后统一发布。重名、非法字段、未知引用（包括取反）都会使本次重载失败，原有规则和队列保留。重载成功后，新局使用新规则，已开局的队伍继续按原规则游玩。

在游戏内修改物品规则或回滚玩法时，后台按上次成功加载的命名条件编译。等待 `/nd edit info` 恢复到 `EDITING` 再继续。无效规则不会覆盖草稿。检查、预览和发布沿用草稿已编译的规则，撤销时同时还原规则。玩法修订只包含玩法本身。若还改动了共用条件，需单独备份和还原 `item-conditions/`，并执行 `/nd reload`。

## 从箱子到消耗

|配置位置|行为|
|---|---|
|`interactions.<名称>.type: container`|使用模板存档中的箱子，`at` 为任一半的坐标，`material` 支持 `CHEST`、`TRAPPED_CHEST`、`BARREL`。入场前核对类型与重叠，两个半箱合为一个来源。|
|`interactions.<名称>.local`|原箱默认为 true，生成箱 `type: chest` 默认为 false。true 给每一叠写入插件的 `neigedungeon:source` 标记，其值为本局 UUID 加斜线及来源名。false 允许携出，重复开局会再次产出。|
|`deliveries.<名称>.source`|只收当前局指定箱子的掉落物。另核对投递者、落点、物品条件、数量和物品快照。满足后仅扣目标数量。|
|`interactions.<名称>.source`|左右键和放置按机关的物品条件匹配手持物品。来源必须指向本关的局内箱子。未指定来源的交互、投递和门票都拒绝有局内标记的物品。|

开场用 `nd-arm: relic` 开放原箱。只有有效成员可以在六格内打开。原版窗口保留查看和左击整箱领取，拦截普通移物、拖拽及漏斗转移。下一剧情刻复查身份、距离、窗口、条件、实际方块和双箱组合。关闭窗口会丢弃本次请求。先模拟背包合栈与空位分配，放不下就保留整箱。成功时只发一次，清空本局容器并关闭查看者窗口。每局使用独立的方块实体。以后再次武装也不会补发。

声明任一局内来源时，关卡必须指定 `policy.game-mode`。场内仅开放已登记的地图容器，局内物品可在个人格子间移动。NeigeEngine 队伍界面不占用物品栏。限制合成、收纳袋、转移、普通使用、消耗和随意丢弃。合法投递保留投递者归属。持有局内箭或烟花时限制弩的使用，避免把弹药藏进武器。离开、结算、过期返程与重启恢复按局号检查背包、装备、副手、光标和个人合成格。名称和 Lore 不参与核销。

这些限制适用于经本插件发放和管理的物品。第三方插件直接改背包、清除标记、复制物品或提供独立仓库时需由其自身配合。地图其他掉落、怪物额外奖励和任意外部发奖动作没有自动来源。不要把高价值物品放在未登记容器中。一次性任务若需要允许持有者提前退场，应在剧情中另设获取路径。

## 收费、名册与场内限制

以下字段放在 `encounters/<玩法名>.yml` 的 `policy` 节下。

|字段|默认与处理|
|---|---|
|`ticket`|`amount` 为 1 至 64。按[门票规则](#物品匹配)逐叠验证，合计普通储物格内各叠，忽略装备、副手和局内物品。|
|`continue-on-leave`|默认 false。true 允许运行中尚有队友时个人 `/nd leave` 或留位超时后移出，其他人继续。准备、排队、管理员中止和最后一人退出仍按原流程处理。|
|`game-mode`|默认保留原模式。可指定 `SURVIVAL` 或 `ADVENTURE`。进场和复活时确认，返程恢复原模式。启用强制模式或个人退场后，运行中限制直接跨世界传送。|
|`blocked-items`、`blocked-projectiles`|前者使用本玩法的物品规则拦截使用、对实体交互和食用，后者按 Bukkit 实体类型列表拦截玩家发射事件。|
|`blocked-commands`|默认空列表。只写小写命令根，不加斜线。匹配时忽略大小写、命名空间和参数，保留 `nd` 和 `neigedungeon`。需自行列出其他别名。|

申请、派发和交付时检查资格。整队入场前记录实际扣取的票叠，保留独立元数据。入场失败时逐人原样退还，满包只留下尚未放入的部分，腾出空间后用 `/nd recover`。正式开场后个人离开、团灭和重启都不返已消费的门票。详见[补偿边界](operations.md#扣票补偿与重启)。

个人退场先停止该成员操作。返程被取消会重试，确认返程或离线后同时更新挑战和队伍名册。队长离开时优先选名册中第一位未掉线且未退场的队友。所有人都在留位时按名册顺序处理。重算集结、人数阈值、团灭和结算资格。留位有效时先等重连，保留同一局的任务物品。过期玩家重登只处理返程，不转入同名新局。

## 检查点与复活

关卡顶层 `checkpoints` 每个名称对应三个整数组成的脚部方块坐标。策略 `revive-at` 默认为 `spawn`。已有的 `revives`、`wipe-seconds` 和 `revive-actions` 仍然生效。

|NeigeItems 关卡动作|结果|
|---|---|
|`nd-checkpoint: shrine`|校验并激活全队共享检查点。重连时优先返回有效检查点。|
|`nd-teleport: shrine`|将当前有效执行者传到指定点，可用 `target: all` 的动作组逐人传送。|
|`nd-revive-at: spawn`|后续复活回入口。|
|`nd-revive-at: checkpoint`|回当前检查点，未激活或不安全时回入口。|
|`nd-revive-at: death`|优先采用本局地图范围内、区块仍在加载且安全的死亡位置，否则依次尝试检查点和入口。|
|`nd-revive: all`、`nd-revive: self`|免个人次数救起符合条件的所有倒下成员，或只检查当前动作执行者。仍要求同局、在线、已重生且未过期。普通存活者调用 self 不产生效果。|

复活点要求脚、头可通过且无液体，脚下为实心支撑并排除岩浆块等常见危险。入口也不可用时拒绝自救。死亡后先进入旁观。只有传送和模式都确认才扣个人次数，被取消或重复请求不会多扣。全员倒下期间剧情暂停，仍可在抢救窗口内自救或由管理员救起。公开变量 `checkpoint` 和 `revive_at` 暴露当前策略，条件用 `memberCount` 读取当前名册人数，和 `areaCounts` 联用判断集合。
