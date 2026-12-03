import { translate as t } from '@/i18n'
import { PATHS } from '@/router/paths'
import { activeModuleKey, type ShellModuleKey } from './shell-nav'

/**
 * 最近访问历史（ADR 0078）：替代原固定多标签条，只保留路径与标题在内存态，
 * 不做 keep-alive、不持久化；列表页切换仍按 ADR 0009/0018 重新加载。
 */
export interface RecentView {
  path: string
  title: string
}

export const MAX_RECENT_VIEWS = 12

export function isWorkbenchView(path: string): boolean {
  return (path.split('?')[0].split('#')[0] || '') === PATHS.WORKBENCH
}

export function workbenchView(): RecentView {
  return { path: PATHS.WORKBENCH, title: t('shell.modules.workbench') }
}

export function initialRecentViews(): RecentView[] {
  return [workbenchView()]
}

/** 记录或置顶最近访问视图：工作台固定保留或归并，其余路径按最近访问排序并裁剪上限。 */
export function recordRecentView(
  views: readonly RecentView[],
  view: RecentView,
  limit = MAX_RECENT_VIEWS,
): RecentView[] {
  const path = isWorkbenchView(view.path) ? PATHS.WORKBENCH : view.path
  const entry: RecentView = { path, title: view.title }
  const deduped = views.filter((candidate) => candidate.path !== path)
  return [entry, ...deduped].slice(0, limit)
}

/** 切到某个一级模块时，优先回到该模块最近一次访问的路径。 */
export function lastViewForModule(
  views: readonly RecentView[],
  key: ShellModuleKey,
): string | null {
  for (const view of views) {
    if (activeModuleKey(view.path) === key) return view.path
  }
  return null
}
