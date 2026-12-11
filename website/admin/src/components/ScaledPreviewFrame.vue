<template>
  <div
    class="scaled-preview"
    :class="{
      'is-mobile': viewport === 'mobile',
      'is-tablet': viewport === 'tablet',
      'is-auto': viewport === 'auto',
    }"
  >
    <div v-if="showToolbar" class="scaled-toolbar">
      <div class="scaled-toolbar__group">
        <button
          type="button"
          class="scaled-btn"
          :disabled="userZoom <= MIN_ZOOM"
          title="缩小 (-25%)"
          @click="zoomOut"
        >
          −
        </button>
        <span class="scaled-zoom-badge" :title="`当前缩放 ${zoomPercent}%（支持 Ctrl + 滚轮缩放）`">
          {{ zoomPercent }}%
        </span>
        <button
          type="button"
          class="scaled-btn"
          :disabled="userZoom >= MAX_ZOOM"
          title="放大 (+25%)"
          @click="zoomIn"
        >
          +
        </button>
        <button
          type="button"
          class="scaled-btn scaled-btn--reset"
          :disabled="isDefaultTransform"
          title="重置缩放与位置"
          @click="resetZoom"
        >
          重置
        </button>
      </div>

      <span class="scaled-toolbar__hint">直接点击交互 · 放大后按住拖动视图</span>
    </div>

    <div
      ref="stageRef"
      class="scaled-stage"
      :class="{
        'is-mobile': viewport === 'mobile',
        'is-tablet': viewport === 'tablet',
        'is-auto': viewport === 'auto',
        'is-zoomed': userZoom > 1,
        'is-dragging': isDragging,
      }"
      @mousedown="onStageMouseDown"
      @wheel="onStageWheel"
    >
      <div class="scaled-stage__canvas" :style="canvasTransformStyle">
        <div
          class="scaled-stage__frame"
          :class="{
            'is-mobile': viewport === 'mobile',
            'is-tablet': viewport === 'tablet',
            'is-auto': viewport === 'auto',
          }"
        >
          <iframe
            ref="iframeRef"
            :src="src"
            class="scaled-stage__iframe"
            :title="title"
            :style="iframeStyle"
            @load="onIframeLoad"
          ></iframe>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'

const MIN_ZOOM = 0.5
const MAX_ZOOM = 2.5
const ZOOM_STEP = 0.25

const props = withDefaults(
  defineProps<{
    src: string
    viewport: 'desktop' | 'mobile' | 'tablet' | 'auto'
    title?: string
    desktopWidth?: number
    tabletWidth?: number
    mobileWidth?: number
    showToolbar?: boolean
    expandToDocumentHeight?: boolean
  }>(),
  {
    title: '同屏实景草稿预览',
    desktopWidth: 1440,
    tabletWidth: 820,
    mobileWidth: 390,
    showToolbar: true,
    expandToDocumentHeight: false,
  },
)

const emit = defineEmits<{
  load: []
}>()

const stageRef = ref<HTMLElement | null>(null)
const iframeRef = ref<HTMLIFrameElement | null>(null)
const stageWidth = ref(640)
const stageHeight = ref(720)
const reportedDocHeight = ref(0)

const userZoom = ref(1)
const panX = ref(0)
const panY = ref(0)
const isDragging = ref(false)

let observer: ResizeObserver | null = null
let dragStartX = 0
let dragStartY = 0
let dragOriginPanX = 0
let dragOriginPanY = 0

function updateSize() {
  if (!stageRef.value) return
  stageWidth.value = stageRef.value.clientWidth || 640
  stageHeight.value = stageRef.value.clientHeight || 720
}

function postToIframe(message: unknown, targetOrigin = '*') {
  try {
    iframeRef.value?.contentWindow?.postMessage(message, targetOrigin)
  } catch {
    // 忽略跨域沙箱异常
  }
}

function syncZoomState() {
  postToIframe({ type: 'cms-preview:zoom-state', zoomed: userZoom.value > 1 })
}

function onIframeLoad() {
  syncZoomState()
  emit('load')
}

