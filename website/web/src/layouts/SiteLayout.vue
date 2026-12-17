<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import SiteHeader from '@/components/SiteHeader.vue'
import SiteFooter from '@/components/SiteFooter.vue'
import ConsultDialog from '@/components/ConsultDialog.vue'
import VideoModal from '@/components/VideoModal.vue'
import AiWakeFab from '@/components/AiWakeFab.vue'
import { ApiError } from '@/api/http'
import { isDraftPreviewMode, syncPreviewModeFromUrl } from '@/composables/previewMode'
import { usePublicAiConfig } from '@/composables/useAiConfig'
import { getCachedSiteStrict } from '@/composables/usePageHero'
import { useRealtimeSync } from '@/composables/useRealtimeSync'
import type { SiteConfig } from '@/data/types'

const route = useRoute()
const config = ref<SiteConfig | null>(null)
const notice = ref('')
const draftBadgeVisible = computed(() => route.query.preview === 'draft' || isDraftPreviewMode())
const { aiConfig, aiConfigLoaded, loadPublicAiConfig } = usePublicAiConfig()
const isModeAFullscreenAi = computed(() => {
  if (route.path !== '/') return false
  if (route.query.mode === 'browse') return false
  if (!aiConfigLoaded.value) return true
  return Boolean(aiConfig.value?.enabled && aiConfig.value.defaultMode === 'FULLSCREEN_AI')
})

void loadPublicAiConfig()

syncPreviewModeFromUrl()

let heightObserver: ResizeObserver | null = null
let heightRafId = 0
let lastPostedHeight = 0

let prevHtmlOverscroll = ''
let prevBodyOverscroll = ''
let isZoomedIn = false
let pointerDown = false
let dragMoved = false
let startX = 0
let startY = 0
let lastX = 0
let lastY = 0
let suppressClickUntil = 0

function isEditableTarget(target: EventTarget | null): boolean {
  if (!(target instanceof Element)) return false
  if (['INPUT', 'TEXTAREA', 'SELECT', 'OPTION'].includes(target.tagName)) return true
  return Boolean(target.closest('[contenteditable="true"], [contenteditable=""]'))
}

function endPointerPan(withSuppressClick: boolean) {
  if (!pointerDown) return
  if (withSuppressClick && dragMoved) {
    suppressClickUntil = Date.now() + 200
  }
  pointerDown = false
  dragMoved = false
  document.documentElement.style.cursor = isZoomedIn ? 'grab' : ''
  if (document.body) {
    document.body.style.userSelect = ''
  }
}

function onParentMessage(e: MessageEvent) {
  if (!e.data || typeof e.data !== 'object') return
  if (e.data.type === 'cms-preview:zoom-state') {
    isZoomedIn = Boolean(e.data.zoomed)
    if (!dragMoved) {
      document.documentElement.style.cursor = isZoomedIn ? 'grab' : ''
    }
  }
}

function onPreviewMouseDown(e: MouseEvent) {
  const canDrag = (e.button === 0 && isZoomedIn) || e.button === 1
  if (!canDrag || isEditableTarget(e.target)) return
  if (e.button === 1) {
    e.preventDefault()
  }
  pointerDown = true
  dragMoved = false
  startX = e.screenX
  startY = e.screenY
  lastX = e.screenX
  lastY = e.screenY
}

function onPreviewMouseMove(e: MouseEvent) {
  if (!pointerDown) return
  if (!(e.buttons & 1) && !(e.buttons & 4)) {
    endPointerPan(false)
    return
  }
  const dx = e.screenX - lastX
  const dy = e.screenY - lastY
  if (!dragMoved && Math.hypot(e.screenX - startX, e.screenY - startY) >= 6) {
    dragMoved = true
    document.documentElement.style.cursor = 'grabbing'
    if (document.body) {
      document.body.style.userSelect = 'none'
    }
  }
  if (dragMoved) {
    lastX = e.screenX
    lastY = e.screenY
    if (dx !== 0 || dy !== 0) {
      window.parent.postMessage({ type: 'cms-preview:pan-delta', dx, dy }, '*')
    }
  }
}

function onPreviewMouseUp() {
  endPointerPan(true)
}

function onPreviewWindowBlur() {
  endPointerPan(false)
}

function onPreviewClickCapture(e: MouseEvent) {
  if (Date.now() < suppressClickUntil) {
    e.preventDefault()
    e.stopPropagation()
  }
}

function onPreviewWheel(e: WheelEvent) {
  if (e.ctrlKey || e.metaKey) {
    e.preventDefault()
    window.parent.postMessage({ type: 'cms-preview:wheel-zoom', deltaY: e.deltaY }, '*')
  }
}

function postPreviewHeight() {
  if (typeof window === 'undefined' || window.self === window.top) return
  const height = Math.max(
    document.documentElement.scrollHeight,
    document.body?.scrollHeight || 0,
  )
  if (height > 0 && Math.abs(height - lastPostedHeight) >= 2) {
    lastPostedHeight = height
    window.parent.postMessage({ type: 'cms-preview:height', height }, '*')
  }
}

function schedulePreviewHeightPost() {
  if (heightRafId || typeof window === 'undefined') return
  heightRafId = window.requestAnimationFrame(() => {
    heightRafId = 0
    postPreviewHeight()
  })
}

function notifyStudioRoute(type: 'cms-preview:route' | 'cms-preview:ready' = 'cms-preview:route') {
  if (typeof window === 'undefined' || window.self === window.top) return
  window.parent.postMessage({ type, path: route.path }, '*')
}

