# CI/CD 并行容器化：PR 单次 Maven 生命周期、回归三 job 拆分与 Buildx 层缓存

#315。ADR 0030 定了「PR 轻量 / push main 跑栈回归 / 每周安全 / 性能留本地」的节奏，ADR 0070 把 PR 门禁收窄到 draft 态触发、镜像构建归主栈回归。两条 ADR 之后，拓扑没再动过，但等待时间一直在涨：push main 的 Regression 实测 **18m27s**（2026-12-02），其中 `npx playwright install --with-deps chromium webkit` 单步约 **8 分钟**；单 job 串行跑「清栈 → 重建 → 两轮接口 → 功能 → 兼容矩阵」，兼容矩阵跟后端/数据库拴在一起，前端镜像每轮被重建数次。PR 门禁 6m31s，后端 `mvn test` 之后又 `mvn -DskipTests package` 一次，两次各自解析与编译。

问题不在「跑了什么」，而在「怎么编排」：

- **重复构建**：`phase_ci_stack` 先 `up --build --wait`，`phase_api`/`phase_functional` 又各自 `refresh_stack`（再 `--build` 一次）——单轮至少三次镜像构建，每次都从源码重来。
- **串行耦合**：静态兼容矩阵只依赖已构建的前端产物，却被排在真栈后面，还要等 `require_stack_origin`。真栈与矩阵本可并行。
- **宿主装浏览器**：`--with-deps` 每次都 apt 装系统依赖 + 下载浏览器包，是墙钟最大的一块。
- **Maven 生命周期两遍**：`test` 一遍、`package` 一遍（`-DskipTests` 省掉测试但仍要编译与 repackage）。
- **安全轮无缓存**：镜像每次源码构建，浏览器每次下载，ZAP 2.17.0 归档每次重下。

本 ADR 演进 ADR 0030（节奏不变，改的是单次执行内的编排）与 ADR 0070（draft 门禁与镜像归属不变，改的是 PR 内部怎么跑、回归怎么拆）。

决定：

- **PR 后端合成单次 Maven 生命周期**（`ci.yml`）：`mvn -B -ntp -f server/pom.xml verify` 一次完成测试、JaCoCo 聚合覆盖率与 boot repackage 打包。coverage summary/upload/assert 三步保留，但只读这一轮的产物，不再触发第二次构建；新增 `Assert backend jar` 保证 `verify` 的打包阶段仍被门禁覆盖（`mvn test` 走不到 boot repackage）。
- **PR 前端跑在官方 Playwright 容器里**（`ci.yml`）：job 加 `container: mcr.microsoft.com/playwright:v1.64.0-noble` + `options: --user 1001`，删掉 `playwright install --with-deps chromium`，浏览器直接来自镜像的 `/ms-playwright`。`--user 1001` 与 hosted runner 的 runner 用户一致，让挂载进来的 `_work`/`_temp`/toolset 目录保持可写（这是 Playwright 官方 CI 文档给的写法）。保留 ADR 0070 的 draft 跳过。
- **主栈回归拆成三个并行 job**（`regression.yml`）：
  - `stack-e2e`：`docker/setup-buildx-action` + `docker/build-push-action` 各构建一次后端与前端镜像（`push: false, load: true`，`cache-from`/`cache-to` 用 `type=gha`、按 `scope=server`/`scope=web` 分开），然后 `SKIP_BUILD=1 API_ROUNDS=1 ./scripts/test-round.sh ci-stack`。compose 项目名固定为 `regression`，镜像 tag 就是 `regression-lingshu-oa-server` / `regression-client`，脚本内 `--no-build` 直接复用；浏览器仍装在这台宿主 runner 上（容器 job 没有 Docker），但加了按版本键的缓存。
    **与 spec「仅装 Chromium」的偏离（2026-12-03 复审补充）**：spec §4 写的是 `installs/caches only Chromium`，实现装的是 `chromium` + `webkit`。原因在 `web/tests/e2e-stack/playwright.config.ts` 有一个 `stack-webkit-mobile` project（跑 `p0-7-mobile-approval`，验证手机 WebKit 上的审批路径），只装 Chromium 会让它在启动浏览器时直接报错。取舍是保留该 project 并装双引擎，而不是删掉这条覆盖——真栈上的移动端 WebKit 行为无法由静态兼容矩阵替代（后者不连后端）。代价是本 job 多一次浏览器下载，已由版本键缓存摊薄。若将来要严格对齐 spec，正确做法是先把 `stack-webkit-mobile` 挪进 `compat-webkit`，而不是在这里少装一个引擎。
  - `compat-chromium`：官方 Playwright 容器内 `npm ci` → `./scripts/test-round.sh compat-static`（`build:prod` + `vite preview` + 兼容矩阵），跑 `desktop-chromium`、`mobile-chromium`、`desktop-1440-chromium`。
  - `compat-webkit`：同上，跑 `desktop-webkit`、`mobile-webkit`。两个 job 与 `stack-e2e` 并行，静态矩阵完全不依赖后端与数据库。
