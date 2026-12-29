#!/usr/bin/env bash
set -euo pipefail

tag=$VERSION
flags=()
if git show-ref --verify --quiet "refs/tags/$VERSION" && [[ "$(git rev-list -1 "refs/tags/$VERSION")" != "$GITHUB_SHA" ]]; then
  tag="$VERSION-build.${GITHUB_SHA:0:12}"
  flags+=(--prerelease --latest=false)
fi
if git show-ref --verify --quiet "refs/tags/$tag"; then
  [[ "$(git rev-list -1 "refs/tags/$tag")" == "$GITHUB_SHA" ]] || exit 1
  if gh release view "$tag" >/dev/null; then
    echo "NeigeDungeon $tag already published"
    exit 0
  fi
fi

files=()
for mc in 1.20.1 26.3; do
  files+=("build/release/NeigeDungeon-MC$mc-ServerPlugin-Paper-v$VERSION.jar"
          "build/release/NeigeDungeon-MC$mc-EchoChamber-v$VERSION.zip")
done
for file in "${files[@]}"; do unzip -tq "$file"; done

notes='请按版本选择一个服务端插件。需要 NeigeItems、NeigeEngine 和已配置数据库的 MySQLSaferModified。可选的回声石室示例请先解压，备份后合并到 plugins 目录。地形不可跨版本混用。

Install one matching server JAR with NeigeItems, NeigeEngine and a configured MySQLSaferModified database. Back up first, then merge the optional EchoChamber ZIP into plugins. Keep the two terrain versions separate.

- Paper 1.20.1 #117 · Java 17
- Paper 26.3 #277 · Java 25
- [中文手册](https://neige7.github.io/NeigeDungeon/) · [English manual](https://neige7.github.io/NeigeDungeon/en/)'

gh release create "$tag" "${files[@]}" --target "$GITHUB_SHA" --title "NeigeDungeon $tag" \
  --notes "$notes" --generate-notes "${flags[@]}"
