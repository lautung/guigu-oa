<template>
  <el-config-provider :size="shell.density">
    <div
      class="app-shell"
      :class="{ 'is-narrow': narrow, 'is-single-page': hideSidebar }"
      :inert="lockScreen.locked ? 'true' : undefined"
    >
      <app-rail
        v-if="!narrow"
        class="shell-rail"
        :modules="navModules"
        :active-module="shell.activeModule"
        @switch-module="switchModule"
      />

      <div class="shell-frame">
        <app-top-bar
          :narrow="narrow"
          :desktop-hint="showDesktopHint"
          :current-title="currentTitle"
          @toggle-menu="shell.toggleDrawer"
        />

        <div class="shell-body">
          <div
            v-if="narrow && shell.drawerOpen"
            class="shell-backdrop"
            @click="shell.closeDrawer"
          />
          <app-sidebar
            v-if="!hideSidebar || (narrow && shell.drawerOpen)"
            :module="activeModuleView"
            :active-path="route.path"
            :collapsed="shell.collapsed && !narrow"
            :narrow="narrow"
            :drawer-open="shell.drawerOpen"
            :modules="navModules"
            :active-module="shell.activeModule"
            @toggle-collapse="shell.toggleCollapsed"
            @switch-module="switchModule"
            @navigate="shell.closeDrawer"
          />

          <div class="shell-main">
            <shell-breadcrumb :items="breadcrumb" />
            <main v-if="!lockScreen.locked" class="shell-content">
              <router-view />
            </main>
          </div>
        </div>
      </div>
    </div>
    <LockScreen v-if="lockScreen.locked" />
  </el-config-provider>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/store/modules/user'
import AppRail from './AppRail.vue'
import AppTopBar from './AppTopBar.vue'
import AppSidebar from './AppSidebar.vue'
import LockScreen from './LockScreen.vue'
import ShellBreadcrumb from './ShellBreadcrumb.vue'
import { buildBreadcrumb } from './breadcrumb'
import { useLockScreenStore } from './lock-screen'
import { lastViewForModule } from './recent-views'
import { activeModuleKey, buildShellNav, type ShellModuleKey } from './shell-nav'
import { useShellStore } from './shell-state'

const NARROW_BREAKPOINT = 900

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const shell = useShellStore()
const lockScreen = useLockScreenStore()

const viewportWidth = ref(typeof window === 'undefined' ? NARROW_BREAKPOINT : window.innerWidth)
const narrow = computed(() => viewportWidth.value < NARROW_BREAKPOINT)

const navModules = computed(() => buildShellNav(userStore.menus || []))
const activeModuleView = computed(
  () =>
    navModules.value.find((module) => module.key === shell.activeModule) ||
    navModules.value[0] ||
    null,
)
/**
 * 单页模块智能隐身（ADR 0078）：工作台只有一页，隐藏二级栏让 Bento 拿到最大画布。
 * 判定按「该模块没有分组且叶子不超过一项」，任一模块新增页面就自动恢复侧栏。
 */
const hideSidebar = computed(() => {
  const module = activeModuleView.value
  if (!module) return false
  return module.groups.length === 0 && module.items.length <= 1
})
const showDesktopHint = computed(() => narrow.value && shell.activeModule === 'system')
const currentTitle = computed(() =>
  typeof route.meta.title === 'string' ? route.meta.title : route.path,
)
const breadcrumb = computed(() =>
  buildBreadcrumb({
    path: route.path,
    title: typeof route.meta.title === 'string' ? route.meta.title : undefined,
    menus: userStore.menus || [],
  }),
)

function syncRoute(): void {
  shell.syncRoute({
    path: route.path,
    fullPath: route.fullPath,
    title: typeof route.meta.title === 'string' ? route.meta.title : route.path,
  })
}

function handleResize(): void {
  viewportWidth.value = window.innerWidth
}

function pushIfChanged(path: string): void {
  if (path !== route.fullPath) void router.push(path)
}

function switchModule(key: ShellModuleKey): void {
  const module = navModules.value.find((candidate) => candidate.key === key)
  if (!module || !module.firstPath) return
  shell.closeDrawer()
  if (shell.activeModule === key) return

  // 优先回到该模块最近一次访问的页面（ADR 0078 的最近访问栈）。
  pushIfChanged(lastViewForModule(shell.recentViews, key) || module.firstPath)
}

watch(
  () => route.fullPath,
  () => {
    syncRoute()
    if (narrow.value) shell.closeDrawer()
  },
  { immediate: true },
)

watch(narrow, (isNarrow) => {
  if (!isNarrow) shell.closeDrawer()
})

watch(
  navModules,
  (modules) => {
    if (shell.activeModule && !modules.some((module) => module.key === shell.activeModule)) {
      shell.setActiveModule(activeModuleKey(route.path))
    }
  },
  { deep: true },
)

shell.applyTheme()

onMounted(() => window.addEventListener('resize', handleResize))
onBeforeUnmount(() => window.removeEventListener('resize', handleResize))
</script>

<style lang="scss" scoped>
.app-shell {
  height: 100vh;
  height: 100dvh;
  display: flex;
  overflow: hidden;
  background: var(--ls-canvas);
  color: var(--ls-text-primary);
}

.shell-rail {
  height: 100%;
}

.shell-frame {
  flex: 1;
  min-width: 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.shell-body {
  flex: 1;
  min-height: 0;
  min-width: 0;
  display: flex;
}

.shell-main {
  flex: 1;
  min-width: 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.shell-content {
  flex: 1;
  min-height: 0;
  min-width: 0;
  overflow: auto;
  padding: 16px;
}

.shell-backdrop {
  position: fixed;
  inset: 52px 0 0;
  z-index: 110;
  background: var(--ls-backdrop);
}

@media (max-width: 899px) {
  .shell-content {
    padding: 12px;
  }
}
</style>
