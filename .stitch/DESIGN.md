# 灵枢办公 (Lingshu OA) Design System

> _依 [ADR 0078](../docs/adr/0078-双轨外壳命令面板与精密协同视觉体系.md) 修订 [ADR 0051](../docs/adr/0051-产品形态改为桌面优先泛OA后台且撤销统一客户端约束.md) §2（「顶部一级 + 左侧二级 + 多标签栏」），改用「左侧 App Rail（Stitch 设计系统 60px / ADR 0078 工程落地 68px）+ 216px 上下文二级栏 + 48px 极简指令顶栏 + `⌘K` 命令面板」。_

## Brand & Aesthetic
Crisp Slate & Indigo enterprise collaboration aesthetic: clean `#F8FAFC` canvas, crisp `1px solid #E2E8F0` hairline borders instead of heavy drop shadows, deep slate `#0F172A` 60px primary App Rail paired with a `#FFFFFF` 216px contextual submenu panel, and refined `#4F46E5` Cobalt-Indigo primary accent.

## Layout Architecture
- **App Rail (60px, `#0F172A`)**: Geometric Lingshu hub mark at top, 6 primary modules (工作台 / 办事 / 业务 / 系统管理 / 系统监控 / 系统工具), bottom pinned user avatar, theme toggle, and lock screen.
- **Contextual Sidebar (216px, `#FFFFFF`)**: Shown for multi-page modules; auto-hidden on single-page Workbench (`/workbench`) for full Bento breathing room. Collapsible.
- **Slim Command Header (48px, `#FFFFFF` / `rgba(255,255,255,0.88)` backdrop-blur)**: Left breadcrumb trail, centered `⌘K` Command Palette spotlight trigger, right notice bell with unread badge, locale switcher, fullscreen, and user menu.
- **No multi-tab bar**: Replaced by `⌘K` Command Palette (pages + global actions) and recent views.
- **Mobile (<900px)**: 52px mobile header + slide-over dual-pane navigation drawer.

## Color Tokens
- Light: Canvas `#F8FAFC`, Surface `#FFFFFF`, Subtle `#F1F5F9`, Border `#E2E8F0`, Text Primary `#0F172A`, Secondary `#475569`, Muted `#64748B`, Primary `#4F46E5`, Primary Hover `#4338CA`, Primary Tint `#EEF2FF`.
- Dark (`html.dark`): Canvas `#0B1120`, Surface `#111827`, Subtle `#1E293B`, Border `rgba(255,255,255,0.08)`, Text Primary `#F8FAFC`, Secondary `#94A3B8`, Primary `#6366F1`.
- Semantic: Success `#10B981`, Warning `#F59E0B`, Danger `#EF4444`, Info `#0EA5E9`.

## Typography & Density
- Sans: Inter / PingFang SC / Noto Sans SC, `tabular-nums` on KPIs, timestamps, and tables.
- Radius: 8px cards/modals, 6px inputs/buttons/nav items, 9999px status pills.
