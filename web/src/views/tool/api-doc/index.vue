<template>
  <div class="ls-page tool-page">
    <PageHeader title="接口文档" subtitle="开放文档探测与 Swagger UI 调试入口" />

    <DataCard v-if="availability === 'unavailable'" class="api-doc-card">
      <el-empty class="api-doc-unavailable" description="当前环境未启用接口文档，仅开发环境提供" />
    </DataCard>

    <DataCard
      v-else-if="availability === 'available'"
      class="api-doc-panel"
      title="OpenAPI / Swagger UI"
    >
      <p class="api-doc-summary">当前环境已启用接口文档，Swagger UI 会在新窗口中打开。</p>
      <el-button type="primary" class="open-swagger-button" @click="openSwaggerUi">
        打开 Swagger UI
      </el-button>
      <dl class="api-doc-endpoints ls-kv-grid">
        <div class="api-doc-endpoint ls-kv-item">
          <dt class="ls-kv-label">OpenAPI 描述</dt>
          <dd class="ls-kv-value">
            <code class="ls-mono">{{ API_DOCS_PATH }}</code>
          </dd>
        </div>
        <div class="api-doc-endpoint ls-kv-item">
          <dt class="ls-kv-label">Swagger UI</dt>
          <dd class="ls-kv-value">
            <code class="ls-mono">{{ SWAGGER_UI_PATH }}</code>
          </dd>
        </div>
      </dl>
    </DataCard>

    <div v-else v-loading="true" class="api-doc-probing" />
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'

import DataCard from '@/components/DataCard.vue'
import PageHeader from '@/components/PageHeader.vue'
import {
  API_DOCS_PATH,
  SWAGGER_UI_PATH,
  probeApiDoc,
  type ApiDocAvailability,
} from '@/config/api-doc'

defineOptions({ name: 'ToolApiDocPage' })

/**
 * null 是挂载后的探测中；探测结果只有可用/未启用两态（ADR 0061）。
 * 这是一次无认证的可选端点探测，没有身份归属与迟到结果问题，不套请求作用域/快照读。
 */
const availability = ref<ApiDocAvailability | null>(null)

function openSwaggerUi(): void {
  window.open(SWAGGER_UI_PATH, '_blank', 'noopener')
}

onMounted(async () => {
  availability.value = await probeApiDoc()
})
</script>

<style lang="scss" scoped>
.tool-page {
  min-width: 0;
}

.api-doc-summary {
  margin: 0 0 16px;
  font-size: 14px;
  color: var(--ls-text-secondary);
}

.api-doc-endpoints {
  margin: 20px 0 0;
}

.api-doc-probing {
  min-height: 120px;
}
</style>