- **兼容矩阵从 `ci-stack` 摘出**：`phase_ci_stack` 不再调 `compat_matrix`，只跑基线、冒烟、单轮接口与功能。静态矩阵由 `compat-static` 子命令承载，入口 `COMPAT_STATIC_ORIGIN`（默认 `http://127.0.0.1:4173`）。
- **本地回归脚本提速**（`scripts/test-round.sh`）：`bring_up_stack` 统一判定构建策略，组合流程（`clean`/`ci-stack`/`all`/`fast`）用 `stack_built` 标记整轮只构建一次；新增 `SKIP_BUILD=1`（`up --no-build`，镜像缺失时直接报错而非悄悄回退成源码构建）、`API_ROUNDS`（默认 2，CI 用 1）、`fast` 子命令（起栈可复用 + 单轮接口 + 功能）与 `compat-static` 子命令。
- **周安全回归接三类缓存**（`security.yml`）：Buildx GHA 层缓存（与 regression 共用 `scope`，跨 workflow 复用层）、Playwright 浏览器缓存（键含版本）、ZAP Core 按 `ZAP_VERSION` 版本键缓存解压目录（命中时跳过下载与解压）。ZAP 版本只声明一次，缓存键/下载 URL/`ZAP_HOME` 都从它派生。
- **工具链门禁**（`web/scripts/check-test-tooling.mjs`）：`@playwright/test` 必须是精确版本（去掉 `^`），并遍历 `.github/workflows` 下**全部** `.yml`/`.yaml` 收集 `mcr.microsoft.com/playwright:v<X>-` 的 `<X>`，要求与依赖版本完全一致；零引用视为流水线漂移同样报错。硬编码文件名清单会让新增 workflow 天然绕过门禁，所以走 `readdirSync`。

## 考虑过的替代方案

- **只加 `cache: type=gha`、不拆 job**：层缓存能省构建时间，但串行结构不变，兼容矩阵仍排在真栈后面、仍要等栈起；墙钟由「最慢的串行段」决定，缓存省下的那几分钟顶不住兼容矩阵的整段执行。
- **保留单 job，用 matrix 拆浏览器**：GitHub 的 matrix 会给每个组合起独立 runner，等于把 `npm ci` 与 `build:prod` 各付两遍；显式两个 job 更省，且能分别控制 project 清单。
- **回归里也用 Playwright 容器跑真栈 E2E**：容器 job 里没有 Docker daemon，起不了 Compose 栈；把 docker socket 挂进容器等于给容器 root 等价权限，风险与收益不匹配。
- **用 `docker compose build` + 依赖 compose 自带缓存，不引 Buildx**：compose 的 build cache 只在同一 runner 的本地层缓存里有效，跨 run 不共享；Buildx + `type=gha` 才能跨 workflow、跨 run 复用层（release.yml 也复用同一 scope）。
- **PR 也用 Buildx 构建镜像**：ADR 0070 已定 PR 不构建镜像（镜像不是门禁内容）；本次只把「前端跑测试」搬进预装浏览器的容器，不引入 PR 镜像构建。
- **保留两轮接口**：第二轮的价值是抓「首轮写入的后置状态污染」，但这个信号由 `functional` 与每周安全轮覆盖；CI 上单轮已经把接口契约跑全，省下的时间直接减墙钟。
- **安全轮也拆 job 并行**：安全轮的套件共享同一套会话与数据态（恢复基线快照 → 定向扫描 → ZAP → 存储型 XSS 顺序耦合），拆开要各起一套栈，反而更慢。
- **ZAP 用 `zaproxy/zap-stable` 镜像**：镜像体积大（~1GB）且拉取时间不稳定；Core 归档约 100MB，按版本键缓存后命中成本接近 0，更适合周任务。
- **`compat-static` 复用 nginx 容器而不是 `vite preview`**：nginx 入口要走 Compose 栈，就又把矩阵绑回后端；`vite preview` 只服务 `dist`，进程随 job 结束回收，完全解耦。

