<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import ArticleBody from '../../../shared/ArticleBody.vue'
import type { MediaItem } from '@/api/content'
import { sanitizePreviewHtml } from '@/utils/format'

const props = defineProps<{ modelValue: string }>()
const emit = defineEmits<{
  (e: 'update:modelValue', value: string): void
  (e: 'pick-media', kind: 'IMAGE' | 'VIDEO', cb: (media: MediaItem) => void): void
}>()

const BASE = import.meta.env?.VITE_API_BASE ?? ''
const QUICK_WIDTHS = [25, 40, 50, 65, 75, 100]

const mode = ref<'visual' | 'split' | 'code'>('visual')
const canvasRef = ref<HTMLElement | null>(null)
const canvasWrapRef = ref<HTMLElement | null>(null)
const codeTextareaRef = ref<HTMLTextAreaElement | null>(null)

let lastEmittedHtml = ''
let savedRange: Range | null = null
let resizeState: { startX: number; startWidth: number; canvasWidth: number } | null = null

const selectedEl = ref<HTMLElement | null>(null)
const handleStyle = ref<Record<string, string> | null>(null)
const inspector = reactive({
  widthNum: 75,
  unit: '%' as '%' | 'px',
  align: 'center' as 'left' | 'center' | 'right',
  caption: '',
  kind: 'IMAGE' as 'IMAGE' | 'VIDEO',
})

const previewHtml = computed(() => sanitizePreviewHtml(props.modelValue))
const widthMin = computed(() => (inspector.unit === '%' ? 15 : 120))
const widthMax = computed(() => (inspector.unit === '%' ? 100 : 1000))

function adminMediaUrl(id: string | number) {
  return `${BASE}/api/admin/media/${id}/file`
}

function normalizeWidth(raw?: string | null): { num: number; unit: '%' | 'px'; str: string } | null {
  if (!raw) return null
  const v = raw.trim().toLowerCase()
  const pct = v.match(/^(\d{1,3})%$/)
  if (pct) {
    const num = Math.max(15, Math.min(100, Number(pct[1])))
    return { num, unit: '%', str: `${num}%` }
  }
  const px = v.match(/^(\d{2,4})(?:px)?$/)
  if (px) {
    const num = Math.max(120, Math.min(1000, Number(px[1])))
    return { num, unit: 'px', str: `${num}px` }
  }
  return null
}

function hydrateHtmlForVisual(raw: string): string {
  if (!raw || !raw.trim()) return ''
  const doc = new DOMParser().parseFromString(raw, 'text/html')
  doc.body.querySelectorAll('img, video').forEach((node) => {
    const el = node as HTMLElement
    let id = (el.getAttribute('data-media-id') || '').trim()
    if (!/^\d+$/.test(id)) {
      const m = (el.getAttribute('src') || '').trim().match(/\/api\/(?:public|admin)\/media\/(\d+)/)
      if (m?.[1]) id = m[1]
    }
    if (/^\d+$/.test(id)) {
      el.setAttribute('data-media-id', id)
      el.setAttribute('src', adminMediaUrl(id))
    }
    if (el.tagName === 'VIDEO') {
      el.setAttribute('controls', '')
      el.setAttribute('playsinline', '')
      if (!el.getAttribute('preload')) el.setAttribute('preload', 'metadata')
    }
    const fig = el.closest('figure') as HTMLElement | null
    const w = normalizeWidth(fig?.getAttribute('data-width') || el.getAttribute('data-width') || el.getAttribute('width'))
    if (fig) {
      if (w) {
        fig.setAttribute('data-width', w.str)
        fig.style.width = w.str
        el.style.width = '100%'
      }
      const align = fig.getAttribute('data-align') || el.getAttribute('data-align')
      if (align === 'left' || align === 'center' || align === 'right') fig.setAttribute('data-align', align)
    } else if (w) {
      el.setAttribute('data-width', w.str)
      el.style.width = w.str
    }
  })
  return doc.body.innerHTML
}

