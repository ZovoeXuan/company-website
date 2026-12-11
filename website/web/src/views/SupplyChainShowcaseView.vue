<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { getServicePage } from '@/api/public'
import { isVideoMediaUrl } from '@/composables/livePreviewBridge'
import { isDraftPreviewMode } from '@/composables/previewMode'
import { openConsult } from '@/composables/consult'
import { usePageMeta } from '@/composables/usePageMeta'
import { useRealtimeSync } from '@/composables/useRealtimeSync'
import {
  SUPPLY_CHAIN_PAGES,
  type SupplyChainIconName,
  type SupplyChainPageConfig,
} from '@/data/supplyChainPages'

const route = useRoute()

const resolvedSlug = computed<string>(() => {
  const raw = String(route.params.slug || 'supply-chain').trim().toLowerCase()
  return /^[a-z0-9](?:[a-z0-9-]{0,48}[a-z0-9])?$/.test(raw) ? raw : 'supply-chain'
})

const remoteOverride = ref<Record<string, any> | null>(null)
let serviceReqSeq = 0

function mergeServicePage(
  base: SupplyChainPageConfig,
  remote: Record<string, any> | null,
): SupplyChainPageConfig {
  if (!remote || typeof remote !== 'object') return base

  const draft = isDraftPreviewMode()
  const remoteHero = remote.hero && typeof remote.hero === 'object' ? remote.hero : null
  const mergedBadges =
    remoteHero && Array.isArray(remoteHero.badges)
      ? remoteHero.badges.map((b: any, i: number) => ({
          icon: (b?.icon || base.hero.badges?.[i]?.icon || 'smart') as SupplyChainIconName,
          label: String(b?.label || ''),
        }))
      : base.hero.badges

  const remoteGrid =
    remote.cardGrid && typeof remote.cardGrid === 'object' ? remote.cardGrid : null
  const mergedCardItems =
    remoteGrid && Array.isArray(remoteGrid.items)
      ? remoteGrid.items.map((it: any, i: number) => ({
          icon: (it?.icon || base.cardGrid.items[i]?.icon || 'omni-channel') as SupplyChainIconName,
          title: String(it?.title || ''),
          description: it?.description ? String(it.description) : undefined,
          bullets: Array.isArray(it?.bullets) ? it.bullets.map(String) : undefined,
        }))
      : base.cardGrid.items

  const remoteSplits = Array.isArray(remote.splits)
    ? remote.splits.map((sp: any, i: number) => ({
        title: String(sp?.title || ''),
        lines: Array.isArray(sp?.lines) ? sp.lines.map(String) : [],
        image: sp && 'image' in sp ? String(sp.image ?? '') : (base.splits[i]?.image ?? ''),
        imageAlt: String(sp?.imageAlt || sp?.title || ''),
        bg: sp?.bg === 'white' ? ('white' as const) : ('gray' as const),
        imageSide: sp?.imageSide === 'left' ? ('left' as const) : ('right' as const),
      }))
    : base.splits

  const remoteBanner =
    remote.overviewBanner && typeof remote.overviewBanner === 'object'
      ? {
          heading:
            draft && typeof remote.overviewBanner.heading === 'string'
              ? remote.overviewBanner.heading
              : String(remote.overviewBanner.heading || base.overviewBanner?.heading || ''),
          lines: Array.isArray(remote.overviewBanner.lines)
            ? remote.overviewBanner.lines.map(String)
            : base.overviewBanner?.lines || [],
          image:
            'image' in remote.overviewBanner
              ? String(remote.overviewBanner.image ?? '')
              : (base.overviewBanner?.image ?? ''),
          imageAlt: String(remote.overviewBanner.imageAlt || ''),
        }
      : undefined

  const remoteV5 =
    remote.valueGrid5 && typeof remote.valueGrid5 === 'object'
      ? {
          heading:
            draft && typeof remote.valueGrid5.heading === 'string'
              ? remote.valueGrid5.heading
              : String(remote.valueGrid5.heading || base.valueGrid5?.heading || ''),
          items: Array.isArray(remote.valueGrid5.items)
            ? remote.valueGrid5.items.map((it: any, i: number) => ({
                icon: (it?.icon || base.valueGrid5?.items[i]?.icon || 'val-cost') as SupplyChainIconName,
                title: String(it?.title || ''),
                lines: Array.isArray(it?.lines) ? it.lines.map(String) : [],
              }))
            : base.valueGrid5?.items || [],
        }
      : base.valueGrid5

  const remoteAdv =
    remote.advantagesList && typeof remote.advantagesList === 'object'
      ? {
          heading:
            draft && typeof remote.advantagesList.heading === 'string'
              ? remote.advantagesList.heading
              : String(remote.advantagesList.heading || base.advantagesList?.heading || ''),
          items: Array.isArray(remote.advantagesList.items)
            ? remote.advantagesList.items.map((it: any, i: number) => ({
                icon: (it?.icon || base.advantagesList?.items[i]?.icon || 'adv-legal') as SupplyChainIconName,
                title: String(it?.title || ''),
                description: String(it?.description || ''),
              }))
            : base.advantagesList?.items || [],
        }
      : base.advantagesList

  return {
    ...base,
    pageTitle: typeof remote.pageTitle === 'string' && remote.pageTitle.trim() ? remote.pageTitle : base.pageTitle,
    seoDescription:
      typeof remote.seoDescription === 'string' && remote.seoDescription.trim()
        ? remote.seoDescription
        : base.seoDescription,
    hero: {
      ...base.hero,
      title:
        draft && typeof remoteHero?.title === 'string'
          ? remoteHero.title
          : remoteHero?.title || base.hero.title,
      subtitle: remoteHero?.subtitle !== undefined ? remoteHero.subtitle : base.hero.subtitle,
      note: remoteHero?.note !== undefined ? remoteHero.note : base.hero.note,
      ctaText:
        draft && typeof remoteHero?.ctaText === 'string'
          ? remoteHero.ctaText
          : remoteHero?.ctaText || base.hero.ctaText,
      image: remoteHero && 'image' in remoteHero ? String(remoteHero.image ?? '') : base.hero.image,
      imageAlt: remoteHero?.imageAlt || base.hero.imageAlt,
      badges: mergedBadges,
    },
    cardGrid: {
      ...base.cardGrid,
      heading: remoteGrid?.heading !== undefined ? remoteGrid.heading : base.cardGrid.heading,
      items: mergedCardItems,
    },
    overviewBanner: remoteBanner,
    splits: remoteSplits,
    valueGrid5: remoteV5,
    advantagesList: remoteAdv,
  }
}

function buildFallbackBase(slug: string): SupplyChainPageConfig {
  if (slug in SUPPLY_CHAIN_PAGES) {
    return SUPPLY_CHAIN_PAGES[slug]!
  }
  const template = SUPPLY_CHAIN_PAGES['supply-chain']!
  return {
    ...template,
    slug,
    hero: {
      ...template.hero,
      image: '',
      badges: [...(template.hero.badges || [])],
    },
    cardGrid: {
      ...template.cardGrid,
      items: template.cardGrid.items.map((it) => ({ ...it })),
    },
    overviewBanner: undefined,
    splits: template.splits.map((sp) => ({ ...sp, lines: [...sp.lines], image: '' })),
    valueGrid5: undefined,
    advantagesList: undefined,
  }
}

const page = computed<SupplyChainPageConfig>(() => {
  const base = buildFallbackBase(resolvedSlug.value)
  return mergeServicePage(base, remoteOverride.value)
})

async function loadRemoteServicePage() {
  const seq = ++serviceReqSeq
  try {
    const res = await getServicePage(resolvedSlug.value)
    if (seq !== serviceReqSeq) return
    remoteOverride.value = res?.content ?? null
  } catch {
    if (seq !== serviceReqSeq) return
    remoteOverride.value = null
  }
  await nextTick()
  refreshModulesMeta()
  setupSplitObserver()
  syncActiveIndexFromScroll()
}

usePageMeta(() => ({
  title: page.value.pageTitle,
  description: page.value.seoDescription,
}))

interface ScrollStop {
  el: HTMLElement
  top: number
  isFooter: boolean
}

const pageRootRef = ref<HTMLElement | null>(null)
const splitRefs = ref<Array<HTMLElement | null>>([])
const isPreviewHost = computed(() => isDraftPreviewMode())
const revealedMap = ref<Record<number, boolean>>({})
const moduleLabels = ref<string[]>([])
const activeModuleIdx = ref(0)
const activeStopIdx = ref(0)

let observer: IntersectionObserver | null = null
let sectionScrollTimer: ReturnType<typeof setTimeout> | null = null
let rafId = 0
let isGliding = false
let targetStopIdx: number | null = null
let lastWheelEventAt = 0
let lastStepAt = 0
let lastStepDir = 0
let prevAbsDelta = 0

function setSplitRef(el: unknown, idx: number) {
  splitRefs.value[idx] = el instanceof HTMLElement ? el : null
}