## 后果

- 预计墙钟：旧 Regression 18m27s（单 job，含 8 分钟装浏览器 + 三次镜像构建 + 两轮接口 + 串行矩阵）。新拓扑三个 job 并行，墙钟由最慢的 `stack-e2e` 决定：
  - 构建：Buildx 命中 GHA 层缓存时，业务层只重编改动模块（几分钟级）；冷缓存等价于原来的全量构建。
  - 真栈：清栈 + 单轮接口 + 功能，不再有重复 `--build`；预计 5–7 分钟。
  - 兼容矩阵：容器内 `npm ci`（~40s）+ `build:prod`（~10s）+ 矩阵执行（Chromium 三档 / WebKit 两档各约 1–3 分钟），并行后各 2–4 分钟。
  - 目标 **4–5 分钟**要求构建与 `npm ci` 都命中缓存；冷缓存首次运行会更长（约 8–12 分钟），这是预期的冷启动成本，不是回归。实测需在合并后的 main run 上确认，本次实现只能给出分段估算与结构依据。
- PR 门禁：后端一次 `verify` 省掉一遍编译与 repackage（本地 `mvn verify` 实测 2m58s，含 587 个测试）；前端省掉浏览器安装，预计从 6m31s 降到 4 分钟量级。
- 安全轮：缓存命中时省掉镜像源码构建、浏览器下载与 ZAP 下载，预计比原来快数分钟；`ZAP_VERSION` 与 Playwright 版本成为需要跟依赖同步的单点，前者由安全 workflow 自己持有，后者由 workflow 运行时从 `web/package.json` 的 `devDependencies['@playwright/test']` 读出（不再有独立的 `PLAYWRIGHT_VERSION` 变量），`check:test-tooling` 负责拦住任何一处漏改。
- 兼容覆盖不缩水：desktop/mobile Chromium、1440 Chromium、desktop/mobile WebKit 五档全部保留，只是分两个 job 并行。
- `SKIP_BUILD=1` 用 `--no-build`：镜像缺失时 compose 直接报错，不会静默回退成源码构建——静默回退会让人误以为「缓存生效」，实际在偷偷花十分钟。
- `ci-stack` 不再跑兼容矩阵：本地想跑完整回归用 `all` 或 `compat`，`ci-stack` 与 CI 语义一致（真栈部分）。
- Release（#316）独立成 `release.yml`，按语义化标签触发、推 GHCR 并建 Release；它与本案共享 Buildx GHA scope，但不参与 push main 的日常回归。
- 依赖升级：`@playwright/test` 升级时必须同时改三个 workflow 的容器 tag，`check:test-tooling` 会拦住任何一处漏改；这是有意的摩擦（版本错配的症状比报错难查得多）。

Related: #315（本条）、#309（父规格）；ADR 0030（测试常态化节奏，本条只改单次执行内的编排）、ADR 0070（PR draft 门禁与镜像归属，本条只改 PR 内部执行方式与回归拆分）；`docs/agents/testing.md`（命令说明）、`scripts/test-round.sh`、`.github/workflows/{ci,regression,security}.yml`。