function serializeFromVisual(): string {
  const root = canvasRef.value
  if (!root) return props.modelValue
  const clone = root.cloneNode(true) as HTMLElement
  clone.querySelectorAll('.rme-resize-handle').forEach((n) => n.remove())
  clone.querySelectorAll('*').forEach((node) => {
    const el = node as HTMLElement
    el.classList.remove('is-media-selected')
    if (!el.getAttribute('class')?.trim()) el.removeAttribute('class')
    el.removeAttribute('contenteditable')
    el.removeAttribute('style')
    if (el.tagName === 'IMG' || el.tagName === 'VIDEO') {
      let id = (el.getAttribute('data-media-id') || '').trim()
      if (!/^\d+$/.test(id)) {
        const m = (el.getAttribute('src') || '').trim().match(/\/api\/(?:public|admin)\/media\/(\d+)/)
        if (m?.[1]) id = m[1]
      }
      if (/^\d+$/.test(id)) {
        el.setAttribute('data-media-id', id)
        el.setAttribute('src', `/api/public/media/${id}`)
      }
    }
  })
  return clone.innerHTML
}

function emitFromVisual() {
  const html = serializeFromVisual()
  lastEmittedHtml = html
  emit('update:modelValue', html)
}

function syncVisualFromProp(val: string) {
  if (!canvasRef.value) return
  clearSelection()
  canvasRef.value.innerHTML = hydrateHtmlForVisual(val)
}

function saveCurrentSelection() {
  const sel = window.getSelection()
  if (sel && sel.rangeCount > 0 && canvasRef.value?.contains(sel.anchorNode)) {
    savedRange = sel.getRangeAt(0).cloneRange()
  }
}

function getMediaTarget(el: HTMLElement | null): HTMLElement | null {
  if (!el || !canvasRef.value?.contains(el)) return null
  const fig = el.closest('figure') as HTMLElement | null
  if (fig && canvasRef.value.contains(fig)) return fig
  if (el.tagName === 'IMG' || el.tagName === 'VIDEO') return el
  return null
}

function updateHandlePosition() {
  const el = selectedEl.value
  const wrap = canvasWrapRef.value
  if (!el || !wrap || !canvasRef.value?.contains(el)) {
    handleStyle.value = null
    return
  }
  const er = el.getBoundingClientRect()
  const wr = wrap.getBoundingClientRect()
  const top = er.top - wr.top + er.height / 2 - 20
  const left = er.right - wr.left - 5
  if (top < -12 || top > wr.height - 8) {
    handleStyle.value = null
    return
  }
  handleStyle.value = { top: `${Math.max(4, top)}px`, left: `${Math.max(4, left)}px` }
}

function selectMediaBlock(target: HTMLElement) {
  if (selectedEl.value && selectedEl.value !== target) {
    selectedEl.value.classList.remove('is-media-selected')
  }
  selectedEl.value = target
  target.classList.add('is-media-selected')
  const inner = target.tagName === 'FIGURE' ? (target.querySelector('img, video') as HTMLElement | null) : target
  inspector.kind = inner?.tagName === 'VIDEO' ? 'VIDEO' : 'IMAGE'
  const w = normalizeWidth(target.getAttribute('data-width') || inner?.getAttribute('data-width'))
  if (w) {
    inspector.widthNum = w.num
    inspector.unit = w.unit
  } else {
    inspector.widthNum = 100
    inspector.unit = '%'
  }
  const align = target.getAttribute('data-align') || inner?.getAttribute('data-align') || 'center'
  inspector.align = align === 'left' || align === 'right' ? align : 'center'
  inspector.caption = target.tagName === 'FIGURE' ? (target.querySelector('figcaption')?.textContent ?? '') : ''
  nextTick(updateHandlePosition)
}

function clearSelection() {
  if (selectedEl.value) selectedEl.value.classList.remove('is-media-selected')
  selectedEl.value = null
  handleStyle.value = null
}

