<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import { translate as t } from '@/i18n'
import { useUserStore } from '@/store/modules/user'
import BrandMark from './BrandMark.vue'
import { useLockScreenStore } from './lock-screen'

const userStore = useUserStore()
const lockScreen = useLockScreenStore()
const password = ref('')
const submitting = ref(false)
const passwordInput = ref<HTMLInputElement | null>(null)
const userInitial = computed(() => (userStore.name || 'U').slice(0, 1).toUpperCase())

onMounted(async () => {
  await nextTick()
  passwordInput.value?.focus()
})

async function submit(): Promise<void> {
  if (submitting.value || lockScreen.loggingOut) return
  if (!password.value) return
  submitting.value = true
  try {
    const unlocked = await lockScreen.unlock(password.value)
    if (!unlocked) {
      password.value = ''
      await nextTick()
      passwordInput.value?.focus()
    }
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="lock-screen" role="dialog" aria-modal="true" :aria-label="t('shell.lockScreen.aria')">
    <div class="lock-glow" aria-hidden="true" />
    <div class="lock-brand-top">
      <BrandMark size="md" />
      <span class="lock-brand-text">{{ t('shell.brand') }}</span>
    </div>

    <form class="lock-panel" @submit.prevent="submit">
      <div class="lock-user">
        <div class="lock-avatar">{{ userInitial }}</div>
        <div class="lock-user-meta">
          <h2 class="lock-title">{{ t('shell.lockScreen.locked') }}</h2>
          <p class="lock-hint">
            {{
              userStore.name
                ? t('shell.lockScreen.hintNamed', { name: userStore.name })
                : t('shell.lockScreen.hint')
            }}
          </p>
        </div>
      </div>

      <input
        ref="passwordInput"
        v-model="password"
        class="lock-password"
        type="password"
        autocomplete="current-password"
        :placeholder="t('shell.lockScreen.passwordPlaceholder')"
        :disabled="submitting || lockScreen.loggingOut"
      />
      <p v-if="lockScreen.error" class="lock-error" role="alert">{{ lockScreen.error }}</p>
      <button
        class="lock-submit"
        type="submit"
        :disabled="submitting || lockScreen.loggingOut || !password"
      >
        {{ t('shell.lockScreen.unlock') }}
      </button>
    </form>
  </div>
</template>

<style lang="scss" scoped>
.lock-screen {
  position: fixed;
  inset: 0;
  z-index: 3000;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 20px;
  padding: 24px;
  background: #0b1120;
  color: #f8fafc;
  overflow: hidden;
}

.lock-glow {
  position: absolute;
  width: 380px;
  height: 380px;
  border-radius: 9999px;
  background: rgba(79, 70, 229, 0.24);
  filter: blur(84px);
  pointer-events: none;
}

.lock-brand-top {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  gap: 10px;
}

.lock-brand-text {
  font-size: 15px;
  font-weight: 600;
  color: #e2e8f0;
  letter-spacing: -0.01em;
}

.lock-panel {
  position: relative;
  z-index: 1;
  width: min(390px, 100%);
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 28px;
  border: 1px solid rgba(255, 255, 255, 0.12);
  border-radius: 12px;
  background: #111827;
  box-shadow: 0 24px 64px -12px rgba(0, 0, 0, 0.65);
}

.lock-user {
  display: flex;
  align-items: center;
  gap: 12px;
}

.lock-avatar {
  width: 44px;
  height: 44px;
  border-radius: 9999px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  background: linear-gradient(135deg, #6366f1, #4338ca);
  color: #ffffff;
  font-size: 18px;
  font-weight: 700;
}

.lock-user-meta {
  min-width: 0;
}

.lock-title {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  color: #f8fafc;
}

.lock-hint {
  margin: 4px 0 0;
  font-size: 13px;
  color: #94a3b8;
}

.lock-password {
  width: 100%;
  box-sizing: border-box;
  padding: 10px 12px;
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 6px;
  background: #0b1120;
  color: #f8fafc;
  font-size: 14px;
  transition:
    border-color 0.14s ease,
    box-shadow 0.14s ease;
}

.lock-password::placeholder {
  color: #64748b;
}

.lock-password:focus {
  border-color: #6366f1;
  box-shadow: 0 0 0 3px rgba(99, 102, 241, 0.25);
  outline: none;
}

.lock-password:disabled {
  opacity: 0.6;
}

.lock-error {
  margin: 0;
  font-size: 13px;
  color: #fca5a5;
}

.lock-submit {
  padding: 10px 14px;
  border: 0;
  border-radius: 6px;
  background: #4f46e5;
  color: #fff;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: background-color 0.14s ease;
}

.lock-submit:hover:not(:disabled) {
  background: #6366f1;
}

.lock-submit:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}
</style>
