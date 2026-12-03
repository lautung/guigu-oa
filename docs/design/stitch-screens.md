# 灵枢办公（Lingshu OA）Stitch 全站设计稿与路由映射清单

- **Stitch Project**: `5722090981358363579`（`灵枢办公 (Lingshu OA) UI Redesign`）
- **Design System Asset**: `assets/544435441712635413`（Crisp Slate & Indigo）
- **关联决策**: [ADR 0051](../adr/0051-产品形态改为桌面优先泛OA后台且撤销统一客户端约束.md)（本套设计以「60px App Rail + 216px 上下文二级栏 + 48px 极简指令顶栏 + `⌘K` 命令面板」取代其第 2 条的「顶部一级 + 左侧二级 + 多标签栏」外壳规范；对应修订草案待与外壳重构分支一并合入 `docs/adr/`）
- **元数据清单**: [metadata.json](../../.stitch/metadata.json)

> _Contradicts [ADR 0051](../adr/0051-产品形态改为桌面优先泛OA后台且撤销统一客户端约束.md) §2（外壳结构与多标签栏条款），原因：配合外壳与视觉重构去掉网页多标签栏并引入双轨侧栏 + `⌘K` 命令面板。_

> 本文档与 [metadata.json](../../.stitch/metadata.json) 一一对应，为 `#341`（全站前端模板级结构重写）提供路由到 Stitch Screen ID 的视觉基准；所有屏幕均绑定同一 Design System 资产，严格遵循双轨外壳（桌面 60px App Rail + 216px 上下文二级栏 + 48px 极简指令顶栏 + `⌘K` 命令面板，无多标签栏；`<900px` 切为 52px 移动顶栏 + 双栏联动抽屉）与 [GLOSSARY.md](../../GLOSSARY.md) 领域词汇。

## 1. 认证、锁屏与个人表面

| 路由 / 表面 | 端 / 模式 | Stitch Screen ID | 画面说明 |
|---|---|---|---|
| `/login` | DESKTOP / 亮色 | `6de4e142c6f844b4960696ddd1f18bf9` | 45/55 非对称分屏登录页 |
| `/register` | DESKTOP / 亮色 | `215d05d173f044e184a02c488e308864` | 45/55 非对称分屏注册表单态 |
| `/register` | DESKTOP / 亮色 | `239b3f7fc0894aa4b881f441de0ee19b` | 匿名注册关闭态（「注册未开放」） |
| 锁屏（`LockScreen` 表面） | DESKTOP / 暗色聚光 | `cb64e1975b754c7f8dc82a2bcfcbf80f` | 全屏不透明手动锁屏解锁遮罩（不改变用户状态或退出会话） |
| `/`、`/workbench` | DESKTOP / 亮色 | `5ae69e08b2e74f9188a8557842b58725` | Bento Grid 工作台（登录落点） |
| `/workbench` | DESKTOP / 暗色 | `2b5cb8d3e5be44e7977d79da3ee9e6b7` | 暗色模式工作台与 `⌘K` 命令面板 |
| `/profile` | DESKTOP / 亮色 | `e28833408609476486fde3829ab42003` | 个人中心（基础资料 + 头像上传与裁剪预览框 + 改密） |
| `/notice` | DESKTOP / 亮色 | `13ae8f1e444c4a1fa23a99c629095f72` | 全部公告（全部 / 未读筛选与分页） |
| `/notice/:id` | DESKTOP / 亮色 | `8dad09010dba449b930abbebd14b07c4` | 公告详情阅读页（含同源图文与已读回执） |

## 2. 办事模块（`/work/*`）

