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
        <div class="month-line ls-tnum">
          <span class="ls-section-title month-text">{{ monthView.month }}</span>
          <span class="month-count">共 {{ monthView.days.length }} 天</span>
        </div>
      </template>

      <div class="day-list">
        <div
          v-for="day in monthView.days"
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
    </DataCard>
  </div>
</template>

<script lang="ts">
import { computed, defineComponent, onBeforeUnmount, onMounted, ref } from 'vue'

import DataCard from '@/components/DataCard.vue'
import ListLoadError from '@/components/ListLoadError.vue'
import PageHeader from '@/components/PageHeader.vue'
import {
  attendanceDayStatusTagType,
  balancesRequest,
  monthRecordsRequest,
  presentBalances,
  presentMonth,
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
    const monthView = computed(() => opening.value.value)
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
      monthView,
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

.month-line {
  display: flex;
  align-items: center;
  gap: 10px;
}

.month-count {
  font-size: 12px;
  color: var(--ls-text-muted);
}

.day-list {
  display: flex;
  flex-direction: column;
}

.day-row {
  display: grid;
  grid-template-columns: 140px 96px 128px minmax(0, 1fr);
  align-items: center;
  gap: 12px;
  padding: 12px 18px;
  border-bottom: 1px solid var(--ls-border-subtle);

  &:last-child {
    border-bottom: 0;
  }
}

.day-row.is-off {
  background: var(--ls-surface-subtle);
}

.day-row.is-pending .day-status {
  color: var(--ls-text-muted);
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
  font-size: 12px;
  color: var(--ls-text-muted);
}

.day-times {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 20px;
  color: var(--ls-text-secondary);
  font-size: 13px;
}

@media (max-width: 720px) {
  .day-row {
    grid-template-columns: minmax(0, 1fr) auto;
    row-gap: 8px;
    padding: 12px 14px;
  }

  .day-times {
    grid-column: 1 / -1;
  }
}
</style>
