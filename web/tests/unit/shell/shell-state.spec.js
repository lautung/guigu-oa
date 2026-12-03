import { beforeEach, describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useShellStore } from '@/shell/shell-state'
import { SHELL_DENSITY_KEY, SHELL_THEME_KEY } from '@/shell/shell-preferences'

function freshStore() {
  setActivePinia(createPinia())
  return useShellStore()
}

describe('外壳状态', () => {
  beforeEach(() => {
    localStorage.clear()
    document.documentElement.classList.remove('dark')
  })

  it('defaults to light theme and small density', () => {
    const shell = freshStore()

    expect(shell.theme).toBe('light')
    expect(shell.density).toBe('small')
    // ADR 0078：最近访问栈取代固定多标签，初始只有工作台。
    expect(shell.recentViews).toEqual([{ path: '/workbench', title: '工作台' }])
    expect(shell.commandOpen).toBe(false)
    expect(shell.collapsed).toBe(false)
    expect(shell.drawerOpen).toBe(false)
  })

  it('persists theme and density, and applies html.dark', () => {
    const shell = freshStore()

    shell.setTheme('dark')
    shell.setDensity('large')

    expect(localStorage.getItem(SHELL_THEME_KEY)).toBe('dark')
    expect(localStorage.getItem(SHELL_DENSITY_KEY)).toBe('large')
    expect(document.documentElement.classList.contains('dark')).toBe(true)

    const reloaded = freshStore()
    expect(reloaded.theme).toBe('dark')
    expect(reloaded.density).toBe('large')

    reloaded.setTheme('light')
    expect(document.documentElement.classList.contains('dark')).toBe(false)
  })

  it('toggles the theme between light and dark', () => {
    const shell = freshStore()

    shell.toggleTheme()
    expect(shell.theme).toBe('dark')
    expect(document.documentElement.classList.contains('dark')).toBe(true)

    shell.toggleTheme()
    expect(shell.theme).toBe('light')
    expect(document.documentElement.classList.contains('dark')).toBe(false)
  })

  it('ignores malformed stored preferences', () => {
    localStorage.setItem(SHELL_THEME_KEY, 'neon')
    localStorage.setItem(SHELL_DENSITY_KEY, 'huge')

    const shell = freshStore()

    expect(shell.theme).toBe('light')
    expect(shell.density).toBe('small')
  })

  it('syncs the active module and records recent views', () => {
    const shell = freshStore()

    shell.syncRoute({ path: '/work/pending', fullPath: '/work/pending', title: '待处理' })
    expect(shell.activeModule).toBe('work')
    expect(shell.activePath).toBe('/work/pending')
    expect(shell.recentViews.map((view) => view.path)).toEqual(['/work/pending', '/workbench'])

    shell.syncRoute({
      path: '/system/sysUser',
      fullPath: '/system/sysUser?page=2',
      title: '用户管理',
    })
    expect(shell.activeModule).toBe('system')
    expect(shell.recentViews[0]).toEqual({ path: '/system/sysUser?page=2', title: '用户管理' })

    shell.syncRoute({ path: '/workbench', fullPath: '/workbench', title: '工作台' })
    // 工作台固定归并到第一条，不重复占位（ADR 0078）。
    expect(shell.recentViews.map((view) => view.path)).toEqual([
      '/workbench',
      '/system/sysUser?page=2',
      '/work/pending',
    ])
    expect(shell.activeModule).toBe('workbench')
  })

  it('does not persist recent views across a new store', () => {
    const shell = freshStore()
    shell.syncRoute({ path: '/work/pending', fullPath: '/work/pending', title: '待处理' })

    const reloaded = freshStore()

    expect(reloaded.recentViews).toEqual([{ path: '/workbench', title: '工作台' }])
    expect(localStorage.getItem('lingshu_oa_shell_tabs')).toBeNull()
  })

  it('opens and closes the command palette', () => {
    const shell = freshStore()

    shell.openCommand()
    expect(shell.commandOpen).toBe(true)

    shell.closeCommand()
    expect(shell.commandOpen).toBe(false)
  })

  it('toggles the sidebar and drawer', () => {
    const shell = freshStore()

    shell.toggleCollapsed()
    expect(shell.collapsed).toBe(true)
    shell.toggleCollapsed()
    expect(shell.collapsed).toBe(false)

    shell.toggleDrawer()
    expect(shell.drawerOpen).toBe(true)
    shell.closeDrawer()
    expect(shell.drawerOpen).toBe(false)
  })
})
