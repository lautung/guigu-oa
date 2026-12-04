<template>
  <div class="ls-page ls-page--narrow attendance-record-page">
    <PageHeader title="考勤记录" subtitle="本人当月逐日状态；未到下班时刻且缺卡显示「未打卡」">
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

    <ListLoadError :status="status" :error="error" @retry="retry" />

    <DataCard title="假期余额" subtitle="可用 = 发放 + 入账 − 扣减 − 在途" class="balance-card">
      <div v-if="balanceStatus === 'failed'" class="balance-empty">{{ balanceError }}</div>
      <div v-else class="balance-grid">
        <div
          v-for="balance in balances"
          :key="balance.leaveTypeId"
          class="balance-item"
          :class="{ 'is-negative': balance.negative, 'is-off': balance.status !== 1 }"
        >
          <span class="balance-name">{{ balance.leaveTypeName }}</span>
          <span class="balance-value ls-tnum">{{ balance.availableHoursText }} 小时</span>
          <span v-if="balance.pendingText" class="balance-pending ls-tnum">
            {{ balance.pendingText }}
          </span>
        </div>
        <div v-if="balanceStatus === 'ready' && balances.length === 0" class="balance-empty">
          暂无需要余额的假期类型
        </div>
      </div>
    </DataCard>

    <DataCard v-if="status === 'ready' && monthView" no-padding>
      <template #header>
        <div class="month-head">
          <div class="month-line ls-tnum">
            <span class="ls-section-title month-text">{{ monthView.month }}</span>
            <span class="month-count">共 {{ monthView.days.length }} 天</span>
          </div>
          <el-radio-group v-model="viewMode" size="small" aria-label="考勤视图切换">
            <el-radio-button value="calendar">月历</el-radio-button>
            <el-radio-button value="list">列表</el-radio-button>
          </el-radio-group>
        </div>
      </template>

      <div v-if="viewMode === 'calendar'" class="calendar-wrap">
        <div class="calendar-weekdays" aria-hidden="true">
          <span v-for="weekday in weekdayHeaders" :key="weekday" class="calendar-weekday">
            周{{ weekday }}
          </span>
        </div>
        <div class="calendar-grid">
          <div
            v-for="cell in calendarCells"
            :key="cell.key"
            class="calendar-cell"
            :class="{
              'is-blank': cell.blank,
              'is-off': cell.day && !cell.day.workday,
              'is-pending': cell.day?.pending,
            }"
          >
            <template v-if="cell.day">
              <div class="calendar-cell-top">
                <div class="day-date ls-tnum">
                  <span class="date-text">{{ cell.day.date }}</span>
                  <span class="weekday-text">{{ cell.day.weekdayLabel }}</span>
                </div>
                <span class="calendar-day-num ls-tnum">{{ cell.dayNumber }}</span>
              </div>
              <div class="calendar-cell-tags">
                <el-tag class="day-type" size="small" type="info">{{
                  cell.day.dayTypeLabel
                }}</el-tag>
                <el-tag
                  class="day-status"
                  size="small"
                  :type="attendanceDayStatusTagType(cell.day.status, cell.day.pending)"
                >
                  {{ cell.day.statusLabel }}
                </el-tag>
              </div>
              <div class="calendar-cell-times ls-tnum">
                <span>上班 {{ cell.day.clockInText || '—' }}</span>
                <span>下班 {{ cell.day.clockOutText || '—' }}</span>
              </div>
            </template>
          </div>
        </div>
      </div>

      <div v-else class="ls-day-list day-list">
        <div
          v-for="day in monthView.days"
          :key="day.date"
          class="ls-day-row day-row"
          :class="{ 'is-off': !day.workday, 'is-pending': day.pending }"
        >
          <div class="ls-day-date day-date ls-tnum">
            <span class="ls-day-date__date date-text">{{ day.date }}</span>
            <span class="ls-day-date__weekday weekday-text">{{ day.weekdayLabel }}</span>
          </div>
          <el-tag class="day-type" size="small" type="info">{{ day.dayTypeLabel }}</el-tag>
          <el-tag
            class="day-status"
            size="small"
            :type="attendanceDayStatusTagType(day.status, day.pending)"
          >
            {{ day.statusLabel }}
          </el-tag>
          <div class="ls-day-times day-times ls-tnum">
            <span>上班 {{ day.clockInText || '—' }}</span>
            <span>下班 {{ day.clockOutText || '—' }}</span>
          </div>
        </div>
      </div>
    </DataCard>
  </div>
</template>

<script lang="ts">
import { computed, defineComponent, onBeforeUnmount, onMounted, ref } from 'vue'

import DataCard from '@/components/DataCard.vue'
import ListLoadError from '@/components/ListLoadError.vue'
import PageHeader from '@/components/PageHeader.vue'
import {
  CALENDAR_WEEKDAY_HEADERS,
  attendanceDayStatusTagType,
  balancesRequest,
  monthRecordsRequest,
  presentBalances,
  presentMonth,
  presentMonthCalendar,
} from '@/config/attendance'
import { openRequestScope } from '@/request/request-scope'
import { createSnapshotRead } from '@/request/snapshot-read'
import { useUserStore } from '@/store/modules/user'
import type {
  AttendanceBalanceRecord,
  AttendanceBalanceView,
  AttendanceMonthRecord,
  AttendanceMonthView,
} from '@/types/domain'

