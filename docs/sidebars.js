const catalog = require('./scripts/catalog');
const group = (label, items) => ({type: 'category', label, items});

module.exports = {
  manual: [
    group('开始使用', ['getting-started', 'compatibility-1201', 'recipes', 'config', 'commands']),
    group('地图与组队', ['maps', 'challenges', 'operations', 'scale']),
    group('编写关卡', ['encounters', 'flow', 'combat', 'assets', 'extensions']),
    group('编辑与接入', ['studio', 'authoring', 'server-api']),
    group('维护', ['upgrading', 'troubleshooting', 'source-guide']),
    group('示例原文', Object.keys(catalog).map(id => 'samples/' + id)),
  ],
};
