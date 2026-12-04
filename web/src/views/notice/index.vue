<template>
  <div class="ls-page notice-page">
    <PageHeader title="全部公告" subtitle="全员广播的通知与公告，点击标题阅读详情并记录已读回执">
      <template #badge>
        <span class="notice-total ls-tnum">共 {{ view.total }} 条</span>
      </template>
    </PageHeader>

    <ListLoadError :status="view.status" :error="view.error" @retry="list.retry" />

    <DataCard no-padding>
      <div class="notice-tabs-bar">
        <el-tabs v-model="tab" class="notice-tabs" @tab-change="changeTab">
          <el-tab-pane label="全部" name="all" />
          <el-tab-pane label="未读" name="unread" />
        </el-tabs>
      </div>

      <div class="ls-table-scroll">
        <el-table
          v-loading="view.status === 'loading'"
          :data="rows"
          :empty-text="emptyText"
          row-key="id"
          stripe
          class="notice-table"
          @row-click="openDetail"
        >
          <el-table-column label="类型" width="96" align="center">
            <template #default="scope">
              <DictTag
                :dict-type="DICT_TYPES.noticeType"
                :value="scope.row.type"
                :tag-type="scope.row.typeTagType"
              />
            </template>
          </el-table-column>
          <el-table-column label="标题" min-width="260">
            <template #default="scope">
              <el-button link class="notice-title-link" @click.stop="openDetail(scope.row)">
                {{ scope.row.title }}
              </el-button>
            </template>
          </el-table-column>
          <el-table-column prop="publisherName" label="发布人" width="130" />
          <el-table-column prop="publishTime" label="发布时间" min-width="170" />
          <el-table-column label="状态" width="96" align="center">
            <template #default="scope">
              <el-tag :type="scope.row.readTagType" size="small">{{ scope.row.readLabel }}</el-tag>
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

import DataCard from '@/components/DataCard.vue'
import DictTag from '@/components/DictTag.vue'
import ListLoadError from '@/components/ListLoadError.vue'
import ListPagination from '@/components/ListPagination.vue'
import PageHeader from '@/components/PageHeader.vue'
import { DICT_TYPES } from '@/config/dict'
import { createListPage } from '@/list/list-page'
import { listPageEffects } from '@/list/list-page-browser'
import {
  NOTICE_PAGE_SIZE,
  feedQueryForTab,
  feedRequest,
  presentFeedItem,
  type NoticeFeedQuery,
  type NoticeListTab,
} from '@/notice/config'
import { openRequestScope } from '@/request/request-scope'
import { noticeDetailPath } from '@/router/paths'
import { useUserStore } from '@/store/modules/user'
import type { EntityId, NoticeFeedItem, NoticeFeedRecord } from '@/types/domain'

export default defineComponent({
  name: 'NoticeList',
  components: { DataCard, DictTag, ListLoadError, ListPagination, PageHeader },
  setup() {
    const userStore = useUserStore()
    const recognition = userStore.recognition
    if (!recognition) throw new Error('认出 module 尚未接入')
    const effects = listPageEffects()
    const list = createListPage<NoticeFeedRecord, NoticeFeedItem, NoticeFeedQuery>({
      openScope: () => openRequestScope(recognition, { notifyNormalErrors: false }),
      toRequest: ({ page, size, query }) => feedRequest(page, size, query),
      present: presentFeedItem,
      size: NOTICE_PAGE_SIZE,
      query: feedQueryForTab('all'),
      ...effects,
    })
    onBeforeUnmount(() => list.release())
    return { list, DICT_TYPES, view: list.view, rows: list.rows, emptyText: list.emptyText }
  },
  data() {
    return { tab: 'all' as NoticeListTab }
  },
  methods: {
    changeTab(name: string | number) {
      this.tab = name === 'unread' ? 'unread' : 'all'
      this.list.search(feedQueryForTab(this.tab))
    },
    openDetail(row: unknown) {
      const id = (row as { id?: EntityId | '' } | null)?.id
      if (id == null || id === '') return
      void this.$router.push(noticeDetailPath(id))
    },
  },
})
</script>

<style lang="scss" scoped>
.notice-total {
  padding: 2px 10px;
  border-radius: var(--ls-radius-pill);
  background: var(--ls-surface-subtle);
  font-size: 12px;
  font-weight: 500;
  color: var(--ls-text-secondary);
}

.notice-tabs-bar {
  padding: 6px 16px 0;
}

.notice-tabs :deep(.el-tabs__header) {
  margin-bottom: 0;
}

.notice-table :deep(.el-table__row) {
  cursor: pointer;
}

.notice-title-link {
  padding: 0;
  font-size: 14px;
  font-weight: 500;
  text-align: left;
  white-space: normal;
}
</style>