/**
 * 办事「考勤记录」（#281/#280，ADR 0073）：本人当月逐日状态 + 各类型可用余额。
 * 逐日状态与后台下钻、月统计复用同一推导 service；余额由账本按用户求和，
 * 在途只算审批中请假单。登录即有，不套后台授权与数据范围。
 * 窄屏下余额卡片换行、逐日行折成两列，日期/状态与上下班时刻都能读。
 */
export default defineComponent({
  name: 'WorkMyAttendanceRecord',
  components: { DataCard, ListLoadError, PageHeader },
  setup() {
    const userStore = useUserStore()
    const recognition = userStore.recognition
    if (!recognition) throw new Error('认出 module 尚未接入')
    const scope = openRequestScope(recognition, { notifyNormalErrors: false })
    const balanceScope = openRequestScope(recognition, { notifyNormalErrors: false })
    const opening = createSnapshotRead<AttendanceMonthView>(scope)
    const balanceOpening = createSnapshotRead<AttendanceBalanceView[]>(balanceScope)
    const monthText = ref('')
    const viewMode = ref<'calendar' | 'list'>('calendar')
    const monthView = computed(() => opening.value.value)
    const calendarCells = computed(() => presentMonthCalendar(monthView.value))
    const balances = computed(() => balanceOpening.value.value || [])

    async function load(month: string): Promise<void> {
      await Promise.all([
        opening.load(async (requestScope) => {
          const response = await requestScope.request<AttendanceMonthRecord>(
            monthRecordsRequest(month),
          )
          return presentMonth(response.data || {})
        }),
        balanceOpening.load(async (requestScope) => {
          const response = await requestScope.request<AttendanceBalanceRecord[]>(balancesRequest())
          return presentBalances(response.data || [])
        }),
      ])
      if (opening.value.value?.month) monthText.value = opening.value.value.month
    }

    function loadMonth(value?: string): void {
      void load(value || monthText.value)
    }

    onMounted(() => void load(''))
    onBeforeUnmount(() => {
      opening.release()
      balanceOpening.release()
    })

    return {
      monthText,
      viewMode,
      weekdayHeaders: CALENDAR_WEEKDAY_HEADERS,
      monthView,
      calendarCells,
      balances,
      loadMonth,
      status: opening.status,
      error: opening.error,
      balanceStatus: balanceOpening.status,
      balanceError: balanceOpening.error,
      retry: () => loadMonth(),
      attendanceDayStatusTagType,
    }
  },
})
</script>

<style lang="scss" scoped>
.month-picker {
  width: 150px;
}

.balance-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(160px, 1fr));
  gap: 10px;
}

.balance-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px 14px;
  background: var(--ls-surface-subtle);
  border: 1px solid var(--ls-border-subtle);
  border-radius: var(--ls-radius-sm);
}

.balance-item.is-off {
  opacity: 0.65;
}

.balance-name {
  color: var(--ls-text-secondary);
  font-size: 12px;
  font-weight: 500;
}

.balance-value {
  color: var(--ls-text-primary);
  font-size: 18px;
  font-weight: 700;
}

.balance-item.is-negative .balance-value {
  color: var(--ls-danger);
}

.balance-pending {
  color: var(--ls-warning);
  font-size: 12px;
}

.balance-empty {
  color: var(--ls-text-muted);
  font-size: 13px;
}

.month-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.month-line {
  display: flex;
  align-items: center;
  gap: 10px;
}

.month-count {
  font-size: 12px;
  color: var(--ls-text-muted);
}

.calendar-wrap {
  padding: 12px 16px 16px;
}

.calendar-weekdays {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 8px;
  margin-bottom: 8px;
}

.calendar-weekday {
  text-align: center;
  font-size: 12px;
  font-weight: 600;
  color: var(--ls-text-muted);
}

.calendar-grid {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 8px;
}

.calendar-cell {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
  padding: 10px;
  border: 1px solid var(--ls-border);
  border-radius: var(--ls-radius-sm);
  background: var(--ls-surface);

  &.is-blank {
    border-style: dashed;
    background: transparent;
    opacity: 0.45;
  }

  &.is-off {
    background: var(--ls-surface-subtle);
  }

  &.is-pending {
    border-style: dashed;
  }
}

.calendar-cell-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 6px;
}

.calendar-cell-top .day-date {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.calendar-cell-top .date-text {
  font-size: 11px;
  color: var(--ls-text-muted);
}

.calendar-cell-top .weekday-text {
  display: none;
  font-size: 11px;
  color: var(--ls-text-muted);
}

.calendar-day-num {
  font-size: 15px;
  font-weight: 700;
  color: var(--ls-text-primary);
}

.calendar-cell-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.calendar-cell-times {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin-top: auto;
  font-size: 11px;
  color: var(--ls-text-secondary);
}

@media (max-width: 880px) {
  .calendar-weekdays,
  .calendar-cell.is-blank {
    display: none;
  }

  .calendar-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .calendar-cell-top .date-text {
    font-size: 13px;
    font-weight: 600;
    color: var(--ls-text-primary);
  }

  .calendar-cell-top .weekday-text {
    display: inline;
  }

  .calendar-cell-times {
    flex-direction: row;
    flex-wrap: wrap;
    gap: 4px 14px;
    font-size: 12px;
  }
}
</style>
