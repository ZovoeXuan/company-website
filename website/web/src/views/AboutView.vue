<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getAbout, getNews, getSite } from '@/api/public'
import { openConsult } from '@/composables/consult'
import { isVideoMediaUrl } from '@/composables/livePreviewBridge'
import { isDraftPreviewMode } from '@/composables/previewMode'
import { usePageMeta } from '@/composables/usePageMeta'
import { useRealtimeSync } from '@/composables/useRealtimeSync'
import { isPlaceholderContact } from '@/utils/siteDisplay'
import type {
  AboutOfficeItem,
  AboutPage,
  NewsSummary,
  SiteConfig,
} from '@/data/types'

type TabIndex = '1' | '2' | '3'
type CityKey = string

interface HistoryMilestoneItem {
  key: string
  year: string
  bullets: string[]
}

interface AwardDisplayItem {
  name: string
  issuer: string
  imageUrl?: string | null
  serial: string
}

interface CertWallItem {
  title: string
  code: string
  category: string
  imageUrl?: string | null
}

interface DisplayNewsRow {
  id: string
  title: string
  summary: string
  displayTime: string
  coverUrl: string
  isFallback?: boolean
}

interface WelfareItem {
  key: string
  title: string
  iconImage?: string
}

interface JobOpeningItem {
  key: string
  title: string
  icon?: string
  iconImage?: string
  duties: string[]
  requirements: string[]
  location: string
}

interface WorkplaceCityInfo {
  key: CityKey
  label: string
  officeTitle: string
  address: string
  landmark: string
  riverLabel: string
  roads: [string, string, string]
  image: string
}

const route = useRoute()
const router = useRouter()

const data = ref<AboutPage | null>(null)
const siteConfig = ref<SiteConfig | null>(null)
const siteName = ref('鑫链科技')

const activeIndex = ref<TabIndex>('1')
const activeOfficeIndex = ref(0)

const newsPage = ref(1)
const newsPageSize = 6
const newsTotal = ref(0)
const newsItems = ref<NewsSummary[]>([])
const newsLoading = ref(false)

const activeWorkplaceIndex = ref(0)

const resolvedTabs = computed<Array<{ index: TabIndex; label: string }>>(() => {
  const custom = Array.isArray(data.value?.tabLabels) ? data.value!.tabLabels : []
  return [
    { index: '1', label: custom[0]?.trim() || '公司概况' },
    { index: '2', label: custom[1]?.trim() || '新闻资讯' },
    { index: '3', label: custom[2]?.trim() || '招贤纳士' },
  ]
})

const displayBrandName = computed(() => {
  const raw = (siteName.value || '').trim()
  if (!raw || raw === '企业官网') return '鑫链科技'
  return raw
})

const heroHeadline = computed(
  () => data.value?.heroTitle?.trim() || '前沿科技与产业深度融合 为企业打造数字化供应链生态',
)

usePageMeta(() => ({
  title: '关于我们',
  description:
    data.value?.intro?.slice(0, 120) ||
    `${displayBrandName.value}致力于前沿物联网科技与产业深度融合，了解公司简介、发展历程、资质荣誉、新闻资讯与招贤纳士。`,
}))

function scrollToSectionId(id: string) {
  void nextTick(() => {
    window.setTimeout(() => {
      document.getElementById(id)?.scrollIntoView({
        behavior: 'smooth',
        block: 'start',
      })
    }, 120)
  })
}

const ABOUT_SECTION_HASHES = new Set([
  '#about-intro',
  '#about-milestones',
  '#about-honors',
  '#about-contact',
])

function syncTabFromQuery() {
  const idxParam = String(route.query.activeIndex || '').trim()
  const legacyTab = String(route.query.tab || '').trim().toLowerCase()
  const hashId = ABOUT_SECTION_HASHES.has(route.hash) ? route.hash.slice(1) : ''

  if (idxParam === '1' || idxParam === '2' || idxParam === '3') {
    activeIndex.value = idxParam
    if (hashId && idxParam === '1') {
      scrollToSectionId(hashId)
    }
    return
  }

  if (legacyTab === 'media') {
    activeIndex.value = '2'
  } else if (legacyTab === 'join') {
    activeIndex.value = '3'
  } else if (legacyTab === 'milestones') {
    activeIndex.value = '1'
    scrollToSectionId('about-milestones')
  } else {
    activeIndex.value = '1'
    if (hashId) {
      scrollToSectionId(hashId)
    }
  }
}

watch(
  () => [route.query.activeIndex, route.query.tab, route.hash],
  () => {
    syncTabFromQuery()
  },
)

function switchTab(idx: TabIndex) {
  activeIndex.value = idx
  router.replace({ path: '/about', query: { activeIndex: idx } }).catch(() => {})
}

/* ==================== Tab 1: 公司简介 + 愿景使命价值观 + 发展历程 ==================== */
const introImageUrl = computed(() =>
  typeof data.value?.introImage === 'string' ? data.value.introImage : '/images/hm2-slide-3.jpg',
)

const introParagraphs = computed<string[]>(() => {
  const raw = (data.value?.intro || '').trim()
  if (raw) {
    const split = raw
      .split(/\n+/)
      .map((s) => s.trim())
      .filter(Boolean)
    if (split.length > 0) return split
  }
  const brand = displayBrandName.value
  return [
    `${brand}是一家专注于产业物联网与数字化供应链协同创新的高新技术科技企业。公司深耕智能感知硬件、AI 边缘视觉算法、云原生协同架构与行业大数据分析，致力于打通生产制造、商贸流通、仓储枢纽与干线运力之间的信息壁垒，为企业打造端到端可视、可控、可优的数字化供应链基础设施。`,
    `依托自主研发的智能车载终端、全链路订单协同平台（OTWB）、多式联运控制塔与主动安全风控中心，${brand}实现了从寻源计划、订单排程、智能调度、在途安全监控到电子回单与业财一体结算的全流程数字化闭环，广泛服务于先进制造、能源化工、快消零售、医药冷链及现代综合物流等核心行业。`,
    `目前，${brand}已在珠海、上海、北京、深圳等重点城市布局研发创新基地与本地化运营服务中心，累计获得多项国家发明专利、核心软件著作权及国际权威质量与信息安全管理体系认证，平台日均稳定承载海量物联网设备连接与跨区域业务协同指令。`,
    `面向数字技术与实体经济深度融合的新时代，${brand}始终秉持长期主义与务实创新精神，持续升级产业物联网底座与智能化供应链产品矩阵，携手生态合作伙伴推动产业链协同提效与数字化精益经营。`,
  ]
})

const vmvCards = computed(() => {
  const vision =
    data.value?.vision?.trim() ||
    '成为领先的产业物联网与数字供应链服务提供商，成就企业数字化精益经营！'
  const mission =
    data.value?.mission?.trim() || '科技赋能产业，数据驱动协同，让每一环运行透明高效！'
  const valuesJoined =
    Array.isArray(data.value?.values) && data.value!.values!.length > 0
      ? data
          .value!.values!.map((v) => v?.title?.trim())
          .filter(Boolean)
          .join('、')
      : ''
  const values = valuesJoined
    ? `${valuesJoined}！`
    : '客户第一、团队合作、务实笃行、诚信创新、持续进化！'

  return [
    { key: 'vision', watermark: 'VISION', title: '公司的愿景', text: vision },
    { key: 'mission', watermark: 'MISSION', title: '公司的使命', text: mission },
    { key: 'values', watermark: 'VALUES', title: '公司的价值观', text: values },
  ]
})

const FALLBACK_MILESTONES: Array<{ year: string; title?: string; description: string }> = [
  { year: '2018', description: '公司正式成立，启动产业物联网与数字化供应链协同平台研发' },
  { year: '2019', description: '发布第一代智能车载感知与在途可视化系统，落地制造标杆客户' },
  { year: '2020', description: '推出 OTWB 全链路协同平台，贯通订单、仓储与干线运输闭环' },
  { year: '2021', description: '获评国家高新技术企业，上海华东与北京华北服务中心相继启用' },
  { year: '2023', description: '上线 AI 主动安全风控与多式联运控制塔，生态协同运力破十万级' },
  { year: '2025', description: '通过 ISO27001 信息安全认证与双软认定，升级供应链数据中台' },
  { year: '2026', description: '深化行业大模型与物联感知融合，赋能千余家企业数字化精益经营' },
]

function buildMilestoneBullets(title?: string, description?: string): string[] {
  const cleanTitle = (title || '').trim()
  const cleanDesc = (description || '').trim()
  const parts = cleanDesc
    ? cleanDesc
        .split(/[\r\n；;]+/)
        .map((s) => s.trim())
        .filter(Boolean)
    : []
  const bullets: string[] = []
  if (cleanTitle) {
    const dup = parts.length > 0 && parts[0].startsWith(cleanTitle)
    if (!dup) bullets.push(cleanTitle)
  }
  bullets.push(...parts)
  return bullets.length > 0 ? bullets : ['关键发展里程碑节点']
}

const historyMilestones = computed<HistoryMilestoneItem[]>(() => {
  const raw = Array.isArray(data.value?.milestones)
    ? data.value!.milestones.filter((m) => m && m.year)
    : []
  const source = raw.length >= 2 ? raw : FALLBACK_MILESTONES
  return source.map((m, idx) => ({
    key: `${m.year}-${idx}`,
    year: String(m.year).trim(),
    bullets: buildMilestoneBullets(m.title, m.description),
  }))
})

interface HistoryLoopItem {
  item: HistoryMilestoneItem
  idx: number
  cycle: number
  loopKey: string
}

const historyLoopItems = computed<HistoryLoopItem[]>(() => {
  const list = historyMilestones.value
  if (list.length === 0) return []
  const out: HistoryLoopItem[] = []
  for (let cycle = 0; cycle < 3; cycle++) {
    for (let idx = 0; idx < list.length; idx++) {
      const item = list[idx]!
      out.push({
        item,
        idx,
        cycle,
        loopKey: `${cycle}-${idx}-${item.key}`,
      })
    }
  }
  return out
})

const historyCursor = ref(historyMilestones.value.length)
const historyAnimating = ref(true)
const historyTrackRef = ref<HTMLElement | null>(null)
const isHistoryDragging = ref(false)
const dragOffsetPx = ref(0)
let historyAutoTimer: ReturnType<typeof setInterval> | null = null
let historySafetyTimer: ReturnType<typeof setTimeout> | null = null
let dragPointerId: number | null = null
let dragStartX = 0
let dragStartY = 0
let dragAxis: 'none' | 'x' | 'y' = 'none'
let suppressCardClickUntil = 0

function wrapHistoryIdx(idx: number): number {
  const len = historyMilestones.value.length
  if (len === 0) return 0
  return ((idx % len) + len) % len
}

const activeHistoryIdx = computed(() => wrapHistoryIdx(historyCursor.value))

watch(
  () => historyMilestones.value.length,
  (len) => {
    if (historySafetyTimer !== null) {
      clearTimeout(historySafetyTimer)
      historySafetyTimer = null
    }
    historyAnimating.value = false
    historyCursor.value = len > 0 ? len : 0
    void nextTick(() => {
      void historyTrackRef.value?.offsetWidth
      requestAnimationFrame(() => {
        requestAnimationFrame(() => {
          historyAnimating.value = true
        })
      })
    })
  },
)

function normalizeHistoryCursor() {
  const N = historyMilestones.value.length
  if (N <= 1) return
  if (historySafetyTimer !== null) {
    clearTimeout(historySafetyTimer)
    historySafetyTimer = null
  }
  if (historyCursor.value >= N && historyCursor.value < 2 * N) return
  historyAnimating.value = false
  historyCursor.value = N + wrapHistoryIdx(historyCursor.value)
  void nextTick(() => {
    void historyTrackRef.value?.offsetWidth
    requestAnimationFrame(() => {
      requestAnimationFrame(() => {
        historyAnimating.value = true
      })
    })
  })
}

function scheduleHistoryWrapSafety() {
  if (historySafetyTimer !== null) {
    clearTimeout(historySafetyTimer)
  }
  historySafetyTimer = setTimeout(() => {
    historySafetyTimer = null
    normalizeHistoryCursor()
  }, 540)
}

function onHistoryTransitionEnd(e: TransitionEvent) {
  if (e.target !== e.currentTarget || e.propertyName !== 'transform') return
  normalizeHistoryCursor()
}

function stepHistory(delta: number) {
  const N = historyMilestones.value.length
  if (N <= 1 || delta === 0) return
  const nextCursor = historyCursor.value + delta
  if (nextCursor < 1 || nextCursor >= 3 * N - 1) {
    if (historySafetyTimer !== null) {
      clearTimeout(historySafetyTimer)
      historySafetyTimer = null
    }
    historyAnimating.value = false
    historyCursor.value = N + wrapHistoryIdx(historyCursor.value)
    void nextTick(() => {
      void historyTrackRef.value?.offsetWidth
      requestAnimationFrame(() => {
        requestAnimationFrame(() => {
          historyAnimating.value = true
          historyCursor.value += delta
          scheduleHistoryWrapSafety()
        })
      })
    })
    return
  }
  historyAnimating.value = true
  historyCursor.value = nextCursor
  scheduleHistoryWrapSafety()
}

function selectHistoryLoop(loopIdx: number) {
  if (Date.now() < suppressCardClickUntil) return
  if (historyMilestones.value.length <= 1) return
  const delta = loopIdx - historyCursor.value
  if (delta !== 0) stepHistory(delta)
}

function onHistoryPointerDown(e: PointerEvent) {
  if (historyMilestones.value.length <= 1) return
  if (e.pointerType === 'mouse' && e.button !== 0) return
  if (e.target instanceof Element) {
    const bulletsEl = e.target.closest('.g7-history-bullets')
    if (bulletsEl && bulletsEl.scrollHeight > bulletsEl.clientHeight) {
      const rect = bulletsEl.getBoundingClientRect()
      if (e.clientX >= rect.right - 14) return
    }
  }
  dragPointerId = e.pointerId
  dragStartX = e.clientX
  dragStartY = e.clientY
  dragAxis = 'none'
  dragOffsetPx.value = 0
  stopHistoryAutoplay()
}

function onHistoryPointerMove(e: PointerEvent) {
  if (dragPointerId === null || e.pointerId !== dragPointerId) return
  const dx = e.clientX - dragStartX
  const dy = e.clientY - dragStartY
  if (dragAxis === 'none') {
    if (Math.abs(dx) < 6 && Math.abs(dy) < 6) return
    if (Math.abs(dy) > Math.abs(dx)) {
      dragAxis = 'y'
      dragPointerId = null
      isHistoryDragging.value = false
      dragOffsetPx.value = 0
      startHistoryAutoplay()
      return
    }
    dragAxis = 'x'
    isHistoryDragging.value = true
    try {
      ;(e.currentTarget as HTMLElement)?.setPointerCapture?.(e.pointerId)
    } catch {
      // ignore pointer capture issues
    }
  }
  if (dragAxis === 'x') {
    if (e.cancelable) e.preventDefault()
    dragOffsetPx.value = dx
  }
}

function onHistoryPointerEnd(e: PointerEvent) {
  if (dragPointerId === null || e.pointerId !== dragPointerId) return
  const finalDx = dragAxis === 'x' ? dragOffsetPx.value : 0
  try {
    if ((e.currentTarget as HTMLElement)?.hasPointerCapture?.(e.pointerId)) {
      ;(e.currentTarget as HTMLElement)?.releasePointerCapture?.(e.pointerId)
    }
  } catch {
    // ignore
  }
  dragPointerId = null
  dragAxis = 'none'
  isHistoryDragging.value = false
  dragOffsetPx.value = 0
  if (Math.abs(finalDx) > 8) {
    suppressCardClickUntil = Date.now() + 260
  }
  if (Math.abs(finalDx) >= 50) {
    stepHistory(finalDx > 0 ? -1 : 1)
  }
  startHistoryAutoplay()
}

function selectHistory(idx: number) {
  const N = historyMilestones.value.length
  if (N <= 1) return
  const target = N + wrapHistoryIdx(idx)
  const delta = target - historyCursor.value
  if (delta !== 0) stepHistory(delta)
}

function stopHistoryAutoplay() {
  if (historyAutoTimer !== null) {
    clearInterval(historyAutoTimer)
    historyAutoTimer = null
  }
}

function startHistoryAutoplay() {
  stopHistoryAutoplay()
  if (historyMilestones.value.length <= 1) return
  historyAutoTimer = setInterval(() => {
    stepHistory(1)
  }, 5000)
}

