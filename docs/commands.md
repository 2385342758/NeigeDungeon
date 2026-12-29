# 命令与权限

主命令 `/neigedungeon`，别名 `/nd`。基础权限 `neigedungeon.use` 默认开放，管理权限 `neigedungeon.admin` 默认仅 OP。菜单、组队、队聊、开本、口令和复活可分别授予[玩家权限](operations.md#组队和权限)。

| 命令 | 权限 | 效果 |
| --- | --- | --- |
| `/nd`、`/nd help`、`/nd h` | 所有人 | 列出可用命令和缩写。用 `/nd help team`、`edit`、`import`、`admin`、`debug` 展开有权限的分组 |
| `/nd status` | 玩家 | 版本与当前进度。管理员另见地图和实例数 |
| `/nd menu`、`/nd team menu` | 玩家 | 打开 [NeigeEngine 队伍界面](operations.md#组队界面)，查看门票和队伍，选择玩法或取消排队 |
| `/nd edit open <关卡>` | neigedungeon.edit.view | 进入独立编辑世界，修改和发布另按[角色](studio.md#权限)授予 |
| `/nd import scan <来源>`、`/nd import preview …` | neigedungeon.edit.view 与 neigedungeon.edit.terrain | [旧玩法盘点与导入预览](studio.md)，发布前不会创建正式模板 |
| `/nd team [操作]` | 玩家 | 创建、邀请、申请、接受、批准、转让、确认、退出或解散队伍 |
| `/nd chat <文字>` | 玩家 | 发送队伍消息 |
| `/nd start <玩法> [参数名=值 ...]` | 玩家 | 单人或队长发起挑战，队员提交带参数的提议。见[开本参数](flow.md) |
| `/nd trigger <口令>` | 玩家 | 只触发本局配置的精确口令，需 neigedungeon.trigger 权限 |
| `/nd revive [玩家]` | 玩家 | 主动复活。指定玩家强制复活需要管理权限 |
| `/nd recover` | 本人 | 重试上次未确认的返程或补偿 |
| `/nd leave` | 本人 | 取消队伍排队，运行时按退出策略处理。手动地图只撤离本人 |
| `/nd abort <UUID>` | 管理 | 取消排队，或终止准备中或运行中的挑战 |
| `/nd reload` | 管理 | 在后台完整读取配置和地形，成功后一起发布 |
| `/nd list` | 管理 | 查看实例 UUID、模板、状态及是否为预备实例，列出排队请求和名次 |
| `/nd pool <地图>` | 管理 | 查看目标、就绪、在建、预计区块数和本次重载后的领取统计 |
| `/nd save-region` | 管理玩家 | 点击复制已领取世界中原图边界内的已加载区块，人工审阅后写入模板 |
| `/nd create <模板>` | 管理 | 领取一个已就绪实例或等待新实例，返回独立 UUID |
| `/nd enter <UUID>` | 管理 | 进入手动领取的实例，不能插入他人挑战 |
| `/nd destroy <UUID>` | 管理 | 取消未就绪请求或销毁实例，拒绝卸载有人的副本 |