function getHeaderHeight(): number {
  if (typeof document === 'undefined') return 88
  return document.querySelector<HTMLElement>('.site-header')?.offsetHeight || 88
}

function getModuleElements(): HTMLElement[] {
  if (!pageRootRef.value) return []
  return Array.from(pageRootRef.value.querySelectorAll<HTMLElement>('[data-sc-module]'))
}

function refreshModulesMeta() {
  const modules = getModuleElements()
  moduleLabels.value = modules.map((el) => el.dataset.scLabel || '')
}

function collectStops(): ScrollStop[] {
  if (typeof window === 'undefined') return []
  const headerH = getHeaderHeight()
  const modules = getModuleElements()
  const stops: ScrollStop[] = modules.map((el, idx) => {
    const top =
      idx === 0
        ? 0
        : Math.max(0, Math.round(el.getBoundingClientRect().top + window.scrollY - headerH))
    return { el, top, isFooter: false }
  })

  const footerEl = document.querySelector<HTMLElement>('.site-footer')
  if (footerEl) {
    const maxScroll = Math.max(0, document.documentElement.scrollHeight - window.innerHeight)
    const footerTop = Math.max(
      0,
      Math.round(footerEl.getBoundingClientRect().top + window.scrollY - headerH),
    )
    const clampedFooterTop = Math.min(footerTop, maxScroll)
    const lastModuleTop = stops.length > 0 ? stops[stops.length - 1]!.top : -1
    if (clampedFooterTop > lastModuleTop + 24) {
      stops.push({ el: footerEl, top: clampedFooterTop, isFooter: true })
    }
  }

  return stops
}

function findCurrentStopIndex(stops: ScrollStop[]): number {
  if (stops.length === 0 || typeof window === 'undefined') return 0
  const y = window.scrollY
  const vh = window.innerHeight || 900
  const maxScroll = Math.max(0, document.documentElement.scrollHeight - vh)

  const last = stops[stops.length - 1]
  if (last?.isFooter && maxScroll > 0 && y >= maxScroll - 12) {
    return stops.length - 1
  }

  const headerH = getHeaderHeight()
  const probeY = headerH + (vh - headerH) * 0.42
  for (let i = 0; i < stops.length; i += 1) {
    const rect = stops[i]!.el.getBoundingClientRect()
    if (rect.top <= probeY && rect.bottom >= probeY) {
      return i
    }
  }

  let bestIdx = 0
  let bestDist = Infinity
  for (let i = 0; i < stops.length; i += 1) {
    const d = Math.abs(y - stops[i]!.top)
    if (d < bestDist) {
      bestDist = d
      bestIdx = i
    }
  }
  return bestIdx
}

function syncActiveIndexFromScroll() {
  if (isGliding) return
  const stops = collectStops()
  if (stops.length === 0) {
    activeStopIdx.value = 0
    activeModuleIdx.value = 0
    return
  }
  const idx = findCurrentStopIndex(stops)
  activeStopIdx.value = idx
  activeModuleIdx.value = idx < moduleLabels.value.length ? idx : -1
}

function revealStopIfSplit(el: HTMLElement) {
  const rawIdx = el.dataset.splitIdx
  if (rawIdx !== undefined && /^\d+$/.test(rawIdx)) {
    revealedMap.value[Number(rawIdx)] = true
  }
}

function cancelGlide() {
  if (rafId) {
    cancelAnimationFrame(rafId)
    rafId = 0
  }
  isGliding = false
  targetStopIdx = null
}

function easeOutQuart(t: number): number {
  return 1 - Math.pow(1 - t, 4)
}

function scrollInstant(top: number) {
  window.scrollTo({ top, behavior: 'instant' as ScrollBehavior })
}

function animateScrollTo(targetTop: number, duration = 380, onDone?: () => void) {
  if (typeof window === 'undefined') return
  cancelGlide()
  const maxScroll = Math.max(0, document.documentElement.scrollHeight - window.innerHeight)
  const destY = Math.max(0, Math.min(Math.round(targetTop), maxScroll))
  const startY = window.scrollY

  if (
    Math.abs(destY - startY) < 2 ||
    window.matchMedia('(prefers-reduced-motion: reduce)').matches
  ) {
    scrollInstant(destY)
    onDone?.()
    return
  }

  isGliding = true
  const startTime = performance.now()
  const step = (now: number) => {
    const elapsed = now - startTime
    const t = Math.min(1, elapsed / duration)
    const currentY = startY + (destY - startY) * easeOutQuart(t)
    scrollInstant(currentY)
    if (t < 1) {
      rafId = requestAnimationFrame(step)
    } else {
      rafId = 0
      isGliding = false
      targetStopIdx = null
      onDone?.()
    }
  }
  rafId = requestAnimationFrame(step)
}

function scrollToStop(targetIdx: number, duration = 380) {
  const stops = collectStops()
  if (stops.length === 0) return
  const clamped = Math.max(0, Math.min(targetIdx, stops.length - 1))
  const target = stops[clamped]!
  revealStopIfSplit(target.el)
  activeStopIdx.value = clamped
  activeModuleIdx.value = clamped < moduleLabels.value.length ? clamped : -1
  lastStepAt = performance.now()
  animateScrollTo(target.top, duration, () => {
    activeStopIdx.value = clamped
    activeModuleIdx.value = clamped < moduleLabels.value.length ? clamped : -1
  })
  targetStopIdx = isGliding ? clamped : null
}

function handleWheel(e: WheelEvent) {
  if (typeof window === 'undefined' || window.innerWidth < 1024) return
  if (e.ctrlKey || e.metaKey) return
  if (Math.abs(e.deltaX) > Math.abs(e.deltaY)) return
  if (document.querySelector('[role="dialog"]') || document.querySelector('.mega-panel')) return

  let normDelta = e.deltaY
  if (e.deltaMode === 1) normDelta *= 16
  else if (e.deltaMode === 2) normDelta *= window.innerHeight

  const absDelta = Math.abs(normDelta)
  if (absDelta < 4) return

  const stops = collectStops()
  if (stops.length === 0) return

  e.preventDefault()

  const now = performance.now()
  const dir = normDelta > 0 ? 1 : -1
  const dtSinceWheel = now - lastWheelEventAt
  const dtSinceStep = now - lastStepAt

  // 高频触控板惯性尾波过滤；实体鼠标滚轮离散刻度（或距上次触发 ≥180ms）立即响应
  const isTrackpadInertia =
    dir === lastStepDir &&
    dtSinceWheel < 55 &&
    absDelta <= prevAbsDelta * 1.2 &&
    dtSinceStep < 650

  lastWheelEventAt = now
  prevAbsDelta = absDelta

  if (isTrackpadInertia) return

  // 滑行中如在 180ms 内连续发出未换向脉冲（如触控板微抖动），忽略；换向或间隔 ≥180ms 则允许立即连滚重定向
  if (isGliding && dir === lastStepDir && dtSinceStep < 180) {
    return
  }

  const currentIdx =
    isGliding && targetStopIdx !== null ? targetStopIdx : findCurrentStopIndex(stops)
  const currentStop = stops[currentIdx]!
  const vh = window.innerHeight || 900
  const headerH = getHeaderHeight()

  if (!isGliding && !currentStop.isFooter) {
    const rect = currentStop.el.getBoundingClientRect()
    const currentBottomScroll = Math.max(
      currentStop.top,
      Math.round(currentStop.top + rect.height - (vh - headerH)),
    )
    if (dir > 0 && rect.bottom > vh + 10 && window.scrollY < currentBottomScroll - 6) {
      lastStepAt = now
      lastStepDir = dir
      animateScrollTo(
        Math.min(window.scrollY + Math.min(360, rect.bottom - vh), currentBottomScroll),
        240,
      )
      return
    }
    if (dir < 0 && rect.top < headerH - 10 && window.scrollY > currentStop.top + 6) {
      lastStepAt = now
      lastStepDir = dir
      animateScrollTo(Math.max(currentStop.top, window.scrollY - Math.min(360, headerH - rect.top)), 240)
      return
    }
  }

  const nextIdx = Math.max(0, Math.min(currentIdx + dir, stops.length - 1))
  if (nextIdx === currentIdx) return

  lastStepDir = dir
  scrollToStop(nextIdx, 380)
}

function handleKeydown(e: KeyboardEvent) {
  if (typeof window === 'undefined' || window.innerWidth < 1024) return
  if (document.querySelector('[role="dialog"]') || document.querySelector('.mega-panel')) return

  const target = e.target as HTMLElement | null
  if (
    target &&
    (target.tagName === 'INPUT' ||
      target.tagName === 'TEXTAREA' ||
      target.tagName === 'SELECT' ||
      target.isContentEditable)
  ) {
    return
  }

  let dir = 0
  let jumpTop = false
  if (e.key === 'ArrowDown' || e.key === 'PageDown') dir = 1
  else if (e.key === 'ArrowUp' || e.key === 'PageUp') dir = -1
  else if (e.key === 'Home') jumpTop = true
  else return

  const stops = collectStops()
  if (stops.length === 0) return

  e.preventDefault()

  if (jumpTop) {
    lastStepDir = -1
    scrollToStop(0, 380)
    return
  }

  const currentIdx =
    isGliding && targetStopIdx !== null ? targetStopIdx : findCurrentStopIndex(stops)
  const nextIdx = Math.max(0, Math.min(currentIdx + dir, stops.length - 1))
  if (nextIdx === currentIdx) return
  lastStepDir = dir
  scrollToStop(nextIdx, 380)
}