/* ==================== Tab 1B: 资质荣誉 ==================== */
const FALLBACK_AWARDS: AwardDisplayItem[] = [
  {
    name: '国家高新技术企业',
    issuer: '高新技术企业认定管理机构颁授',
    serial: 'GR202444002819',
  },
  {
    name: '专精特新科技企业',
    issuer: '工业和信息化主管部门权威认定',
    serial: 'ZJTX-GD-202409',
  },
  {
    name: 'ISO9001 质量管理体系认证',
    issuer: '国际标准化质量管理体系认证证书',
    serial: 'QMS-CN-900182',
  },
  {
    name: 'ISO27001 信息安全管理认证',
    issuer: '国际信息安全管理体系权威认证',
    serial: 'ISMS-27001-639',
  },
  {
    name: '工业物联网技术创新奖',
    issuer: '中国产业物联网创新发展峰会组委会',
    serial: 'IIOT-AWARD-2025',
  },
  {
    name: '智慧供应链标杆服务商',
    issuer: '全国数字化供应链生态合作联盟',
    serial: 'DSC-BENCH-086',
  },
  {
    name: '双软认定高成长企业',
    issuer: '软件行业协会软件企业与软件产品评估',
    serial: 'SR-CERT-202518',
  },
  {
    name: '年度数字化转型实践金奖',
    issuer: '中国企业数字化领航实践评选委员会',
    serial: 'DT-GOLD-202501',
  },
]

const resolvedAwards = computed<AwardDisplayItem[]>(() => {
  const raw = Array.isArray(data.value?.qualifications)
    ? data.value!.qualifications.filter((q) => q && q.name)
    : []
  if (raw.length > 0) {
    return raw.map((q, idx) => ({
      name: q.name,
      issuer: q.description?.trim() || '权威行业机构颁授认证',
      imageUrl: q.imageUrl || null,
      serial: `CERT-${202401 + idx}`,
    }))
  }
  return FALLBACK_AWARDS
})

const CERT_WALL_ITEMS: CertWallItem[] = [
  {
    category: '发明专利证书',
    title: '智能车载多源边缘感知方法及系统',
    code: 'ZL 2022 1 0864219.X',
  },
  {
    category: '软件著作权登记',
    title: 'OTWB 全链路订单协同调度平台 V3.0',
    code: '软著登字第 10845210 号',
  },
  {
    category: '管理体系认证',
    title: 'ISO/IEC 20000 信息技术服务管理认证',
    code: 'ITSM-CN-20000-518',
  },
  {
    category: '核心软件著作权',
    title: '数字供应链控制塔与智能预警系统 V4.0',
    code: '软著登字第 11692038 号',
  },
  {
    category: '软件能力成熟度',
    title: 'CMMI Level 3 研发管理成熟度国际认证',
    code: 'CMMI-DEV-ML3-9042',
  },
  {
    category: '发明专利证书',
    title: '基于主动视觉算法的在途风控评估装置',
    code: 'ZL 2023 1 0519302.6',
  },
  {
    category: '软件著作权登记',
    title: '多式联运路径优化与碳排核算引擎 V2.0',
    code: '软著登字第 12308941 号',
  },
]

const resolvedCertWall = computed<CertWallItem[]>(() => {
  const raw = Array.isArray(data.value?.certificates)
    ? data.value!.certificates!.filter((c) => c && c.title)
    : []
  if (raw.length > 0) {
    return raw.map((c, idx) => ({
      category: c.category?.trim() || '权威资质认证',
      title: c.title,
      code: c.code?.trim() || `CERT-${202401 + idx}`,
      imageUrl: c.imageUrl || null,
    }))
  }
  return CERT_WALL_ITEMS
})

const activeCertIndex = ref(Math.floor(CERT_WALL_ITEMS.length / 2))

watch(
  () => resolvedCertWall.value.length,
  (len) => {
    if (len > 0) {
      activeCertIndex.value = Math.floor(len / 2)
    } else {
      activeCertIndex.value = 0
    }
  },
  { immediate: true },
)

function certSheetStyle(cIdx: number): Record<string, string | number> {
  const offset = cIdx - activeCertIndex.value
  const abs = Math.abs(offset)
  const scale = Math.max(0.62, 1 - abs * 0.085)
  const zIndex = Math.max(1, 30 - abs * 3)
  const opacity = abs > 4 ? Math.max(0.3, 1 - (abs - 4) * 0.25) : 1
  return {
    transform: `translateX(calc(${offset} * var(--cert-step, 128px))) scale(${scale.toFixed(3)})`,
    zIndex,
    opacity,
  }
}

function stepCert(delta: number) {
  const len = resolvedCertWall.value.length
  if (len <= 1) return
  activeCertIndex.value = (activeCertIndex.value + delta + len) % len
}

/* ==================== Shared Lightbox Modal ==================== */
type LightboxKind = 'award' | 'cert' | 'milestone'

interface LightboxEntry {
  imageUrl: string
  title: string
  subtitle: string
  meta: string
}

const lightboxOpen = ref(false)
const lightboxKind = ref<LightboxKind>('award')
const lightboxIndex = ref(0)

const lightboxItems = computed<LightboxEntry[]>(() => {
  if (lightboxKind.value === 'milestone') {
    const img = data.value?.milestonesImage?.trim() || ''
    return img
      ? [
          {
            imageUrl: img,
            title: '发展历程',
            subtitle: displayBrandName.value,
            meta: '',
          },
        ]
      : []
  }
  if (lightboxKind.value === 'cert') {
    return resolvedCertWall.value.map((c) => ({
      imageUrl: c.imageUrl || '',
      title: c.title,
      subtitle: c.category,
      meta: c.code,
    }))
  }
  return resolvedAwards.value.map((a) => ({
    imageUrl: a.imageUrl || '',
    title: a.name,
    subtitle: a.issuer,
    meta: a.serial,
  }))
})

const currentLightboxItem = computed<LightboxEntry | null>(
  () => lightboxItems.value[lightboxIndex.value] ?? null,
)

function openGallery(kind: LightboxKind, index = 0) {
  lightboxKind.value = kind
  lightboxIndex.value = Math.max(0, index)
  lightboxOpen.value = true
}

function closeLightbox() {
  lightboxOpen.value = false
}

function stepLightbox(delta: number) {
  const len = lightboxItems.value.length
  if (len <= 1) return
  lightboxIndex.value = (lightboxIndex.value + delta + len) % len
  if (lightboxKind.value === 'cert') {
    activeCertIndex.value = lightboxIndex.value
  }
}

function handleCertClick(cIdx: number) {
  activeCertIndex.value = cIdx
  openGallery('cert', cIdx)
}

function handleLightboxKeydown(e: KeyboardEvent) {
  if (!lightboxOpen.value) return
  if (e.key === 'Escape') {
    e.preventDefault()
    closeLightbox()
  } else if (e.key === 'ArrowLeft') {
    e.preventDefault()
    stepLightbox(-1)
  } else if (e.key === 'ArrowRight') {
    e.preventDefault()
    stepLightbox(1)
  }
}

/* ==================== Tab 1C: 联系我们 ==================== */
const FALLBACK_OFFICES: AboutOfficeItem[] = [
  {
    city: '珠海总部及研发中心',
    phone: '0756-8888688',
    address: '广东省珠海市香洲区富力优派广场 F 栋 2708',
    image: '/images/hm2-slide-3.jpg',
    mapX: 62.5,
    mapY: 44.5,
  },
  {
    city: '深圳运营与交付中心',
    phone: '0756-8888688',
    address: '服务大湾区重点产业物联网与智慧供应链数字化项目交付',
    image: '/images/hm2-slide-1.jpg',
    mapX: 71.5,
    mapY: 38.5,
  },
]

const officesList = computed<AboutOfficeItem[]>(() => {
  const raw = Array.isArray(data.value?.offices)
    ? data.value!.offices!.filter((o) => o && o.city)
    : []
  if (raw.length > 0) {
    return raw.map((o, idx) => {
      const preset = FALLBACK_OFFICES[idx % FALLBACK_OFFICES.length]
      return {
        ...o,
        image: o.image || preset.image,
        mapX: o.mapX ?? preset.mapX,
        mapY: o.mapY ?? preset.mapY,
      }
    })
  }
  return FALLBACK_OFFICES
})

const officeItemRefs = ref<Array<HTMLElement | null>>([])

function setOfficeItemRef(el: unknown, idx: number) {
  officeItemRefs.value[idx] = el instanceof HTMLElement ? el : null
}

function selectOfficeFromMap(oIdx: number) {
  activeOfficeIndex.value = oIdx
  const target = officeItemRefs.value[oIdx]
  if (target) {
    target.scrollIntoView({ block: 'nearest', behavior: 'smooth' })
  }
}

const KNOWN_CITIES = [
  '珠海',
  '广州',
  '深圳',
  '香港',
  '北京',
  '上海',
  '成都',
  '西安',
  '杭州',
  '南京',
  '武汉',
  '重庆',
  '天津',
  '苏州',
  '厦门',
  '大湾区',
]

function shortCityLabel(city: string): string {
  const matched = KNOWN_CITIES.find((c) => city.includes(c))
  if (matched) return matched
  return city.replace(/(总部|研发中心|项目交付中心|交付中心|运营中心|服务中心|分公司|办事处).*/g, '').slice(0, 3) || city.slice(0, 2)
}

const displayEmail = computed(() => {
  const aboutHr = data.value?.hrEmail?.trim()
  if (aboutHr && !isPlaceholderContact(aboutHr)) {
    return aboutHr
  }
  const emails = siteConfig.value?.contactEmails ?? []
  const hrCandidate = emails.find(
    (item) =>
      item?.email &&
      !isPlaceholderContact(item.email) &&
      (item.desc?.includes('招聘') || item.desc?.includes('HR') || item.email.toLowerCase().startsWith('hr@')),
  )
  if (hrCandidate) return hrCandidate.email.trim()

  const firstValid = emails.find((item) => item?.email && !isPlaceholderContact(item.email))
  if (firstValid) return firstValid.email.trim()

  const contactEmail = siteConfig.value?.contact?.email
  if (contactEmail && !isPlaceholderContact(contactEmail)) {
    return contactEmail.trim()
  }
  return 'hr@xinlian-tech.com'
})

/* ==================== Tab 2: 新闻资讯 ==================== */
const FALLBACK_NEWS: DisplayNewsRow[] = [
  {
    id: 'fallback-1',
    title: '鑫链科技新一代数字供应链控制塔正式发布，助力制造企业全链路实时协同',
    summary:
      '融合多源物联网感知与智能运筹算法，新一代控制塔实现跨区域订单追踪、异常智能预警与多式联运动态调度，帮助大型货主企业显著提升交付准时率。',
    displayTime: '2026-03-18',
    coverUrl: '/images/dashboard.jpg',
    isFallback: true,
  },
  {
    id: 'fallback-2',
    title: '深化产业物联网场景落地，鑫链科技携手华南制造龙头共建智慧厂区协同标杆',
    summary:
      '通过厂区预约排队、智能道闸识别、无人值守地磅与月台可视化调度一体化部署，车辆平均在厂周转耗时缩短 38%，全面消除厂门拥堵痛点。',
    displayTime: '2026-02-26',
    coverUrl: '/images/factory.jpg',
    isFallback: true,
  },
  {
    id: 'fallback-3',
    title: 'AI 主动安全风控引擎再升级，护航冷链与危化品干线运输全天候零盲区监管',
    summary:
      '搭载新一代边缘视觉感知终端与云端风控模型，支持疲劳驾驶识别、温湿度偏离毫秒级告警及 7×24 小时安全管家闭环干预，大幅降低在途风险事故率。',
    displayTime: '2026-01-19',
    coverUrl: '/images/device.jpg',
    isFallback: true,
  },
  {
    id: 'fallback-4',
    title: '打通业财一体最后一公里，OTWB 协同平台电子回单与自动清分模块全面上线',
    summary:
      '基于可信电子签章与智能计费规则引擎，实现运输任务完成后自动触发电子回单签署、运费多维对账及发票合规校验，结算对账效率提升 60% 以上。',
    displayTime: '2025-12-12',
    coverUrl: '/images/data.jpg',
    isFallback: true,
  },
  {
    id: 'fallback-5',
    title: '荣获年度智慧供应链标杆服务商殊荣，技术创新实力再获行业权威认可',
    summary:
      '在全国数字化供应链生态峰会上，鑫链科技凭借扎实的物联网底层能力与丰富的行业标杆实践脱颖而出，斩获年度标杆服务商与技术创新双项大奖。',
    displayTime: '2025-11-25',
    coverUrl: '/images/electronics.jpg',
    isFallback: true,
  },
  {
    id: 'fallback-6',
    title: '构建绿色低碳智慧物流体系，多式联运路径优化算法助力企业精准降本减排',
    summary:
      '依托公铁水多式联运运力池与实时路网大数据，智能推荐兼顾时效、成本与碳足迹的最优联运方案，赋能企业高质量履行绿色供应链可持续发展目标。',
    displayTime: '2025-10-30',
    coverUrl: '/images/hm2-slide-1.jpg',
    isFallback: true,
  },
]

const NEWS_FALLBACK_COVERS = [
  '/images/dashboard.jpg',
  '/images/factory.jpg',
  '/images/device.jpg',
  '/images/data.jpg',
  '/images/electronics.jpg',
  '/images/hm2-slide-1.jpg',
]

const displayNewsRows = computed<DisplayNewsRow[]>(() => {
  if (newsItems.value.length > 0) {
    return newsItems.value.map((item, idx) => ({
      id: String(item.id),
      title: item.title,
      summary:
        item.summary?.trim() ||
        `${displayBrandName.value}持续聚焦产业物联网与数字化供应链创新实践，推动行业高质量协同发展。`,
      displayTime: item.displayTime || '2026-01-15',
      coverUrl: item.cover?.url || NEWS_FALLBACK_COVERS[idx % NEWS_FALLBACK_COVERS.length],
      isFallback: false,
    }))
  }
  return FALLBACK_NEWS
})

const totalNewsPages = computed(() => {
  if (newsItems.value.length > 0 && newsTotal.value > 0) {
    return Math.max(1, Math.ceil(newsTotal.value / newsPageSize))
  }
  return 1
})

const visiblePageNumbers = computed<number[]>(() => {
  const total = totalNewsPages.value
  const current = newsPage.value
  const pages: number[] = []
  const start = Math.max(1, current - 2)
  const end = Math.min(total, start + 4)
  for (let p = Math.max(1, end - 4); p <= end; p++) {
    pages.push(p)
  }
  return pages
})

async function loadNewsPage(page: number) {
  const target = Math.max(1, page)
  newsPage.value = target
  newsLoading.value = true
  try {
    const res = await getNews({ page: target, pageSize: newsPageSize })
    newsItems.value = Array.isArray(res?.items) ? res.items : []
    newsTotal.value = typeof res?.total === 'number' ? res.total : newsItems.value.length
  } catch {
    if (target === 1) {
      newsItems.value = []
      newsTotal.value = 0
    }
  } finally {
    newsLoading.value = false
  }
}

