<template>
  <div v-loading="view.loading" class="ls-page ls-page--narrow apply-page">
    <PageHeader
      :title="view.template?.name || '发起审批'"
      subtitle="填写申请表单、可选抄送人与独立附件后提交发起"
      show-back
      @back="goBack"
    />

    <el-alert v-if="view.error" :title="view.error" type="error" :closable="false" show-icon />
    <div v-if="view.error && view.phase === 'editing'" class="retry-row">
      <el-button @click="start.reload">重试读取</el-button>
    </div>

    <template v-if="view.template">
      <DataCard title="申请信息" class="apply-form-card">
        <div class="carbon-copy-field">
          <label for="carbon-copy-users">抄送给</label>
          <el-select
            id="carbon-copy-users"
            v-model="ccUserIds"
            multiple
            filterable
            collapse-tags
            collapse-tags-tooltip
            placeholder="选择知情人（可不选）"
            class="carbon-copy-select"
            :disabled="view.locked"
          >
            <el-option
              v-for="recipient in view.recipients"
              :key="recipient.id"
              :label="recipient.name"
              :value="recipient.id"
            />
          </el-select>
        </div>

        <div class="form-create-wrap">
          <form-create v-model="formData" :rule="rule" :option="option" @submit="start.submit" />
        </div>
      </DataCard>

      <ApprovalStartAttachments :start="start" />
    </template>

    <section
      v-if="view.phase === 'unconfirmed' || view.phase === 'completed'"
      class="confirmation"
      aria-label="核实发起结果"
    >
      <h3>{{ view.phase === 'completed' ? '本次已发起' : '发起结果待确认' }}</h3>
      <p>
        {{
          view.phase === 'completed'
            ? '请查看已发起，再结束本次内容。'
            : '请先核实已发起。暂未找到对应审批，并不能证明本次发起没有成功。'
        }}
      </p>
      <div class="confirmation-actions">
        <router-link class="confirmation-link" :to="ROUTES.STARTED">查看已发起</router-link>
        <el-button @click="start.finishFoundApproval">已找到，结束本次</el-button>
        <el-button v-if="view.phase === 'unconfirmed'" @click="start.prepareStartAgain">
          仍未找到，重新发起
        </el-button>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { useRoute, useRouter } from 'vue-router'

import DataCard from '@/components/DataCard.vue'
import PageHeader from '@/components/PageHeader.vue'
import { ROUTES } from '@/navigation/constants'
import { useApprovalStart } from '@/work/approval-start-browser'
import ApprovalStartAttachments from '@/work/ApprovalStartAttachments.vue'

defineOptions({ name: 'WorkStartApply' })

const route = useRoute()
const router = useRouter()
const start = useApprovalStart(() =>
  typeof route.params.processTemplateId === 'string' ? route.params.processTemplateId : undefined,
)
const { view, formData, ccUserIds, rule, option } = start

function goBack() {
  void router.push(ROUTES.START)
}
</script>

<style lang="scss" scoped>
.retry-row {
  display: flex;
}

.carbon-copy-field {
  display: grid;
  gap: 8px;
  max-width: 560px;
  margin-bottom: 18px;

  label {
    font-size: 13px;
    font-weight: 500;
    color: var(--ls-text-secondary);
  }
}

.carbon-copy-select {
  width: 100%;
}

.form-create-wrap {
  padding-top: 16px;
  border-top: 1px solid var(--ls-border-subtle);
}

.confirmation {
  padding: 16px 20px;
  background: var(--ls-warning-tint);
  border: 1px solid var(--ls-warning);
  border-radius: var(--ls-radius-md);

  h3 {
    margin: 0 0 6px;
    font-size: 15px;
    font-weight: 600;
    color: var(--ls-text-primary);
  }

  p {
    margin: 0 0 12px;
    font-size: 13px;
    line-height: 1.6;
    color: var(--ls-text-secondary);
  }
}

.confirmation-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;

  .el-button {
    margin: 0;
  }
}

.confirmation-link {
  font-size: 13px;
  font-weight: 600;
  color: var(--ls-primary);
  text-decoration: none;

  &:hover {
    text-decoration: underline;
  }
}
</style>
