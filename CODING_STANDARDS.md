# 代码审查标准（Coding Standards）

本文件面向代码审查阶段（`code-review`），聚焦静态门禁无法替代的**判断型约定**；语法格式、未定义 `--ls-*` 设计令牌、空组件块、`v-html` 单点边界、旧品牌词与合同一致性由 `./scripts/verify.sh` 自动守卫，不在本文重复。

详细地图请按需查阅：

- 前端模块与状态机边界：[客户端模块地图](docs/agents/client-modules.md)
- 服务端分层与安全过滤链：[服务端模块地图](docs/agents/server-modules.md)
- 视觉与双轨外壳约束：[ADR 0078](docs/adr/0078-双轨外壳命令面板与精密协同视觉体系.md)

## 前端（`web/`）

- **逻辑与视图分离**：领域投影、列表查询构造、展示文案（如列表页副标题/状态文案表）、提交恢复状态机与权限判定必须留在领域模块（`src/work/`、`src/config/`、`src/notice/`、`src/profile/`、`src/auth/`）中；`.vue` 页面只负责模板布局与局部交互绑定。
- **跨页样式与原语复用**：通用页面布局优先复用 [page-primitives.scss](web/src/styles/page-primitives.scss) 排版原语及 [PageHeader.vue](web/src/components/PageHeader.vue)、[DataCard.vue](web/src/components/DataCard.vue)；当 2 个以上页面出现相同结构块（如监控 KPI 行、筛选栏）时抽离到全局原语而非复制 scoped SCSS。
- **颜色与暗色模式兼容性**：业务视图与共享组件统一使用 [tokens.css](web/src/styles/tokens.css) 的 `var(--ls-*)` 与 `--el-*` 语义变量，确保 `html.dark` 切换后对比度完整；固定深色品牌面板（登录/注册左栏与锁屏聚焦遮罩）属于有意设计的暗色表面例外。
- **Vue 3.5+ 组合式约定**：新建共享组件优先使用 `<script setup lang="ts">` → `<template>` → `<style lang="scss" scoped>`，并使用响应式的 `defineProps` 解构默认值；纯标量高频更新状态使用 `shallowRef`；仅注册并保留实际被引用的内置图标（[shell-icons.ts](web/src/shell/shell-icons.ts)）。
- **测试定位与无障碍名称稳定**：重构页面模板时，确保按钮无障碍名称与严格模式文本定位不因装饰性首字母徽标、重复「返回」按钮或冗余同名摘要卡片而产生歧义（同一页头不叠加 `show-back` 与同名「返回」按钮）。

## 服务端（`server/`）

- 维持 15 个领域模块划分与 `ArchitectureTest` 分层约束：Controller 只做传输层适配与响应组装，业务规则与并发兜底（乐观锁、唯一约束冲突、权限失效清理）收拢在模块服务内部。
- 合同与回归语义以 [服务端模块地图](docs/agents/server-modules.md) 及相关 ADR 为准。
