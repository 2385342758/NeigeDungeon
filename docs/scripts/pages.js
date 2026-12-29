const fs = require('node:fs');

// Pages 使用 404.html，语言菜单则访问各语言下的 /404/。
for (const site of ['build', 'build/en']) {
  if (!fs.existsSync(site + '/404.html')) continue;
  fs.mkdirSync(site + '/404', {recursive: true});
  fs.copyFileSync(site + '/404.html', site + '/404/index.html');
}