function goNewsPage(page: number) {
  if (page < 1 || page > totalNewsPages.value || page === newsPage.value) return
  void loadNewsPage(page)
  document.getElementById('part')?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

/* ==================== Tab 3: 招贤纳士 ==================== */
const WELFARE_ITEMS: WelfareItem[] = [
  { key: 'salary', title: '薪酬及五险一金' },
  { key: 'leave', title: '带薪年假' },
  { key: 'overtime', title: '加班福利' },
  { key: 'teambuild', title: '团建活动' },
  { key: 'festival', title: '节庆关怀' },
  { key: 'checkup', title: '年度体检' },
]

const JOB_OPENINGS: JobOpeningItem[] = [
  {
    key: 'java',
    title: '高级 Java 开发工程师',
    duties: [
      '负责数字化供应链协同平台（OTWB）、智能调度及业财清分核心微服务架构设计与研发；',
      '主导高并发物联网设备上报数据接入、分布式消息队列及数据库读写性能优化；',
      '参与核心业务领域建模、代码评审与技术攻关，保障生产系统高可用稳定运行。',
    ],
    requirements: [
      '本科及以上学历，计算机或软件工程相关专业，5 年以上 Java 后端研发经验；',
      '精通 Spring Boot / Spring Cloud 微服务体系，深入理解 MySQL、Redis、Kafka 等中间件调优；',
      '具备物流供应链、工业物联网或大型企业级 SaaS 平台核心研发经验者优先。',
    ],
    location: '珠海 / 上海',
  },
  {
    key: 'frontend',
    title: '资深前端开发工程师',
    duties: [
      '负责数字供应链控制塔、GIS 实时轨迹大屏及企业管理中台的前端架构设计与核心模块开发；',
      '建设高复用企业级 UI 组件库与前端工程化规范，持续提升复杂业务界面的交互流畅度；',
      '与产品经理、UI 设计师及后端团队紧密协作，高质量推进产品版本迭代落地。',
    ],
    requirements: [
      '本科及以上学历，3 年以上现代前端开发经验，精通 Vue3、TypeScript 及主流前端工程化工具链；',
      '熟悉 Canvas / SVG / ECharts / WebGL 地图可视化及大规模实时数据渲染性能优化；',
      '具备良好的代码审美、架构抽象能力及跨端（Web / 小程序 / H5）开发实践经验。',
    ],
    location: '珠海 / 上海',
  },
  {
    key: 'iot',
    title: '物联网嵌入式工程师',
    duties: [
      '负责智能车载定位终端、冷链温控传感器及边缘视觉网关的嵌入式固件开发与调试；',
      '实现多传感器数据采集融合、4G/5G 弱网断点续传协议及 OTA 远程安全升级机制；',
      '配合硬件及测试团队完成整机可靠性验证、功耗优化与量产交付技术支持。',
    ],
    requirements: [
      '本科及以上学历，电子信息、自动化或通信工程相关专业，3 年以上嵌入式研发经验；',
      '精通 C / C++ 语言与 RTOS / Embedded Linux 系统开发，熟悉 CAN、RS485、UART、MQTT、JT/T808 协议；',
      '具备车载智能硬件、工业物联网网关或高精度北斗定位设备量产经验者优先。',
    ],
    location: '珠海',
  },
  {
    key: 'pm',
    title: '数字供应链产品经理',
    duties: [
      '负责订单协同、智能配载调度、厂区预约协同及在途可视化产品的全生命周期规划与设计；',
      '深入制造、快消、能源化工等大中型客户一线调研业务痛点，输出高质量产品方案与原型文档；',
      '协同研发、算法与实施交付团队推进版本落地，持续跟踪客户使用指标与业务商业价值。',
    ],
    requirements: [
      '本科及以上学历，3 年以上 B 端供应链、TMS / WMS / OMS 或产业互联网产品规划经验；',
      '具备清晰的复杂业务流程抽象能力、跨系统集成视野与良好的数据驱动迭代意识；',
      '沟通推进能力出色，有大型制造或商贸流通企业数字化转型落地项目经验者优先。',
    ],
    location: '珠海 / 上海 / 北京',
  },
  {
    key: 'solution',
    title: '大客户解决方案经理',
    duties: [
      '面向制造、能源化工、医药冷链及大型物流集团客户，负责售前业务诊断与数字化供应链整体方案设计；',
      '主导高层业务汇报、产品深度演示、标书技术方案撰写及 POC 概念验证场景落地；',
      '沉淀行业标准化解决方案白皮书与标杆案例方法论，赋能区域业务团队市场拓展。',
    ],
    requirements: [
      '本科及以上学历，4 年以上企业级供应链软件、工业物联网或管理咨询售前方案经验；',
      '深刻理解生产制造与现代物流业务运作逻辑，具备优秀的方案架构呈现与高层对话能力；',
      '逻辑严谨、抗压能力强，适应适度全国重点客户差旅支持。',
    ],
    location: '上海 / 北京 / 珠海',
  },
]

const resolvedWelfareItems = computed<WelfareItem[]>(() => {
  const raw = Array.isArray(data.value?.welfareItems)
    ? data.value!.welfareItems!.filter((w) => w && w.title)
    : []
  if (raw.length > 0) {
    return raw.map((w, idx) => ({
      key: w.key?.trim() || `salary-${idx}`,
      title: w.title,
      iconImage: w.iconImage?.trim() || '',
    }))
  }
  return WELFARE_ITEMS
})

const resolvedJobOpenings = computed<JobOpeningItem[]>(() => {
  const raw = Array.isArray(data.value?.jobOpenings)
    ? data.value!.jobOpenings!.filter((j) => j && j.title)
    : []
  if (raw.length > 0) {
    return raw.map((j, idx) => ({
      key: j.key?.trim() || `job-${idx}`,
      title: j.title,
      icon: j.icon?.trim() || 'default',
      iconImage: j.iconImage?.trim() || '',
      location: j.location?.trim() || '珠海 / 上海',
      duties: Array.isArray(j.duties) ? j.duties : [],
      requirements: Array.isArray(j.requirements) ? j.requirements : [],
    }))
  }
  return JOB_OPENINGS
})

const PRESET_CITY_SCENERY: Array<{
  keyword: string
  shortLabel: string
  landmark: string
  riverLabel: string
  roads: [string, string, string]
  fallbackImage: string
}> = [
  {
    keyword: '珠海',
    shortLabel: '珠海',
    landmark: '唐家湾科创海岸 · 港湾大道',
    riverLabel: '情侣北路海岸线',
    roads: ['港湾大道', '金唐东路', '科技六路'],
    fallbackImage: '/images/hm2-slide-3.jpg',
  },
  {
    keyword: '上海',
    shortLabel: '上海',
    landmark: '张江科学城 · 核心科创区',
    riverLabel: '川杨河生态水系',
    roads: ['祖冲之路', '科苑路', '高科中路'],
    fallbackImage: '/images/hm2-slide-1.jpg',
  },
  {
    keyword: '北京',
    shortLabel: '北京',
    landmark: '望京数字经济核心区',
    riverLabel: '坝河滨水绿廊',
    roads: ['机场高速辅路', '启阳路', '望京东路'],
    fallbackImage: '/images/factory.jpg',
  },
  {
    keyword: '深圳',
    shortLabel: '深圳',
    landmark: '南山科技生态园 · 粤海创新谷',
    riverLabel: '深圳湾科创走廊',
    roads: ['高新南九道', '科苑南路', '白石路'],
    fallbackImage: '/images/dashboard.jpg',
  },
]

const workplaceList = computed<WorkplaceCityInfo[]>(() => {
  return officesList.value.map((off, idx) => {
    const matchedPreset = PRESET_CITY_SCENERY.find((p) => off.city.includes(p.keyword))
    const shortLabel = matchedPreset?.shortLabel || off.city.slice(0, 2) || `城市${idx + 1}`
    const defaultRoads = matchedPreset?.roads || ['科技大道', '创新一路', '产业大道']
    const customRoads = Array.isArray(off.roads)
      ? off.roads.map((r) => r?.trim()).filter(Boolean)
      : []
    const roads: [string, string, string] = [
      customRoads[0] || defaultRoads[0],
      customRoads[1] || defaultRoads[1],
      customRoads[2] || defaultRoads[2],
    ]
    return {
      key: `${off.city || 'office'}-${idx}`,
      label: shortLabel,
      officeTitle: off.city,
      address: off.address,
      landmark: off.landmark?.trim() || matchedPreset?.landmark || '重点产业创新园区',
      riverLabel: off.riverLabel?.trim() || matchedPreset?.riverLabel || '城市生态绿廊',
      roads,
      image:
        off.workplaceImage?.trim() ||
        (typeof off.image === 'string' && off.image.trim() ? off.image.trim() : '') ||
        matchedPreset?.fallbackImage ||
        '/images/hm2-slide-3.jpg',
    }
  })
})

const currentWorkplace = computed<WorkplaceCityInfo>(
  () => workplaceList.value[activeWorkplaceIndex.value] ?? workplaceList.value[0],
)

function handleResumeConsult() {
  openConsult({
    sourcePosition: 'OTHER_CTA',
    title: '投递简历与岗位沟通',
  })
}

async function reloadAll() {
  const [aboutRes, siteRes, newsRes] = await Promise.all([
    getAbout().catch(() => null),
    getSite().catch(() => null),
    getNews({ page: newsPage.value, pageSize: newsPageSize }).catch(() => null),
  ])

  if (aboutRes) {
    data.value = aboutRes
    if (activeOfficeIndex.value >= (aboutRes.offices?.length || 1)) {
      activeOfficeIndex.value = 0
    }
    if (activeWorkplaceIndex.value >= (aboutRes.offices?.length || 1)) {
      activeWorkplaceIndex.value = 0
    }
  }
  if (siteRes) {
    siteConfig.value = siteRes
    if (siteRes.siteName?.trim()) {
      siteName.value = siteRes.siteName.trim()
    }
  }
  if (newsRes) {
    newsItems.value = Array.isArray(newsRes.items) ? newsRes.items : []
    newsTotal.value = typeof newsRes.total === 'number' ? newsRes.total : newsItems.value.length
  }
}

useRealtimeSync(['aboutVersion', 'siteConfigVersion', 'contentVersion'], () => {
  void reloadAll()
})

const aboutRootRef = ref<HTMLElement | null>(null)
let aboutRevealObserver: IntersectionObserver | null = null

function disconnectAboutRevealObserver() {
  if (aboutRevealObserver) {
    aboutRevealObserver.disconnect()
    aboutRevealObserver = null
  }
}

function setupAboutRevealObserver() {
  disconnectAboutRevealObserver()
  if (typeof window === 'undefined' || !aboutRootRef.value) return
  const nodes = Array.from(aboutRootRef.value.querySelectorAll<HTMLElement>('[data-g7-reveal]'))
  if (nodes.length === 0) return

  const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches
  if (isDraftPreviewMode() || reduceMotion || typeof IntersectionObserver === 'undefined') {
    for (const el of nodes) {
      el.classList.add('is-revealed')
    }
    return
  }

  const vh = window.innerHeight || document.documentElement.clientHeight || 900
  aboutRevealObserver = new IntersectionObserver(
    (entries, observer) => {
      for (const entry of entries) {
        if (!entry.isIntersecting) continue
        const target = entry.target as HTMLElement
        target.classList.add('is-revealed')
        observer.unobserve(target)
      }
    },
    { threshold: 0.08 },
  )

  for (const el of nodes) {
    const rect = el.getBoundingClientRect()
    if (rect.top < vh * 0.96 && rect.bottom > 0) {
      el.classList.add('is-revealed')
    } else if (!el.classList.contains('is-revealed')) {
      aboutRevealObserver.observe(el)
    }
  }
}

watch(
  () => activeIndex.value,
  () => {
    void nextTick(() => {
      setupAboutRevealObserver()
    })
  },
)

onMounted(async () => {
  window.addEventListener('keydown', handleLightboxKeydown)
  syncTabFromQuery()
  void nextTick(() => {
    setupAboutRevealObserver()
  })
  await reloadAll()
  void nextTick(() => {
    setupAboutRevealObserver()
  })
  startHistoryAutoplay()
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', handleLightboxKeydown)
  disconnectAboutRevealObserver()
  stopHistoryAutoplay()
  if (historySafetyTimer !== null) {
    clearTimeout(historySafetyTimer)
    historySafetyTimer = null
  }
})
</script>

<template>
  <div ref="aboutRootRef" class="wly-about-page">
    <!-- ==================== 1. Top Dark Futuristic Hero Banner ==================== -->
    <section class="wly-about-hero">
      <div class="wly-about-hero__bg">
        <video
          v-if="data?.heroBgType === 'video' && data?.heroBgVideo"
          class="wly-about-hero__media"
          :src="data.heroBgVideo"
          autoplay
          muted
          loop
          playsinline
        ></video>
        <img
          v-else-if="data?.heroBgType === 'image' && data?.heroBgImage"
          class="wly-about-hero__media"
          :src="data.heroBgImage"
          :alt="heroHeadline"
        />
        <img
          v-else
          src="/images/hero.jpg"
          alt=""
          aria-hidden="true"
          class="wly-about-hero__media wly-about-hero__media--dim"
        />

        <!-- Deep blue tech radial glow + perspective circuit grid -->
        <div class="wly-about-hero__glow" aria-hidden="true"></div>
        <svg
          class="wly-about-hero__circuit"
          viewBox="0 0 1920 700"
          preserveAspectRatio="xMidYMid slice"
          aria-hidden="true"
        >
          <defs>
            <linearGradient id="heroGridLine" x1="0%" y1="0%" x2="100%" y2="0%">
              <stop offset="0%" stop-color="#38bdf8" stop-opacity="0" />
              <stop offset="50%" stop-color="#3b82f6" stop-opacity="0.32" />
              <stop offset="100%" stop-color="#38bdf8" stop-opacity="0" />
            </linearGradient>
            <linearGradient id="heroRay" x1="50%" y1="0%" x2="50%" y2="100%">
              <stop offset="0%" stop-color="#60a5fa" stop-opacity="0.04" />
              <stop offset="100%" stop-color="#2563eb" stop-opacity="0.28" />
            </linearGradient>
          </defs>
          <!-- Perspective horizon & grid lines -->
          <line x1="0" y1="470" x2="1920" y2="470" stroke="url(#heroGridLine)" stroke-width="1" />
          <line x1="0" y1="530" x2="1920" y2="530" stroke="url(#heroGridLine)" stroke-width="1" />
          <line x1="0" y1="600" x2="1920" y2="600" stroke="url(#heroGridLine)" stroke-width="1" />
          <line x1="960" y1="360" x2="160" y2="700" stroke="url(#heroRay)" stroke-width="1" />
          <line x1="960" y1="360" x2="520" y2="700" stroke="url(#heroRay)" stroke-width="1" />
          <line x1="960" y1="360" x2="820" y2="700" stroke="url(#heroRay)" stroke-width="1" />
          <line x1="960" y1="360" x2="1100" y2="700" stroke="url(#heroRay)" stroke-width="1" />
          <line x1="960" y1="360" x2="1400" y2="700" stroke="url(#heroRay)" stroke-width="1" />
          <line x1="960" y1="360" x2="1760" y2="700" stroke="url(#heroRay)" stroke-width="1" />
          <!-- Futuristic circuit traces -->
          <polyline
            points="120,210 260,210 310,260 460,260"
            fill="none"
            stroke="rgba(96, 165, 250, 0.28)"
            stroke-width="1.5"
          />
          <circle cx="460" cy="260" r="4" fill="#60a5fa" fill-opacity="0.65" />
          <polyline
            points="1800,190 1650,190 1600,245 1450,245"
            fill="none"
            stroke="rgba(96, 165, 250, 0.28)"
            stroke-width="1.5"
          />
          <circle cx="1450" cy="245" r="4" fill="#60a5fa" fill-opacity="0.65" />
          <circle cx="960" cy="350" r="240" fill="none" stroke="rgba(59, 130, 246, 0.12)" stroke-dasharray="6 8" />
        </svg>
      </div>

      <div class="wly-about-hero__content">
        <div class="wly-about-hero__lockup g7-hero-anim" style="--g7-delay: 0.1s">
          <span class="wly-about-hero__emblem" aria-hidden="true">
            <svg viewBox="0 0 40 40" fill="none">
              <rect x="2" y="2" width="36" height="36" rx="10" stroke="rgba(255,255,255,0.38)" stroke-width="1.5" />
              <path
                d="M14.5 23.5L11.5 20.5C9.8 18.8 9.8 16 11.5 14.3L14.8 11C16.5 9.3 19.3 9.3 21 11L22.5 12.5"
                stroke="#ffffff"
                stroke-width="2.2"
                stroke-linecap="round"
              />
              <path
                d="M25.5 16.5L28.5 19.5C30.2 21.2 30.2 24 28.5 25.7L25.2 29C23.5 30.7 20.7 30.7 19 29L17.5 27.5"
                stroke="#60a5fa"
                stroke-width="2.2"
                stroke-linecap="round"
              />
              <path d="M16 24L24 16" stroke="#ffffff" stroke-width="2.2" stroke-linecap="round" />
            </svg>
          </span>
          <div class="wly-about-hero__brand-text">
            <span class="wly-about-hero__brand-cn">{{ siteName === '企业官网' ? '鑫链科技' : siteName || '鑫链科技' }}</span>
            <span class="wly-about-hero__brand-en">XINLIAN TECHNOLOGY</span>
          </div>
        </div>

        <h1 class="wly-about-hero__title g7-hero-anim" style="--g7-delay: 0.2s">
          {{ heroHeadline }}
        </h1>
      </div>
    </section>

    <!-- ==================== 2. Floating Overlapping 3-Tab Navigation Bar ==================== -->
    <nav id="part" class="wly-about-tabs g7-hero-anim" style="--g7-delay: 0.3s" aria-label="关于我们栏目导航">
      <button
        v-for="tab in resolvedTabs"
        :key="tab.index"
        type="button"
        class="wly-about-tabs__btn"
        :class="{ 'is-active': activeIndex === tab.index }"
        @click="switchTab(tab.index)"
      >
        {{ tab.label }}
      </button>
    </nav>

    <!-- ==================== 4. Tab 1: 公司概况 ==================== -->
    <div v-if="activeIndex === '1'" class="about-relation">
      <!-- A. 公司简介 + 愿景/使命/价值观 + 发展历程 -->
      <section id="about-intro" class="about-brief-sec">
        <h2 class="wly-about-head" data-g7-reveal style="--g7-delay: 0.1s">公司简介</h2>

        <div class="about-brief-wrap" data-g7-reveal style="--g7-delay: 0.2s">
          <video
            v-if="introImageUrl && isVideoMediaUrl(introImageUrl)"
            :src="introImageUrl"
            class="about-brief-img"
            style="object-fit: cover"
            autoplay
            muted
            loop
            playsinline
          ></video>
          <img
            v-else-if="introImageUrl"
            :src="introImageUrl"
            :alt="`${displayBrandName}办公大楼与研发环境`"
            class="about-brief-img"
          />
          <div v-else class="about-brief-img about-media-empty">暂无图片</div>
          <p v-for="(para, pIdx) in introParagraphs" :key="pIdx" class="about-brief-para">
            {{ para }}
          </p>
        </div>

        <!-- 愿景 / 使命 / 价值观 -->
        <div class="about-vmv-grid" data-g7-reveal style="--g7-delay: 0.3s">
          <article v-for="card in vmvCards" :key="card.key" class="about-vmv-card">
            <span class="about-vmv-card__wm" aria-hidden="true">{{ card.watermark }}</span>
            <h3 class="about-vmv-card__title">{{ card.title }}</h3>
            <p class="about-vmv-card__desc">{{ card.text }}</p>
          </article>
        </div>

        <!-- 发展历程 (G7 Continuous Horizontal Track Slider) -->
        <div
          id="about-milestones"
          class="g7-history-sec"
          :class="{
            'is-snapping': !historyAnimating || isHistoryDragging,
            'is-dragging': isHistoryDragging,
          }"
          :style="{
            '--total-items': historyLoopItems.length,
            '--cursor': historyCursor,
            '--drag-offset': `${dragOffsetPx}px`,
            '--track-transition':
              !historyAnimating || isHistoryDragging ? 'none' : 'transform 500ms ease',
          }"
          @mouseenter="stopHistoryAutoplay"
          @mouseleave="startHistoryAutoplay"
        >
          <div class="g7-history-container">
            <h2 class="g7-history-head" data-g7-reveal style="--g7-delay: 0.1s">发展历程</h2>

            <div class="g7-history-years" data-g7-reveal style="--g7-delay: 0.2s" role="tablist" aria-label="发展历程年份">
              <button
                type="button"
                class="g7-history-arrow g7-history-arrow--prev"
                aria-label="上一年份"
                @click="stepHistory(-1)"
              >
                <svg viewBox="0 0 1024 1024" width="36" height="36" fill="currentColor" aria-hidden="true">
                  <path d="M595.7 511.1L240.8 866l93.2 93.1 447.4-447.4-0.6-0.6 0.6-0.5L334 63.1l-93.2 93.2z" />
                </svg>
              </button>

              <div
                class="g7-history-years__viewport"
                @pointerdown="onHistoryPointerDown"
                @pointermove="onHistoryPointerMove"
                @pointerup="onHistoryPointerEnd"
                @pointercancel="onHistoryPointerEnd"
              >
                <div class="g7-history-years__track">
                  <div
                    v-for="(entry, loopIdx) in historyLoopItems"
                    :key="`yr-${entry.loopKey}`"
                    class="g7-history-years__slot"
                  >
                    <button
                      type="button"
                      role="tab"
                      :aria-selected="loopIdx === historyCursor"
                      class="g7-history-year-btn"
                      :class="{ 'is-active': loopIdx === historyCursor }"
                      @click="selectHistoryLoop(loopIdx)"
                    >
                      {{ entry.item.year }}
                    </button>
                  </div>
                </div>
              </div>

              <button
                type="button"
                class="g7-history-arrow g7-history-arrow--next"
                aria-label="下一年份"
                @click="stepHistory(1)"
              >
                <svg viewBox="0 0 1024 1024" width="36" height="36" fill="currentColor" aria-hidden="true">
                  <path d="M595.7 511.1L240.8 866l93.2 93.1 447.4-447.4-0.6-0.6 0.6-0.5L334 63.1l-93.2 93.2z" />
                </svg>
              </button>
            </div>

            <div
              class="g7-history-stage"
              data-g7-reveal
              style="--g7-delay: 0.3s"
              @pointerdown="onHistoryPointerDown"
              @pointermove="onHistoryPointerMove"
              @pointerup="onHistoryPointerEnd"
              @pointercancel="onHistoryPointerEnd"
            >
              <div class="g7-history-center-box" aria-hidden="true"></div>
              <div class="g7-history-viewport">
                <div
                  ref="historyTrackRef"
                  class="g7-history-track"
                  @transitionend="onHistoryTransitionEnd"
                >
                  <article
                    v-for="(entry, loopIdx) in historyLoopItems"
                    :key="entry.loopKey"
                    class="g7-history-card"
                    :class="{ 'is-current': loopIdx === historyCursor }"
                    @click="selectHistoryLoop(loopIdx)"
                  >
                    <strong class="g7-history-card__year">{{ entry.item.year }}</strong>
                    <ul class="g7-history-bullets">
                      <li v-for="(bullet, bIdx) in entry.item.bullets" :key="bIdx">
                        {{ bullet }}
                      </li>
                    </ul>
                  </article>
                </div>
              </div>
            </div>

            <div v-if="historyMilestones.length > 1" class="g7-history-mobile-nav">
              <button
                type="button"
                class="g7-history-mobile-nav__btn"
                aria-label="上一年份"
                @click="stepHistory(-1)"
              >
                ‹
              </button>
              <div class="g7-history-mobile-nav__dots" role="tablist" aria-label="发展历程切换">
                <button
                  v-for="(m, mIdx) in historyMilestones"
                  :key="`dot-${m.key}`"
                  type="button"
                  role="tab"
                  :aria-selected="mIdx === activeHistoryIdx"
                  :aria-label="m.year"
                  class="g7-history-mobile-nav__dot"
                  :class="{ 'is-active': mIdx === activeHistoryIdx }"
                  @click="selectHistory(mIdx)"
                ></button>
              </div>
              <button
                type="button"
                class="g7-history-mobile-nav__btn"
                aria-label="下一年份"
                @click="stepHistory(1)"
              >
                ›
              </button>
            </div>
          </div>
        </div>
      </section>

      <!-- B. 资质荣誉 -->
      <section id="about-honors" class="about-cert-sec">
        <h2 class="wly-about-head" data-g7-reveal style="--g7-delay: 0.1s">资质荣誉</h2>
        <p class="about-cert-sub" data-g7-reveal style="--g7-delay: 0.2s">— 获得荣誉 —</p>

        <div class="about-award-grid" data-g7-reveal style="--g7-delay: 0.3s">
          <button
            v-for="(award, aIdx) in resolvedAwards"
            :key="`${award.name}-${aIdx}`"
            type="button"
            class="about-award-card"
            :aria-label="`点击放大查看：${award.name}`"
            @click="openGallery('award', aIdx)"
          >
            <div class="about-award-card__visual">
              <img
                v-if="award.imageUrl"
                :src="award.imageUrl"
                :alt="award.name"
                class="about-award-card__img"
                loading="lazy"
              />
              <svg
                v-else
                class="about-award-card__plaque"
                viewBox="0 0 280 210"
                fill="none"
                aria-hidden="true"
              >
                <rect x="6" y="6" width="268" height="198" rx="6" fill="#fffdf7" stroke="#d4af37" stroke-width="3" />
                <rect x="15" y="15" width="250" height="180" rx="3" stroke="#2563eb" stroke-opacity="0.32" stroke-width="1.2" />
                <path d="M15 36L36 15M265 36L244 15M15 174L36 195M265 174L244 195" stroke="#d4af37" stroke-width="1.5" />
                <circle cx="140" cy="54" r="18" fill="rgba(37, 99, 235, 0.08)" stroke="#2563eb" stroke-width="1.5" />
                <polygon
                  points="140,42 143.5,49.5 151.5,50.5 145.6,56 147.2,64 140,60 132.8,64 134.4,56 128.5,50.5 136.5,49.5"
                  fill="#d4af37"
                />
                <text x="140" y="92" text-anchor="middle" fill="#64748b" font-size="9" letter-spacing="2">
                  HONORARY CERTIFICATE
                </text>
                <text x="140" y="122" text-anchor="middle" fill="#1e293b" font-size="14" font-weight="700">
                  {{ award.name.slice(0, 12) }}
                </text>
                <line x1="66" y1="142" x2="214" y2="142" stroke="#e2e8f0" stroke-width="1" />
                <text x="140" y="162" text-anchor="middle" fill="#64748b" font-size="10">
                  {{ displayBrandName }}
                </text>
                <text x="140" y="180" text-anchor="middle" fill="#94a3b8" font-size="9">
                  NO. {{ award.serial }}
                </text>
              </svg>
            </div>

            <div class="about-award-card__meta">
              <p class="about-award-card__issuer">{{ award.issuer }}</p>
              <h3 class="about-award-card__title">{{ award.name }}</h3>
            </div>
          </button>
        </div>

        <p class="about-cert-sub about-cert-sub--bottom" data-g7-reveal style="--g7-delay: 0.2s">— 行业资质 —</p>

        <div class="about-cert-fan-wrap" data-g7-reveal style="--g7-delay: 0.3s">
          <button
            v-if="resolvedCertWall.length > 1"
            type="button"
            class="about-cert-fan__nav about-cert-fan__nav--prev"
            aria-label="上一项行业资质"
            @click="stepCert(-1)"
          >
            ‹
          </button>

          <div class="about-cert-fan" aria-label="行业权威资质证书展示墙">
            <button
              v-for="(cert, cIdx) in resolvedCertWall"
              :key="`${cert.code}-${cIdx}`"
              type="button"
              class="about-cert-sheet"
              :class="{ 'is-center': cIdx === activeCertIndex }"
              :style="certSheetStyle(cIdx)"
              :aria-label="`点击放大查看：${cert.title}`"
              @click="handleCertClick(cIdx)"
            >
              <img
                v-if="cert.imageUrl"
                :src="cert.imageUrl"
                :alt="cert.title"
                class="about-cert-sheet__img"
                loading="lazy"
              />
              <div v-else class="about-cert-sheet__frame">
                <span class="about-cert-sheet__badge">{{ cert.category }}</span>
                <div class="about-cert-sheet__seal" aria-hidden="true">
                  <svg viewBox="0 0 48 48" fill="none">
                    <circle cx="24" cy="24" r="20" stroke="#2563eb" stroke-width="1.6" stroke-dasharray="3 2" />
                    <circle cx="24" cy="24" r="14" fill="rgba(37, 99, 235, 0.1)" />
                    <path d="M18 24.5L22 28.5L30.5 20" stroke="#2563eb" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" />
                  </svg>
                </div>
                <h4 class="about-cert-sheet__title">{{ cert.title }}</h4>
                <div class="about-cert-sheet__lines" aria-hidden="true">
                  <span></span>
                  <span></span>
                  <span></span>
                </div>
                <p class="about-cert-sheet__code">{{ cert.code }}</p>
              </div>
            </button>
          </div>

          <button
            v-if="resolvedCertWall.length > 1"
            type="button"
            class="about-cert-fan__nav about-cert-fan__nav--next"
            aria-label="下一项行业资质"
            @click="stepCert(1)"
          >
            ›
          </button>
        </div>
      </section>

      <!-- C. 联系我们 (G7 Style) -->
      <section id="about-contact" class="about-contact-sec">
        <div class="g7-contact-container">
          <h2 class="about-contact-head" data-g7-reveal style="--g7-delay: 0.1s">联系我们</h2>

          <div class="g7-contact-wrap">
            <!-- Left Column: Scrollable Office List -->
            <div class="g7-office-list" data-g7-reveal style="--g7-delay: 0.2s" role="tablist" aria-label="分支机构列表">
              <button
                v-for="(off, oIdx) in officesList"
                :key="`${off.city}-${oIdx}`"
                :ref="(el) => setOfficeItemRef(el, oIdx)"
                type="button"
                role="tab"
                :aria-selected="activeOfficeIndex === oIdx"
                class="g7-office-item"
                :class="{ 'is-active': activeOfficeIndex === oIdx }"
                @mouseenter="activeOfficeIndex = oIdx"
                @click="activeOfficeIndex = oIdx"
              >
                <strong>{{ off.city }}</strong>
                <p v-if="off.phone"><span>电话：</span>{{ off.phone }}</p>
                <p v-if="off.address"><span>地址：</span>{{ off.address }}</p>
              </button>
            </div>

            <!-- Right Column: Dotted World Map + Pins + Floating Photo Popup -->
            <div class="g7-map-panel" data-g7-reveal style="--g7-delay: 0.3s">
              <div class="g7-map-canvas">
                <img
                  src="/images/about-contact-map.jpg"
                  alt=""
                  aria-hidden="true"
                  class="g7-map-bg"
                />

                <!-- Popup Layer (z-index: 8, strictly BELOW all city dots & labels) -->
                <div
                  v-for="(off, oIdx) in officesList"
                  :key="`popup-${off.city}-${oIdx}`"
                  class="g7-map-popup-anchor"
                  :style="{
                    left: `${off.mapX ?? 68}%`,
                    top: `${off.mapY ?? 50}%`,
                  }"
                  aria-hidden="true"
                >
                  <div
                    class="g7-map-popup"
                    :class="{ 'is-active': activeOfficeIndex === oIdx }"
                  >
                    <video
                      v-if="off.image && isVideoMediaUrl(off.image)"
                      :src="off.image"
                      class="g7-map-popup__media"
                      autoplay
                      muted
                      loop
                      playsinline
                    ></video>
                    <img
                      v-else-if="off.image"
                      :src="off.image"
                      :alt="off.city"
                      class="g7-map-popup__media"
                    />
                    <div v-else class="g7-map-popup__empty">{{ off.city }}</div>
                  </div>
                </div>

                <!-- City Pins & Right-Side Labels Layer (z-index: 20 / active 25, ABOVE popups) -->
                <button
                  v-for="(off, oIdx) in officesList"
                  :key="`pin-${off.city}-${oIdx}`"
                  type="button"
                  class="g7-map-pin"
                  :class="{ 'is-active': activeOfficeIndex === oIdx }"
                  :style="{
                    left: `${off.mapX ?? 68}%`,
                    top: `${off.mapY ?? 50}%`,
                  }"
                  :aria-label="`${off.city} 位置`"
                  @mouseenter="selectOfficeFromMap(oIdx)"
                  @click="selectOfficeFromMap(oIdx)"
                >
                  <i class="g7-map-pin__dot" aria-hidden="true"></i>
                  <span class="g7-map-pin__label">
                    {{ shortCityLabel(off.city) }}
                  </span>
                </button>
              </div>
            </div>
          </div>
        </div>
      </section>
    </div>

    <!-- ==================== 5. Tab 2: 新闻资讯 ==================== -->
    <section v-else-if="activeIndex === '2'" class="about-news-tab">
      <div data-g7-reveal style="--g7-delay: 0.1s">
        <div class="about-news-list" :class="{ 'is-loading': newsLoading }">
        <article
          v-for="item in displayNewsRows"
          :key="item.id"
          class="about-news-row"
        >
          <RouterLink
            :to="item.isFallback ? '/news' : `/news/${item.id}`"
            class="about-news-row__media"
          >
            <img :src="item.coverUrl" :alt="item.title" loading="lazy" />
          </RouterLink>

          <div class="about-news-row__body">
            <div class="about-news-row__top">
              <h3 class="about-news-row__title">
                <RouterLink :to="item.isFallback ? '/news' : `/news/${item.id}`">
                  {{ item.title }}
                </RouterLink>
              </h3>
              <p class="about-news-row__excerpt">{{ item.summary }}</p>
            </div>

            <div class="about-news-row__foot">
              <RouterLink
                :to="item.isFallback ? '/news' : `/news/${item.id}`"
                class="about-news-row__btn"
              >
                查看详情
              </RouterLink>
              <time class="about-news-row__date">{{ item.displayTime }}</time>
            </div>
          </div>
        </article>
        </div>
      </div>

      <!-- Centered Pagination Bar -->
      <nav class="about-news-pager" aria-label="新闻分页导航">
        <button
          type="button"
          class="about-news-pager__pill"
          :disabled="newsPage <= 1"
          aria-label="上一页"
          @click="goNewsPage(newsPage - 1)"
        >
          ‹
        </button>
        <button
          v-for="p in visiblePageNumbers"
          :key="p"
          type="button"
          class="about-news-pager__pill"
          :class="{ 'is-active': p === newsPage }"
          @click="goNewsPage(p)"
        >
          {{ p }}
        </button>
        <button
          type="button"
          class="about-news-pager__pill"
          :disabled="newsPage >= totalNewsPages"
          aria-label="下一页"
          @click="goNewsPage(newsPage + 1)"
        >
          ›
        </button>
      </nav>
    </section>

    <!-- ==================== 6. Tab 3: 招贤纳士 ==================== -->
    <div v-else class="about-recruit-tab">
      <!-- 1. 薪酬与福利 极具竞争力 -->
      <section class="about-welfare-sec">
        <h2 class="wly-about-head about-welfare-head" data-g7-reveal style="--g7-delay: 0.1s">
          {{ data?.welfareTitle?.trim() || '薪酬与福利 极具竞争力' }}
        </h2>
        <p class="about-welfare-sub" data-g7-reveal style="--g7-delay: 0.2s">
          {{ data?.welfareSubtitle?.trim() || '优厚的薪酬与福利，是你追梦路上的坚强后盾，为你扫除后顾之忧。' }}
        </p>

        <div class="about-welfare-grid" data-g7-reveal style="--g7-delay: 0.3s">
          <div v-for="(w, wIdx) in resolvedWelfareItems" :key="`${w.key}-${wIdx}`" class="about-welfare-card">
            <div class="about-welfare-card__icon" aria-hidden="true">
              <img
                v-if="w.iconImage"
                :src="w.iconImage"
                :alt="w.title"
                class="about-welfare-card__custom-img"
              />

              <!-- 1. 薪酬及五险一金 -->
              <svg v-else-if="w.key === 'salary'" viewBox="0 0 64 64" fill="none">
                <rect x="8" y="16" width="48" height="34" rx="6" fill="#eff6ff" stroke="#334155" stroke-width="2.4" />
                <path d="M20 16V12C20 9.8 21.8 8 24 8H40C42.2 8 44 9.8 44 12V16" stroke="#334155" stroke-width="2.4" />
                <circle cx="32" cy="33" r="10" fill="#2563eb" />
                <path d="M28.5 29.5L32 33L35.5 29.5M28 33.5H36M28 36.8H36M32 33V39.5" stroke="#ffffff" stroke-width="2" stroke-linecap="round" />
              </svg>

              <!-- 2. 带薪年假 -->
              <svg v-else-if="w.key === 'leave'" viewBox="0 0 64 64" fill="none">
                <rect x="10" y="14" width="44" height="40" rx="6" fill="#eff6ff" stroke="#334155" stroke-width="2.4" />
                <line x1="10" y1="25" x2="54" y2="25" stroke="#334155" stroke-width="2.4" />
                <line x1="22" y1="9" x2="22" y2="18" stroke="#2563eb" stroke-width="3" stroke-linecap="round" />
                <line x1="42" y1="9" x2="42" y2="18" stroke="#2563eb" stroke-width="3" stroke-linecap="round" />
                <path d="M24 39L29.5 44.5L41 33" stroke="#2563eb" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round" />
              </svg>

              <!-- 3. 加班福利 -->
              <svg v-else-if="w.key === 'overtime'" viewBox="0 0 64 64" fill="none">
                <path d="M14 26H44V40C44 47.7 37.7 54 30 54H28C20.3 54 14 47.7 14 40V26Z" fill="#eff6ff" stroke="#334155" stroke-width="2.4" />
                <path d="M44 30H49C52.3 30 55 32.7 55 36C55 39.3 52.3 42 49 42H44" stroke="#2563eb" stroke-width="2.6" />
                <path d="M23 18C23 15 25 13 25 10M31 18C31 15 33 13 33 10M39 18C39 15 41 13 41 10" stroke="#2563eb" stroke-width="2.4" stroke-linecap="round" />
                <circle cx="29" cy="39" r="5" fill="#2563eb" />
              </svg>

              <!-- 4. 团建活动 -->
              <svg v-else-if="w.key === 'teambuild'" viewBox="0 0 64 64" fill="none">
                <circle cx="32" cy="21" r="7" fill="#2563eb" />
                <circle cx="17" cy="25" r="5.5" fill="#cbd5e1" stroke="#334155" stroke-width="2.2" />
                <circle cx="47" cy="25" r="5.5" fill="#cbd5e1" stroke="#334155" stroke-width="2.2" />
                <path d="M20 48C20 40.8 25.4 35 32 35C38.6 35 44 40.8 44 48" fill="#eff6ff" stroke="#2563eb" stroke-width="2.6" stroke-linecap="round" />
                <path d="M8 48C8 42.8 11.8 38.5 16.8 38M56 48C56 42.8 52.2 38.5 47.2 38" stroke="#334155" stroke-width="2.4" stroke-linecap="round" />
              </svg>

              <!-- 5. 节庆关怀 -->
              <svg v-else-if="w.key === 'festival'" viewBox="0 0 64 64" fill="none">
                <rect x="12" y="28" width="40" height="26" rx="4" fill="#eff6ff" stroke="#334155" stroke-width="2.4" />
                <rect x="9" y="20" width="46" height="9" rx="3" fill="#ffffff" stroke="#334155" stroke-width="2.4" />
                <rect x="29" y="20" width="6" height="34" fill="#2563eb" />
                <path d="M32 20C26 20 21 16.5 21 13C21 10.2 23.5 8.5 26.2 9.5C28.8 10.5 31 15 32 20Z" fill="#2563eb" />
                <path d="M32 20C38 20 43 16.5 43 13C43 10.2 40.5 8.5 37.8 9.5C35.2 10.5 33 15 32 20Z" fill="#2563eb" />
              </svg>

              <!-- 6. 绩效奖金 -->
              <svg
                v-else-if="w.key === 'bonus'"
                class="about-welfare-card__stroke-svg"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.8"
                stroke-linecap="round"
                stroke-linejoin="round"
              >
                <path d="M8 21h8M12 17v4M7 4h10v5a5 5 0 0 1-10 0V4Z" />
                <path d="M7 6H4v2a3 3 0 0 0 3 3M17 6h3v2a3 3 0 0 1-3 3" />
              </svg>

              <!-- 7. 培训成长 -->
              <svg
                v-else-if="w.key === 'training'"
                class="about-welfare-card__stroke-svg"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.8"
                stroke-linecap="round"
                stroke-linejoin="round"
              >
                <path d="M22 10 12 5 2 10l10 5 10-5Z" />
                <path d="M6 12v5c0 1.7 2.7 3 6 3s6-1.3 6-3v-5M22 10v6" />
              </svg>

              <!-- 8. 餐补津贴 -->
              <svg
                v-else-if="w.key === 'meal'"
                class="about-welfare-card__stroke-svg"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.8"
                stroke-linecap="round"
                stroke-linejoin="round"
              >
                <path d="M3 2v7c0 1.7 1.3 3 3 3h1v10M7 2v7M11 2v7c0 1.7-1.3 3-3 3" />
                <path d="M18 2v20M18 2c2 1.5 3 4 3 7h-3" />
              </svg>

              <!-- 9. 住房补贴 -->
              <svg
                v-else-if="w.key === 'housing'"
                class="about-welfare-card__stroke-svg"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.8"
                stroke-linecap="round"
                stroke-linejoin="round"
              >
                <path d="M3 10.5 12 3l9 7.5" />
                <path d="M5 9.5V20a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V9.5" />
                <path d="M9.5 21v-6h5v6" />
              </svg>

              <!-- 10. 交通补贴 -->
              <svg
                v-else-if="w.key === 'transport'"
                class="about-welfare-card__stroke-svg"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.8"
                stroke-linecap="round"
                stroke-linejoin="round"
              >
                <rect x="4" y="4" width="16" height="13" rx="2" />
                <path d="M4 11h16M8 17v3M16 17v3M7.5 14h.01M16.5 14h.01" />
              </svg>

              <!-- 11. 期权激励 -->
              <svg
                v-else-if="w.key === 'stock'"
                class="about-welfare-card__stroke-svg"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.8"
                stroke-linecap="round"
                stroke-linejoin="round"
              >
                <path d="M3 3v18h18" />
                <path d="m7 15 4-4 3 3 6-7" />
                <path d="M16 7h4v4" />
              </svg>

              <!-- 12. 年度体检 -->
              <svg v-else viewBox="0 0 64 64" fill="none">
                <path
                  d="M32 53C32 53 11 40.2 11 24.5C11 17.6 16.4 12 23 12C27 12 30.4 14.1 32 17.2C33.6 14.1 37 12 41 12C47.6 12 53 17.6 53 24.5C53 40.2 32 53 32 53Z"
                  fill="#eff6ff"
                  stroke="#334155"
                  stroke-width="2.4"
                />
                <path
                  d="M19 30H26L29.5 22L34.5 37L38 30H45"
                  stroke="#2563eb"
                  stroke-width="2.8"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                />
              </svg>
            </div>

            <h3 class="about-welfare-card__title">{{ w.title }}</h3>
          </div>
        </div>
      </section>

      <!-- 2. 无限可能 等你探索 -->
      <section class="about-quote-band" data-g7-reveal style="--g7-delay: 0.2s">
        <div class="about-quote-inner">
          <svg class="about-quote-mark" viewBox="0 0 56 44" fill="none" aria-hidden="true">
            <path
              d="M22.4 0L14.2 18.8H24V44H0V22.2L11.6 0H22.4ZM54.4 0L46.2 18.8H56V44H32V22.2L43.6 0H54.4Z"
              fill="#dcdfe6"
            />
          </svg>

          <div class="about-quote-copy">
            <h3>{{ data?.recruitSloganTitle?.trim() || '无限可能 等你探索' }}</h3>
            <p>{{ data?.recruitSloganSubtitle?.trim() || '在这里，与优秀团队携手重塑产业物联网与数字供应链未来' }}</p>
          </div>

          <svg class="about-quote-mark about-quote-mark--end" viewBox="0 0 56 44" fill="none" aria-hidden="true">
            <path
              d="M22.4 0L14.2 18.8H24V44H0V22.2L11.6 0H22.4ZM54.4 0L46.2 18.8H56V44H32V22.2L43.6 0H54.4Z"
              fill="#dcdfe6"
            />
          </svg>
        </div>
      </section>

      <!-- 3. 招聘职位 -->
      <section class="about-jobs-sec">
        <h2 class="wly-about-head" data-g7-reveal style="--g7-delay: 0.1s">招聘职位</h2>

        <div class="about-jobs-list" data-g7-reveal style="--g7-delay: 0.2s">
          <article v-for="(job, jIdx) in resolvedJobOpenings" :key="`${job.key}-${jIdx}`" class="about-job-card">
            <div class="about-job-card__left">
              <div class="about-job-card__avatar" aria-hidden="true">
                <img
                  v-if="job.iconImage"
                  :src="job.iconImage"
                  :alt="job.title"
                  class="about-job-card__custom-img"
                />
                <!-- 后端研发 -->
                <svg v-else-if="job.icon === 'backend'" viewBox="0 0 108 108" fill="none">
                  <circle cx="54" cy="54" r="52" fill="#eff6ff" stroke="#dbeafe" stroke-width="2" />
                  <rect x="28" y="30" width="52" height="18" rx="4" fill="#ffffff" stroke="#2563eb" stroke-width="2.6" />
                  <rect x="28" y="56" width="52" height="18" rx="4" fill="#ffffff" stroke="#2563eb" stroke-width="2.6" />
                  <circle cx="38" cy="39" r="3" fill="#2563eb" />
                  <circle cx="38" cy="65" r="3" fill="#2563eb" />
                  <path d="M48 39h22M48 65h22" stroke="#2563eb" stroke-width="2.6" stroke-linecap="round" />
                </svg>
                <!-- 前端架构 -->
                <svg v-else-if="job.icon === 'frontend'" viewBox="0 0 108 108" fill="none">
                  <circle cx="54" cy="54" r="52" fill="#eff6ff" stroke="#dbeafe" stroke-width="2" />
                  <rect x="24" y="29" width="60" height="50" rx="6" fill="#ffffff" stroke="#2563eb" stroke-width="2.6" />
                  <path d="M24 41h60" stroke="#2563eb" stroke-width="2.4" />
                  <path d="M43 52l-8 8 8 8M65 52l8 8-8 8M57 49l-6 22" stroke="#2563eb" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round" />
                </svg>
                <!-- 物联网/硬件 -->
                <svg v-else-if="job.icon === 'iot'" viewBox="0 0 108 108" fill="none">
                  <circle cx="54" cy="54" r="52" fill="#eff6ff" stroke="#dbeafe" stroke-width="2" />
                  <rect x="34" y="34" width="40" height="40" rx="6" fill="#ffffff" stroke="#2563eb" stroke-width="2.6" />
                  <rect x="45" y="45" width="18" height="18" rx="2" fill="#2563eb" fill-opacity="0.18" stroke="#2563eb" stroke-width="2.4" />
                  <path d="M44 24v10M64 24v10M44 74v10M64 74v10M24 44h10M24 64h10M74 44h10M74 64h10" stroke="#2563eb" stroke-width="2.6" stroke-linecap="round" />
                </svg>
                <!-- AI算法 -->
                <svg v-else-if="job.icon === 'ai'" viewBox="0 0 108 108" fill="none">
                  <circle cx="54" cy="54" r="52" fill="#eff6ff" stroke="#dbeafe" stroke-width="2" />
                  <circle cx="54" cy="54" r="10" fill="#2563eb" />
                  <circle cx="32" cy="36" r="6" fill="#ffffff" stroke="#2563eb" stroke-width="2.6" />
                  <circle cx="76" cy="36" r="6" fill="#ffffff" stroke="#2563eb" stroke-width="2.6" />
                  <circle cx="32" cy="72" r="6" fill="#ffffff" stroke="#2563eb" stroke-width="2.6" />
                  <circle cx="76" cy="72" r="6" fill="#ffffff" stroke="#2563eb" stroke-width="2.6" />
                  <path d="M37 40l10 8M71 40l-10 8M37 68l10-8M71 68l-10-8" stroke="#2563eb" stroke-width="2.4" stroke-linecap="round" />
                </svg>
                <!-- 产品经理 -->
                <svg v-else-if="job.icon === 'product'" viewBox="0 0 108 108" fill="none">
                  <circle cx="54" cy="54" r="52" fill="#eff6ff" stroke="#dbeafe" stroke-width="2" />
                  <path d="M54 25L80 39v30L54 83 28 69V39l26-14Z" fill="#ffffff" stroke="#2563eb" stroke-width="2.6" stroke-linejoin="round" />
                  <path d="M28 39l26 14 26-14M54 53v30" stroke="#2563eb" stroke-width="2.6" stroke-linejoin="round" />
                </svg>
                <!-- 方案顾问 -->
                <svg v-else-if="job.icon === 'solution'" viewBox="0 0 108 108" fill="none">
                  <circle cx="54" cy="54" r="52" fill="#eff6ff" stroke="#dbeafe" stroke-width="2" />
                  <rect x="26" y="38" width="56" height="40" rx="6" fill="#ffffff" stroke="#2563eb" stroke-width="2.6" />
                  <path d="M42 38v-6a4 4 0 0 1 4-4h16a4 4 0 0 1 4 4v6M26 54h56" stroke="#2563eb" stroke-width="2.6" stroke-linecap="round" />
                  <rect x="49" y="50" width="10" height="8" rx="2" fill="#2563eb" />
                </svg>
                <!-- 运营管理 -->
                <svg v-else-if="job.icon === 'ops'" viewBox="0 0 108 108" fill="none">
                  <circle cx="54" cy="54" r="52" fill="#eff6ff" stroke="#dbeafe" stroke-width="2" />
                  <path d="M28 78h52" stroke="#2563eb" stroke-width="2.6" stroke-linecap="round" />
                  <rect x="33" y="54" width="10" height="24" rx="2" fill="#2563eb" fill-opacity="0.24" stroke="#2563eb" stroke-width="2.4" />
                  <rect x="49" y="42" width="10" height="36" rx="2" fill="#2563eb" fill-opacity="0.45" stroke="#2563eb" stroke-width="2.4" />
                  <rect x="65" y="30" width="10" height="48" rx="2" fill="#2563eb" stroke="#2563eb" stroke-width="2.4" />
                </svg>
                <!-- 通用岗位 -->
                <svg v-else viewBox="0 0 108 108" fill="none">
                  <circle cx="54" cy="54" r="52" fill="#eff6ff" stroke="#dbeafe" stroke-width="2" />
                  <circle cx="54" cy="39" r="15" fill="#2563eb" fill-opacity="0.18" stroke="#2563eb" stroke-width="2.6" />
                  <path
                    d="M28 84C28 69.6 39.6 58 54 58C68.4 58 80 69.6 80 84"
                    fill="#ffffff"
                    stroke="#2563eb"
                    stroke-width="2.6"
                    stroke-linecap="round"
                  />
                  <rect x="40" y="68" width="28" height="16" rx="4" fill="#2563eb" />
                  <circle cx="54" cy="76" r="2.5" fill="#ffffff" />
                </svg>
              </div>
              <h3 class="about-job-card__role">{{ job.title }}</h3>
            </div>

            <div class="about-job-card__right">
              <div class="about-job-card__block">
                <h4>岗位职责：</h4>
                <ol>
                  <li v-for="(duty, dIdx) in job.duties" :key="dIdx">{{ duty }}</li>
                </ol>
              </div>

              <div class="about-job-card__block">
                <h4>职位要求：</h4>
                <ol>
                  <li v-for="(req, rIdx) in job.requirements" :key="rIdx">{{ req }}</li>
                </ol>
              </div>

              <div class="about-job-card__loc">
                <h4>工作地点：</h4>
                <span>{{ job.location }}</span>
              </div>
            </div>
          </article>
        </div>
      </section>

      <!-- 4. 工作地点 -->
      <section class="about-workplace-sec">
        <h2 class="wly-about-head about-workplace-head" data-g7-reveal style="--g7-delay: 0.1s">工作地点</h2>

        <div class="about-city-pills" data-g7-reveal style="--g7-delay: 0.2s" role="tablist" aria-label="工作城市切换">
          <button
            v-for="(city, cIdx) in workplaceList"
            :key="city.key"
            type="button"
            role="tab"
            :aria-selected="activeWorkplaceIndex === cIdx"
            class="about-city-pills__btn"
            :class="{ 'is-active': activeWorkplaceIndex === cIdx }"
            @click="activeWorkplaceIndex = cIdx"
          >
            {{ city.label }}
          </button>
        </div>

        <div class="about-workplace-stage" data-g7-reveal style="--g7-delay: 0.3s">
          <div class="about-workplace-stage__bg">
            <video
              v-if="isVideoMediaUrl(currentWorkplace.image)"
              :src="currentWorkplace.image"
              class="about-workplace-stage__photo"
              style="object-fit: cover"
              autoplay
              muted
              loop
              playsinline
            ></video>
            <img
              v-else
              :src="currentWorkplace.image"
              :alt="currentWorkplace.officeTitle"
              class="about-workplace-stage__photo"
            />
          </div>

          <!-- Bottom Translucent Brand-Blue Overlay CTA -->
          <div class="about-recruit-shade">
            <h4>发送邮件，投递简历备注职位，开启我们的故事</h4>
            <button
              type="button"
              class="about-recruit-shade__btn"
              @click="handleResumeConsult"
            >
              {{ displayEmail }}
            </button>
          </div>
        </div>
      </section>
    </div>

    <!-- ==================== 7. Shared Crisp Lightbox Modal ==================== -->
    <Teleport to="body">
      <div
        v-if="lightboxOpen && currentLightboxItem"
        class="about-lightbox"
        role="dialog"
        aria-modal="true"
        :aria-label="currentLightboxItem.title"
        @click.self="closeLightbox"
      >
        <button
          type="button"
          class="about-lightbox__close"
          aria-label="关闭预览"
          @click="closeLightbox"
        >
          ✕
        </button>

        <button
          v-if="lightboxItems.length > 1"
          type="button"
          class="about-lightbox__nav about-lightbox__nav--prev"
          aria-label="上一张"
          @click="stepLightbox(-1)"
        >
          ‹
        </button>

        <div class="about-lightbox__body">
          <div class="about-lightbox__stage">
            <img
              v-if="currentLightboxItem.imageUrl"
              :src="currentLightboxItem.imageUrl"
              :alt="currentLightboxItem.title"
              class="about-lightbox__img"
            />
            <div v-else class="about-lightbox__placeholder">
              <span class="about-lightbox__placeholder-sub">{{ currentLightboxItem.subtitle }}</span>
              <strong class="about-lightbox__placeholder-title">{{ currentLightboxItem.title }}</strong>
              <span v-if="currentLightboxItem.meta" class="about-lightbox__placeholder-meta">
                {{ currentLightboxItem.meta }}
              </span>
            </div>
          </div>

          <div class="about-lightbox__caption">
            <h3 class="about-lightbox__title">{{ currentLightboxItem.title }}</h3>
            <p v-if="currentLightboxItem.subtitle || currentLightboxItem.meta" class="about-lightbox__sub">
              <span>{{ currentLightboxItem.subtitle }}</span>
              <span v-if="currentLightboxItem.subtitle && currentLightboxItem.meta"> · </span>
              <span v-if="currentLightboxItem.meta">{{ currentLightboxItem.meta }}</span>
            </p>
            <span v-if="lightboxItems.length > 1" class="about-lightbox__counter">
              {{ lightboxIndex + 1 }} / {{ lightboxItems.length }}
            </span>
          </div>
        </div>

        <button
          v-if="lightboxItems.length > 1"
          type="button"
          class="about-lightbox__nav about-lightbox__nav--next"
          aria-label="下一张"
          @click="stepLightbox(1)"
        >
          ›
        </button>
      </div>
    </Teleport>
  </div>