function handlePassiveScroll() {
  syncActiveIndexFromScroll()
}

function disconnectObserver() {
  if (observer) {
    observer.disconnect()
    observer = null
  }
}

function checkVisibleSplitsImmediate() {
  if (typeof window === 'undefined') return
  const vh = window.innerHeight || document.documentElement.clientHeight || 900
  splitRefs.value.forEach((el, idx) => {
    if (!el || revealedMap.value[idx]) return
    const rect = el.getBoundingClientRect()
    if (rect.top < vh * 0.9 && rect.bottom > 40) {
      revealedMap.value[idx] = true
    }
  })
}

function setupSplitObserver() {
  disconnectObserver()
  if (typeof window === 'undefined') return

  if (typeof IntersectionObserver === 'undefined') {
    page.value.splits.forEach((_, idx) => {
      revealedMap.value[idx] = true
    })
    return
  }

  observer = new IntersectionObserver(
    (entries) => {
      for (const entry of entries) {
        if (!entry.isIntersecting) continue
        const rawIdx = (entry.target as HTMLElement).dataset.splitIdx
        const idx = rawIdx !== undefined ? Number(rawIdx) : NaN
        if (!Number.isNaN(idx) && !revealedMap.value[idx]) {
          revealedMap.value[idx] = true
        }
      }
    },
    { threshold: 0.12 },
  )

  splitRefs.value.forEach((el) => {
    if (el) observer?.observe(el)
  })

  checkVisibleSplitsImmediate()
}

function parseSectionIndex(raw: unknown): number | null {
  if (raw === undefined || raw === null || raw === '') return null
  const str = Array.isArray(raw) ? String(raw[0] ?? '') : String(raw)
  if (!/^\d+$/.test(str.trim())) return null
  const n = Number.parseInt(str.trim(), 10)
  if (Number.isNaN(n) || n < 0 || n >= page.value.splits.length) return null
  return n
}

function scheduleSectionScroll() {
  if (sectionScrollTimer) {
    clearTimeout(sectionScrollTimer)
    sectionScrollTimer = null
  }
  const targetIdx = parseSectionIndex(route.query.section)
  if (targetIdx === null) return

  revealedMap.value[targetIdx] = true
  sectionScrollTimer = setTimeout(() => {
    const el = splitRefs.value[targetIdx]
    if (!el || typeof window === 'undefined') return
    revealedMap.value[targetIdx] = true
    if (window.innerWidth >= 1024) {
      const stops = collectStops()
      const stopIdx = stops.findIndex((s) => s.el === el)
      if (stopIdx !== -1) {
        scrollToStop(stopIdx, 380)
        return
      }
    }
    const headerH = getHeaderHeight()
    const top = Math.max(0, el.getBoundingClientRect().top + window.scrollY - headerH)
    window.scrollTo({ top, behavior: 'smooth' })
  }, 120)
}

function handleRepeatSectionScrollEvent() {
  scheduleSectionScroll()
}

function handleHeroCta() {
  openConsult({
    sourcePosition: 'OTHER_CTA',
    title: `${page.value.pageTitle} - ${page.value.hero.ctaText}`,
    initialDemand: `咨询「${page.value.pageTitle}」方案演示与落地详情`,
  })
}

watch(
  () => resolvedSlug.value,
  async () => {
    cancelGlide()
    remoteOverride.value = null
    revealedMap.value = {}
    splitRefs.value = []
    activeStopIdx.value = 0
    activeModuleIdx.value = 0
    await loadRemoteServicePage()
    if (parseSectionIndex(route.query.section) === null && typeof window !== 'undefined') {
      scrollInstant(0)
    }
    syncActiveIndexFromScroll()
  },
)

watch(
  () => [route.params.slug, route.query.section],
  async () => {
    await nextTick()
    refreshModulesMeta()
    setupSplitObserver()
    scheduleSectionScroll()
  },
)

useRealtimeSync(['siteConfigVersion'], async () => {
  await loadRemoteServicePage()
})

onMounted(async () => {
  await loadRemoteServicePage()
  scheduleSectionScroll()
  syncActiveIndexFromScroll()
  window.addEventListener('sc-scroll-section', handleRepeatSectionScrollEvent)
  window.addEventListener('wheel', handleWheel, { passive: false })
  window.addEventListener('keydown', handleKeydown)
  window.addEventListener('scroll', handlePassiveScroll, { passive: true })
  window.addEventListener('resize', syncActiveIndexFromScroll, { passive: true })
})

onBeforeUnmount(() => {
  cancelGlide()
  disconnectObserver()
  if (sectionScrollTimer) {
    clearTimeout(sectionScrollTimer)
    sectionScrollTimer = null
  }
  window.removeEventListener('sc-scroll-section', handleRepeatSectionScrollEvent)
  window.removeEventListener('wheel', handleWheel)
  window.removeEventListener('keydown', handleKeydown)
  window.removeEventListener('scroll', handlePassiveScroll)
  window.removeEventListener('resize', syncActiveIndexFromScroll)
})