function applyWidth(num: number, unit: '%' | 'px' = inspector.unit) {
  const target = selectedEl.value
  if (!target) return
  const clamped = unit === '%' ? Math.max(15, Math.min(100, Math.round(num))) : Math.max(120, Math.min(1000, Math.round(num)))
  inspector.unit = unit
  inspector.widthNum = clamped
  const val = `${clamped}${unit}`
  target.setAttribute('data-width', val)
  target.style.width = val
  const inner = target.tagName === 'FIGURE' ? (target.querySelector('img, video') as HTMLElement | null) : null
  if (inner) {
    inner.setAttribute('data-width', val)
    inner.style.width = '100%'
  }
  emitFromVisual()
  nextTick(updateHandlePosition)
}

function onUnitChange(unit: '%' | 'px') {
  const canvasW = canvasRef.value?.clientWidth || 720
  const converted = unit === 'px' ? Math.round((inspector.widthNum / 100) * canvasW) : Math.round((inspector.widthNum / canvasW) * 100)
  applyWidth(converted, unit)
}

function applyMediaAlign(align: 'left' | 'center' | 'right') {
  const target = selectedEl.value
  if (!target) return
  inspector.align = align
  target.setAttribute('data-align', align)
  const inner = target.tagName === 'FIGURE' ? (target.querySelector('img, video') as HTMLElement | null) : null
  if (inner) inner.setAttribute('data-align', align)
  emitFromVisual()
  nextTick(updateHandlePosition)
}

function applyCaption(text: string) {
  let target = selectedEl.value
  if (!target) return
  const trimmed = text.trim()
  if (target.tagName !== 'FIGURE') {
    if (!trimmed) return
    const fig = document.createElement('figure')
    const w = target.getAttribute('data-width')
    const a = target.getAttribute('data-align')
    if (w) { fig.setAttribute('data-width', w); fig.style.width = w }
    if (a) fig.setAttribute('data-align', a)
    target.replaceWith(fig)
    target.style.width = '100%'
    fig.appendChild(target)
    target = fig
    selectMediaBlock(fig)
  }
  let cap = target.querySelector('figcaption')
  if (!trimmed) {
    cap?.remove()
  } else {
    if (!cap) {
      cap = document.createElement('figcaption')
      target.appendChild(cap)
    }
    cap.textContent = trimmed
  }
  emitFromVisual()
  nextTick(updateHandlePosition)
}

function moveSelected(dir: -1 | 1) {
  const target = selectedEl.value
  if (!target || !target.parentNode) return
  if (dir === -1 && target.previousElementSibling) {
    target.parentNode.insertBefore(target, target.previousElementSibling)
  } else if (dir === 1 && target.nextElementSibling) {
    target.parentNode.insertBefore(target.nextElementSibling, target)
  }
  emitFromVisual()
  nextTick(updateHandlePosition)
}