</template>

<style scoped>
.wly-about-page {
  width: 100%;
  background: #ffffff;
  color: #333333;
  overflow-x: clip;
}

/* ==================== 1. Top Dark Futuristic Hero Banner ==================== */
.wly-about-hero {
  margin-top: var(--header-height, 88px);
  height: 700px;
  width: 100%;
  position: relative;
  overflow: visible;
}

.wly-about-hero__bg {
  position: absolute;
  inset: 0;
  overflow: hidden;
  background: #040b18;
}

.wly-about-hero__media {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.wly-about-hero__media--dim {
  opacity: 0.32;
  filter: saturate(1.15) contrast(1.08);
}

.wly-about-hero__glow {
  position: absolute;
  inset: 0;
  background:
    radial-gradient(ellipse 62% 54% at 50% 44%, rgba(37, 99, 235, 0.34) 0%, rgba(4, 11, 24, 0) 72%),
    linear-gradient(180deg, rgba(4, 11, 24, 0.58) 0%, rgba(4, 11, 24, 0.34) 50%, rgba(4, 11, 24, 0.82) 100%);
  pointer-events: none;
}

.wly-about-hero__circuit {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  pointer-events: none;
}

.wly-about-hero__content {
  position: relative;
  z-index: 2;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  padding: 0 24px 48px;
}

.wly-about-hero__lockup {
  display: inline-flex;
  align-items: center;
  gap: 14px;
  padding: 8px 22px 8px 12px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.08);
  border: 1px solid rgba(255, 255, 255, 0.22);
  backdrop-filter: blur(6px);
}

