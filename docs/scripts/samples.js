const fs = require('node:fs');
const path = require('node:path');
const catalog = require('./catalog');
const docs = path.resolve(__dirname, '..');
const repository = 'https://github.com/Neige7/NeigeDungeon/blob/main/';
const links = new Map();

function generate() {
  for (const [id, [zh, en, guide, ...paths]] of Object.entries(catalog)) {
    const blocks = [];
    for (const file of paths) {
      const slug = file.replace(/\.yml$/, '').replaceAll('/', '-');
      links.set(file, './samples/' + id + '.md#' + slug);
      const yaml = fs.readFileSync(path.join(docs, '..', file), 'utf8').replaceAll('\r\n', '\n').trimEnd();
      blocks.push('## ' + path.basename(file) + ' {#' + slug + '}', '[`' + file + '`](' + repository + file + ')',
        '```yaml\n' + yaml + '\n```');
    }
    for (const english of [false, true]) {
      const dir = path.join(docs, english ? 'i18n/en/docusaurus-plugin-content-docs/current/samples' : 'samples');
      fs.mkdirSync(dir, {recursive: true});
      const content = ['# ' + (english ? en : zh),
        '[' + (english ? 'Usage' : '查看用法') + '](../' + guide + '.md)',
        english ? 'The YAML retains its original Chinese comments and messages. Check the destination and IDs before merging.'
          : '以下内容直接取自仓库。合并前请先核对文件位置、名称与定义 ID。',
        ...blocks].join('\n\n') + '\n';
      const output = path.join(dir, id + '.md');
      if (!fs.existsSync(output) || fs.readFileSync(output, 'utf8') !== content) fs.writeFileSync(output, content);
    }
  }
}

// 在仓库中直达原文件，在站点中保持读者当前语言。
function sampleLinks() {
  return function visit(node) {
    if (node.type === 'link' && node.url.startsWith('../')) {
      const file = node.url.replace(/^(?:\.\.\/)+/, '');
      if (links.has(file)) node.url = links.get(file);
      else if (file.startsWith('migrations/')) node.url = repository + 'docs/i18n/en/' + file;
      else if (/^(server-|examples\/|\.agents\/|\.github\/|gradle)/.test(file)) node.url = repository + file;
    }
    node.children?.forEach(visit);
  };
}

module.exports = {generate, sampleLinks};