const ICON_PATHS: Record<string, string[]> = {
  smart: [
    'M12 3v3m0 12v3M3 12h3m12 0h3',
    'M7.5 7.5h9v9h-9z',
    'M10 10h4v4h-4z',
  ],
  'control-tower': [
    'M9 3h6a1 1 0 0 1 1 1v2H8V4a1 1 0 0 1 1-1Z',
    'M8 5H6a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2',
    'M9 12l2 2 4-4M9 17h6',
  ],
  'data-asset': [
    'M3 3h7v7H3z',
    'M14 3h7v7h-7z',
    'M14 14h7v7h-7z',
    'M3 14h7v7H3z',
  ],
  efficiency: [
    'M12 3l8 4.5v9L12 21l-8-4.5v-9L12 3Z',
    'M12 8v5m0 0l2.5-2.5M12 13L9.5 10.5',
  ],
  warning: [
    'M12 2l8 3.6v6c0 5.1-3.4 9.6-8 10.9-4.6-1.3-8-5.8-8-10.9v-6L12 2Z',
    'M12 9v4m0 3h.01',
  ],
  synergy: [
    'M8 7a3 3 0 1 0 0-6 3 3 0 0 0 0 6Z',
    'M17 12a3 3 0 1 0 0-6 3 3 0 0 0 0 6Z',
    'M8 23a3 3 0 1 0 0-6 3 3 0 0 0 0 6Z',
    'M10.6 5.5l3.8 2M14.4 10.5l-3.8 7.8M8 7v10',
  ],
  efficient: [
    'M13 2L4 14h7l-1 8 9-12h-7l1-8Z',
  ],
  integration: [
    'M12 2l9 4.5v11L12 22l-9-4.5v-11L12 2Z',
    'M12 22V11',
    'M21 6.5L12 11 3 6.5',
  ],
  dependable: [
    'M12 2l8 3.6v6c0 5.1-3.4 9.6-8 10.9-4.6-1.3-8-5.8-8-10.9v-6L12 2Z',
    'M8.5 12.2l2.4 2.4 4.8-5',
  ],
  safety: [
    'M6 10V7a6 6 0 1 1 12 0v3',
    'M5 10h14a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1v-9a1 1 0 0 1 1-1Z',
    'M12 14v3',
  ],
  eco: [
    'M20 4c-7.5 0-14 4.5-14 12 0 1.8.5 3.3 1.4 4.6C14.5 20.6 20 15 20 4Z',
    'M6 20c2.5-4.5 6.5-8 11-10',
  ],
  deploy: [
    'M4.5 16.5c-1.5 1.3-2 4.5-2 4.5s3.2-.5 4.5-2c.8-.9.8-2.2 0-3-.8-.8-2.1-.8-2.5.5Z',
    'M12 15l-3-3a22 22 0 0 1 2-3.95A12.88 12.88 0 0 1 22 2c0 2.72-.78 7.5-6 11a22.35 22.35 0 0 1-4 2Z',
    'M9 12H4s.55-3.03 2-4c1.62-1.08 5 0 5 0M12 15v5s3.03-.55 4-2c1.08-1.62 0-5 0-5',
  ],
  'omni-channel': [
    'M12 12m-3 0a3 3 0 1 0 6 0 3 3 0 1 0-6 0',
    'M5 5m-2 0a2 2 0 1 0 4 0 2 2 0 1 0-4 0',
    'M19 5m-2 0a2 2 0 1 0 4 0 2 2 0 1 0-4 0',
    'M5 19m-2 0a2 2 0 1 0 4 0 2 2 0 1 0-4 0',
    'M19 19m-2 0a2 2 0 1 0 4 0 2 2 0 1 0-4 0',
    'M6.5 6.5l3.2 3.2M17.5 6.5l-3.2 3.2M6.5 17.5l3.2-3.2M17.5 17.5l-3.2-3.2',
  ],
  standard: [
    'M9 3h6a1 1 0 0 1 1 1v2H8V4a1 1 0 0 1 1-1Z',
    'M8 5H6a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2',
    'M9 12l2 2 4-4M9 17h6',
  ],
  'multi-scene': [
    'M3 3h7v7H3z',
    'M14 3h7v7h-7z',
    'M14 14h7v7h-7z',
    'M3 14h7v7H3z',
  ],
  'fast-deploy': [
    'M12 3l8 4.5v9L12 21l-8-4.5v-9L12 3Z',
    'M12 8v5m0 0l2.5-2.5M12 13L9.5 10.5',
  ],
  'pain-slow': [
    'M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20Z',
    'M12 6v6l4 2',
  ],
  'pain-cost': [
    'M12 2v20',
    'M17 5H9.5a3.5 3.5 0 0 0 0 7h5a3.5 3.5 0 0 1 0 7H6',
  ],
  'pain-archive': [
    'M3 7h18v13a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7Z',
    'M2 3h20v4H2z',
    'M10 12h4',
  ],
  'pain-trace': [
    'M11 19a8 8 0 1 0 0-16 8 8 0 0 0 0 16Z',
    'M21 21l-4.35-4.35',
    'M11 8v4m0 3h.01',
  ],
  'pain-dispatch': [
    'M16 3h5v5M4 20L21 3',
    'M21 16v5h-5M15 15l6 6M4 4l5 5',
  ],
  'pain-lag': [
    'M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v10Z',
    'M8 10h.01M12 10h.01M16 10h.01',
  ],
  'pain-control': [
    'M4 21v-7M4 10V3M12 21v-9M12 8V3M20 21v-5M20 12V3',
    'M1 14h6M9 8h6M17 16h6',
  ],
  'pain-sensor': [
    'M14 14.76V3.5a2.5 2.5 0 0 0-5 0v11.26a4.5 4.5 0 1 0 5 0Z',
    'M18 6h3M18 10h2',
  ],
  'pain-verify': [
    'M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8l-6-6Z',
    'M14 2v6h6',
    'M9 14l2 2 4-4',
  ],
  'pain-kpi': [
    'M18 20V10M12 20V4M6 20v-6',
    'M3 20h18',
  ],
  'data-trust': [
    'M12 3c4.97 0 9 1.34 9 3s-4.03 3-9 3-9-1.34-9-3 4.03-3 9-3Z',
    'M3 6v6c0 1.66 4.03 3 9 3s9-1.34 9-3V6',
    'M3 12v6c0 1.66 4.03 3 9 3s9-1.34 9-3v-6',
  ],
  'cost-save': [
    'M3 3v18h18',
    'M7 10l4 4 4-3 5 5',
    'M16 16h4v-4',
  ],
  'biz-value': [
    'M6 3h12l4 6-10 12L2 9l4-6Z',
    'M2 9h20',
    'M12 21L8 9l4-6 4 6-4 12Z',
  ],
  'val-cost': [
    'M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20Z',
    'M9 9l3 3 3-3M9 13h6M9 16h6M12 12v6',
  ],
  'val-safe': [
    'M12 2l8 3.6v6c0 5.1-3.4 9.6-8 10.9-4.6-1.3-8-5.8-8-10.9v-6L12 2Z',
    'M9 12l2 2 4-4',
  ],
  'val-cycle': [
    'M21 12a9 9 0 0 0-15.4-6.4L3 8',
    'M3 3v5h5',
    'M3 12a9 9 0 0 0 15.4 6.4L21 16',
    'M16 16h5v5',
  ],
  'val-search': [
    'M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8l-6-6Z',
    'M11.5 15.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5ZM13.5 15l2 2',
  ],
  'val-open': [
    'M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71',
    'M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71',
  ],
  'adv-legal': [
    'M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8l-6-6Z',
    'M14 2v6h6',
    'M8 13h8M8 17h5',
  ],
  'adv-evidence': [
    'M9 12l2 2 4-4',
    'M4 6h16M4 18h16',
    'M4 6a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6Z',
  ],
  'adv-security': [
    'M12 2l8 3.6v6c0 5.1-3.4 9.6-8 10.9-4.6-1.3-8-5.8-8-10.9v-6L12 2Z',
    'M12 9v4m0 3h.01',
  ],
  'adv-team': [
    'M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2',
    'M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8Z',
    'M23 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75',
  ],
}

function getIconPaths(icon: SupplyChainIconName | string): string[] {
  return ICON_PATHS[icon] ?? ICON_PATHS.smart!
}
</script>