async function loadSite(force = false) {
  notice.value = ''
  try {
    config.value = await getCachedSiteStrict(force, force)
  } catch (error) {
    notice.value =
      error instanceof ApiError && error.code === 'NOT_FOUND'
        ? '站点内容尚未发布，请管理员在后台完成「全站设置」并发布。'
        : '站点信息加载失败，请稍后刷新重试。'
  }
}

useRealtimeSync(['siteConfigVersion'], () => {
  void loadSite(true)
  void loadPublicAiConfig(true)
})

watch(
  () => [route.path, route.query.preview],
  () => {
    syncPreviewModeFromUrl()
    notifyStudioRoute('cms-preview:route')
    schedulePreviewHeightPost()
  },
)

onMounted(() => {
  syncPreviewModeFromUrl()
  notifyStudioRoute('cms-preview:route')
  notifyStudioRoute('cms-preview:ready')
  void loadSite(false)
  void loadPublicAiConfig()
  if (typeof window !== 'undefined' && window.self !== window.top) {
    prevHtmlOverscroll = document.documentElement.style.overscrollBehavior
    document.documentElement.style.overscrollBehavior = 'contain'
    if (document.body) {
      prevBodyOverscroll = document.body.style.overscrollBehavior
      document.body.style.overscrollBehavior = 'contain'
    }
    window.addEventListener('message', onParentMessage)
    window.addEventListener('mousedown', onPreviewMouseDown, true)
    window.addEventListener('mousemove', onPreviewMouseMove)
    window.addEventListener('mouseup', onPreviewMouseUp)
    window.addEventListener('blur', onPreviewWindowBlur)
    window.addEventListener('click', onPreviewClickCapture, true)
    window.addEventListener('wheel', onPreviewWheel, { passive: false })

    postPreviewHeight()
    if (typeof ResizeObserver !== 'undefined') {
      heightObserver = new ResizeObserver(() => {
        schedulePreviewHeightPost()
      })
      heightObserver.observe(document.documentElement)
      if (document.body) {
        heightObserver.observe(document.body)
      }
    }
  }
})

onBeforeUnmount(() => {
  if (typeof window !== 'undefined' && window.self !== window.top) {
    window.removeEventListener('message', onParentMessage)
    window.removeEventListener('mousedown', onPreviewMouseDown, true)
    window.removeEventListener('mousemove', onPreviewMouseMove)
    window.removeEventListener('mouseup', onPreviewMouseUp)
    window.removeEventListener('blur', onPreviewWindowBlur)
    window.removeEventListener('click', onPreviewClickCapture, true)
    window.removeEventListener('wheel', onPreviewWheel)
    document.documentElement.style.overscrollBehavior = prevHtmlOverscroll
    document.documentElement.style.cursor = ''
    if (document.body) {
      document.body.style.overscrollBehavior = prevBodyOverscroll
      document.body.style.userSelect = ''
    }
  }
  if (heightObserver) {
    heightObserver.disconnect()
    heightObserver = null
  }
  if (heightRafId && typeof window !== 'undefined') {
    window.cancelAnimationFrame(heightRafId)
    heightRafId = 0
  }
})
</script>

<template>
  <div class="site">
    <a class="skip-link" href="#main">跳到主要内容</a>

    <SiteHeader
      v-if="config && !isModeAFullscreenAi"
      :site-name="config.siteName"
      :nav="config.nav"
      :logo-url="config.logoUrl"
      :logo-alt="config.logoAlt"
      :mega-columns="config.megaColumns"
      :mega-cta="config.megaCta"
    />

    <main id="main" class="site__main" tabindex="-1">
      <div v-if="notice" class="container notice" role="status">
        <span>{{ notice }}</span>
        <button type="button" class="notice__retry" @click="loadSite(true)">重试</button>
      </div>
      <RouterView v-slot="{ Component }">
        <Transition name="page" mode="out-in">
          <component :is="Component" :key="route.path" />
        </Transition>
      </RouterView>
    </main>

    <SiteFooter v-if="config && !isModeAFullscreenAi" :config="config" />

    <!-- 居中预约产品展示弹窗 + 视频播放弹窗 + 悬浮唤醒 AI 按钮 -->
    <ConsultDialog />
    <VideoModal />
    <AiWakeFab />

    <div v-if="draftBadgeVisible" class="draft-float-pill" role="status">
      <span class="draft-float-pill__dot"></span>
      <span>草稿预演中 · 留资提交已拦截</span>
    </div>
  </div>
</template>

<style scoped>
.site {
  display: flex;
  flex-direction: column;
  min-height: 100dvh;
}

.site__main {
  flex: 1;
  outline: none;
}

.notice {
  margin-top: 16px;
  padding: 12px 16px;
  border: 1px solid #f0e0bd;
  background: #fdf6e3;
  border-radius: 8px;
  color: #8a6d1f;
  font-size: 14px;
  line-height: 1.7;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.notice__retry {
  padding: 4px 12px;
  border-radius: 6px;
  border: 1px solid #d8be82;
  background: #fff;
  color: #8a6d1f;
  font-size: 12.5px;
  cursor: pointer;
}

.draft-float-pill {
  position: fixed;
  left: 16px;
  bottom: 16px;
  z-index: 85;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 12px;
  border-radius: 999px;
  background: rgba(15, 23, 42, 0.9);
  color: #fde68a;
  font-size: 12px;
  font-weight: 600;
  border: 1px solid rgba(251, 191, 36, 0.4);
  box-shadow: 0 8px 20px rgba(0, 0, 0, 0.22);
  pointer-events: none;
}

.draft-float-pill__dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #f59e0b;
}
</style>