const targetWidth = computed(() => {
  if (props.viewport === 'mobile') return props.mobileWidth
  if (props.viewport === 'tablet') return props.tabletWidth
  if (props.viewport === 'auto') return Math.max(320, Math.round(stageWidth.value))
  return props.desktopWidth
})

const frameBorderPx = computed(() => {
  if (props.viewport === 'mobile') return 12
  if (props.viewport === 'tablet') return 8
  return 0
})

const stagePadTop = computed(() => {
  if (props.viewport === 'auto') return 0
  if (props.viewport === 'mobile' || props.viewport === 'tablet') return 12
  return 8
})

const baseFitScale = computed(() => {
  if (props.viewport === 'auto') return 1
  if (props.viewport === 'mobile') {
    const availW = Math.max(240, stageWidth.value - 24)
    return Math.min(1, availW / (props.mobileWidth + frameBorderPx.value))
  }
  if (props.viewport === 'tablet') {
    const availW = Math.max(320, stageWidth.value - 24)
    return Math.min(1, availW / (props.tabletWidth + frameBorderPx.value))
  }
  const availW = Math.max(320, stageWidth.value - 16)
  return Math.min(1, availW / props.desktopWidth)
})

const effectiveScale = computed(() => baseFitScale.value * userZoom.value)
const zoomPercent = computed(() => Math.round(userZoom.value * 100))

const targetHeight = computed(() => {
  const s = baseFitScale.value || 1
  const availH = Math.max(420, stageHeight.value - stagePadTop.value * 2)
  const fitHeight = Math.max(640, Math.round(availH / s))
  if (!props.expandToDocumentHeight || reportedDocHeight.value <= 0) {
    return fitHeight
  }
  return Math.max(fitHeight, reportedDocHeight.value)
})

const scaledWidth = computed(() => (targetWidth.value + frameBorderPx.value) * effectiveScale.value)
const scaledHeight = computed(() => (targetHeight.value + frameBorderPx.value) * effectiveScale.value)

const baseOffsetX = computed(() => {
  if (scaledWidth.value < stageWidth.value) {
    return Math.round((stageWidth.value - scaledWidth.value) / 2)
  }
  return 0
})

const baseOffsetY = computed(() => stagePadTop.value)

function getPanBounds() {
  const w = stageWidth.value
  const h = stageHeight.value
  const sw = scaledWidth.value
  const sh = scaledHeight.value
  const padY = baseOffsetY.value

  const minRenderX = sw > w ? w - sw - 16 : 0
  const maxRenderX = sw > w ? 16 : Math.max(0, w - sw)
  const minRenderY = sh > h ? h - sh - 16 : padY
  const maxRenderY = sh > h ? 16 : Math.max(padY, h - sh)

  return {
    minPanX: minRenderX - baseOffsetX.value,
    maxPanX: maxRenderX - baseOffsetX.value,
    minPanY: minRenderY - baseOffsetY.value,
    maxPanY: maxRenderY - baseOffsetY.value,
  }
}

function clampPan() {
  const { minPanX, maxPanX, minPanY, maxPanY } = getPanBounds()
  panX.value = Math.min(maxPanX, Math.max(minPanX, panX.value))
  panY.value = Math.min(maxPanY, Math.max(minPanY, panY.value))
}

function applyZoom(nextZoom: number, focalX?: number, focalY?: number) {
  const clamped = Math.round(Math.min(MAX_ZOOM, Math.max(MIN_ZOOM, nextZoom)) * 100) / 100
  if (clamped === userZoom.value) return

  const oldScale = effectiveScale.value
  const oldRenderX = baseOffsetX.value + panX.value
  const oldRenderY = baseOffsetY.value + panY.value

  const px = focalX ?? stageWidth.value / 2
  const py = focalY ?? Math.min(stageHeight.value / 2, 320)

  const logicalX = (px - oldRenderX) / (oldScale || 1)
  const logicalY = (py - oldRenderY) / (oldScale || 1)

  userZoom.value = clamped

  const newScale = effectiveScale.value
  const targetRenderX = px - logicalX * newScale
  const targetRenderY = py - logicalY * newScale

  panX.value = targetRenderX - baseOffsetX.value
  panY.value = targetRenderY - baseOffsetY.value
  clampPan()
}