<template>
  <div ref="pageRootRef" class="sc-page" :class="`sc-page--${page.heroStyle}`">
    <!-- 右侧桌面端全屏模块快速定位指示器 -->
    <nav v-if="moduleLabels.length > 1" class="sc-module-nav" aria-label="模块导航">
      <button
        v-for="(label, mIdx) in moduleLabels"
        :key="`${page.slug}-dot-${mIdx}`"
        type="button"
        class="sc-module-nav__dot"
        :class="{ 'is-active': activeModuleIdx === mIdx }"
        :aria-label="label || `第 ${mIdx + 1} 模块`"
        :aria-current="activeModuleIdx === mIdx ? 'step' : undefined"
        @click="scrollToStop(mIdx)"
      >
        <span class="sc-module-nav__tip">{{ label }}</span>
      </button>
    </nav>

    <!-- 1. 顶部一屏展示型 Hero -->
    <section class="sc-hero" data-sc-module :data-sc-label="page.hero.title">
      <div class="sc-hero__inner">
        <div class="sc-hero__content">
          <h1 class="sc-hero__title">{{ page.hero.title }}</h1>
          <p v-if="page.hero.subtitle" class="sc-hero__subtitle">
            {{ page.hero.subtitle }}
          </p>

          <div
            v-if="page.hero.badges && page.hero.badges.length > 0"
            class="sc-hero__badges"
            :class="{ 'sc-hero__badges--five': page.hero.badges.length >= 5 }"
          >
            <div
              v-for="(badge, bIdx) in page.hero.badges"
              :key="`${bIdx}-${badge.icon}`"
              class="sc-hero__badge-item"
            >
              <span class="sc-hero__badge-circle" aria-hidden="true">
                <svg
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="1.75"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                >
                  <path
                    v-for="(d, pIdx) in getIconPaths(badge.icon)"
                    :key="pIdx"
                    :d="d"
                  />
                </svg>
              </span>
              <span class="sc-hero__badge-label">{{ badge.label }}</span>
            </div>
          </div>

          <p v-if="page.hero.note" class="sc-hero__note">
            {{ page.hero.note }}
          </p>

          <button
            type="button"
            class="sc-hero__cta"
            :class="{ 'sc-hero__cta--spaced': page.hero.ctaMarginTop === 100 }"
            @click="handleHeroCta"
          >
            {{ page.hero.ctaText }}
          </button>
        </div>

        <div class="sc-hero__visual-wrap">
          <div class="sc-hero__visual">
            <video
              v-if="page.hero.image && isVideoMediaUrl(page.hero.image)"
              :src="page.hero.image"
              style="width: 100%; height: 100%; object-fit: cover; border-radius: inherit; display: block"
              autoplay
              muted
              loop
              playsinline
            ></video>
            <img
              v-else-if="page.hero.image"
              :src="page.hero.image"
              :alt="page.hero.imageAlt || page.hero.title"
              loading="eager"
            />
            <div v-else class="sc-media-empty">暂无图片</div>
          </div>
        </div>
      </div>
    </section>

    <!-- 2. 核心卡片矩阵区（支持 4-flat / 4-pain / 6-pain / 3-flat 四种模板变体） -->
    <section
      class="sc-cards-sec"
      :class="`sc-cards-sec--${page.cardGrid.variant}`"
      data-sc-module
      :data-sc-label="page.cardGrid.heading || '核心亮点'"
    >
      <div class="sc-cards-sec__inner">
        <h2 v-if="page.cardGrid.heading" class="sc-sec-head">
          {{ page.cardGrid.heading }}
        </h2>

        <!-- 4-pain 左对齐痛点卡片 -->
        <div
          v-if="page.cardGrid.variant === '4-pain'"
          class="sc-grid sc-grid--4-pain"
        >
          <article
            v-for="(card, cIdx) in page.cardGrid.items"
            :key="`${cIdx}-${card.icon}`"
            class="sc-pain4-card"
          >
            <span class="sc-pain4-card__icon" aria-hidden="true">
              <svg
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.85"
                stroke-linecap="round"
                stroke-linejoin="round"
              >
                <path
                  v-for="(d, pIdx) in getIconPaths(card.icon)"
                  :key="pIdx"
                  :d="d"
                />
              </svg>
            </span>
            <h3 class="sc-pain4-card__title">{{ card.title }}</h3>
            <ul v-if="card.bullets && card.bullets.length > 0" class="sc-pain4-card__list">
              <li v-for="(line, lIdx) in card.bullets" :key="lIdx">{{ line }}</li>
            </ul>
          </article>
        </div>

        <!-- 6-pain 3x2 行业痛点卡片 -->
        <div
          v-else-if="page.cardGrid.variant === '6-pain'"
          class="sc-grid sc-grid--6-pain"
        >
          <article
            v-for="(card, cIdx) in page.cardGrid.items"
            :key="`${cIdx}-${card.icon}`"
            class="sc-pain6-card"
          >
            <span class="sc-pain6-card__icon" aria-hidden="true">
              <svg
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.85"
                stroke-linecap="round"
                stroke-linejoin="round"
              >
                <path
                  v-for="(d, pIdx) in getIconPaths(card.icon)"
                  :key="pIdx"
                  :d="d"
                />
              </svg>
            </span>
            <h3 class="sc-pain6-card__title">{{ card.title }}</h3>
            <p v-if="card.description" class="sc-pain6-card__desc">
              {{ card.description }}
            </p>
          </article>
        </div>

        <!-- 4-flat / 3-flat 居中亮点卡片 -->
        <div
          v-else
          class="sc-grid"
          :class="
            page.cardGrid.variant === '3-flat' ? 'sc-grid--3-flat' : 'sc-grid--4-flat'
          "
        >
          <article
            v-for="(card, cIdx) in page.cardGrid.items"
            :key="`${cIdx}-${card.icon}`"
            class="sc-flat-card"
          >
            <span class="sc-flat-card__icon" aria-hidden="true">
              <svg
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.85"
                stroke-linecap="round"
                stroke-linejoin="round"
              >
                <path
                  v-for="(d, pIdx) in getIconPaths(card.icon)"
                  :key="pIdx"
                  :d="d"
                />
              </svg>
            </span>
            <h3 class="sc-flat-card__title">{{ card.title }}</h3>
            <p v-if="card.description" class="sc-flat-card__desc">
              {{ card.description }}
            </p>
          </article>
        </div>
      </div>
    </section>

    <!-- 3. 全景总览横幅（仅 visual 模板开启，无底部分隔短横线） -->
    <section
      v-if="page.overviewBanner"
      class="sc-overview"
      data-sc-module
      :data-sc-label="page.overviewBanner.heading"
    >
      <div class="sc-overview__inner">
        <h2 class="sc-overview__title">{{ page.overviewBanner.heading }}</h2>
        <div class="sc-overview__lines">
          <p v-for="(line, lIdx) in page.overviewBanner.lines" :key="lIdx">
            {{ line }}
          </p>
        </div>
        <div class="sc-overview__visual">
          <video
            v-if="page.overviewBanner.image && isVideoMediaUrl(page.overviewBanner.image)"
            :src="page.overviewBanner.image"
            style="width: 100%; height: 100%; object-fit: cover; border-radius: inherit; display: block"
            autoplay
            muted
            loop
            playsinline
          ></video>
          <img
            v-else-if="page.overviewBanner.image"
            :src="page.overviewBanner.image"
            :alt="page.overviewBanner.imageAlt || page.overviewBanner.heading"
            loading="lazy"
          />
          <div v-else class="sc-media-empty">暂无图片</div>
        </div>
      </div>
    </section>

    <!-- 4. 交替全屏左右滑入图文分栏（2s ease both 视口入场动画 + ?section=N 精准锚点滚动） -->
    <section
      v-for="(split, idx) in page.splits"
      :key="`${page.slug}-split-${idx}`"
      :ref="(el) => setSplitRef(el, idx)"
      :data-split-idx="idx"
      data-sc-module
      :data-sc-label="split.title"
      class="sc-split"
      :class="[
        split.bg === 'gray' ? 'sc-split--gray' : 'sc-split--white',
        split.imageSide === 'left' ? 'sc-split--img-left' : 'sc-split--img-right',
        { 'is-revealed': isPreviewHost || Boolean(revealedMap[idx]) },
      ]"
    >
      <div class="sc-split__inner">
        <!-- 物理左列：当 imageSide === 'left' 时渲染图片，否则渲染文案 -->
        <div
          class="sc-split__left"
          :class="
            split.imageSide === 'left' ? 'sc-split__col--media' : 'sc-split__col--text'
          "
        >
          <div v-if="split.imageSide === 'left'" class="sc-split__media">
            <video
              v-if="split.image && isVideoMediaUrl(split.image)"
              :src="split.image"
              style="width: 100%; height: 100%; object-fit: cover; border-radius: inherit; display: block"
              autoplay
              muted
              loop
              playsinline
            ></video>
            <img
              v-else-if="split.image"
              :src="split.image"
              :alt="split.imageAlt || split.title"
              loading="lazy"
            />
            <div v-else class="sc-media-empty">暂无图片</div>
          </div>
          <div v-else class="sc-split__text">
            <h2 class="sc-split__title">{{ split.title }}</h2>
            <div v-if="page.listMode === 'paragraphs'" class="sc-split__paragraphs">
              <p v-for="(line, lIdx) in split.lines" :key="lIdx" class="sc-split__para">
                {{ line }}
              </p>
            </div>
            <ul v-else class="sc-split__bullets">
              <li v-for="(line, lIdx) in split.lines" :key="lIdx">{{ line }}</li>
            </ul>
          </div>
        </div>

        <!-- 物理右列：当 imageSide === 'right' 时渲染图片，否则渲染文案 -->
        <div
          class="sc-split__right"
          :class="
            split.imageSide === 'right' ? 'sc-split__col--media' : 'sc-split__col--text'
          "
        >
          <div v-if="split.imageSide === 'right'" class="sc-split__media">
            <video
              v-if="split.image && isVideoMediaUrl(split.image)"
              :src="split.image"
              style="width: 100%; height: 100%; object-fit: cover; border-radius: inherit; display: block"
              autoplay
              muted
              loop
              playsinline
            ></video>
            <img
              v-else-if="split.image"
              :src="split.image"
              :alt="split.imageAlt || split.title"
              loading="lazy"
            />
            <div v-else class="sc-media-empty">暂无图片</div>
          </div>
          <div v-else class="sc-split__text">
            <h2 class="sc-split__title">{{ split.title }}</h2>
            <div v-if="page.listMode === 'paragraphs'" class="sc-split__paragraphs">
              <p v-for="(line, lIdx) in split.lines" :key="lIdx" class="sc-split__para">
                {{ line }}
              </p>
            </div>
            <ul v-else class="sc-split__bullets">
              <li v-for="(line, lIdx) in split.lines" :key="lIdx">{{ line }}</li>
            </ul>
          </div>
        </div>
      </div>
    </section>

    <!-- 5. 五列无边框核心价值区（paperless 模板） -->
    <section
      v-if="page.valueGrid5"
      class="sc-val5"
      data-sc-module
      :data-sc-label="page.valueGrid5.heading"
    >
      <div class="sc-val5__inner">
        <h2 class="sc-sec-head">{{ page.valueGrid5.heading }}</h2>
        <div class="sc-val5__grid">
          <article
            v-for="(item, vIdx) in page.valueGrid5.items"
            :key="`${vIdx}-${item.icon}`"
            class="sc-val5-card"
          >
            <span class="sc-val5-card__icon" aria-hidden="true">
              <svg
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.85"
                stroke-linecap="round"
                stroke-linejoin="round"
              >
                <path
                  v-for="(d, pIdx) in getIconPaths(item.icon)"
                  :key="pIdx"
                  :d="d"
                />
              </svg>
            </span>
            <h3 class="sc-val5-card__title">{{ item.title }}</h3>
            <div class="sc-val5-card__lines">
              <p v-for="(line, lIdx) in item.lines" :key="lIdx">{{ line }}</p>
            </div>
          </article>
        </div>
      </div>
    </section>

    <!-- 6. 四行横向核心保障优势列表（paperless 模板） -->
    <section
      v-if="page.advantagesList"
      class="sc-adv"
      data-sc-module
      :data-sc-label="page.advantagesList.heading"
    >
      <div class="sc-adv__inner">
        <h2 class="sc-sec-head">{{ page.advantagesList.heading }}</h2>
        <div class="sc-adv__list">
          <article
            v-for="(item, aIdx) in page.advantagesList.items"
            :key="`${aIdx}-${item.icon}`"
            class="sc-adv-row"
          >
            <span class="sc-adv-row__icon" aria-hidden="true">
              <svg
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.85"
                stroke-linecap="round"
                stroke-linejoin="round"
              >
                <path
                  v-for="(d, pIdx) in getIconPaths(item.icon)"
                  :key="pIdx"
                  :d="d"
                />
              </svg>
            </span>
            <div class="sc-adv-row__body">
              <h3 class="sc-adv-row__title">{{ item.title }}</h3>
              <p class="sc-adv-row__desc">{{ item.description }}</p>
            </div>
          </article>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.sc-page {
  width: 100%;
  overflow-x: clip;
  background: #ffffff;
  color: #333333;
}

