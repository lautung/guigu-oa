<template>
  <nav class="app-rail" :aria-label="t('shell.modulesAria')">
    <router-link :to="PATHS.WORKBENCH" class="rail-brand" :title="t('shell.brand')">
      <brand-mark size="md" />
    </router-link>

    <div class="rail-modules">
      <button
        v-for="module in modules"
        :key="module.key"
        type="button"
        class="rail-nav-item"
        :class="{ active: module.key === activeModule, disabled: !module.firstPath }"
        :disabled="!module.firstPath"
        :aria-disabled="!module.firstPath"
        :title="module.title"
        @click="$emit('switch-module', module.key)"
      >
        <span class="rail-icon-wrap">
          <el-icon><component :is="shellIcon(module.icon)" /></el-icon>
        </span>
        <span class="rail-label">{{ module.title }}</span>
      </button>
    </div>

    <div class="rail-footer">
      <button
        type="button"
        class="rail-util-btn"
        :title="
          shell.theme === 'dark'
            ? t('shell.userMenu.themes.light')
            : t('shell.userMenu.themes.dark')
        "
        :aria-label="t('shell.userMenu.theme')"
        @click="shell.toggleTheme()"
      >
        <el-icon><component :is="shellIcon(shell.theme === 'dark' ? 'Sun' : 'Moon')" /></el-icon>
      </button>
      <button
        type="button"
        class="rail-util-btn"
        :title="t('shell.userMenu.lock')"
        :aria-label="t('shell.userMenu.lock')"
        @click="lockScreen.lock()"
      >
        <el-icon><component :is="shellIcon('Lock')" /></el-icon>
      </button>
    </div>
  </nav>
</template>

<script setup lang="ts">
import { translate as t } from '@/i18n'
import { PATHS } from '@/router/paths'
import BrandMark from './BrandMark.vue'
import { useLockScreenStore } from './lock-screen'
import { shellIcon } from './shell-icons'
import type { ShellModule, ShellModuleKey } from './shell-nav'
import { useShellStore } from './shell-state'

defineProps<{
  modules: ShellModule[]
  activeModule: ShellModuleKey | null
}>()

defineEmits<{
  (event: 'switch-module', key: ShellModuleKey): void
}>()

const shell = useShellStore()
const lockScreen = useLockScreenStore()
</script>

<style lang="scss" scoped>
.app-rail {
  width: var(--ls-rail-width, 68px);
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 12px 6px;
  background: var(--ls-rail-bg, #0f172a);
  border-right: 1px solid var(--ls-rail-border, rgba(255, 255, 255, 0.08));
  color: var(--ls-rail-text, #cbd5e1);
  z-index: 20;
  user-select: none;
}

.rail-brand {
  width: 44px;
  height: 44px;
  display: grid;
  place-items: center;
  border-radius: 10px;
  margin-bottom: 14px;
  text-decoration: none;
  transition: transform 0.14s ease;
}

.rail-brand:hover {
  transform: translateY(-1px);
}

.rail-modules {
  flex: 1;
  min-height: 0;
  width: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  overflow-y: auto;
  scrollbar-width: none;
}

.rail-modules::-webkit-scrollbar {
  display: none;
}

.rail-nav-item {
  width: 56px;
  padding: 7px 4px 6px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--ls-rail-text, #cbd5e1);
  cursor: pointer;
  transition:
    background-color 0.14s ease,
    color 0.14s ease;
}

.rail-nav-item:hover:not(.disabled) {
  background: var(--ls-rail-hover-bg, rgba(255, 255, 255, 0.08));
  color: #ffffff;
}

.rail-nav-item.active {
  background: var(--ls-rail-active-bg, #4f46e5);
  color: var(--ls-rail-active-text, #ffffff);
  box-shadow: 0 4px 12px rgba(79, 70, 229, 0.35);
}

.rail-nav-item.disabled {
  opacity: 0.36;
  cursor: default;
}

.rail-icon-wrap {
  display: grid;
  place-items: center;
  font-size: 18px;
  line-height: 1;
}

.rail-label {
  font-size: 11px;
  line-height: 1.15;
  font-weight: 500;
  max-width: 54px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.rail-footer {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding-top: 10px;
  border-top: 1px solid var(--ls-rail-border, rgba(255, 255, 255, 0.08));
}

.rail-util-btn {
  width: 36px;
  height: 36px;
  padding: 0;
  display: grid;
  place-items: center;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--ls-rail-muted, #94a3b8);
  font-size: 16px;
  cursor: pointer;
  transition:
    background-color 0.14s ease,
    color 0.14s ease;
}

.rail-util-btn:hover,
.rail-util-btn:focus-visible {
  background: var(--ls-rail-hover-bg, rgba(255, 255, 255, 0.08));
  color: #ffffff;
  outline: none;
}
</style>