function replaceSelectedMedia() {
  const target = selectedEl.value
  if (!target) return
  emit('pick-media', inspector.kind, (media) => {
    const inner = target.tagName === 'FIGURE' ? (target.querySelector('img, video') as HTMLElement | null) : target
    if (!inner) return
    inner.setAttribute('data-media-id', String(media.id))
    inner.setAttribute('src', adminMediaUrl(media.id))
    if (inner.tagName === 'IMG') inner.setAttribute('alt', media.originalName.replace(/"/g, ''))
    emitFromVisual()
  })
}

function deleteSelectedMedia() {
  const target = selectedEl.value
  if (!target) return
  target.remove()
  clearSelection()
  emitFromVisual()
}

function startResize(e: MouseEvent) {
  const target = selectedEl.value
  const canvas = canvasRef.value
  if (!target || !canvas) return
  resizeState = {
    startX: e.clientX,
    startWidth: target.getBoundingClientRect().width,
    canvasWidth: Math.max(200, canvas.clientWidth - 40),
  }
  window.addEventListener('mousemove', onResizeMove)
  window.addEventListener('mouseup', onResizeEnd)
}

function onResizeMove(e: MouseEvent) {
  if (!resizeState || !selectedEl.value) return
  const factor = inspector.align === 'center' ? 2 : 1
  const nextPx = resizeState.startWidth + (e.clientX - resizeState.startX) * factor
  const pct = Math.max(15, Math.min(100, Math.round((nextPx / resizeState.canvasWidth) * 100)))
  applyWidth(pct, '%')
}

function onResizeEnd() {
  resizeState = null
  window.removeEventListener('mousemove', onResizeMove)
  window.removeEventListener('mouseup', onResizeEnd)
}

function execCmd(cmd: string, value?: string) {
  canvasRef.value?.focus()
  document.execCommand(cmd, false, value)
  saveCurrentSelection()
  emitFromVisual()
}

function setBlockAlign(align: 'left' | 'center' | 'right') {
  if (selectedEl.value) {
    applyMediaAlign(align)
    return
  }
  const sel = window.getSelection()
  if (!sel || !sel.rangeCount || !canvasRef.value?.contains(sel.anchorNode)) return
  let node: Node | null = sel.anchorNode
  while (node && node !== canvasRef.value) {
    if (node.nodeType === Node.ELEMENT_NODE && /^(P|H2|H3|H4|BLOCKQUOTE|LI|DIV|FIGURE)$/.test((node as HTMLElement).tagName)) {
      ;(node as HTMLElement).setAttribute('data-align', align)
      emitFromVisual()
      return
    }
    node = node.parentNode
  }
}

function insertMedia(kind: 'IMAGE' | 'VIDEO') {
  saveCurrentSelection()
  const rangeToRestore = savedRange?.cloneRange() ?? null
  emit('pick-media', kind, (media) => {
    const safeAlt = media.originalName.replace(/"/g, '')
    if (mode.value === 'code') {
      const publicUrl = `/api/public/media/${media.id}`
      const inner = kind === 'IMAGE'
        ? `<img data-media-id="${media.id}" src="${publicUrl}" alt="${safeAlt}" data-width="75%" data-align="center" />`
        : `<video data-media-id="${media.id}" src="${publicUrl}" controls playsinline preload="metadata" data-width="75%" data-align="center"></video>`
      const snippet = `<figure data-align="center" data-width="75%">${inner}</figure><p><br></p>`
      const ta = codeTextareaRef.value
      const s = ta?.selectionStart ?? props.modelValue.length
      const e = ta?.selectionEnd ?? props.modelValue.length
      const next = props.modelValue.slice(0, s) + snippet + props.modelValue.slice(e)
      lastEmittedHtml = next
      emit('update:modelValue', next)
      return
    }
    const root = canvasRef.value
    if (!root) return
    const fig = document.createElement('figure')
    fig.setAttribute('data-align', 'center')
    fig.setAttribute('data-width', '75%')
    fig.style.width = '75%'
    const mediaEl = document.createElement(kind === 'IMAGE' ? 'img' : 'video')
    mediaEl.setAttribute('data-media-id', String(media.id))
    mediaEl.setAttribute('src', adminMediaUrl(media.id))
    mediaEl.setAttribute('data-width', '75%')
    mediaEl.setAttribute('data-align', 'center')
    mediaEl.style.width = '100%'
    if (kind === 'IMAGE') {
      mediaEl.setAttribute('alt', safeAlt)
    } else {
      mediaEl.setAttribute('controls', '')
      mediaEl.setAttribute('playsinline', '')
      mediaEl.setAttribute('preload', 'metadata')
    }
    fig.appendChild(mediaEl)
    const p = document.createElement('p')
    p.innerHTML = '<br>'
    const frag = document.createDocumentFragment()
    frag.appendChild(fig)
    frag.appendChild(p)

    if (rangeToRestore && root.contains(rangeToRestore.startContainer)) {
      rangeToRestore.deleteContents()
      let block: Node | null = rangeToRestore.startContainer
      while (block && block.parentNode !== root) block = block.parentNode
      if (block && block.nodeType === Node.ELEMENT_NODE && (block as HTMLElement).tagName === 'P') {
        const after = document.createRange()
        after.setStart(rangeToRestore.endContainer, rangeToRestore.endOffset)
        after.setEnd(block, block.childNodes.length)
        const tail = after.extractContents()
        const tailText = (tail.textContent || '').trim()
        if (tailText) {
          p.innerHTML = ''
          p.appendChild(tail)
        }
        ;(block as HTMLElement).after(frag)
        if (!(block.textContent || '').trim() && !(block as HTMLElement).querySelector('img, video')) (block as HTMLElement).remove()
      } else {
        rangeToRestore.insertNode(frag)
      }
    } else if (selectedEl.value && root.contains(selectedEl.value)) {
      selectedEl.value.after(frag)
    } else {
      root.appendChild(frag)
    }
    const sel = window.getSelection()
    if (sel) {
      const r = document.createRange()
      r.setStart(p, 0)
      r.collapse(true)
      sel.removeAllRanges()
      sel.addRange(r)
      savedRange = r.cloneRange()
    }
    selectMediaBlock(fig)
    emitFromVisual()
  })
}

function onCanvasClick(e: MouseEvent) {
  const target = getMediaTarget(e.target as HTMLElement | null)
  if (target) {
    selectMediaBlock(target)
  } else {
    clearSelection()
    saveCurrentSelection()
  }
}

function onCanvasInput() {
  saveCurrentSelection()
  emitFromVisual()
  if (selectedEl.value) nextTick(updateHandlePosition)
}

function onCodeInput(e: Event) {
  const val = (e.target as HTMLTextAreaElement).value
  lastEmittedHtml = val
  emit('update:modelValue', val)
}

watch(
  () => props.modelValue,
  (val) => {
    if (val === lastEmittedHtml) return
    if (mode.value !== 'code') syncVisualFromProp(val || '')
  },
)

watch(mode, async (nextMode, prevMode) => {
  if (nextMode === 'code') {
    if (prevMode !== 'code') emitFromVisual()
    clearSelection()
  } else {
    await nextTick()
    syncVisualFromProp(props.modelValue || '')
  }
})

onMounted(() => {
  if (mode.value !== 'code') syncVisualFromProp(props.modelValue || '')
  window.addEventListener('resize', updateHandlePosition)
})

onBeforeUnmount(() => {
  onResizeEnd()
  window.removeEventListener('resize', updateHandlePosition)
})
</script>

<template>
  <div class="rme">
    <div class="rme-toolbar">
      <div class="rme-toolbar__btns">
        <template v-if="mode !== 'code'">
          <el-button-group size="small">
            <el-button @mousedown.prevent @click="execCmd('formatBlock', 'P')">正文</el-button>
            <el-button @mousedown.prevent @click="execCmd('formatBlock', 'H2')">H2</el-button>
            <el-button @mousedown.prevent @click="execCmd('formatBlock', 'H3')">H3</el-button>
          </el-button-group>
          <el-button-group size="small">
            <el-button @mousedown.prevent @click="execCmd('bold')"><b>B</b></el-button>
            <el-button @mousedown.prevent @click="execCmd('italic')"><i>I</i></el-button>
            <el-button @mousedown.prevent @click="execCmd('formatBlock', 'BLOCKQUOTE')">引用</el-button>
            <el-button @mousedown.prevent @click="execCmd('insertUnorderedList')">UL</el-button>
            <el-button @mousedown.prevent @click="execCmd('insertOrderedList')">OL</el-button>
          </el-button-group>
          <el-button-group size="small">
            <el-button @mousedown.prevent @click="setBlockAlign('left')">左</el-button>
            <el-button @mousedown.prevent @click="setBlockAlign('center')">中</el-button>
            <el-button @mousedown.prevent @click="setBlockAlign('right')">右</el-button>
          </el-button-group>
          <el-button size="small" @mousedown.prevent @click="execCmd('removeFormat')">清除格式</el-button>
        </template>
        <el-button size="small" type="primary" plain @mousedown.prevent @click="insertMedia('IMAGE')">插入图片</el-button>
        <el-button size="small" type="primary" plain @mousedown.prevent @click="insertMedia('VIDEO')">插入视频</el-button>
      </div>
      <el-radio-group v-model="mode" size="small">
        <el-radio-button value="visual">可视化编辑</el-radio-button>
        <el-radio-button value="split">左右分屏预览</el-radio-button>
        <el-radio-button value="code">HTML 源码</el-radio-button>
      </el-radio-group>
    </div>

    <div v-if="mode !== 'code' && selectedEl" class="rme-inspector">
      <div class="rme-inspector__row">
        <span class="rme-inspector__label">快捷宽度</span>
        <el-button-group size="small">
          <el-button
            v-for="w in QUICK_WIDTHS"
            :key="w"
            :type="inspector.unit === '%' && inspector.widthNum === w ? 'primary' : 'default'"
            @click="applyWidth(w, '%')"
          >
            {{ w }}%
          </el-button>
        </el-button-group>
        <el-input-number
          :model-value="inspector.widthNum"
          :min="widthMin"
          :max="widthMax"
          size="small"
          controls-position="right"
          style="width: 96px"
          @update:model-value="(v: number | undefined) => v != null && applyWidth(v)"
        />
        <el-radio-group :model-value="inspector.unit" size="small" @update:model-value="(u: unknown) => onUnitChange(u === 'px' ? 'px' : '%')">
          <el-radio-button value="%">%</el-radio-button>
          <el-radio-button value="px">px</el-radio-button>
        </el-radio-group>
        <input
          type="range"
          class="rme-slider"
          :min="widthMin"
          :max="widthMax"
          :value="inspector.widthNum"
          @input="applyWidth(Number(($event.target as HTMLInputElement).value))"
        />
      </div>
      <div class="rme-inspector__row">
        <span class="rme-inspector__label">对齐</span>
        <el-button-group size="small">
          <el-button :type="inspector.align === 'left' ? 'primary' : 'default'" @click="applyMediaAlign('left')">左对齐</el-button>
          <el-button :type="inspector.align === 'center' ? 'primary' : 'default'" @click="applyMediaAlign('center')">居中</el-button>
          <el-button :type="inspector.align === 'right' ? 'primary' : 'default'" @click="applyMediaAlign('right')">右对齐</el-button>
        </el-button-group>
        <el-input
          v-model="inspector.caption"
          size="small"
          placeholder="图注说明（选填）"
          style="width: 210px"
          @input="(v: string) => applyCaption(v)"
        />
        <el-button-group size="small">
          <el-button @click="moveSelected(-1)">上移</el-button>
          <el-button @click="moveSelected(1)">下移</el-button>
          <el-button @click="replaceSelectedMedia">替换素材</el-button>
          <el-button type="danger" plain @click="deleteSelectedMedia">删除</el-button>
        </el-button-group>
      </div>
    </div>

    <div class="rme-body" :class="{ 'is-split': mode === 'split' }">
      <div v-if="mode !== 'code'" ref="canvasWrapRef" class="rme-canvas-wrap">
        <div
          ref="canvasRef"
          class="rme-canvas"
          contenteditable="true"
          data-placeholder="在此输入正文内容，点击上方按钮在光标处插入图片或视频..."
          @click="onCanvasClick"
          @input="onCanvasInput"
          @keyup="saveCurrentSelection"
          @mouseup="saveCurrentSelection"
          @scroll="updateHandlePosition"
        ></div>
        <div
          v-if="selectedEl && handleStyle"
          class="rme-resize-handle"
          title="左右拖拽调整宽度"
          :style="handleStyle"
          @mousedown.prevent="startResize"
        ></div>
      </div>

      <textarea
        v-else
        ref="codeTextareaRef"
        :value="modelValue"
        class="rme-code"
        rows="18"
        placeholder="在此直接编辑 HTML 源码..."
        @input="onCodeInput"
      ></textarea>

      <div v-if="mode === 'split'" class="rme-preview">
        <div class="rme-preview__head">前台排版实时预览</div>
        <div class="rme-preview__body">
          <ArticleBody :html="previewHtml" :show-toc="false" />
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.rme { border: 1px solid var(--a-border, #e2e8f0); border-radius: 8px; overflow: hidden; background: #fff; }
.rme-toolbar { display: flex; align-items: center; justify-content: space-between; gap: 8px; flex-wrap: wrap; padding: 8px 12px; background: #f8fafc; border-bottom: 1px solid var(--a-border, #e2e8f0); }
.rme-toolbar__btns { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.rme-inspector { padding: 8px 12px; background: #eff6ff; border-bottom: 1px solid #bfdbfe; display: flex; flex-direction: column; gap: 8px; }
.rme-inspector__row { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.rme-inspector__label { font-size: 12px; font-weight: 600; color: #1e40af; }
.rme-slider { width: 110px; accent-color: #2563eb; cursor: pointer; }
.rme-body { display: grid; grid-template-columns: 1fr; }
.rme-body.is-split { grid-template-columns: 1fr 1fr; }
@media (max-width: 960px) { .rme-body.is-split { grid-template-columns: 1fr; } }
.rme-canvas-wrap { position: relative; min-width: 0; }
.rme-canvas { min-height: 420px; max-height: 600px; overflow-y: auto; padding: 18px 22px; font-size: 15px; line-height: 1.9; color: #1f2937; outline: none; word-break: break-word; }
.rme-canvas:empty::before { content: attr(data-placeholder); color: #94a3b8; pointer-events: none; }
.rme-canvas :deep(h2) { font-size: 21px; font-weight: 700; margin: 1.4em 0 0.6em; color: #111827; }
.rme-canvas :deep(h3) { font-size: 17px; font-weight: 600; margin: 1.2em 0 0.5em; color: #111827; }
.rme-canvas :deep(p) { margin: 0 0 1em; }
.rme-canvas :deep(blockquote) { margin: 1.2em 0; padding: 12px 16px; border-left: 4px solid #2563eb; background: #f8fafc; }
.rme-canvas :deep(ul), .rme-canvas :deep(ol) { margin: 0.8em 0 1em; padding-left: 1.5em; }
.rme-canvas :deep([data-align='left']) { text-align: left; }
.rme-canvas :deep([data-align='center']) { text-align: center; }
.rme-canvas :deep([data-align='right']) { text-align: right; }
.rme-canvas :deep(figure) { margin: 1.2em auto; max-width: 100%; border-radius: 0; cursor: pointer; }
.rme-canvas :deep(figure[data-align='left']), .rme-canvas :deep(img[data-align='left']), .rme-canvas :deep(video[data-align='left']) { margin-left: 0; margin-right: auto; }
.rme-canvas :deep(figure[data-align='center']), .rme-canvas :deep(img[data-align='center']), .rme-canvas :deep(video[data-align='center']) { margin-left: auto; margin-right: auto; }
.rme-canvas :deep(figure[data-align='right']), .rme-canvas :deep(img[data-align='right']), .rme-canvas :deep(video[data-align='right']) { margin-left: auto; margin-right: 0; }
.rme-canvas :deep(img), .rme-canvas :deep(video) { display: block; max-width: 100%; height: auto; border-radius: 0; cursor: pointer; }
.rme-canvas :deep(figure img), .rme-canvas :deep(figure video) { width: 100%; margin: 0 auto; }
.rme-canvas :deep(figcaption) { margin-top: 8px; font-size: 13px; color: #64748b; text-align: center; }
.rme-canvas :deep(.is-media-selected) { outline: 2px solid #2563eb; outline-offset: 2px; }
.rme-resize-handle { position: absolute; width: 10px; height: 40px; background: #2563eb; border: 2px solid #fff; border-radius: 4px; cursor: ew-resize; box-shadow: 0 2px 6px rgba(37, 99, 235, 0.45); z-index: 5; }
.rme-code { width: 100%; min-height: 420px; border: none; padding: 14px; font-family: 'JetBrains Mono', monospace; font-size: 13.5px; line-height: 1.65; outline: none; resize: vertical; background: #0f172a; color: #e2e8f0; box-sizing: border-box; }
.rme-preview { border-left: 1px solid var(--a-border, #e2e8f0); display: flex; flex-direction: column; max-height: 600px; background: #fff; min-width: 0; }
.rme-preview__head { padding: 8px 14px; font-size: 12px; font-weight: 600; color: var(--a-brand, #2563eb); background: var(--a-brand-soft, #eff6ff); border-bottom: 1px solid var(--a-border, #e2e8f0); }
.rme-preview__body { padding: 16px 20px; overflow-y: auto; flex: 1; }
</style>
