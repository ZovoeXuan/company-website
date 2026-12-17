<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { usePublicAiConfig } from '@/composables/useAiConfig'

const route = useRoute()
const router = useRouter()
const { aiConfig, aiConfigLoaded } = usePublicAiConfig()

const scrolledPastHero = ref(false)

function updateScroll() {
  if (typeof window === 'undefined') return
  const threshold = Math.max(420, window.innerHeight * 0.62)
  scrolledPastHero.value = window.scrollY > threshold
}

const visible = computed(() => {
  if (!aiConfigLoaded.value || !aiConfig.value?.enabled) return false
  if (route.path !== '/') return true
  if (route.query.mode === 'browse') return true
  if (aiConfig.value.defaultMode === 'HYBRID' && scrolledPastHero.value) return true
  return false
})

function wakeAiPilot() {
  const nextQuery: Record<string, string> = {}
  if (typeof route.query.preview === 'string' && route.query.preview) {
    nextQuery.preview = route.query.preview
  }
  if (route.path === '/') {
    void router.replace({ path: '/', query: nextQuery }).then(() => {
      window.scrollTo({ top: 0, behavior: 'smooth' })
    })
  } else {
    void router.push({ path: '/', query: nextQuery })
  }
}

onMounted(() => {
  updateScroll()
  window.addEventListener('scroll', updateScroll, { passive: true })
  window.addEventListener('resize', updateScroll, { passive: true })
})

onBeforeUnmount(() => {
  window.removeEventListener('scroll', updateScroll)
  window.removeEventListener('resize', updateScroll)
})
</script>

<template>
  <Transition name="ai-fab">
    <button
      v-if="visible"
      type="button"
      class="ai-wake-fab"
      title="唤醒 AI 顾问"
      aria-label="唤醒 AI 顾问"
      @click="wakeAiPilot"
    >
      <span class="ai-wake-fab__orb" aria-hidden="true">
        <span class="ai-wake-fab__eye ai-wake-fab__eye--l"></span>
        <span class="ai-wake-fab__eye ai-wake-fab__eye--r"></span>
      </span>
      <span class="ai-wake-fab__label">唤醒 AI 顾问</span>
    </button>
  </Transition>
</template>

<style scoped>
.ai-wake-fab {
  position: fixed;
  right: 24px;
  bottom: 24px;
  z-index: 75;
  display: inline-flex;
  align-items: center;
  gap: 10px;
  padding: 7px 15px 7px 7px;
  border-radius: 999px;
  border: 1px solid rgba(15, 23, 42, 0.14);
  background: rgba(255, 255, 255, 0.94);
  color: #0f172a;
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.16);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  cursor: pointer;
  font-family: inherit;
  font-size: 13px;
  font-weight: 600;
  transition: transform 0.24s cubic-bezier(0.22, 1, 0.36, 1), box-shadow 0.24s ease, border-color 0.24s ease;
}

.ai-wake-fab:hover {
  transform: translateY(-3px);
  border-color: rgba(15, 23, 42, 0.32);
  box-shadow: 0 16px 38px rgba(15, 23, 42, 0.22);
}

.ai-wake-fab__orb {
  position: relative;
  width: 38px;
  height: 38px;
  border-radius: 50%;
  background: radial-gradient(circle at 32% 28%, #262934 0%, #0a0b0f 65%, #030305 100%);
  box-shadow: inset 0 1px 2px rgba(255, 255, 255, 0.16), 0 4px 10px rgba(0, 0, 0, 0.24);
  flex-shrink: 0;
}

.ai-wake-fab__eye {
  position: absolute;
  top: 11px;
  width: 4.5px;
  height: 11px;
  border-radius: 99px;
  background: #ffffff;
  transform: rotate(-10deg);
  transition: transform 0.25s ease;
}

.ai-wake-fab__eye--l {
  left: 14px;
}

.ai-wake-fab__eye--r {
  left: 22px;
  height: 10px;
}

.ai-wake-fab:hover .ai-wake-fab__eye {
  transform: rotate(0deg) scaleY(1.08);
}

.ai-wake-fab__label {
  white-space: nowrap;
}

.ai-fab-enter-active,
.ai-fab-leave-active {
  transition: opacity 0.25s ease, transform 0.28s cubic-bezier(0.22, 1, 0.36, 1);
}

.ai-fab-enter-from,
.ai-fab-leave-to {
  opacity: 0;
  transform: translateY(14px) scale(0.92);
}

@media (max-width: 767px) {
  .ai-wake-fab {
    right: 14px;
    bottom: 16px;
    padding: 6px 12px 6px 6px;
    gap: 8px;
    font-size: 12px;
  }

  .ai-wake-fab__orb {
    width: 34px;
    height: 34px;
  }

  .ai-wake-fab__eye {
    top: 9.5px;
    width: 4px;
    height: 10px;
  }

  .ai-wake-fab__eye--l {
    left: 12.5px;
  }

  .ai-wake-fab__eye--r {
    left: 19.5px;
    height: 9px;
  }
}
</style>
