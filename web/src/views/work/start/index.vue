<template>
  <div class="ls-page start-page">
    <PageHeader title="发起审批" subtitle="选择已发布的审批模板发起新的办公请求" />

    <div v-loading="loading" class="start-groups">
      <DataCard v-if="!loading && groups.length === 0">
        <el-empty description="暂无可发起的审批模板" />
      </DataCard>

      <DataCard v-for="group in groups" :key="group.id" :title="group.name" class="type-group">
        <template #header-extra>
          <span class="group-count ls-tnum">{{ group.templates.length }} 个模板</span>
        </template>

        <div class="template-grid">
          <button
            v-for="template in group.templates"
            :key="template.id"
            type="button"
            class="template-card"
            @click="openApply(template.id)"
          >
            <span class="template-icon-wrap" aria-hidden="true">
              <img v-if="template.iconUrl" :src="template.iconUrl" alt="" />
              <span v-else class="template-fallback">{{
                (template.name || '审').slice(0, 1)
              }}</span>
            </span>
            <span class="template-name">{{ template.name }}</span>
          </button>
        </div>
      </DataCard>
    </div>
  </div>
</template>

<script lang="ts">
import { defineComponent } from 'vue'

import DataCard from '@/components/DataCard.vue'
import PageHeader from '@/components/PageHeader.vue'
import { findStartable } from '@/config/process-template'
import request from '@/request/request'
import { startApplyPath } from '@/router/paths'
import type { EntityId, ProcessTemplateStartGroup } from '@/types/domain'

export default defineComponent({
  name: 'WorkStart',
  components: { DataCard, PageHeader },
  data() {
    return {
      loading: false,
      groups: [] as ProcessTemplateStartGroup[],
    }
  },
  created() {
    this.fetchGroups()
  },
  methods: {
    fetchGroups() {
      this.loading = true
      findStartable(request)
        .then((groups) => {
          this.groups = groups
        })
        .finally(() => {
          this.loading = false
        })
    },
    openApply(templateId: EntityId | undefined) {
      if (templateId != null) this.$router.push(startApplyPath(templateId))
    },
  },
})
</script>

<style lang="scss" scoped>
.start-groups {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.group-count {
  font-size: 12px;
  color: var(--ls-text-muted);
}

.template-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(156px, 1fr));
  gap: 12px;
}

.template-card {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  padding: 12px 14px;
  color: var(--ls-text-primary);
  font-size: 13px;
  font-weight: 500;
  text-align: left;
  background: var(--ls-surface-subtle);
  border: 1px solid var(--ls-border);
  border-radius: var(--ls-radius-md);
  cursor: pointer;
  transition:
    border-color 0.15s ease,
    background-color 0.15s ease,
    color 0.15s ease,
    transform 0.15s ease;

  &:hover,
  &:focus-visible {
    border-color: var(--ls-primary-border);
    background: var(--ls-primary-tint);
    color: var(--ls-primary);
    transform: translateY(-1px);
    outline: none;
  }
}

.template-icon-wrap {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  border-radius: var(--ls-radius-sm);
  background: var(--ls-surface);
  border: 1px solid var(--ls-border-subtle);
  overflow: hidden;
  flex-shrink: 0;

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
}

.template-fallback {
  font-size: 15px;
  font-weight: 700;
  color: var(--ls-primary);
}

.template-name {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

@media (max-width: 720px) {
  .template-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px;
  }

  .template-card {
    flex-direction: column;
    text-align: center;
    padding: 12px 10px;
  }
}
</style>