.wly-about-hero__emblem {
  width: 40px;
  height: 40px;
  flex-shrink: 0;
  display: inline-flex;
}

.wly-about-hero__emblem svg {
  width: 100%;
  height: 100%;
}

.wly-about-hero__brand-text {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  line-height: 1.15;
}

.wly-about-hero__brand-cn {
  font-size: 20px;
  font-weight: 700;
  color: #ffffff;
  letter-spacing: 2px;
}

.wly-about-hero__brand-en {
  font-size: 10px;
  font-weight: 500;
  color: rgba(255, 255, 255, 0.76);
  letter-spacing: 1.8px;
  margin-top: 2px;
}

.wly-about-hero__title {
  font-size: clamp(24px, 2.2dvw, 42px);
  font-weight: 700;
  color: #ffffff;
  letter-spacing: 2px;
  line-height: 1.45;
  margin: 22px 0 0;
  max-width: 1080px;
}

/* ==================== 2. Floating Overlapping 3-Tab Navigation Bar ==================== */
.wly-about-tabs {
  position: relative;
  z-index: 6;
  width: min(1200px, calc(100% - 32px));
  height: 100px;
  margin: -50px auto 0;
  background: #ffffff;
  box-shadow: 0 3px 12px rgba(0, 0, 0, 0.22);
  display: flex;
  align-items: stretch;
  padding: 0;
}

