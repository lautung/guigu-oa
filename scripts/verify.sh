#!/usr/bin/env sh
set -eu

repo_root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)

# 安全扫描报告转义的轻量自测：不连栈、不需要 --out。
node "$repo_root/scripts/security-scan.mjs" --self-test

npm --prefix "$repo_root/web" run verify

(
  cd "$repo_root/server"
  mvn -pl lingshu-oa-server -am test
)