/* ================= 通用居中标题 + 50×5 品牌蓝底线 ================= */
.sc-sec-head {
  font-size: clamp(26px, 2.08dvw, 40px);
  line-height: 1.28;
  font-weight: 700;
  color: #333333;
  text-align: center;
  position: relative;
  margin: 0 0 clamp(52px, 5dvw, 96px);
  letter-spacing: 0;
}

.sc-sec-head::after {
  content: '';
  position: absolute;
  left: 50%;
  bottom: -20px;
  width: 50px;
  height: 5px;
  margin-left: -25px;
  background-color: var(--c-brand, #2563eb);
}

/* ================= 1. 顶部 850px Hero ================= */
.sc-hero {
  margin-top: var(--header-height, 88px);
  min-height: 850px;
  background: linear-gradient(135deg, #e8ecf0 0%, #eef2f6 52%, #e3e8ee 100%);
  display: flex;
  align-items: center;
  position: relative;
  overflow: hidden;
}

.sc-hero__inner {
  width: 100%;
  max-width: 1560px;
  margin: 0 auto;
  padding: 64px clamp(24px, 4.5dvw, 72px);
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.05fr);
  align-items: center;
  gap: clamp(32px, 4dvw, 72px);
}

.sc-hero__content {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
}

.sc-hero__title {
  font-size: clamp(30px, 2.4dvw, 46px);
  font-weight: 700;
  line-height: 1.28;
  color: #333333;
  letter-spacing: 0;
}

.sc-hero__subtitle {
  margin-top: 22px;
  font-size: clamp(17px, 1.35dvw, 26px);
  font-weight: 400;
  line-height: 1.48;
  color: #808080;
}

.sc-hero__badges {
  margin-top: 44px;
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  gap: 24px 36px;
}

.sc-hero__badges--five {
  gap: 20px 28px;
}

.sc-hero__badge-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  min-width: 60px;
}

.sc-hero__badge-circle {
  width: 60px;
  height: 60px;
  border-radius: 50%;
  border: 1.5px solid #4d4d4d;
  color: #333333;
  background: rgba(255, 255, 255, 0.45);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: border-color 0.22s ease, color 0.22s ease, background-color 0.22s ease,
    transform 0.22s ease;
}

.sc-hero__badge-circle svg {
  width: 28px;
  height: 28px;
}