function zoomByWheelDelta(deltaY: number, focalX?: number, focalY?: number) {
  const rawDelta = -deltaY * 0.0015
  const step = Math.max(-0.2, Math.min(0.2, rawDelta || (deltaY < 0 ? 0.1 : -0.1)))
  applyZoom(userZoom.value + step, focalX, focalY)
}

function zoomIn() {
  applyZoom(userZoom.value + ZOOM_STEP)
}

function zoomOut() {
  applyZoom(userZoom.value - ZOOM_STEP)
}

function resetZoom() {
  userZoom.value = 1
  panX.value = 0
  panY.value = 0
  syncZoomState()
}

const isDefaultTransform = computed(
  () => userZoom.value === 1 && panX.value === 0 && panY.value === 0,
)

function onStageWheel(event: WheelEvent) {
  if (event.ctrlKey || event.metaKey) {
    event.preventDefault()
    const rect = stageRef.value?.getBoundingClientRect()
    const fx = rect ? event.clientX - rect.left : undefined
    const fy = rect ? event.clientY - rect.top : undefined
    zoomByWheelDelta(event.deltaY, fx, fy)
    return
  }
  if (userZoom.value > 1) {
    const { minPanX, maxPanX, minPanY, maxPanY } = getPanBounds()
    const nextPanX = Math.min(maxPanX, Math.max(minPanX, panX.value - event.deltaX))
    const nextPanY = Math.min(maxPanY, Math.max(minPanY, panY.value - event.deltaY))
    if (nextPanX !== panX.value || nextPanY !== panY.value) {
      event.preventDefault()
      panX.value = nextPanX
      panY.value = nextPanY
    }
  }
}

function onStageMouseDown(event: MouseEvent) {
  if (userZoom.value <= 1) return
  if (event.button !== 0 && event.button !== 1) return
  if (event.target === iframeRef.value) return
  event.preventDefault()
  isDragging.value = true
  dragStartX = event.clientX
  dragStartY = event.clientY
  dragOriginPanX = panX.value
  dragOriginPanY = panY.value
  window.addEventListener('mousemove', onDragMove)
  window.addEventListener('mouseup', onDragEnd)
  window.addEventListener('blur', onDragEnd)
}

function onDragMove(event: MouseEvent) {
  if (!isDragging.value) return
  panX.value = dragOriginPanX + (event.clientX - dragStartX)
  panY.value = dragOriginPanY + (event.clientY - dragStartY)
  clampPan()
}

function onDragEnd() {
  if (!isDragging.value) return
  isDragging.value = false
  window.removeEventListener('mousemove', onDragMove)
  window.removeEventListener('mouseup', onDragEnd)
  window.removeEventListener('blur', onDragEnd)
}

function onWindowMessage(event: MessageEvent) {
  if (event.source !== iframeRef.value?.contentWindow) return
  if (!event.data || typeof event.data !== 'object') return

  const type = event.data.type
  if (type === 'cms-preview:pan-delta') {
    const dx = Number(event.data.dx)
    const dy = Number(event.data.dy)
    if (Number.isFinite(dx) && Number.isFinite(dy)) {
      panX.value += dx
      panY.value += dy
      clampPan()
    }
    return
  }

  if (type === 'cms-preview:wheel-zoom') {
    const deltaY = Number(event.data.deltaY)
    if (Number.isFinite(deltaY) && deltaY !== 0) {
      zoomByWheelDelta(deltaY)
    }
    return
  }

  if (type === 'cms-preview:ready' || type === 'cms-preview:route') {
    syncZoomState()
    return
  }

  if (type === 'cms-preview:height') {
    const raw = Number(event.data.height)
    if (!Number.isFinite(raw) || raw <= 0) return
    const clamped = Math.min(Math.max(Math.round(raw), 900), 12000)
    if (Math.abs(clamped - reportedDocHeight.value) >= 8) {
      reportedDocHeight.value = clamped
    }
  }
}

const canvasTransformStyle = computed(() => {
  const x = Math.round(baseOffsetX.value + panX.value)
  const y = Math.round(baseOffsetY.value + panY.value)
  return {
    transform: `translate(${x}px, ${y}px) scale(${effectiveScale.value})`,
    transformOrigin: '0 0',
  }
})

