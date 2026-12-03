<template>
  <span class="ls-brand-mark" :class="`size-${size}`" aria-hidden="true">
    <svg viewBox="0 0 32 32" fill="none" xmlns="http://www.w3.org/2000/svg">
      <rect width="32" height="32" rx="9" fill="url(#ls-hub-grad)" />
      <path
        d="M16 7.5L23.5 12V20L16 24.5L8.5 20V12L16 7.5Z"
        stroke="white"
        stroke-opacity="0.92"
        stroke-width="1.65"
        stroke-linejoin="round"
      />
      <path
        d="M16 7.5V16M23.5 12L16 16M8.5 12L16 16M16 16V24.5"
        stroke="white"
        stroke-opacity="0.55"
        stroke-width="1.4"
        stroke-linecap="round"
      />
      <circle cx="16" cy="16" r="2.7" fill="white" />
      <defs>
        <linearGradient
          id="ls-hub-grad"
          x1="2"
          y1="2"
          x2="30"
          y2="30"
          gradientUnits="userSpaceOnUse"
        >
          <stop stop-color="#6366F1" />
          <stop offset="1" stop-color="#4338CA" />
        </linearGradient>
      </defs>
    </svg>
  </span>
</template>

<script setup lang="ts">
withDefaults(
  defineProps<{
    size?: 'sm' | 'md' | 'lg'
  }>(),
  { size: 'md' },
)
</script>

<style scoped>
.ls-brand-mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.ls-brand-mark svg {
  width: 100%;
  height: 100%;
  display: block;
}

.size-sm {
  width: 24px;
  height: 24px;
}

.size-md {
  width: 30px;
  height: 30px;
}

.size-lg {
  width: 38px;
  height: 38px;
}
</style>
