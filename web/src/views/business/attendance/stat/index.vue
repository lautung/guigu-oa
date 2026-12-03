<template>
  <div class="ls-page config-page stat-page">
    <PageHeader
      title="月度统计"
      subtitle="应出勤按工作日公式逐日计（含补班、剔除休假日）；实出勤 = 应出勤 − 请假 − 缺卡"
    >
      <template #actions>
        <el-date-picker
          v-model="monthText"
          type="month"
          value-format="YYYY-MM"
          placeholder="选择月份"
          :clearable="false"
          class="month-picker"
          @change="loadMonth"
        />
      </template>
    </PageHeader>

    <ListLoadError :status="view.status" :error="view.error" @retry="list.retry" />

    <DataCard no-padding>
      <div class="ls-table-scroll">
        <el-table
          v-loading="view.status === 'loading'"
          :data="rows"
          :empty-text="emptyText"
          stripe
          class="stat-table"
        >
          <el-table-column prop="name" label="姓名" width="110" fixed />
          <el-table-column prop="username" label="用户名" width="150" />
          <el-table-column prop="deptName" label="部门" min-width="130" show-overflow-tooltip />
          <el-table-column prop="requiredDays" label="应出勤" width="90" align="center" />
          <el-table-column prop="actualDays" label="实出勤" width="90" align="center" />
          <el-table-column prop="lateCount" label="迟到次数" width="100" align="center" />
          <el-table-column prop="earlyCount" label="早退次数" width="100" align="center" />
          <el-table-column prop="missingDays" label="缺卡天数" width="100" align="center" />
          <el-table-column
            v-for="typeName in leaveTypeColumns"
            :key="typeName"
            :label="`${typeName}（天）`"
            width="110"
            align="center"
          >
            <template #default="scope">{{ leaveDaysOf(scope.row, typeName) || '—' }}</template>
          </el-table-column>
          <el-table-column prop="overtimeHoursText" label="加班时长" width="100" align="center" />
          <el-table-column label="操作" width="90" align="center" fixed="right">
            <template #default="scope">
              <el-button link type="primary" @click="openDaily(scope.row)">明细</el-button>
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

    <el-drawer
      v-model="drawerVisible"
      :append-to-body="false"
      size="min(520px, 94vw)"
      destroy-on-close
      @closed="closeDaily"
    >
      <template #header>
        <h3 v-if="selectedUser" class="daily-title">
          {{ selectedUser.name }}（{{ selectedUser.username }}）{{ dailyMonth }} 逐日明细
        </h3>
      </template>

      <ListLoadError :status="dailyStatus" :error="dailyError" @retry="loadDaily" />

      <div v-if="dailyStatus === 'ready' && dailyView" class="day-list">
        <div
          v-for="day in dailyView.days"
          :key="day.date"
          class="day-row"
          :class="{ 'is-off': !day.workday, 'is-pending': day.pending }"
        >
          <div class="day-date ls-tnum">
            <span class="date-text">{{ day.date }}</span>
            <span class="weekday-text">{{ day.weekdayLabel }}</span>
          </div>
          <el-tag class="day-type" size="small" type="info">{{ day.dayTypeLabel }}</el-tag>
          <el-tag
            class="day-status"
            size="small"
            :type="attendanceDayStatusTagType(day.status, day.pending)"
          >
            {{ day.statusLabel }}
          </el-tag>
          <div class="day-times ls-tnum">
            <span>上班 {{ day.clockInText || '—' }}</span>
            <span>下班 {{ day.clockOutText || '—' }}</span>
          </div>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script lang="ts">
import { computed, defineComponent, onBeforeUnmount, ref } from 'vue'

import DataCard from '@/components/DataCard.vue'
import ListLoadError from '@/components/ListLoadError.vue'
import ListPagination from '@/components/ListPagination.vue'
import PageHeader from '@/components/PageHeader.vue'
import {
  attendanceDayStatusTagType,
  currentMonthText,
  presentAttendanceStat,
  presentMonth,
  statDailyRequest,
  statListRequest,
} from '@/config/attendance'
import { createListPage } from '@/list/list-page'
import { listPageEffects } from '@/list/list-page-browser'
import { openRequestScope } from '@/request/request-scope'
import { createSnapshotRead } from '@/request/snapshot-read'
import { useUserStore } from '@/store/modules/user'
import type {
  AttendanceMonthRecord,
  AttendanceMonthView,
  AttendanceStatRecord,
  AttendanceStatView,
} from '@/types/domain'