const iframeStyle = computed(() => ({
  width: `${targetWidth.value}px`,
  height: `${targetHeight.value}px`,
}))

watch(userZoom, () => {
  syncZoomState()
})

watch(
  () => props.viewport,
  () => {
    panX.value = 0
    panY.value = 0
    clampPan()
  },
)

watch(
  () => props.src,
  () => {
    reportedDocHeight.value = 0
  },
)

watch([stageWidth, stageHeight, reportedDocHeight, effectiveScale], () => {
  clampPan()
})

onMounted(() => {
  updateSize()
  window.addEventListener('message', onWindowMessage)
  if (typeof ResizeObserver !== 'undefined' && stageRef.value) {
    observer = new ResizeObserver(updateSize)
    observer.observe(stageRef.value)
  } else {
    window.addEventListener('resize', updateSize)
  }
})

onBeforeUnmount(() => {
  onDragEnd()
  observer?.disconnect()
  window.removeEventListener('resize', updateSize)
  window.removeEventListener('message', onWindowMessage)
})

defineExpose({
  iframeEl: iframeRef,
  getContentWindow(): Window | null {
    return iframeRef.value?.contentWindow ?? null
  },
  postMessage: postToIframe,
  resetZoom,
})
</script>

<style scoped>
.scaled-preview {
  flex: 1;
  min-height: 0;
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  overscroll-behavior: contain;
  background: #e2e8f0;
}

.scaled-preview.is-mobile,
.scaled-preview.is-tablet {
  background: #cbd5e1;
}

.scaled-toolbar {
  flex: none;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
  padding: 6px 10px;
  background: #f1f5f9;
  border-bottom: 1px solid #cbd5e1;
  user-select: none;
}

.scaled-toolbar__group {
  display: flex;
  align-items: center;
  gap: 4px;
}

.scaled-toolbar__hint {
  font-size: 11.5px;
  color: #64748b;
  white-space: nowrap;
}

.scaled-btn {
  min-width: 26px;
  height: 24px;
  padding: 0 7px;
  border: 1px solid #cbd5e1;
  border-radius: 5px;
  background: #ffffff;
  color: #334155;
  font-size: 13px;
  font-weight: 600;
  line-height: 1;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: background-color 0.15s, border-color 0.15s, color 0.15s;
}

.scaled-btn:hover:not(:disabled) {
  border-color: #2563eb;
  color: #1d4ed8;
  background: #eff6ff;
}

.scaled-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.scaled-btn--reset {
  font-size: 11.5px;
  font-weight: 500;
  margin-left: 2px;
}

.scaled-zoom-badge {
  min-width: 44px;
  height: 24px;
  padding: 0 6px;
  border-radius: 5px;
  background: #e2e8f0;
  color: #0f172a;
  font-size: 11.5px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.scaled-stage {
  flex: 1;
  min-height: 0;
  width: 100%;
  height: 100%;
  overflow: hidden;
  overscroll-behavior: contain;
  position: relative;
  background: #e2e8f0;
  box-sizing: border-box;
}

.scaled-stage.is-zoomed {
  cursor: grab;
}

.scaled-stage.is-dragging {
  cursor: grabbing;
}

.scaled-stage.is-mobile,
.scaled-stage.is-tablet {
  background: #cbd5e1;
}

.scaled-stage.is-auto {
  background: #ffffff;
}

.scaled-stage__canvas {
  position: absolute;
  top: 0;
  left: 0;
  will-change: transform;
}

.scaled-stage__frame {
  display: inline-block;
  overflow: hidden;
  border-radius: 10px;
  background: #ffffff;
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.14);
}

.scaled-stage__frame.is-auto {
  border-radius: 0;
  box-shadow: none;
}

.scaled-stage__frame.is-tablet {
  border-radius: 14px;
  border: 4px solid #334155;
  box-shadow: 0 16px 40px rgba(15, 23, 42, 0.18);
}

.scaled-stage__frame.is-mobile {
  border-radius: 20px;
  border: 6px solid #1e293b;
  box-shadow: 0 16px 40px rgba(15, 23, 42, 0.2);
}

.scaled-stage__iframe {
  display: block;
  border: 0;
  background: #ffffff;
}
</style>
