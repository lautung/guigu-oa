<template>
  <header class="ls-page-header" :class="{ 'is-compact': compact }">
    <div class="ls-page-header__main">
      <div class="ls-page-header__title-row">
        <el-button v-if="showBack" class="ls-page-header__back" size="small" @click="$emit('back')">
          {{ backLabel }}
        </el-button>
        <component :is="headingLevel" class="page-title ls-page-header__title">
          {{ title }}
        </component>
        <slot name="badge" />
      </div>
      <p v-if="subtitle || $slots.subtitle" class="ls-page-header__subtitle">
        <slot name="subtitle">{{ subtitle }}</slot>
      </p>
    </div>
    <div v-if="$slots.actions" class="ls-page-header__actions">
      <slot name="actions" />
    </div>
  </header>
</template>

<script setup lang="ts">
withDefaults(
  defineProps<{
    title: string
    subtitle?: string
    headingLevel?: 'h1' | 'h2' | 'h3'
    showBack?: boolean
    backLabel?: string
    compact?: boolean
  }>(),
  {
    subtitle: '',
    headingLevel: 'h2',
    showBack: false,
    backLabel: '返回',
    compact: false,
  },
)

defineEmits<{
  back: []
}>()
</script>

<style lang="scss" scoped>
.ls-page-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px 16px;
  padding: 16px 20px;
  background: var(--ls-surface);
  border: 1px solid var(--ls-border);
  border-radius: var(--ls-radius-md);
  box-shadow: var(--ls-shadow-xs);
}

.ls-page-header.is-compact {
  padding: 12px 16px;
}

.ls-page-header__main {
  min-width: 0;
  flex: 1 1 260px;
}

.ls-page-header__title-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.ls-page-header__title {
  margin: 0;
  font-size: 18px;
  font-weight: 700;
  line-height: 1.3;
  letter-spacing: -0.01em;
  color: var(--ls-text-primary);
}

.ls-page-header__subtitle {
  margin: 6px 0 0;
  font-size: 13px;
  line-height: 1.5;
  color: var(--ls-text-secondary);
}

.ls-page-header__actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

@media (max-width: 720px) {
  .ls-page-header {
    align-items: flex-start;
    padding: 14px;
  }

  .ls-page-header__actions {
    width: 100%;
  }
}
</style>