| 路由 / 表面 | 端 / 模式 | Stitch Screen ID | 画面说明 |
|---|---|---|---|
| `/work/start` | DESKTOP / 亮色 | `3a3eb63510ca48d6b046fd960c01c335` | 发起审批模板大厅（按审批类型分组） |
| `/work/start/:processTemplateId` | DESKTOP / 亮色 | `4f69e908c6f242c8af7d47be2c4dc976` | 发起审批表单、附件上传与发起结果待确认条 |
| `/work`、`/work/pending`、`/work/processed`、`/work/started`、`/work/copied` | DESKTOP / 亮色 | `dbcc02b11fc2493f9dc87a89e78de404` | 通用审批列表（无批量复选框、内联筛选与行内动作） |
| `/work/pending` | DESKTOP / 暗色 | `eec562b58da94898af46a473d7fcab69` | 暗色模式通用审批列表校验 |
| `/work/pending` | MOBILE `<900px` | `2b8526c137a44851ac272866897075a9` | 移动端审批卡片列表 |
| `/work/pending/:id/:taskId`、`/work/processed/:id`、`/work/started/:id`、`/work/copied/:id`、`/system/processMgr/process/:id` | DESKTOP / 亮色 | `9e2e988ae085437499aa8d62fcc5533d` | 62/38 双栏审批详情、附件与流转时间轴 |
| `/work/pending/:id/:taskId` | DESKTOP / 暗色 | `68c7507e8d2640cd9feb2dee83f7083a` | 暗色模式审批详情与处理校验 |
| `/work/pending/:id/:taskId` | MOBILE `<900px` | `0836c9afe6794553a7972177778445c1` | 移动端审批详情与吸底操作栏 |
| `/work/my-attendance` | DESKTOP / 亮色 | `7f1cf911c8d647cba6bed2ca7f912c4a` | 我的考勤打卡双卡实时时钟 |
| `/work/my-attendance` | MOBILE `<900px` | `6213ae37f95549bc9ae2b2f279793dc4` | 移动端打卡与滑出式双栏联动抽屉 |
| `/work/my-attendance-record` | DESKTOP / 亮色 | `ba1de5f8689c47289a01ba1d63951c9e` | 个人考勤月度逐日记录 |
| `/work/my-applications` | DESKTOP / 亮色 | `32686d240955458a8714876e91c73eed` | 我的请假/加班申请（含假期余额条与草稿/审批中/已通过/已拒绝重提/已撤回态） |

## 3. 业务模块 · 考勤管理（`/business/attendance/*`）

| 路由 / 表面 | 端 / 模式 | Stitch Screen ID | 画面说明 |
|---|---|---|---|
| `/business`、`/business/attendance`、`/business/attendance/group` | DESKTOP / 亮色 | `4f5d2307dae3497f9f1b2e5e24aab51a` | 考勤组、班次规则预览与节假日日历 |
| `/business/attendance/leave` | DESKTOP / 亮色 | `29fdd212e9fa4320a1ea6bf20e4f38b7` | 假期类型配置与批量发放假期余额弹窗（含负数冲抵） |
| `/business/attendance/record` | DESKTOP / 亮色 | `2bae63e010c744c5826c0dfb0aacf334` | 后台打卡记录流水查询 |
| `/business/attendance/repair` | DESKTOP / 亮色 | `e73137bf80074407bf46b31afd181ba0` | 后台补卡处理与流水核对 |
| `/business/attendance/stat` | DESKTOP / 亮色 | `37537fb26dcd4b629a6891694109d520` | 月度考勤统计与逐日明细抽屉 |

## 4. 系统管理（`/system/*`）

