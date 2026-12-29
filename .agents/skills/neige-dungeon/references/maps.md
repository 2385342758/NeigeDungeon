# 安装和地图 / Maps

[安装与第一局](../../../../docs/getting-started.md) / [Installation](../../../../docs/i18n/en/docusaurus-plugin-content-docs/current/getting-started.md) · [版本和安装包](../../../../docs/compatibility-1201.md) / [Supported builds](../../../../docs/i18n/en/docusaurus-plugin-content-docs/current/compatibility-1201.md) · [配置实例与地图](../../../../docs/recipes.md) / [Maps and examples](../../../../docs/i18n/en/docusaurus-plugin-content-docs/current/recipes.md)

[地图模板](../../../../docs/maps.md) / [Terrain](../../../../docs/i18n/en/docusaurus-plugin-content-docs/current/maps.md) · [预备池和区块名单](../../../../docs/scale.md) / [Reserves and chunk lists](../../../../docs/i18n/en/docusaurus-plugin-content-docs/current/scale.md)

1. 先确认构建和地形版本。Check `server-1201:platform.WorldAccess#supported` and `server-plugin:platform.WorldAccess#supported` before selecting a JAR. Choose the matching [release files](../../../../.github/scripts/package.sh). For a no-save demonstration, use [the stone platform](../../../../server-plugin/src/main/resources/dungeons/demo.yml) with [demo](../../../../server-plugin/src/main/resources/encounters/demo.yml). Walk east eight blocks and confirm five XP and return.
2. 区块边界和脚部坐标不能混写。Use floor division for negative coordinates. Read `server-plugin:config.Template`, `common:common.Area` and `common:common.RegionReader#visit`. A [custom map](../../../../examples/vault.yml) needs its own offline same-version MCA. The [ruins map](../../../../examples/echo/dungeons/ruins.yml) spans 12–19 and normally needs 10–21 including two rings.
3. For [relay](../../../../examples/scale/encounters/relay.yml) use the [corridor map](../../../../examples/scale/dungeons/ruins.yml) under its own ID if another map uses ruins. Review `server-plugin:runtime.ChunkPlan` for neighbor overlap. Include full mob paths, region interiors and exits. A ticket list cannot be combined with a positive inset. 禁存不能防卸载。A ticket list is not a wall.
4. Before increasing reserves, compare `/nd pool` and `/nd list` at peak and idle. Count shared plus dedicated slots, including neighboring chunks in the global budget. Only fresh unclaimed worlds are eligible. Inspect `server-plugin:runtime.DungeonService#pool` for claim timing.

| Game | 标准 / Standard | 双箱 / Double chest |
| --- | --- | --- |
| 1.20.1 | [ruins](../../../../examples/terrain/1.20.1/ruins/r.0.0.mca) | [vault](../../../../examples/terrain/1.20.1/vault/r.0.0.mca) |
| 26.3 | [ruins](../../../../examples/terrain/26.3/ruins/r.0.0.mca) | [vault](../../../../examples/terrain/26.3/vault/r.0.0.mca) |
