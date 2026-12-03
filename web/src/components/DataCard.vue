<template>
  <section class="ls-data-card">
    <header v-if="title || $slots.header || $slots['header-extra']" class="ls-data-card__head">
      <div class="ls-data-card__title-group">
        <slot name="header">
          <h3 v-if="title" class="ls-data-card__title" :class="{ 'has-accent': accent }">
            {{ title }}
          </h3>
          <span v-if="subtitle" class="ls-data-card__subtitle">{{ subtitle }}</span>
        </slot>
      </div>
      <div v-if="$slots['header-extra']" class="ls-data-card__extra">
        <slot name="header-extra" />
      </div>
    </header>
    <div class="ls-data-card__body" :class="{ 'is-flush': noPadding }">
      <slot />
    </div>
    <footer v-if="$slots.footer" class="ls-data-card__footer">
      <slot name="footer" />
    </footer>
  </section>
</template>

<script setup lang="ts">
withDefaults(
  defineProps<{
    title?: string
    subtitle?: string
    noPadding?: boolean
    accent?: boolean
  }>(),
  {
    title: '',
    subtitle: '',
    noPadding: false,
    accent: true,
  },
)
</script>

<style lang="scss" scoped>
.ls-data-card {
  min-width: 0;
  background: var(--ls-surface);
  border: 1px solid var(--ls-border);
  border-radius: var(--ls-radius-md);
  box-shadow: var(--ls-shadow-xs);
  overflow: hidden;
}

.ls-data-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px 12px;
  padding: 12px 16px;
  border-bottom: 1px solid var(--ls-border-subtle);
}

.ls-data-card__title-group {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  min-width: 0;
}

.ls-data-card__title {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--ls-text-primary);
}

.ls-data-card__title.has-accent::before {
  content: '';
  width: 3px;
  height: 14px;
  border-radius: var(--ls-radius-pill);
  background: var(--ls-primary);
  flex-shrink: 0;
}

.ls-data-card__subtitle {
  font-size: 12px;
  color: var(--ls-text-muted);
}

.ls-data-card__extra {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.ls-data-card__body {
  padding: 16px;
}

.ls-data-card__body.is-flush {
  padding: 0;
}

.ls-data-card__footer {
  padding: 12px 16px;
  border-top: 1px solid var(--ls-border-subtle);
  background: var(--ls-surface);
}

@media (max-width: 720px) {
  .ls-data-card__head {
    padding: 10px 14px;
  }

  .ls-data-card__body:not(.is-flush) {
    padding: 14px;
  }

  .ls-data-card__footer {
    padding: 10px 14px;
  }
}
</style>