/**
 * 后台月度统计（#283，ADR 0073 §统计口径）：读只判页面
 * `/business/attendance/stat` 授予，没有新增按钮点；数据范围五档由服务端过滤。
 * 汇总行按人列出应出勤/实出勤/迟到/早退/缺卡/请假分列/加班时长；点「明细」
 * 下钻当月逐日状态，服务端复用 #281 推导 service 并先按同一行集合与范围校验。
 */
export default defineComponent({
  name: 'AttendanceStatPage',
  components: { DataCard, ListLoadError, ListPagination, PageHeader },
  setup() {
    const userStore = useUserStore()
    const recognition = userStore.recognition
    if (!recognition) throw new Error('认出 module 尚未接入')
    const monthText = ref(currentMonthText())
    const list = createListPage<
      AttendanceStatRecord,
      AttendanceStatView,
      Record<string, string | number>
    >({
      openScope: () => openRequestScope(recognition, { notifyNormalErrors: false }),
      toRequest: ({ page, size, query }) => statListRequest(page, size, String(query.month || '')),
      present: presentAttendanceStat,
      query: { month: monthText.value },
      ...listPageEffects(),
    })

    const selectedUser = ref<AttendanceStatView | null>(null)
    const drawerVisible = computed({
      get: () => selectedUser.value !== null,
      set: (open: boolean) => {
        if (!open) closeDaily()
      },
    })
    const daily = createSnapshotRead<AttendanceMonthView>(
      openRequestScope(recognition, { notifyNormalErrors: false }),
    )
    const dailyView = computed(() => daily.value.value)
    const dailyMonth = computed(() => dailyView.value?.month || monthText.value)

    /** 请假类型列：跨行汇总出现过的类型，保持服务端返回顺序。 */
    const leaveTypeColumns = computed(() => {
      const names: string[] = []
      for (const row of list.rows.value) {
        for (const leave of row.leaveDays) {
          if (!names.includes(leave.leaveTypeName)) names.push(leave.leaveTypeName)
        }
      }
      return names
    })

    function leaveDaysOf(row: unknown, typeName: string): number {
      const stat = row as AttendanceStatView
      return stat.leaveDays.find((leave) => leave.leaveTypeName === typeName)?.days || 0
    }

    function loadDaily(): void {
      const user = selectedUser.value
      if (!user) return
      void daily.load(async (scope) => {
        const response = await scope.request<AttendanceMonthRecord>(
          statDailyRequest(user.userId, monthText.value),
        )
        return presentMonth(response.data || {})
      })
    }

    function openDaily(row: unknown): void {
      selectedUser.value = row as AttendanceStatView
      void loadDaily()
    }

    function closeDaily(): void {
      selectedUser.value = null
      daily.reset()
    }

    function loadMonth(value?: string): void {
      const month = value || monthText.value
      monthText.value = month
      closeDaily()
      list.search({ month })
    }

    onBeforeUnmount(() => {
      list.release()
      daily.release()
    })

    return {
      monthText,
      list,
      view: list.view,
      rows: list.rows,
      emptyText: list.emptyText,
      leaveTypeColumns,
      leaveDaysOf,
      selectedUser,
      drawerVisible,
      dailyView,
      dailyMonth,
      dailyStatus: daily.status,
      dailyError: daily.error,
      loadDaily,
      openDaily,
      closeDaily,
      loadMonth,
      attendanceDayStatusTagType,
    }
  },
})
</script>

<style lang="scss" scoped>
.month-picker {
  width: 160px;
}

.daily-title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--ls-text-primary);
}

.day-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.day-row {
  display: grid;
  grid-template-columns: 120px 80px 104px minmax(0, 1fr);
  align-items: center;
  gap: 8px 10px;
  padding: 10px 12px;
  border: 1px solid var(--ls-border);
  border-radius: var(--ls-radius-sm);
  background: var(--ls-surface);

  &.is-off {
    background: var(--ls-surface-subtle);
  }

  &.is-pending {
    border-style: dashed;
  }
}

.day-date {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.date-text {
  font-size: 13px;
  font-weight: 600;
  color: var(--ls-text-primary);
}

.weekday-text {
  color: var(--ls-text-muted);
  font-size: 12px;
}

.day-times {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  color: var(--ls-text-secondary);
  font-size: 12px;
}

@media (max-width: 720px) {
  .month-picker {
    width: 100%;
  }

  .day-row {
    grid-template-columns: minmax(0, 1fr) auto;
  }

  .day-times {
    grid-column: 1 / -1;
  }
}
</style>
