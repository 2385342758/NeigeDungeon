# 配置实例与地图下载

## 从回声石室开始

[发行页](https://github.com/Neige7/NeigeDungeon/releases)的 `EchoChamber` ZIP 含标准地形、`ruins` 地图以及 `echo` 和 `watch` 两个玩法。先停服备份，在临时目录解压，把里面的 `NeigeDungeon/` 合并到后端 `plugins/`。逐个比对已有文件，保留自定义内容。启动后等待预热完成。

从源码安装时，选择下表同一行的一份地形。将 `r.0.0.mca` 放到 `plugins/NeigeDungeon/templates/ruins/region/`，把[地图定义](../examples/echo/dungeons/ruins.yml)放进 `dungeons/`，再从下表选择玩法放进 `encounters/`。插件已启用时执行 `/nd reload`。两个版本各有 8×8 个目标区块和两圈外围地形。

| Paper | 标准地形 | 带双箱的宝库地形 |
| --- | --- | --- |
| 1.20.1 #117 | [ruins](../examples/terrain/1.20.1/ruins/r.0.0.mca) | [vault](../examples/terrain/1.20.1/vault/r.0.0.mca) |
| 26.3 #277 | [ruins](../examples/terrain/26.3/ruins/r.0.0.mca) | [vault](../examples/terrain/26.3/vault/r.0.0.mca) |

## 选择玩法

| 玩法文件 | 体验方法 | 额外要求 |
| --- | --- | --- |
| [echo.yml](../examples/echo/encounters/echo.yml) | 每人带两张普通纸和至少 6 点饥饿值，`/nd s echo`，走[三间石室](encounters.md) | 无 |
| [watch.yml](../examples/echo/encounters/watch.yml) | `/nd s watch difficulty=hard rounds=2`，在[祭坛守点](flow.md) | 无 |
| [siege.yml](../examples/echo/encounters/siege.yml) | `/nd s siege`，按[封印石墙](combat.md)完成两轮战斗、机关和投递 | 守卫和队长 |
| [guide.yml](../examples/echo/encounters/guide.yml) | `/nd s guide`，找[引路人](extensions.md)接任务并交付 | 守卫，投影另装[布局](../examples/neigeengine/gui/dungeon-guide.yml) |
| [vault.yml](../examples/echo/encounters/vault.yml) | `/nd s vault`，从[双箱宝库](assets.md)领取局内物品 | 带双箱的地形、守卫和每人两张[门票](../examples/neigeitems/Items/echo-pass.yml) |
| [studio.yml](../examples/echo/encounters/studio.yml) | `/nd edit open studio`，练习[选点与发布](studio.md) | 守卫，制作权限 |
| [relay.yml](../examples/scale/encounters/relay.yml) | `/nd s relay`，检查[预备池和名单](scale.md) | 守卫，另用[走廊版地图](../examples/scale/dungeons/ruins.yml) |

将 [守卫](../examples/neigemobs/mobs/echo-guard.yml)和[队长](../examples/neigemobs/mobs/echo-captain.yml)按需放在 `plugins/NeigeMobs/mobs/`，门票放在 `plugins/NeigeItems/Items/`，投影布局放在 `plugins/NeigeEngine/gui/`。先让相关插件加载这些定义，再重载副本。不要整目录覆盖。

**宝库和走廊建议单独安装。** 示例都引用 `ruins`。要让宝库和普通版共存，请复制地图定义为 `dungeons/treasury.yml`，把带箱地形放在 `templates/treasury/region/`，并在宝库玩法中改成 `template: treasury`。走廊同理，保留 `reserve-for.relay`，避免其他玩法坐标越出七块名单。