| 路由 / 表面 | 端 / 模式 | Stitch Screen ID | 画面说明 |
|---|---|---|---|
| `/system`、`/system/sysUser` | DESKTOP / 亮色 | `3827e34c6fd74e90aa7645a5ef8624dd` | 用户管理与左树独立卡片（含页头「导出」按钮直下 blob） |
| `/system/sysUser`（弹窗） | DESKTOP / 亮色 | `b79c4bca3bba4a3bb2a923dea6835e24` | 分配角色弹窗（含待确认条）与 Excel 批量导入弹窗 |
| `/system/sysRole` | DESKTOP / 亮色 | `0ed721423ecd4263a2da06ff79548226` | 角色管理与分配用户双列表穿梭抽屉 |
| `/system/assignAuth` | DESKTOP / 亮色 | `4e6d1ef87d3e420f98b798d70050aff1` | 角色菜单授权树（目录 / 页面 / 按钮点） |
| `/system/sysMenu` | DESKTOP / 亮色 | `0e547d2f940e450ea5ccca3e87edf3ee` | 菜单管理树形表格 |
| `/system/sysDept` | DESKTOP / 亮色 | `d90570419f144c7389f8a187941c4e82` | 部门管理树形表格 |
| `/system/sysPost` | DESKTOP / 亮色 | `323931fa825e435ab80f413dbec5d2e6` | 岗位管理表格 |
| `/system/config` | DESKTOP / 亮色 | `3b3028aa568b4329acc2a59ef87d068e` | 参数设置（系统内置保护标记与自定义项） |
| `/system/dict` | DESKTOP / 亮色 | `ea5762f5f1bc4147914067120aee43b7` | 字典管理左右双栏 |
| `/system/notice` | DESKTOP / 亮色 | `479d565c573f462fbd45466624997bfe` | 通知公告管理列表 |
| `/system/notice/edit/:id?` | DESKTOP / 亮色 | `f0b637e1071d480789dcdcbc63733fa2` / `5c8da9d40a734444893aa9f8f4f2ec9f` | 通知公告富文本编辑器（Quill 2） |
| `/system/log/operLog` | DESKTOP / 亮色 | `61b96a2c71bd4f45a813eb0d30a610fc` | 操作日志与 JSON 参数详情弹窗 |
| `/system/log/loginLog` | DESKTOP / 亮色 | `2fe57ae4bba94f42b7a7461e43b1661f` | 登录与账号锁定/解锁审计日志 |
| `/system/processSet`、`/system/processSet/processType` | DESKTOP / 亮色 | `341a5d27ad234c618f0bc77d9b18e437` | 审批类型管理 |
| `/system/processSet/processTemplate` | DESKTOP / 亮色 | `06dd5232083d4a00988bd726d7f71740` | 审批模板列表（未发布 / 已发布 / 发布证据） |
| `/system/processSet/templateSet` | DESKTOP / 亮色 | `1f3be5ffee9346a1a9ec32081684afd9` | 审批模板设置三步向导（表单 / 流程 zip / 节点规则） |
| `/system/processSet/templateSet` | MOBILE `<900px` | `bdbd3ddb601e426fa9c66706dda13446` | 移动端重交互后台页（「建议桌面」横幅 + 可编辑表单） |
| `/system/processMgr`、`/system/processMgr/process` | DESKTOP / 亮色 | `e299e9c9615a4ab28e7dcf83958dedae` | 审批实例查询台账 |
| `/system/processMgr/process/:id` | DESKTOP / 亮色 | `9e2e988ae085437499aa8d62fcc5533d` | 后台审批实例详情（复用审批详情双栏视图） |

## 5. 系统监控与工具（`/monitor/*`、`/tool/*`）

| 路由 / 表面 | 端 / 模式 | Stitch Screen ID | 画面说明 |
|---|---|---|---|
| `/monitor` | DESKTOP / 亮色 | `61adda6418bc4a8194de4a31ad4a4fc5` | 无可访问监控页面时的模块空态占位兜底 |
| `/monitor/online` | DESKTOP / 亮色 | `6fc2397f80be43c9acbd5c51fe27268d` | 在线用户会话监控与强退控制 |
| `/monitor/server` | DESKTOP / 亮色 | `c9a9d5cf455c48e2b510c06d33bcbdda` | 服务监控快照面板（独立降级） |
| `/monitor/data` | DESKTOP / 亮色 | `695b7240543f4ef3be690d04d69a638b` | 数据监控与连接池折线看板 |
| `/monitor/cache` | DESKTOP / 亮色 | `bbfb73159ce145458ee24417dc9b30be` | Redis 缓存监控快照 |
| `/monitor/cacheList` | DESKTOP / 亮色 | `2499a3046f4f41af961d59805503f899` | Redis SCAN 键浏览器与 `perm:` 受限清理 |
| `/monitor/job` | DESKTOP / 亮色 | `6c5d148e102b4679bbcd217778eedf45` | 定时任务管理与最近 20 条执行记录抽屉 |
| `/tool`、`/tool/api-doc` | DESKTOP / 亮色 | `56d954f0499e433683b60d00fa91bbf1` | 接口文档探测页（含可用态与非开发环境空态对照） |
