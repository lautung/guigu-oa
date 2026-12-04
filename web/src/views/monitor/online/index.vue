<template>
  <div class="ls-page">
    <PageHeader
      class="page-header"
      title="在线用户"
      subtitle="实时查看当前活跃登录会话与终端环境并支持强退下线"
    >
      <template #badge>
        <el-tag type="info" effect="plain" class="page-total ls-tnum"
          >共 {{ view.total }} 条</el-tag
        >
      </template>
    </PageHeader>

    <div class="ls-filter-card">
      <el-form :inline="true" class="filter-form ls-filter-form" @submit.prevent="search">
        <el-form-item label="用户名">
          <el-input v-model="query.username" placeholder="用户名包含" clearable />
        </el-form-item>
        <el-form-item label="登录时间">
          <el-date-picker
            v-model="query.loginTimes"
            type="datetimerange"
            range-separator="至"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            value-format="YYYY-MM-DD HH:mm:ss"
          />
        </el-form-item>
        <el-form-item class="ls-filter-actions">
          <el-button type="primary" @click="search">搜索</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>
    </div>

    <ListLoadError :status="view.status" :error="view.error" @retry="list.retry" />

    <DataCard no-padding>
      <div class="table-scroll ls-table-scroll">
        <el-table
          v-loading="view.status === 'loading'"
          :data="rows"
          :empty-text="emptyText"
          row-key="sessionId"
          stripe
        >
          <el-table-column
            type="index"
            label="序号"
            width="70"
            align="center"
            :index="list.rowIndex"
          />
          <el-table-column label="用户名" min-width="180">
            <template #default="scope">
              <span>{{ scope.row.username }}</span>
              <el-tag v-if="scope.row.current" class="current-tag" size="small">当前会话</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="姓名" min-width="110" />
          <el-table-column prop="loginTime" label="登录时间" min-width="170">
            <template #default="scope">
              <span class="ls-tnum">{{ scope.row.loginTime }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="ip" label="IP" min-width="130">
            <template #default="scope">
              <span class="ls-mono">{{ scope.row.ip }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="browser" label="浏览器" width="110" />
          <el-table-column prop="os" label="操作系统" width="110" />
          <el-table-column prop="lastActive" label="最后活跃" min-width="170">
            <template #default="scope">
              <span class="ls-tnum">{{ scope.row.lastActive }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="90" align="center">
            <template #default="scope">
              <el-button
                v-hasPermi="permissions.forceLogout"
                link
                type="danger"
                :disabled="scope.row.current"
                @click="forceLogoutRow(scope.row)"
                >强退</el-button
              >
            </template>
          </el-table-column>
        </el-table>
      </div>

      <template #footer>
        <ListPagination
          :page="view.page"
          :size="view.size"
          :total="view.total"
          @page-change="list.handlePageChange"
          @size-change="list.handleSizeChange"
        />
      </template>
    </DataCard>
  </div>
</template>

<script lang="ts">
import { defineComponent, onBeforeUnmount } from 'vue'

import { forceLogout } from '@/api/monitor'
import DataCard from '@/components/DataCard.vue'
import ListLoadError from '@/components/ListLoadError.vue'
import ListPagination from '@/components/ListPagination.vue'
import PageHeader from '@/components/PageHeader.vue'
import {
  MONITOR_ONLINE_PERMISSIONS,
  emptyQuery,
  listRequest,
  presentListRecord,
  presentQuery,
} from '@/config/monitor-online'
import { createListPage } from '@/list/list-page'
import { listPageEffects } from '@/list/list-page-browser'
import { openRequestScope } from '@/request/request-scope'
import { useUserStore } from '@/store/modules/user'
import type { OnlineSessionListItem, OnlineSessionRecord } from '@/types/domain'

export default defineComponent({
  name: 'MonitorOnlineList',
  components: { DataCard, ListLoadError, ListPagination, PageHeader },
  setup() {
    const userStore = useUserStore()
    const recognition = userStore.recognition
    if (!recognition) throw new Error('认出 module 尚未接入')
    const effects = listPageEffects()
    const list = createListPage<
      OnlineSessionRecord,
      OnlineSessionListItem,
      Record<string, string | number>
    >({
      openScope: () => openRequestScope(recognition, { notifyNormalErrors: false }),
      // search() 已把表单值投影成查询参数；这里只补 page/size。
      toRequest: ({ page, size, query }) => listRequest(page, size, query),
      present: presentListRecord,
      ...effects,
    })
    onBeforeUnmount(() => list.release())
    return {
      list,
      view: list.view,
      rows: list.rows,
      emptyText: list.emptyText,
      permissions: MONITOR_ONLINE_PERMISSIONS,
      confirm: effects.confirm,
    }
  },
  data() {
    return {
      query: emptyQuery(),
    }
  },
  methods: {
    search() {
      this.list.search(presentQuery(this.query))
    },
    reset() {
      this.query = emptyQuery()
      this.search()
    },
    async forceLogoutRow(record: {
      sessionId?: string
      username?: string
      loginTime?: string
      ip?: string
      current?: boolean
    }) {
      if (!record.sessionId || record.current) return
      await this.list.confirmRemove(
        `确定强制「${record.username}」的会话下线? 登录时间 ${record.loginTime}，IP ${record.ip}。强退只作废该会话，该用户需要重新登录。`,
        () => forceLogout(record.sessionId as string),
        '已强制下线',
      )
    },
  },
})
</script>

<style lang="scss" scoped>
.current-tag {
  margin-left: 8px;
}

@media (max-width: 768px) {
  .table-scroll :deep(.el-table) {
    min-width: 1100px;
  }
}
</style>
