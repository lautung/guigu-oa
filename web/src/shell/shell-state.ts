import { defineStore } from 'pinia'
import { PATHS } from '@/router/paths'
import { activeModuleKey, type ShellModuleKey } from './shell-nav'
import { initialRecentViews, recordRecentView, type RecentView } from './recent-views'
import {
  applyShellTheme,
  readShellPreferences,
  writeShellDensity,
  writeShellTheme,
  type ShellDensity,
  type ShellTheme,
} from './shell-preferences'

interface ShellRouteInput {
  path: string
  fullPath?: string
  title?: string
}

/**
 * 外壳状态（ADR 0078）：取消固定多标签条，改为「最近访问栈 + ⌘K 命令面板」。
 * 最近访问只留路径与标题在内存里，不持久化、不做 keep-alive；
 * 列表页切换仍按 ADR 0009/0018 重新加载。
 */
export const useShellStore = defineStore('shell', {
  state: () => {
    const preferences = readShellPreferences()
    return {
      recentViews: initialRecentViews() as RecentView[],
      activePath: PATHS.WORKBENCH as string,
      activeModule: null as ShellModuleKey | null,
      collapsed: false,
      drawerOpen: false,
      commandOpen: false,
      theme: preferences.theme as ShellTheme,
      density: preferences.density as ShellDensity,
    }
  },
  actions: {
    syncRoute({ path, fullPath, title }: ShellRouteInput): void {
      const viewPath = fullPath || path
      this.activePath = viewPath
      this.activeModule = activeModuleKey(path)
      this.recentViews = recordRecentView(this.recentViews, {
        path: viewPath,
        title: title || path,
      })
    },
    /** 切到某个一级模块时恢复该模块上次访问的路径；由 recent-views 决定，store 只暴露。 */
    setActivePath(path: string): void {
      this.activePath = path
    },
    setActiveModule(key: ShellModuleKey | null): void {
      this.activeModule = key
    },
    toggleCollapsed(): void {
      this.collapsed = !this.collapsed
    },
    toggleDrawer(): void {
      this.drawerOpen = !this.drawerOpen
    },
    closeDrawer(): void {
      this.drawerOpen = false
    },
    openCommand(): void {
      this.commandOpen = true
    },
    closeCommand(): void {
      this.commandOpen = false
    },
    setTheme(theme: ShellTheme): void {
      this.theme = theme
      writeShellTheme(theme)
      applyShellTheme(theme)
    },
    toggleTheme(): void {
      this.setTheme(this.theme === 'dark' ? 'light' : 'dark')
    },
    setDensity(density: ShellDensity): void {
      this.density = density
      writeShellDensity(density)
    },
    applyTheme(): void {
      applyShellTheme(this.theme)
    },
  },
})
