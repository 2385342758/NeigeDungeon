const res = 'server-plugin/src/main/resources/';
const example = 'examples/echo/encounters/';

module.exports = {
  settings: ['全局配置', 'Global settings', 'config', res + 'config.yml', res + 'item-conditions/example.yml'],
  platform: ['石砖平台与点灯试炼', 'Stone platform and Beacon Trial', 'getting-started',
    res + 'dungeons/demo.yml', res + 'encounters/demo.yml', res + 'encounters/zenith.yml'],
  maps: ['区域地图与预备池', 'Region maps and reserves', 'maps',
    'examples/vault.yml', 'examples/echo/dungeons/ruins.yml', 'examples/scale/dungeons/ruins.yml', 'examples/scale/encounters/relay.yml'],
  echo: ['回声石室', 'Echo Chamber', 'encounters', example + 'echo.yml'],
  watch: ['守点试炼', 'Hold the altar', 'flow', example + 'watch.yml'],
  studio: ['编辑练习', 'Editing exercise', 'studio', example + 'studio.yml'],
  siege: ['封印石墙', 'Sealed wall', 'combat', example + 'siege.yml',
    'examples/neigemobs/mobs/echo-guard.yml', 'examples/neigemobs/mobs/echo-captain.yml'],
  vault: ['双箱宝库', 'Double chest vault', 'assets', example + 'vault.yml', 'examples/neigeitems/Items/echo-pass.yml'],
  guide: ['引导员与队伍界面', 'Guide and party screen', 'extensions', example + 'guide.yml',
    res + 'neigeengine/neigedungeon-party.yml', 'examples/neigeengine/gui/dungeon.yml', 'examples/neigeengine/gui/dungeon-guide.yml'],
};
