<template>
  <div class="ls-page monitor-page">
    <PageHeader title="缓存监控" subtitle="观察 Redis 服务状态、内存水位、客户端连接与各库键统计">
      <template #actions>
        <el-button class="refresh-button" :loading="status === 'loading'" @click="load"
          >刷新</el-button
        >
      </template>
    </PageHeader>

    <ListLoadError v-if="status === 'failed'" status="failed" :error="error" @retry="load" />

    <div v-if="view" v-loading="status === 'loading' && !loaded" class="metric-grid">
      <DataCard v-for="card in cards" :key="card.key" class="metric-card">
        <template #header>
          <h3 class="metric-title">{{ card.title }}</h3>
        </template>
        <template v-if="card.key === 'keyspace'">
          <div v-if="view.keyspaceAvailable" class="ls-table-scroll">
            <el-table :data="view.dbs" :empty-text="'暂无数据'" stripe>
              <el-table-column prop="db" label="数据库" min-width="90">
                <template #default="scope">
                  <span class="ls-mono">{{ scope.row.db }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="keys" label="键数" width="100" align="right">
                <template #default="scope">
                  <span class="ls-tnum">{{ scope.row.keys }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="expires" label="带过期" width="100" align="right">
                <template #default="scope">
                  <span class="ls-tnum">{{ scope.row.expires }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="avgTtl" label="平均 TTL" width="120" align="right">
                <template #default="scope">
                  <span class="ls-tnum">{{ scope.row.avgTtl }}</span>
                </template>
              </el-table-column>
            </el-table>
          </div>
          <p v-else class="metric-unavailable">不可用</p>
        </template>
        <template v-else-if="card.section.available">
          <dl class="metric-lines">
            <div v-for="line in card.section.lines" :key="line.label" class="metric-line">
              <dt>{{ line.label }}</dt>
              <dd class="ls-tnum">{{ line.value }}</dd>
            </div>
          </dl>
        </template>
        <p v-else class="metric-unavailable">不可用</p>
      </DataCard>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted } from 'vue'

import DataCard from '@/components/DataCard.vue'
import ListLoadError from '@/components/ListLoadError.vue'
import PageHeader from '@/components/PageHeader.vue'
import { cacheInfoRequest, presentCacheInfo } from '@/config/monitor-cache'
import { openRequestScope } from '@/request/request-scope'
import { createSnapshotRead } from '@/request/snapshot-read'
import { useUserStore } from '@/store/modules/user'
import type { CacheMonitorSnapshot } from '@/types/domain'

defineOptions({ name: 'MonitorCachePage' })

const userStore = useUserStore()
const recognition = userStore.recognition
if (!recognition) throw new Error('认出 module 尚未接入')

/** 一次页面打开一个请求作用域（工作台同款）：身份变化后迟到的读取不再画到当前页面。 */
const scope = openRequestScope(recognition, { notifyNormalErrors: false })
const snapshotRead = createSnapshotRead<CacheMonitorSnapshot>(scope)
const { status, error, value: snapshot, loaded } = snapshotRead

/** 各段独立降级：服务端读不到的段是 null，卡片显示「不可用」，不整页报错（ADR 0060）。 */
const view = computed(() => (loaded.value ? presentCacheInfo(snapshot.value) : null))

const CARD_TITLES: readonly { key: string; title: string }[] = [
  { key: 'server', title: 'Redis 信息' },
  { key: 'memory', title: '内存' },
  { key: 'clients', title: '客户端与命中率' },
  { key: 'keyspace', title: '各 db 键数' },
]

const cards = computed(() => {
  const current = view.value
  if (!current) return []
  return CARD_TITLES.map((definition) => ({
    key: definition.key,
    title: definition.title,
    section:
      definition.key === 'server'
        ? current.server
        : definition.key === 'memory'
          ? current.memory
          : current.clients,
  }))
})

function load(): Promise<void> {
  return snapshotRead.load(async (requestScope) => {
    const response = await requestScope.request<CacheMonitorSnapshot | null>(cacheInfoRequest())
    return response.data ?? null
  })
}

onMounted(() => {
  void load()
})
onBeforeUnmount(() => snapshotRead.release())
</script>

<style lang="scss" scoped>
.monitor-page {
  min-width: 0;
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(340px, 1fr));
  gap: 16px;
  min-height: 120px;
}

.metric-title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--ls-text-primary);
}

.metric-lines {
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.metric-line {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  font-size: 13px;

  dt {
    color: var(--ls-text-secondary);
  }

  dd {
    margin: 0;
    color: var(--ls-text-primary);
    font-weight: 500;
    text-align: right;
    word-break: break-all;
  }
}

.metric-unavailable {
  margin: 0;
  font-size: 13px;
  color: var(--ls-text-muted);
}

@media (max-width: 768px) {
  .metric-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