.sc-hero__badge-item:hover .sc-hero__badge-circle {
  border-color: var(--c-brand, #2563eb);
  color: var(--c-brand, #2563eb);
  background: #ffffff;
  transform: translateY(-2px);
}

.sc-hero__badge-label {
  margin-top: 12px;
  font-size: 16px;
  font-weight: 400;
  line-height: 1.4;
  color: #4d4d4d;
  white-space: nowrap;
}

.sc-hero__note {
  margin-top: 28px;
  font-size: 16px;
  line-height: 1.6;
  color: #808080;
}

.sc-hero__cta {
  margin-top: 48px;
  width: 158px;
  height: 60px;
  border: 1px solid #333333;
  border-radius: 3px;
  background: transparent;
  color: #333333;
  font-size: 18px;
  font-weight: 500;
  font-family: inherit;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: border-color 0.2s ease, color 0.2s ease;
}

.sc-hero__cta--spaced {
  margin-top: 100px;
}

.sc-hero__cta:hover {
  border-color: var(--c-brand, #2563eb);
  color: var(--c-brand, #2563eb);
  background: transparent;
}

.sc-hero__visual-wrap {
  width: 100%;
  display: flex;
  justify-content: flex-end;
}

.sc-hero__visual {
  width: 100%;
  max-width: 740px;
  aspect-ratio: 16 / 10;
  border-radius: 0;
  overflow: hidden;
  background: #ffffff;
  border: 4px solid rgba(255, 255, 255, 0.88);
  box-shadow: 0 24px 56px rgba(15, 23, 42, 0.16), 0 6px 18px rgba(15, 23, 42, 0.08);
}

.sc-hero__visual img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

/* ================= 2. 卡片矩阵区 ================= */
.sc-cards-sec {
  background: #ffffff;
  display: flex;
  align-items: center;
}

.sc-cards-sec--4-flat,
.sc-cards-sec--3-flat {
  min-height: 0;
}

.sc-cards-sec--4-pain {
  min-height: 850px;
}

.sc-cards-sec--6-pain {
  min-height: 900px;
}

.sc-cards-sec__inner {
  width: 100%;
  max-width: 1480px;
  margin: 0 auto;
  padding: 72px clamp(20px, 4dvw, 56px);
}

.sc-cards-sec--4-flat .sc-cards-sec__inner,
.sc-cards-sec--3-flat .sc-cards-sec__inner {
  max-width: 1440px;
  padding: 56px clamp(20px, 4dvw, 48px) 68px;
}

.sc-cards-sec--4-flat .sc-sec-head,
.sc-cards-sec--3-flat .sc-sec-head {
  margin-bottom: 46px;
}

.sc-cards-sec--4-flat .sc-sec-head::after,
.sc-cards-sec--3-flat .sc-sec-head::after {
  bottom: -16px;
}

.sc-grid {
  display: grid;
  gap: 28px;
}

.sc-grid--4-flat {
  gap: 32px;
}

.sc-grid--4-flat,
.sc-grid--4-pain {
  grid-template-columns: repeat(4, minmax(0, 1fr));
}

.sc-grid--3-flat,
.sc-grid--6-pain {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

/* 4-flat & 3-flat 卡片（对齐物流源 Management 四卡尺寸比例） */
.sc-flat-card {
  min-height: 276px;
  background: #f5f5f5;
  border-radius: 0;
  padding: 36px 26px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  transition: transform 0.3s ease, box-shadow 0.3s ease, background-color 0.3s ease;
}

.sc-flat-card:hover {
  transform: scale(1.05);
  box-shadow: 0 3px 16px rgba(0, 0, 0, 0.14);
  background: #ffffff;
  z-index: 2;
}

.sc-flat-card__icon {
  width: 52px;
  height: 52px;
  color: var(--c-brand, #2563eb);
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.sc-flat-card__icon svg {
  width: 46px;
  height: 46px;
}

.sc-flat-card__title {
  margin-top: 20px;
  font-size: 22px;
  font-weight: 700;
  line-height: 1.35;
  color: #333333;
}

.sc-flat-card__desc {
  margin-top: 12px;
  font-size: 16px;
  line-height: 1.65;
  color: #666666;
}

/* 4-pain 左对齐痛点卡片 */
.sc-pain4-card {
  min-height: 350px;
  background: #f7f9fa;
  border-radius: 8px;
  padding: 38px 28px;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  text-align: left;
  transition: transform 0.3s ease, box-shadow 0.3s ease;
}

.sc-pain4-card:hover {
  transform: translateY(-4px);
  box-shadow: 0 10px 24px rgba(15, 23, 42, 0.1);
}

.sc-pain4-card__icon {
  width: 48px;
  height: 48px;
  color: var(--c-brand, #2563eb);
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.sc-pain4-card__icon svg {
  width: 42px;
  height: 42px;
}

.sc-pain4-card__title {
  margin-top: 22px;
  font-size: 28px;
  font-weight: 700;
  line-height: 1.3;
  color: #333333;
}

.sc-pain4-card__list {
  margin-top: 18px;
  padding-left: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.sc-pain4-card__list li {
  position: relative;
  padding-left: 16px;
  font-size: 16px;
  line-height: 1.7;
  color: #666666;
}

.sc-pain4-card__list li::before {
  content: '';
  position: absolute;
  left: 0;
  top: 10px;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--c-brand, #2563eb);
}

/* 6-pain 3×2 居中卡片 */
.sc-pain6-card {
  min-height: 308px;
  background: #f5f5f5;
  border-radius: 8px;
  padding: 38px 30px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  transition: transform 0.3s ease, box-shadow 0.3s ease, background-color 0.3s ease;
}

.sc-pain6-card:hover {
  transform: scale(1.05);
  box-shadow: 0 10px 26px rgba(0, 0, 0, 0.12);
  background: #ffffff;
  z-index: 2;
}

.sc-pain6-card__icon {
  width: 50px;
  height: 50px;
  color: var(--c-brand, #2563eb);
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.sc-pain6-card__icon svg {
  width: 44px;
  height: 44px;
}

.sc-pain6-card__title {
  margin-top: 22px;
  font-size: 20px;
  font-weight: 700;
  line-height: 1.4;
  color: #333333;
}

.sc-pain6-card__desc {
  margin-top: 14px;
  font-size: 18px;
  line-height: 1.65;
  color: #4d4d4d;
}

/* ================= 3. 全景总览横幅（visual 模板） ================= */
.sc-overview {
  min-height: 900px;
  background: #edf3f8;
  display: flex;
  align-items: center;
  justify-content: center;
}

.sc-overview__inner {
  width: 100%;
  max-width: 1360px;
  margin: 0 auto;
  padding: 84px clamp(20px, 4dvw, 56px);
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
}

.sc-overview__title {
  font-size: clamp(26px, 2.08dvw, 40px);
  font-weight: 700;
  line-height: 1.32;
  color: #333333;
  letter-spacing: 0;
}

.sc-overview__lines {
  margin-top: 24px;
  max-width: 980px;
}

.sc-overview__lines p {
  font-size: 18px;
  line-height: 34px;
  color: #666666;
}

.sc-overview__visual {
  margin-top: 44px;
  width: 100%;
  max-width: 1020px;
  aspect-ratio: 16 / 9;
  border-radius: 0;
  overflow: hidden;
  background: #ffffff;
  box-shadow: 0 20px 48px rgba(15, 23, 42, 0.14);
}

.sc-overview__visual img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

/* ================= 4. 交替 900px 图文分栏 + 2s ease both 左右滑入 ================= */
.sc-split {
  min-height: 900px;
  display: flex;
  align-items: center;
  overflow: hidden;
}

.sc-split--gray {
  background: #f2f5fa;
}

.sc-split--white {
  background: #ffffff;
}

.sc-split__inner {
  width: 100%;
  max-width: 1500px;
  margin: 0 auto;
  padding: 84px clamp(24px, 4dvw, 60px);
  display: grid;
  align-items: center;
  gap: clamp(32px, 4.2dvw, 76px);
}

.sc-split--img-right .sc-split__inner {
  grid-template-columns: minmax(0, 1fr) minmax(0, 750px);
}

.sc-split--img-left .sc-split__inner {
  grid-template-columns: minmax(0, 750px) minmax(0, 1fr);
}

.sc-split__left {
  opacity: 0;
  transform: translate3d(-100%, 0, 0);
  will-change: transform, opacity;
}

.sc-split__right {
  opacity: 0;
  transform: translate3d(100%, 0, 0);
  will-change: transform, opacity;
}

.sc-split.is-revealed .sc-split__left {
  animation-name: scSlideInLeft;
  animation-duration: 2s;
  animation-timing-function: ease;
  animation-fill-mode: both;
}

.sc-split.is-revealed .sc-split__right {
  animation-name: scSlideInRight;
  animation-duration: 2s;
  animation-timing-function: ease;
  animation-fill-mode: both;
}

@keyframes scSlideInLeft {
  from {
    opacity: 0;
    transform: translate3d(-100%, 0, 0);
  }
  to {
    opacity: 1;
    transform: translate3d(0, 0, 0);
  }
}

@keyframes scSlideInRight {
  from {
    opacity: 0;
    transform: translate3d(100%, 0, 0);
  }
  to {
    opacity: 1;
    transform: translate3d(0, 0, 0);
  }
}

.sc-split__text {
  max-width: 600px;
}

.sc-split__title {
  font-size: clamp(24px, 2.08dvw, 40px);
  font-weight: 700;
  line-height: 1.32;
  color: #333333;
  letter-spacing: 0;
  margin-bottom: 28px;
}

.sc-split__bullets {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.sc-split__bullets li {
  position: relative;
  padding-left: 20px;
  font-size: 18px;
  line-height: 1.85;
  color: #666666;
}

.sc-split__bullets li::before {
  content: '';
  position: absolute;
  left: 0;
  top: 13px;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--c-brand, #2563eb);
}

.sc-split__paragraphs {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.sc-split__para {
  font-size: 18px;
  line-height: 1.9;
  color: #666666;
}

.sc-split__media {
  width: 100%;
  max-width: 750px;
  aspect-ratio: 750 / 420;
  border-radius: 0;
  overflow: hidden;
  background: #e2e8f0;
  box-shadow: 0 18px 42px rgba(15, 23, 42, 0.12);
}

.sc-split__media img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

/* ================= 5. 五列无边框核心价值区（paperless） ================= */
.sc-val5 {
  min-height: 900px;
  background: #ffffff;
  display: flex;
  align-items: center;
}

.sc-val5__inner {
  width: 100%;
  max-width: 1500px;
  margin: 0 auto;
  padding: 84px clamp(20px, 4dvw, 56px);
}

.sc-val5__grid {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 24px;
}

.sc-val5-card {
  background: transparent;
  border: none;
  padding: 36px 14px;
  border-radius: 10px;
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  transition: transform 0.3s ease;
}

.sc-val5-card:hover {
  transform: scale(1.06);
}

.sc-val5-card__icon {
  width: 46px;
  height: 46px;
  color: var(--c-brand, #2563eb);
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.sc-val5-card__icon svg {
  width: 46px;
  height: 46px;
}

.sc-val5-card__title {
  margin-top: 26px;
  margin-bottom: 16px;
  font-size: 28px;
  font-weight: 700;
  line-height: 1.3;
  color: #333333;
}

.sc-val5-card__lines p {
  font-size: 18px;
  line-height: 1.8;
  color: #666666;
}

/* ================= 6. 四行横向核心保障优势列表（paperless） ================= */
.sc-adv {
  min-height: 900px;
  background: #f2f5fa;
  display: flex;
  align-items: center;
}

.sc-adv__inner {
  width: 100%;
  max-width: 1320px;
  margin: 0 auto;
  padding: 84px clamp(20px, 4dvw, 56px);
}

.sc-adv__list {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.sc-adv-row {
  min-height: 144px;
  width: 100%;
  background: #ffffff;
  border-radius: 8px;
  padding: 26px 44px;
  display: flex;
  align-items: center;
  gap: 32px;
  transition: box-shadow 0.25s ease, transform 0.25s ease;
}

.sc-adv-row:hover {
  box-shadow: 0 3px 6px rgba(0, 0, 0, 0.16);
}

.sc-adv-row__icon {
  width: 64px;
  height: 64px;
  border-radius: 50%;
  background: var(--c-brand-soft, #eff6ff);
  color: var(--c-brand, #2563eb);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.sc-adv-row__icon svg {
  width: 32px;
  height: 32px;
}

.sc-adv-row__body {
  flex: 1;
  min-width: 0;
}

.sc-adv-row__title {
  font-size: 24px;
  font-weight: 700;
  line-height: 1.35;
  color: #333333;
}

.sc-adv-row__desc {
  margin-top: 8px;
  font-size: 18px;
  line-height: 1.65;
  color: #666666;
}

/* ================= 响应式适配：≤1440px ================= */
@media (max-width: 1440px) {
  .sc-hero {
    min-height: 740px;
  }

  .sc-split--img-right .sc-split__inner {
    grid-template-columns: minmax(0, 1fr) minmax(0, 52%);
  }

  .sc-split--img-left .sc-split__inner {
    grid-template-columns: minmax(0, 52%) minmax(0, 1fr);
  }

  .sc-split {
    min-height: 760px;
  }

  .sc-val5-card__title {
    font-size: 23px;
  }

  .sc-val5-card__lines p {
    font-size: 16px;
  }

  .sc-pain4-card__title {
    font-size: 24px;
  }
}

/* ================= 响应式适配：≤1199px ================= */
@media (max-width: 1199px) {
  .sc-hero {
    min-height: 620px;
  }

  .sc-hero__cta--spaced {
    margin-top: 56px;
  }

  .sc-grid--4-flat,
  .sc-grid--4-pain,
  .sc-grid--6-pain {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 22px;
  }

  .sc-val5__grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 1023px) {
  .sc-cards-sec--4-flat,
  .sc-cards-sec--3-flat,
  .sc-cards-sec--4-pain,
  .sc-cards-sec--6-pain,
  .sc-overview,
  .sc-split,
  .sc-val5,
  .sc-adv {
    min-height: auto;
  }
}

/* ================= 响应式适配：≤993px（含 768px 平板） ================= */
@media (max-width: 993px) {
  .sc-hero {
    min-height: auto;
  }

  .sc-hero__inner {
    grid-template-columns: 1fr;
    padding: 52px 28px 60px;
    gap: 36px;
  }

  .sc-hero__visual-wrap {
    justify-content: flex-start;
  }

  .sc-hero__visual {
    max-width: 680px;
  }

  .sc-hero__cta,
  .sc-hero__cta--spaced {
    margin-top: 36px;
  }

  .sc-grid--3-flat {
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 18px;
  }

  .sc-flat-card {
    min-height: 250px;
    padding: 28px 18px;
  }

  .sc-flat-card__title {
    font-size: 20px;
  }

  .sc-flat-card__desc {
    font-size: 15px;
  }

  .sc-split--img-right .sc-split__inner,
  .sc-split--img-left .sc-split__inner {
    grid-template-columns: 1fr;
    padding: 64px 28px;
    gap: 32px;
  }

  .sc-split__col--text {
    order: 1;
  }

  .sc-split__col--media {
    order: 2;
  }

  .sc-split__text {
    max-width: 100%;
  }

  .sc-split__media {
    max-width: 100%;
  }

  .sc-val5__grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .sc-adv-row {
    padding: 24px 28px;
    gap: 22px;
  }
}

/* ================= 响应式适配：≤767px ================= */
@media (max-width: 767px) {
  .sc-sec-head {
    margin-bottom: 44px;
  }

  .sc-sec-head::after {
    bottom: -14px;
    width: 40px;
    height: 4px;
    margin-left: -20px;
  }

  .sc-hero__inner {
    padding: 40px 20px 48px;
    gap: 28px;
  }

  .sc-hero__badges,
  .sc-hero__badges--five {
    margin-top: 28px;
    gap: 14px 12px;
  }

  .sc-hero__badge-item {
    min-width: 52px;
  }

  .sc-hero__badge-circle {
    width: 50px;
    height: 50px;
  }

  .sc-hero__badge-circle svg {
    width: 22px;
    height: 22px;
  }

  .sc-hero__badge-label {
    margin-top: 8px;
    font-size: 13.5px;
  }

  .sc-hero__cta,
  .sc-hero__cta--spaced {
    margin-top: 28px;
    width: 144px;
    height: 48px;
    font-size: 16px;
  }

  .sc-hero__visual {
    border-radius: 0;
    border-width: 2px;
  }

  .sc-cards-sec__inner,
  .sc-overview__inner,
  .sc-val5__inner,
  .sc-adv__inner {
    padding: 52px 20px;
  }

  .sc-grid--3-flat {
    grid-template-columns: 1fr;
    gap: 16px;
  }

  .sc-flat-card:hover,
  .sc-pain6-card:hover,
  .sc-val5-card:hover {
    transform: translateY(-2px);
  }

  .sc-overview__lines p {
    font-size: 15.5px;
    line-height: 1.75;
    margin-bottom: 6px;
  }

  .sc-overview__visual {
    margin-top: 28px;
    border-radius: 0;
  }

  .sc-split--img-right .sc-split__inner,
  .sc-split--img-left .sc-split__inner {
    padding: 52px 20px;
    gap: 24px;
  }

  .sc-split__title {
    margin-bottom: 18px;
  }

  .sc-split__bullets li,
  .sc-split__para {
    font-size: 16px;
    line-height: 1.78;
  }

  .sc-split__bullets li::before {
    top: 11px;
  }

  .sc-split__media {
    border-radius: 0;
  }

  .sc-adv-row {
    min-height: auto;
    padding: 20px;
    flex-direction: column;
    align-items: flex-start;
    gap: 14px;
  }

  .sc-adv-row__icon {
    width: 52px;
    height: 52px;
  }

  .sc-adv-row__icon svg {
    width: 26px;
    height: 26px;
  }

  .sc-adv-row__title {
    font-size: 20px;
  }

  .sc-adv-row__desc {
    font-size: 15.5px;
  }
}

/* ================= 响应式适配：≤640px（含 375px 手机） ================= */
@media (max-width: 640px) {
  .sc-grid--4-flat,
  .sc-grid--4-pain,
  .sc-grid--6-pain,
  .sc-val5__grid {
    grid-template-columns: 1fr;
    gap: 16px;
  }

  .sc-flat-card,
  .sc-pain4-card,
  .sc-pain6-card {
    min-height: auto;
    padding: 28px 22px;
  }

  .sc-val5-card {
    padding: 22px 12px;
  }

  .sc-val5-card__title {
    margin-top: 18px;
    margin-bottom: 10px;
    font-size: 21px;
  }
}

/* ================= 桌面端一屏一模块视口适配 & 右侧指示点 ================= */
.sc-module-nav {
  display: none;
}

@media (min-width: 1024px) {
  .sc-hero,
  .sc-cards-sec--4-pain,
  .sc-cards-sec--6-pain,
  .sc-overview,
  .sc-split,
  .sc-val5,
  .sc-adv {
    min-height: calc(100dvh - var(--header-height, 88px));
    scroll-margin-top: var(--header-height, 88px);
    box-sizing: border-box;
  }

  .sc-cards-sec--4-flat,
  .sc-cards-sec--3-flat {
    min-height: 0;
    scroll-margin-top: var(--header-height, 88px);
    box-sizing: border-box;
  }

  .sc-module-nav {
    position: fixed;
    right: 24px;
    top: 50%;
    transform: translateY(-50%);
    z-index: 40;
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 12px;
    padding: 10px 6px;
  }

  .sc-module-nav__dot {
    position: relative;
    width: 10px;
    height: 10px;
    padding: 0;
    border: none;
    border-radius: 999px;
    background: rgba(15, 23, 42, 0.24);
    cursor: pointer;
    transition: width 0.28s ease, height 0.28s ease, background-color 0.28s ease,
      transform 0.28s ease;
  }

  .sc-module-nav__dot::after {
    content: '';
    position: absolute;
    inset: -6px -8px;
  }

  .sc-module-nav__dot:hover {
    background: rgba(37, 99, 235, 0.65);
    transform: scale(1.15);
  }

  .sc-module-nav__dot.is-active {
    width: 10px;
    height: 26px;
    background: var(--c-brand, #2563eb);
    transform: none;
  }

  .sc-module-nav__tip {
    position: absolute;
    right: calc(100% + 14px);
    top: 50%;
    transform: translateY(-50%) translateX(6px);
    padding: 5px 11px;
    border-radius: 6px;
    background: rgba(15, 23, 42, 0.88);
    color: #ffffff;
    font-size: 12px;
    font-weight: 500;
    line-height: 1.4;
    white-space: nowrap;
    pointer-events: none;
    opacity: 0;
    box-shadow: 0 4px 12px rgba(15, 23, 42, 0.18);
    transition: opacity 0.2s ease, transform 0.2s ease;
  }

  .sc-module-nav__dot:hover .sc-module-nav__tip,
  .sc-module-nav__dot:focus-visible .sc-module-nav__tip {
    opacity: 1;
    transform: translateY(-50%) translateX(0);
  }
}

@media (min-width: 1024px) and (max-height: 940px) {
  .sc-hero__inner {
    padding-top: 36px;
    padding-bottom: 36px;
  }

  .sc-hero__badges {
    margin-top: 28px;
    gap: 18px 28px;
  }

  .sc-hero__cta,
  .sc-hero__cta--spaced {
    margin-top: 34px;
    height: 52px;
  }

  .sc-hero__visual {
    max-height: calc(100dvh - 200px);
  }

  .sc-sec-head {
    margin-bottom: clamp(36px, 4dvh, 60px);
  }

  .sc-cards-sec__inner,
  .sc-overview__inner,
  .sc-split__inner,
  .sc-val5__inner,
  .sc-adv__inner {
    padding-top: 40px;
    padding-bottom: 40px;
  }

  .sc-cards-sec--4-flat .sc-cards-sec__inner,
  .sc-cards-sec--3-flat .sc-cards-sec__inner {
    padding-top: 52px;
    padding-bottom: 64px;
  }

  .sc-cards-sec--4-flat .sc-sec-head,
  .sc-cards-sec--3-flat .sc-sec-head {
    margin-bottom: 42px;
  }

  .sc-flat-card {
    min-height: 270px;
    padding: 34px 24px;
  }

  .sc-pain6-card {
    min-height: 230px;
    padding: 28px 22px;
  }

  .sc-pain4-card {
    min-height: 280px;
    padding: 28px 24px;
  }

  .sc-overview__visual {
    margin-top: 28px;
    max-height: calc(100dvh - 300px);
  }

  .sc-split__media {
    max-height: calc(100dvh - 210px);
  }

  .sc-adv-row {
    min-height: 112px;
    padding: 20px 34px;
  }

  .sc-adv__list {
    gap: 14px;
  }
}

@media (min-width: 1024px) and (max-height: 780px) {
  .sc-sec-head {
    margin-bottom: 30px;
  }

  .sc-sec-head::after {
    bottom: -14px;
  }

  .sc-cards-sec__inner,
  .sc-overview__inner,
  .sc-split__inner,
  .sc-val5__inner,
  .sc-adv__inner {
    padding-top: 28px;
    padding-bottom: 28px;
  }

  .sc-pain6-card,
  .sc-flat-card {
    min-height: 196px;
    padding: 22px 18px;
  }

  .sc-pain6-card__title,
  .sc-flat-card__title {
    margin-top: 14px;
    font-size: 18px;
  }

  .sc-pain6-card__desc,
  .sc-flat-card__desc {
    margin-top: 8px;
    font-size: 15px;
    line-height: 1.5;
  }

  .sc-overview__visual {
    margin-top: 20px;
    max-height: calc(100dvh - 270px);
  }

  .sc-adv-row {
    min-height: 92px;
    padding: 16px 28px;
    gap: 24px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .sc-split .sc-split__left,
  .sc-split .sc-split__right,
  .sc-split.is-revealed .sc-split__left,
  .sc-split.is-revealed .sc-split__right {
    opacity: 1 !important;
    transform: none !important;
    animation: none !important;
  }

  .sc-module-nav__dot,
  .sc-module-nav__tip {
    transition: none !important;
  }
}

.sc-media-empty {
  width: 100%;
  height: 100%;
  min-height: 220px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #f8fafc 0%, #f1f5f9 100%);
  border: 1px dashed #cbd5e1;
  border-radius: 0;
  color: #64748b;
  font-size: 14px;
  letter-spacing: 0.04em;
}
</style>