.wly-about-tabs__btn {
  width: 194px;
  height: 100%;
  font-size: 20px;
  font-weight: 400;
  color: #606266;
  background: #ffffff;
  border: none;
  border-bottom: 2px solid transparent;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-family: inherit;
  transition: color 0.3s ease, border-color 0.3s ease;
}

.wly-about-tabs__btn:hover {
  color: var(--c-brand, #2563eb);
}

.wly-about-tabs__btn.is-active {
  color: var(--c-brand, #2563eb);
  border-bottom-color: var(--c-brand, #2563eb);
}

/* ==================== 3. Shared Section Heading ==================== */
.wly-about-head {
  font-family: 'Noto Sans SC', 'PingFang SC', 'Microsoft YaHei', sans-serif;
  font-size: 44px;
  line-height: 50px;
  letter-spacing: 2px;
  text-align: center;
  font-weight: 800;
  color: #333333;
  position: relative;
  margin: 0 0 80px;
}

@media (max-width: 1799px) {
  .wly-about-head {
    font-size: 38px;
    line-height: 42px;
  }
}

@media (max-width: 1379px) {
  .wly-about-head {
    font-size: 30px;
  }
}

/* ==================== 4A. 公司简介 + 愿景使命价值观 + 发展历程 ==================== */
.about-brief-sec {
  background: #ffffff;
  padding: 110px 0 100px;
  scroll-margin-top: 108px;
}

.about-brief-wrap {
  width: min(1140px, calc(100% - 40px));
  margin: 0 auto;
}

.about-brief-wrap::after {
  content: '';
  display: block;
  clear: both;
}

.about-brief-img {
  width: 440px;
  height: 250px;
  float: right;
  margin: 4px 0 16px 36px;
  object-fit: cover;
  border-radius: 0;
  box-shadow: 0 6px 20px rgba(15, 23, 42, 0.1);
}

.about-brief-para {
  line-height: 30px;
  font-size: 16px;
  color: #333333;
  letter-spacing: 1px;
  text-indent: 2em;
  margin: 0 0 14px;
  text-align: justify;
}

/* 愿景 / 使命 / 价值观 */
.about-vmv-grid {
  width: min(1314px, calc(100% - 40px));
  margin: 64px auto 0;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: clamp(20px, 3dvw, 48px);
}

.about-vmv-card {
  min-height: 220px;
  padding: 48px 28px 36px 48px;
  position: relative;
  overflow: hidden;
  background: #ffffff;
  border: 1px solid #f1f5f9;
  border-radius: 4px;
  transition: box-shadow 0.25s ease;
}

.about-vmv-card:hover {
  box-shadow: 0 3px 12px rgba(0, 0, 0, 0.14);
}

.about-vmv-card__wm {
  font-size: clamp(46px, 3.6dvw, 68px);
  font-weight: 900;
  color: rgba(15, 23, 42, 0.05);
  position: absolute;
  left: 32px;
  bottom: 16px;
  line-height: 1;
  letter-spacing: 2px;
  pointer-events: none;
  user-select: none;
}

.about-vmv-card__title {
  font-size: 26px;
  font-weight: 500;
  line-height: 44px;
  color: #333333;
  margin: 0 0 24px;
  position: relative;
  z-index: 1;
}

.about-vmv-card__title::after {
  content: '';
  position: absolute;
  left: 0;
  bottom: -6px;
  width: 56px;
  height: 4px;
  background-color: var(--c-brand, #2563eb);
}

.about-vmv-card__desc {
  font-size: 16px;
  line-height: 27px;
  color: #333333;
  position: relative;
  z-index: 1;
  margin: 0;
}

/* ==================== 4B. 资质荣誉 ==================== */
.about-cert-sec {
  background: #f2f5fa;
  padding: 100px 0;
  text-align: center;
  scroll-margin-top: 108px;
}

.about-cert-sub {
  font-size: 20px;
  font-weight: 500;
  color: #333333;
  margin: 0 0 44px;
}

.about-cert-sub--bottom {
  margin: 76px 0 40px;
}

.about-award-grid {
  width: min(1180px, calc(100% - 40px));
  max-width: 1180px;
  margin: 0 auto;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 24px;
}

.about-award-card {
  background: #ffffff;
  border: none;
  border-radius: 0;
  box-shadow: 0 4px 18px rgba(15, 23, 42, 0.06);
  padding: 0;
  cursor: zoom-in;
  display: flex;
  flex-direction: column;
  align-items: stretch;
  justify-content: flex-start;
  text-align: center;
  font-family: inherit;
  transition: transform 0.25s ease, box-shadow 0.25s ease;
}

.about-award-card:hover {
  transform: translateY(-4px);
  box-shadow: 0 12px 28px rgba(15, 23, 42, 0.12);
}

.about-award-card__visual {
  width: 100%;
  height: 168px;
  padding: 16px 16px 10px;
  box-sizing: border-box;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}

.about-award-card__img,
.about-award-card__plaque {
  max-width: 100%;
  max-height: 146px;
  width: auto;
  height: auto;
  object-fit: contain;
  border-radius: 0;
  display: block;
}

.about-award-card__meta {
  width: 100%;
  padding: 8px 16px 20px;
  box-sizing: border-box;
  text-align: center;
}

.about-award-card__issuer {
  font-size: 13.5px;
  color: #475569;
  line-height: 1.5;
  margin: 0;
}

.about-award-card__title {
  font-size: 14.5px;
  color: var(--c-brand, #2563eb);
  font-weight: 600;
  line-height: 1.45;
  margin: 4px 0 0;
}

/* Symmetrical Stepped/Fanned Horizontal Certificate Showcase */
.about-cert-fan-wrap {
  position: relative;
  width: min(1320px, calc(100% - 40px));
  margin: 0 auto;
  display: flex;
  align-items: center;
  justify-content: center;
}

.about-cert-fan {
  --cert-step: 128px;
  position: relative;
  width: 100%;
  height: 332px;
  overflow: hidden;
}

.about-cert-fan__nav {
  position: absolute;
  top: 50%;
  transform: translateY(-50%);
  z-index: 40;
  width: 42px;
  height: 42px;
  border-radius: 50%;
  border: 1px solid #cbd5e1;
  background: rgba(255, 255, 255, 0.92);
  color: #334155;
  font-size: 26px;
  line-height: 1;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.1);
  transition: background-color 0.2s ease, color 0.2s ease, border-color 0.2s ease;
}

.about-cert-fan__nav:hover {
  background: #ffffff;
  color: var(--c-brand, #2563eb);
  border-color: var(--c-brand, #2563eb);
}

.about-cert-fan__nav--prev {
  left: 6px;
}

.about-cert-fan__nav--next {
  right: 6px;
}

.about-cert-sheet {
  position: absolute;
  left: 50%;
  top: 50%;
  width: 220px;
  height: 298px;
  margin-left: -110px;
  margin-top: -149px;
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 0;
  padding: 8px;
  box-sizing: border-box;
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.14);
  cursor: zoom-in;
  font-family: inherit;
  transition: transform 0.35s cubic-bezier(0.22, 1, 0.36, 1), box-shadow 0.35s ease, opacity 0.35s ease;
}

.about-cert-sheet.is-center {
  box-shadow: 0 14px 36px rgba(15, 23, 42, 0.22);
}

.about-cert-sheet:hover {
  box-shadow: 0 16px 38px rgba(15, 23, 42, 0.24);
}

.about-cert-sheet__img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: 0;
  display: block;
}

.about-cert-sheet__frame {
  width: 100%;
  height: 100%;
  border: 1.5px solid rgba(37, 99, 235, 0.28);
  border-radius: 0;
  padding: 16px 12px 14px;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: space-between;
  background: linear-gradient(180deg, #ffffff 0%, #f8fafc 100%);
}

.about-cert-sheet__badge {
  font-size: 11px;
  font-weight: 600;
  color: var(--c-brand, #2563eb);
  background: rgba(37, 99, 235, 0.08);
  padding: 3px 10px;
  border-radius: 999px;
}

.about-cert-sheet__seal {
  width: 44px;
  height: 44px;
}

.about-cert-sheet__seal svg {
  width: 100%;
  height: 100%;
}

.about-cert-sheet__title {
  font-size: 13px;
  font-weight: 600;
  line-height: 1.45;
  color: #1e293b;
  margin: 0;
}

.about-cert-sheet__lines {
  width: 82%;
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.about-cert-sheet__lines span {
  display: block;
  height: 2px;
  background: #e2e8f0;
  border-radius: 1px;
}

.about-cert-sheet__lines span:last-child {
  width: 65%;
  margin: 0 auto;
}

.about-cert-sheet__code {
  font-size: 10.5px;
  color: #64748b;
  margin: 0;
  font-variant-numeric: tabular-nums;
}

/* ==================== 4A-2. 发展历程 (G7 Continuous Horizontal Track Slider) ==================== */
.g7-history-sec {
  background: #ffffff;
  padding: 5.72vw 0 3.8vw;
  scroll-margin-top: 108px;
  user-select: none;
  -webkit-user-select: none;
}

.g7-history-container {
  max-width: 1530px;
  padding: 0 15px;
  margin: 0 auto;
  box-sizing: border-box;
}

.g7-history-head {
  font-family: 'Noto Sans SC', 'PingFang SC', 'Microsoft YaHei', sans-serif;
  font-size: 44px;
  line-height: 50px;
  letter-spacing: 2px;
  font-weight: 800;
  color: #333333;
  text-align: center;
  margin: 0;
}

.g7-history-years {
  position: relative;
  height: 85px;
  margin-top: 4.16vw;
  margin-bottom: 1.82vw;
  padding: 0 12.25vw;
  box-sizing: border-box;
}

.g7-history-years::before {
  content: '';
  background: #ebebeb;
  height: 1px;
  position: absolute;
  left: 50px;
  top: 64px;
  right: 50px;
}

.g7-history-arrow {
  position: absolute;
  top: 46px;
  width: 36px;
  height: 36px;
  background: transparent;
  border: none;
  color: #969595;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: color 0.3s ease;
  z-index: 2;
  padding: 0;
}

.g7-history-arrow:hover {
  color: var(--c-brand, #2563eb);
}

.g7-history-arrow--prev {
  left: 0;
  transform: rotate(180deg);
}

.g7-history-arrow--next {
  right: 0;
}

.g7-history-years__viewport {
  overflow: hidden;
  width: 100%;
  height: 100%;
  cursor: grab;
  touch-action: pan-y;
}

.g7-history-sec.is-dragging .g7-history-years__viewport,
.g7-history-sec.is-dragging .g7-history-stage {
  cursor: grabbing;
}

.g7-history-years__track {
  display: flex;
  width: calc(100% * var(--total-items) / 5);
  transform: translate3d(
    calc(-100% * (var(--cursor) - 2) / var(--total-items) + var(--drag-offset, 0px)),
    0,
    0
  );
  transition: var(--track-transition);
  will-change: transform;
}

.g7-history-years__slot {
  flex: 0 0 calc(100% / var(--total-items));
  text-align: center;
}

.g7-history-year-btn {
  font-family: Arial, 'Noto Sans SC', sans-serif;
  padding: 5px 0 0;
  font-size: 18px;
  line-height: 38px;
  font-weight: 700;
  color: #333333;
  background: transparent;
  border: none;
  cursor: pointer;
  transition: all 0.5s ease;
}

.g7-history-year-btn:hover {
  color: #000000;
}

.g7-history-year-btn.is-active {
  padding-top: 0;
  font-size: 26px;
  color: #333333;
}

.g7-history-stage {
  position: relative;
  width: 100%;
  height: 425px;
  cursor: grab;
  touch-action: pan-y;
}

.g7-history-stage::after {
  content: '';
  position: absolute;
  left: 50px;
  right: 50px;
  top: 138px;
  height: 1px;
  border-bottom: 1px dashed #bac0ca;
  pointer-events: none;
  z-index: 1;
}

.g7-history-center-box {
  position: absolute;
  left: 50%;
  top: 26px;
  transform: translateX(-50%);
  width: 33.3333%;
  height: 336px;
  background: #ffffff;
  box-shadow: 0 10px 30px rgba(0, 0, 0, 0.1);
  border-radius: 0;
  pointer-events: none;
  z-index: 1;
}

.g7-history-viewport {
  position: relative;
  z-index: 2;
  width: 100%;
  height: 100%;
  overflow: hidden;
}

.g7-history-track {
  display: flex;
  height: 100%;
  width: calc(100% * var(--total-items) / 3);
  transform: translate3d(
    calc(-100% * (var(--cursor) - 1) / var(--total-items) + var(--drag-offset, 0px)),
    0,
    0
  );
  transition: var(--track-transition);
  will-change: transform;
}

.g7-history-card {
  flex: 0 0 calc(100% / var(--total-items));
  padding: 80px 50px 0;
  position: relative;
  box-sizing: border-box;
  cursor: pointer;
}

.g7-history-card__year {
  display: block;
  height: 90px;
  font-size: 26px;
  line-height: 32px;
  font-weight: 700;
  color: #555555;
  position: relative;
  transition: all 0.5s ease-in-out;
}

.g7-history-card__year::before {
  content: '';
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: #b2bdcd;
  position: absolute;
  left: 0;
  top: 56px;
  transition: all 0.5s ease-in-out;
}

.g7-history-card__year::after {
  content: '';
  width: 19px;
  height: 19px;
  border: 3px solid var(--c-brand, #2563eb);
  border-radius: 50%;
  box-sizing: border-box;
  position: absolute;
  left: 0;
  top: 49px;
  opacity: 0;
  transition: all 0.5s ease-in-out;
}

.g7-history-card.is-current .g7-history-card__year::before {
  background: var(--c-brand, #2563eb);
  left: 7px;
}

.g7-history-card.is-current .g7-history-card__year::after {
  opacity: 1;
  transition-delay: 0.2s;
}

.g7-history-sec.is-snapping .g7-history-year-btn,
.g7-history-sec.is-snapping .g7-history-card__year,
.g7-history-sec.is-snapping .g7-history-card__year::before,
.g7-history-sec.is-snapping .g7-history-card__year::after {
  transition: none !important;
  transition-delay: 0s !important;
}

.g7-history-bullets {
  margin: 0;
  padding: 0 6px 0 0;
  list-style: none;
  font-size: 18px;
  line-height: 30px;
  color: #555555;
  max-height: 150px;
  overflow-y: auto;
  scrollbar-width: thin;
  scrollbar-color: #666666 #f5f5f5;
}

.g7-history-bullets::-webkit-scrollbar {
  width: 4px;
}

.g7-history-bullets::-webkit-scrollbar-track {
  background: #f5f5f5;
}

.g7-history-bullets::-webkit-scrollbar-thumb {
  background: #666666;
  border-radius: 0;
}

.g7-history-bullets li {
  position: relative;
  padding-left: 12px;
}

.g7-history-bullets li::after {
  content: '';
  width: 4px;
  height: 4px;
  background: #666666;
  position: absolute;
  left: 0;
  top: 13px;
}

.g7-history-mobile-nav {
  display: none;
}

@media (max-width: 1799px) {
  .g7-history-container {
    max-width: 1170px;
  }

  .g7-history-head {
    font-size: 38px;
    line-height: 42px;
  }

  .g7-history-years {
    margin-top: 3.2vw;
  }

  .g7-history-stage::after {
    top: 128px;
  }

  .g7-history-card {
    padding: 70px 40px 0;
  }

  .g7-history-bullets {
    font-size: 15px;
    line-height: 26px;
    max-height: 156px;
  }

  .g7-history-bullets li::after {
    top: 10px;
  }
}

@media (max-width: 1379px) {
  .g7-history-head {
    font-size: 30px;
  }
}

@media (max-width: 1199px) {
  .g7-history-container {
    max-width: 970px;
  }
}

@media (max-width: 993px) {
  .g7-history-container {
    max-width: 750px;
  }

  .g7-history-center-box,
  .g7-history-years {
    display: none;
  }

  .g7-history-stage {
    height: 310px;
  }

  .g7-history-stage::after {
    left: 20px;
    right: 20px;
  }

  .g7-history-track {
    width: calc(100% * var(--total-items));
    transform: translate3d(
      calc(-100% * var(--cursor) / var(--total-items) + var(--drag-offset, 0px)),
      0,
      0
    );
  }

  .g7-history-card {
    padding: 56px 20px 0;
  }

  .g7-history-mobile-nav {
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 16px;
    margin-top: 8px;
  }

  .g7-history-mobile-nav__btn {
    width: 34px;
    height: 34px;
    border-radius: 50%;
    border: 1px solid #cbd5e1;
    background: #ffffff;
    color: #333333;
    font-size: 20px;
    line-height: 1;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    cursor: pointer;
  }

  .g7-history-mobile-nav__dots {
    display: flex;
    align-items: center;
    gap: 8px;
  }

  .g7-history-mobile-nav__dot {
    width: 8px;
    height: 8px;
    padding: 0;
    border: none;
    border-radius: 50%;
    background: #cbd5e1;
    cursor: pointer;
    transition: background-color 0.25s ease, transform 0.25s ease;
  }

  .g7-history-mobile-nav__dot.is-active {
    background: var(--c-brand, #2563eb);
    transform: scale(1.25);
  }
}

@media (max-width: 767px) {
  .g7-history-head {
    font-size: 22px;
    line-height: 36px;
  }
}

/* ==================== 4C. 联系我们 (G7 Style) ==================== */
.about-contact-sec {
  background: #eff2f7;
  padding: 5.72vw 0;
  scroll-margin-top: 108px;
}

.g7-contact-container {
  max-width: 1530px;
  padding: 0 15px;
  margin: 0 auto;
  box-sizing: border-box;
}

.about-contact-head {
  font-family: 'Noto Sans SC', 'PingFang SC', 'Microsoft YaHei', sans-serif;
  font-size: 44px;
  line-height: 50px;
  font-weight: 800;
  color: #333333;
  text-align: center;
  margin: 0;
  letter-spacing: 2px;
}

.g7-contact-wrap {
  margin-top: 3.64vw;
  position: relative;
  min-height: 668px;
  box-sizing: border-box;
}

.g7-office-list {
  width: calc(100% - 854px);
  max-height: 620px;
  overflow-y: auto;
  padding-right: 15px;
  position: relative;
  z-index: 2;
  box-sizing: border-box;
}

.g7-office-list::-webkit-scrollbar {
  width: 4px;
}

.g7-office-list::-webkit-scrollbar-track {
  background: #f5f5f5;
  border-radius: 0;
}

.g7-office-list::-webkit-scrollbar-thumb {
  background: #666666;
  border-radius: 0;
}

.g7-office-item {
  padding: 25px 50px 30px;
  cursor: pointer;
  background: transparent;
  border-radius: 0.5em;
  font-size: 18px;
  line-height: 30px;
  transition: all 0.5s ease;
  text-align: left;
  width: 100%;
  border: none;
  display: block;
  font-family: inherit;
  box-sizing: border-box;
}

.g7-office-item.is-active {
  background: #ffffff;
  box-shadow: none;
}

.g7-office-item strong {
  font-size: 24px;
  font-weight: 700;
  color: #333333;
  line-height: 36px;
  letter-spacing: 2px;
  display: block;
  margin-bottom: 10px;
}

.g7-office-item p {
  margin: 0;
  color: #333333;
}

.g7-office-item p span {
  color: #969696;
}

.g7-map-panel {
  position: absolute;
  right: 0;
  top: 55px;
  width: 854px;
}

.g7-map-canvas {
  position: relative;
  width: 854px;
  aspect-ratio: 854 / 609;
  max-width: 100%;
  background: #eff2f7;
}

.g7-map-bg {
  width: 100%;
  height: 100%;
  object-fit: contain;
  display: block;
  mix-blend-mode: multiply;
  user-select: none;
  pointer-events: none;
}

.g7-map-popup-anchor {
  position: absolute;
  width: 0;
  height: 0;
  pointer-events: none;
  z-index: 8;
}

.g7-map-pin {
  width: 0;
  height: 0;
  position: absolute;
  padding: 0;
  border: none;
  background: transparent;
  cursor: pointer;
  z-index: 20;
  font-family: inherit;
}

.g7-map-pin.is-active {
  z-index: 25;
}

.g7-map-pin__dot {
  display: block;
  width: 17px;
  height: 17px;
  border-radius: 50%;
  background: #ffffff;
  border: 5px solid #d2ddeb;
  box-sizing: border-box;
  position: absolute;
  left: 0;
  top: 0;
  transform: translate(-50%, -50%);
  transition: border-color 0.5s ease;
}

.g7-map-pin.is-active .g7-map-pin__dot {
  border-color: #000000;
}

.g7-map-pin__label {
  position: absolute;
  left: 16px;
  top: 0;
  transform: translateY(-50%);
  font-size: 18px;
  line-height: 18px;
  font-weight: 500;
  letter-spacing: 1px;
  color: #000000;
  white-space: nowrap;
  pointer-events: none;
  text-shadow: 0 0 3px rgba(255, 255, 255, 0.98), 0 0 6px rgba(255, 255, 255, 0.92), 0 1px 2px rgba(255, 255, 255, 0.95);
}

.g7-map-popup {
  position: absolute;
  right: -156px;
  bottom: 18px;
  width: 391px;
  height: 220px;
  border: 3px solid #000000;
  background: #000000;
  border-radius: 6px;
  box-shadow: none;
  transform: scale(0);
  transform-origin: center bottom;
  opacity: 0;
  pointer-events: none;
  transition: all 0.5s ease;
  box-sizing: border-box;
}

.g7-map-popup::after {
  content: '';
  position: absolute;
  right: 144px;
  bottom: -12px;
  width: 0;
  height: 0;
  border-left: 12px solid transparent;
  border-right: 12px solid transparent;
  border-top: 12px solid #000000;
}

.g7-map-popup.is-active {
  opacity: 1;
  transform: scale(1);
}

.g7-map-popup__media,
.g7-map-popup img,
.g7-map-popup video {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  border-radius: 0;
}

.g7-map-popup__empty {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #e2e8f0;
  font-size: 14px;
}

@media (max-width: 1799px) {
  .g7-contact-container {
    max-width: 1170px;
  }

  .about-contact-head {
    font-size: 38px;
    line-height: 42px;
  }

  .g7-contact-wrap {
    min-height: 572px;
  }

  .g7-office-list {
    width: calc(100% - 550px);
    max-height: 490px;
  }

  .g7-office-item {
    padding: 20px 35px 20px;
    font-size: 16px;
    line-height: 28px;
  }

  .g7-office-item strong {
    font-size: 20px;
    line-height: 30px;
  }

  .g7-map-panel {
    width: 683px;
    top: 65px;
  }

  .g7-map-canvas {
    width: 683px;
  }

  .g7-map-pin__dot {
    width: 14px;
    height: 14px;
    border-width: 4px;
  }

  .g7-map-pin__label {
    left: 13px;
    font-size: 14.5px;
    line-height: 15px;
  }

  .g7-map-popup {
    width: 313px;
    height: 176px;
    right: -125px;
    bottom: 14px;
    border-width: 2.5px;
    border-radius: 5px;
  }

  .g7-map-popup::after {
    right: 115px;
    bottom: -10px;
    border-left-width: 10px;
    border-right-width: 10px;
    border-top-width: 10px;
  }
}

@media (max-width: 1379px) {
  .about-contact-head {
    font-size: 30px;
  }
}

@media (max-width: 1199px) {
  .g7-contact-container {
    max-width: 970px;
  }

  .g7-office-list {
    width: calc(100% - 470px);
  }

  .g7-map-panel {
    width: 560px;
  }

  .g7-map-canvas {
    width: 560px;
  }

  .g7-map-pin__dot {
    width: 12px;
    height: 12px;
    border-width: 3px;
  }

  .g7-map-pin__label {
    left: 11px;
    font-size: 12px;
    line-height: 12px;
  }

  .g7-map-popup {
    width: 280px;
    height: 158px;
    right: -105px;
    bottom: 12px;
  }

  .g7-map-popup::after {
    right: 95px;
  }
}

@media (max-width: 993px) {
  .g7-contact-container {
    max-width: 750px;
  }

  .g7-contact-wrap {
    min-height: auto;
  }

  .g7-office-list {
    width: 100%;
    max-height: none;
    padding-right: 0;
  }

  .g7-map-panel {
    display: block;
    position: relative;
    right: auto;
    top: auto;
    width: 100%;
    margin-top: 24px;
  }

  .g7-map-canvas {
    width: 100%;
  }
}

@media (max-width: 767px) {
  .about-contact-head {
    font-size: 22px;
    line-height: 36px;
  }

  .g7-map-pin__label {
    font-size: 13px;
    left: 12px;
  }

  .g7-map-popup {
    width: 240px;
    height: 136px;
    right: -70px;
  }

  .g7-map-popup::after {
    right: 60px;
  }
}

/* ==================== 5. Tab 2: 新闻资讯 ==================== */
.about-news-tab {
  background: #ffffff;
  padding: 100px 5% 100px;
}

.about-news-list.is-loading {
  opacity: 0.65;
  transition: opacity 0.2s ease;
}

.about-news-row {
  width: min(1048px, 100%);
  min-height: 268px;
  margin: 0 auto 24px;
  display: flex;
  align-items: stretch;
  background: #ffffff;
  border-bottom: 1px solid #f1f5f9;
  padding-bottom: 24px;
  box-sizing: border-box;
}

.about-news-row__media {
  width: 480px;
  max-width: 46%;
  flex-shrink: 0;
  height: 268px;
  overflow: hidden;
  border-radius: 0;
  background: #0f172a;
  display: block;
}

.about-news-row__media img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.35s ease;
}

.about-news-row:hover .about-news-row__media img {
  transform: scale(1.04);
}

.about-news-row__body {
  flex: 1;
  min-width: 0;
  padding: 8px 0 8px 30px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
}

.about-news-row__title {
  font-size: 24px;
  line-height: 32px;
  font-weight: 600;
  color: #333333;
  margin: 0 0 14px;
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  overflow: hidden;
}

.about-news-row__title a {
  color: inherit;
  text-decoration: none;
  transition: color 0.2s ease;
}

.about-news-row__title a:hover {
  color: var(--c-brand, #2563eb);
}

.about-news-row__excerpt {
  font-size: 14px;
  line-height: 24px;
  color: #666666;
  margin: 0;
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  overflow: hidden;
}

.about-news-row__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-top: 24px;
}

.about-news-row__btn {
  width: 180px;
  height: 44px;
  background: var(--c-brand, #2563eb);
  color: #ffffff;
  font-size: 16px;
  border-radius: 4px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  text-decoration: none;
  transition: background-color 0.2s ease;
}

.about-news-row__btn:hover {
  background: #1d4ed8;
}

.about-news-row__date {
  font-size: 14px;
  color: #666666;
  font-variant-numeric: tabular-nums;
  flex-shrink: 0;
}

.about-news-pager {
  margin-top: 40px;
  display: flex;
  justify-content: center;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.about-news-pager__pill {
  min-width: 38px;
  height: 38px;
  padding: 0 12px;
  border-radius: 4px;
  border: 1px solid #dcdfe6;
  background: #ffffff;
  color: #606266;
  font-size: 14px;
  font-family: inherit;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: all 0.2s ease;
}

.about-news-pager__pill:hover:not(:disabled) {
  border-color: var(--c-brand, #2563eb);
  color: var(--c-brand, #2563eb);
}

.about-news-pager__pill.is-active {
  background: var(--c-brand, #2563eb);
  border-color: var(--c-brand, #2563eb);
  color: #ffffff;
}

.about-news-pager__pill:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

/* ==================== 6. Tab 3: 招贤纳士 ==================== */
.about-welfare-sec {
  background: #ffffff;
  padding: 100px 4% 110px;
}

.about-welfare-head {
  margin-bottom: 44px;
}

.about-welfare-sub {
  font-size: 16px;
  color: #666666;
  margin: 0 0 56px;
  text-align: center;
}

.about-welfare-grid {
  width: min(1300px, 100%);
  margin: 0 auto;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: clamp(20px, 2.6dvw, 44px);
}

.about-welfare-card {
  height: 280px;
  background: #ffffff;
  box-shadow: 0 3px 10px rgba(0, 0, 0, 0.14);
  border-radius: 4px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 22px;
  transition: transform 0.3s ease, box-shadow 0.3s ease;
}

.about-welfare-card:hover {
  transform: scale(1.05);
  box-shadow: 0 8px 20px rgba(0, 0, 0, 0.16);
}

.about-welfare-card__icon {
  width: 64px;
  height: 64px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.about-welfare-card__icon svg {
  width: 100%;
  height: 100%;
}

.about-welfare-card__icon svg.about-welfare-card__stroke-svg {
  width: 44px;
  height: 44px;
  color: #2563eb;
}

.about-welfare-card__custom-img {
  width: 56px;
  height: 56px;
  object-fit: contain;
  display: block;
  border-radius: 0;
}

.about-welfare-card__title {
  font-size: 20px;
  font-weight: 500;
  color: #333333;
  margin: 0;
}

/* Quote Band */
.about-quote-band {
  background: #f5f5f5;
  min-height: 280px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 48px 20px;
}

.about-quote-inner {
  max-width: 888px;
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
}

.about-quote-mark {
  width: 52px;
  height: 40px;
  flex-shrink: 0;
}

.about-quote-mark--end {
  transform: rotate(180deg);
}

.about-quote-copy {
  flex: 1;
  text-align: center;
}

.about-quote-copy h3 {
  font-size: clamp(26px, 2dvw, 38px);
  font-weight: 400;
  color: #1f2329;
  margin: 0 0 12px;
  line-height: 1.3;
}

.about-quote-copy p {
  font-size: 18px;
  color: #666666;
  margin: 0;
  line-height: 1.6;
}

/* Job Openings */
.about-jobs-sec {
  background: #ffffff;
  padding: 100px 4% 40px;
}

.about-job-card {
  width: min(1440px, 100%);
  margin: 0 auto 24px;
  background: #ffffff;
  box-shadow: 0 3px 10px rgba(0, 0, 0, 0.14);
  border-radius: 20px;
  padding: clamp(24px, 2.5dvw, 40px);
  display: flex;
  align-items: center;
  gap: clamp(24px, 3dvw, 48px);
  box-sizing: border-box;
}

.about-job-card__left {
  flex: 0 0 36%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  gap: 18px;
}

.about-job-card__avatar {
  width: 108px;
  height: 108px;
  flex-shrink: 0;
}

.about-job-card__avatar svg {
  width: 100%;
  height: 100%;
}

.about-job-card__custom-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  border-radius: 0;
}

.about-job-card__role {
  font-size: clamp(22px, 1.6dvw, 30px);
  font-weight: 500;
  color: #1f2329;
  margin: 0;
  line-height: 1.35;
}

.about-job-card__right {
  flex: 1;
  min-width: 0;
}

.about-job-card__block {
  margin-bottom: 16px;
}

.about-job-card__block h4,
.about-job-card__loc h4 {
  font-size: 18px;
  font-weight: 600;
  color: #1f2329;
  margin: 0 0 8px;
  line-height: 1.5;
}

.about-job-card__block ol {
  margin: 0;
  padding-left: 20px;
}

.about-job-card__block li {
  font-size: 16px;
  line-height: 26px;
  color: #666666;
}

.about-job-card__loc {
  display: flex;
  align-items: baseline;
  gap: 6px;
  flex-wrap: wrap;
}

.about-job-card__loc h4 {
  margin: 0;
}

.about-job-card__loc span {
  font-size: 16px;
  line-height: 26px;
  color: #666666;
}

/* Workplace Switcher & Map Stage */
.about-workplace-sec {
  background: #ffffff;
  padding: 80px 4% 110px;
  text-align: center;
}

.about-workplace-head {
  margin-bottom: 64px;
}

.about-city-pills {
  display: inline-flex;
  justify-content: center;
  margin-bottom: 52px;
  max-width: 100%;
}

.about-city-pills__btn {
  width: clamp(100px, 14dvw, 250px);
  height: 60px;
  font-size: clamp(16px, 1.3dvw, 24px);
  background: #ffffff;
  border: 1px solid #b3b3b3;
  color: #999999;
  cursor: pointer;
  font-family: inherit;
  transition: all 0.2s ease;
}

.about-city-pills__btn:first-child {
  border-radius: 50px 0 0 50px;
}

.about-city-pills__btn:nth-child(2) {
  border-left: none;
  border-right: none;
}

.about-city-pills__btn:last-child {
  border-radius: 0 50px 50px 0;
}

.about-city-pills__btn:hover:not(.is-active) {
  color: var(--c-brand, #2563eb);
}

.about-city-pills__btn.is-active {
  background: var(--c-brand, #2563eb);
  border-color: var(--c-brand, #2563eb);
  color: #ffffff;
}

.about-workplace-stage {
  width: min(1480px, 100%);
  height: 560px;
  margin: 0 auto;
  position: relative;
  border-radius: 0;
  overflow: hidden;
  background: #e8f0f7;
}

.about-workplace-stage__bg {
  position: absolute;
  inset: 0;
}

.about-workplace-stage__photo {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  opacity: 1;
  filter: none;
  border-radius: 0;
}

.about-recruit-shade {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  height: 220px;
  background: rgba(37, 99, 235, 0.72);
  backdrop-filter: blur(2px);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 22px;
  padding: 0 20px;
  text-align: center;
  z-index: 4;
}

.about-recruit-shade h4 {
  font-size: clamp(20px, 1.7dvw, 32px);
  font-weight: 400;
  color: #ffffff;
  margin: 0;
  line-height: 1.35;
}

.about-recruit-shade__btn {
  min-width: 280px;
  max-width: 100%;
  height: 58px;
  padding: 0 32px;
  border-radius: 50px;
  background: #ffffff;
  color: var(--c-brand, #2563eb);
  font-size: clamp(18px, 1.4dvw, 26px);
  font-weight: 500;
  border: none;
  cursor: pointer;
  font-family: inherit;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 6px 18px rgba(15, 23, 42, 0.16);
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}

.about-recruit-shade__btn:hover {
  transform: translateY(-2px);
  box-shadow: 0 10px 24px rgba(15, 23, 42, 0.24);
}

/* ==================== Responsive Breakpoints ==================== */
@media (max-width: 1199px) {
  .wly-about-hero {
    height: 520px;
  }

  .about-cert-fan {
    --cert-step: 92px;
    height: 300px;
  }

  .about-cert-sheet {
    width: 190px;
    height: 258px;
    margin-left: -95px;
    margin-top: -129px;
  }
}

@media (max-width: 1024px) {
  .about-award-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 993px) {
  .about-brief-img {
    float: none;
    display: block;
    width: 100%;
    height: auto;
    max-height: 300px;
    aspect-ratio: 16 / 9;
    margin: 0 0 24px 0;
  }

  .about-vmv-grid {
    grid-template-columns: 1fr;
    gap: 20px;
  }

  .about-vmv-card {
    min-height: 190px;
    padding: 36px 28px 32px;
  }

  .about-welfare-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .about-job-card {
    flex-direction: column;
    align-items: flex-start;
  }

  .about-job-card__left {
    flex: none;
    width: 100%;
    flex-direction: row;
    justify-content: flex-start;
    text-align: left;
  }

  .about-job-card__avatar {
    width: 80px;
    height: 80px;
  }
}

@media (max-width: 860px) {
  .about-news-row {
    flex-direction: column;
    min-height: 0;
  }

  .about-news-row__media {
    width: 100%;
    max-width: 100%;
    height: 210px;
  }

  .about-news-row__body {
    padding: 16px 0 0;
  }
}

@media (max-width: 767px) {
  .wly-about-hero {
    height: 400px;
  }

  .wly-about-hero__content {
    padding: 0 16px 36px;
  }

  .wly-about-hero__lockup {
    padding: 6px 16px 6px 10px;
    gap: 10px;
  }

  .wly-about-hero__emblem {
    width: 32px;
    height: 32px;
  }

  .wly-about-hero__brand-cn {
    font-size: 17px;
  }

  .wly-about-tabs {
    height: 68px;
    margin-top: -34px;
  }

  .wly-about-tabs__btn {
    flex: 1;
    width: auto;
    font-size: 15px;
  }

  .wly-about-head {
    font-size: 22px;
    line-height: 36px;
    margin-bottom: 56px;
  }

  .about-brief-sec,
  .about-cert-sec {
    padding: 68px 0 72px;
  }

  .about-contact-sec {
    padding: 48px 0 64px;
  }

  .about-cert-fan {
    --cert-step: 58px;
    height: 268px;
  }

  .about-cert-sheet {
    width: 168px;
    height: 228px;
    margin-left: -84px;
    margin-top: -114px;
  }

  .g7-office-item {
    padding: 16px 20px;
  }

  .g7-office-item strong {
    font-size: 18px;
  }

  .about-news-tab {
    padding: 64px 16px 72px;
  }

  .about-news-row__title {
    font-size: 19px;
    line-height: 27px;
  }

  .about-welfare-sec,
  .about-jobs-sec,
  .about-workplace-sec {
    padding-top: 68px;
    padding-bottom: 72px;
  }

  .about-quote-inner {
    gap: 12px;
  }

  .about-quote-mark {
    width: 30px;
    height: 24px;
  }

  .about-quote-copy p {
    font-size: 15px;
  }

  .about-city-pills {
    width: 100%;
    margin-bottom: 36px;
  }

  .about-city-pills__btn {
    flex: 1;
    width: auto;
    height: 48px;
  }

  .about-workplace-stage {
    height: 440px;
  }

  .about-recruit-shade {
    height: 184px;
    gap: 14px;
    padding: 0 16px;
  }

  .about-recruit-shade__btn {
    min-width: min(260px, 100%);
    height: 48px;
    padding: 0 22px;
  }
}

@media (max-width: 560px) {
  .about-award-grid,
  .about-welfare-grid {
    grid-template-columns: 1fr;
  }

  .about-award-card:hover,
  .about-welfare-card:hover {
    transform: translateY(-4px);
  }

  .about-welfare-card {
    height: 210px;
  }

  .about-news-row__btn {
    width: 136px;
    height: 40px;
    font-size: 14px;
  }
}

/* ==================== 7. Shared Crisp Lightbox Modal ==================== */
.about-lightbox {
  position: fixed;
  inset: 0;
  z-index: 9999;
  background: rgba(15, 23, 42, 0.86);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px 64px;
  box-sizing: border-box;
}

.about-lightbox__close {
  position: fixed;
  top: 22px;
  right: 26px;
  width: 44px;
  height: 44px;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.25);
  background: rgba(15, 23, 42, 0.65);
  color: #ffffff;
  font-size: 20px;
  line-height: 1;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: background-color 0.2s ease, border-color 0.2s ease;
}

.about-lightbox__close:hover {
  background: rgba(255, 255, 255, 0.18);
  border-color: rgba(255, 255, 255, 0.55);
}

.about-lightbox__nav {
  position: fixed;
  top: 50%;
  transform: translateY(-50%);
  width: 48px;
  height: 48px;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.25);
  background: rgba(15, 23, 42, 0.65);
  color: #ffffff;
  font-size: 30px;
  line-height: 1;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: background-color 0.2s ease, border-color 0.2s ease;
}

.about-lightbox__nav:hover {
  background: rgba(255, 255, 255, 0.2);
  border-color: rgba(255, 255, 255, 0.6);
}

.about-lightbox__nav--prev {
  left: 20px;
}

.about-lightbox__nav--next {
  right: 20px;
}

.about-lightbox__body {
  display: flex;
  flex-direction: column;
  align-items: center;
  max-width: 100%;
  max-height: 100%;
}

.about-lightbox__stage {
  display: flex;
  align-items: center;
  justify-content: center;
}

.about-lightbox__img {
  max-width: 86vw;
  max-height: 76vh;
  width: auto;
  height: auto;
  object-fit: contain;
  border-radius: 0;
  background: #ffffff;
  display: block;
  box-shadow: 0 20px 56px rgba(0, 0, 0, 0.45);
}

.about-lightbox__placeholder {
  width: min(520px, 84vw);
  min-height: 300px;
  padding: 40px 32px;
  background: #ffffff;
  border-radius: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  text-align: center;
  box-sizing: border-box;
}

.about-lightbox__placeholder-sub {
  font-size: 14px;
  color: #64748b;
}

.about-lightbox__placeholder-title {
  font-size: 22px;
  font-weight: 700;
  color: #1e293b;
}

.about-lightbox__placeholder-meta {
  font-size: 13px;
  color: #94a3b8;
}

.about-lightbox__caption {
  margin-top: 16px;
  text-align: center;
  color: #f8fafc;
  max-width: min(680px, 86vw);
}

.about-lightbox__title {
  margin: 0;
  font-size: 17px;
  font-weight: 600;
  color: #ffffff;
  line-height: 1.45;
}

.about-lightbox__sub {
  margin: 6px 0 0;
  font-size: 13.5px;
  color: rgba(226, 232, 240, 0.85);
  line-height: 1.5;
}

.about-lightbox__counter {
  display: inline-block;
  margin-top: 8px;
  font-size: 12.5px;
  color: rgba(203, 213, 225, 0.85);
  font-variant-numeric: tabular-nums;
}

@media (max-width: 767px) {
  .about-lightbox {
    padding: 20px 16px;
  }

  .about-lightbox__nav {
    width: 38px;
    height: 38px;
    font-size: 24px;
  }

  .about-lightbox__nav--prev {
    left: 10px;
  }

  .about-lightbox__nav--next {
    right: 10px;
  }
}

.about-media-empty {
  width: 100%;
  height: 100%;
  min-height: 180px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f1f5f9;
  color: #64748b;
  font-size: 14px;
  border-radius: 0;
}

/* ==================== 8. G7 Scroll-Reveal & Hero Entrance Animations ==================== */
@keyframes g7FadeInUp {
  0% {
    opacity: 0;
    transform: translate3d(0, 36px, 0);
  }
  100% {
    opacity: 1;
    transform: translate3d(0, 0, 0);
  }
}

.g7-hero-anim {
  animation: g7FadeInUp 0.85s cubic-bezier(0.22, 1, 0.36, 1) var(--g7-delay, 0.1s) both;
}

[data-g7-reveal] {
  opacity: 0;
  transform: translate3d(0, 36px, 0);
  transition:
    opacity 0.85s cubic-bezier(0.22, 1, 0.36, 1),
    transform 0.85s cubic-bezier(0.22, 1, 0.36, 1);
  transition-delay: var(--g7-delay, 0.1s);
}

[data-g7-reveal].is-revealed {
  opacity: 1;
  transform: none;
}

@media (prefers-reduced-motion: reduce) {
  .g7-hero-anim {
    animation: none;
    opacity: 1;
    transform: none;
  }

  [data-g7-reveal] {
    opacity: 1;
    transform: none;
    transition: none;
  }
}
</style>
