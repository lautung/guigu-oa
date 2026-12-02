#!/usr/bin/env sh
set -eu

repo_root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)

# 安全扫描报告转义自测已并入 web 的 verify:static（check:security-report），
# 这里不再重复跑；本地与 CI 两条链因此共用同一步。
npm --prefix "$repo_root/web" run verify

(
  cd "$repo_root/server"
  mvn -pl lingshu-oa-server -am test
)
