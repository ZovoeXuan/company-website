<!-- 对应源码路径: website/web/src/views/HomeView.vue -->
<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AiHeroStage from '@/components/AiHeroStage.vue'
import { getHome, getSite } from '@/api/public'
import { isVideoMediaUrl } from '@/composables/livePreviewBridge'
import { isDraftPreviewMode } from '@/composables/previewMode'
import { openConsult } from '@/composables/consult'
import { usePublicAiConfig } from '@/composables/useAiConfig'
import { usePageMeta } from '@/composables/usePageMeta'
import { useRealtimeSync } from '@/composables/useRealtimeSync'
import { HOME_FEATURE_ITEMS } from '@/data/homeFeatures'
import { vReveal } from '@/directives/reveal'
import type {
  HomeCard,
  HomeCustomer,
  HomeHeroItem,
  HomeLink,
  HomeNewsItem,
  HomeView,
} from '@/data/types'

const route = useRoute()
const router = useRouter()
const data = ref<HomeView | null>(null)
const siteName = ref('企业官网')
const siteLogoUrl = ref<string | null>(null)
const heroIndex = ref(0)
const { aiConfig, aiConfigLoaded, loadPublicAiConfig } = usePublicAiConfig()

const isBrowseQuery = computed(() => route.query.mode === 'browse')
const aiEnabled = computed(() => Boolean(aiConfigLoaded.value && aiConfig.value?.enabled))
const aiMode = computed(() => aiConfig.value?.defaultMode || 'FULLSCREEN_AI')
const showAiStage = computed(() => aiEnabled.value && (aiMode.value === 'HYBRID' || !isBrowseQuery.value))
const showCmsContent = computed(
  () => isBrowseQuery.value || (aiConfigLoaded.value && (!aiEnabled.value || aiMode.value === 'HYBRID')),
)

function scrollToCmsContent() {
  void nextTick(() => {
    const el = document.getElementById('cms-home-content')
    if (el) {
      el.scrollIntoView({ behavior: 'smooth', block: 'start' })
    }
  })
}

function handleExploreBrowse() {
  const nextQuery: Record<string, string> = {}
  for (const [k, v] of Object.entries(route.query)) {
    if (typeof v === 'string' && v) nextQuery[k] = v
  }
  nextQuery.mode = 'browse'
  void router.replace({ path: '/', query: nextQuery }).then(() => {
    if (aiMode.value === 'HYBRID') {
      scrollToCmsContent()
    } else {
      window.scrollTo({ top: 0, behavior: 'smooth' })
    }
  })
}

let heroTimer: number | null = null

// 默认 3 屏全屏首屏轮播（后台未配置焦点图时同样完整展示首屏功能，支持后台或实景工作台随时覆盖）
const DEFAULT_HERO_IMAGES = ['/images/hero.jpg', '/images/dashboard.jpg', '/images/factory.jpg']

const DEFAULT_HEROES: HomeHeroItem[] = [
  {
    key: 'hero-1',
    title: '珠海鑫链科技有限公司',
    subtitle: '专注智慧供应链、工业物联网、AI视觉大模型与数字化综合安全领域\n国家高新技术企业，携手华为、腾讯云、百度智能云构建产业数字化体系',
    theme: 'dark',
    watermark: 'XINLIAN TECH',
    desktopImage: null,
    mobileImage: null,
    buttonText: '探索核心平台',
    link: { type: 'PAGE', url: '/products' },
  },
  {
    key: 'hero-2',
    title: '供应链数字化管理平台',
    subtitle: '打通商务、操作、运输、安环与财务五大部门协同\n港口货代、仓储堆场与集卡车队全流程线上化管控，订单处理提效 65%',
    theme: 'dark',
    kicker: '珠海港环通实测验证 · 99.5% 数据准确率',
    badgeText: '实战验证',
    desktopImage: null,
    mobileImage: null,
    buttonText: '预约演示',
    link: { type: 'CONSULT' },
  },
  {
    key: 'hero-3',
    title: '工业传感监测与 AI 声纹质检',
    subtitle: '融合骨传导传感器、AI 声纹大模型与 W300 融合定位工单系统\n服务香港 6000+ 环卫一线、日月光产线、格力美的验证与康诺德化工监测',
    theme: 'dark',
    desktopImage: null,
    mobileImage: null,
    buttonText: '了解鑫链',
    link: { type: 'PAGE', url: '/about' },
  },
]

function getHeroMediaUrl(item: HomeHeroItem, idx: number): string {
  if (item.desktopImage?.url) return item.desktopImage.url
  if (isDraftPreviewMode() && (data.value?.hero?.items?.length ?? 0) > 0) return ''
  return DEFAULT_HERO_IMAGES[idx % DEFAULT_HERO_IMAGES.length]
}

const heroes = computed<HomeHeroItem[]>(() => {
  const configured = (data.value?.hero?.items ?? []).filter(
    (item) => item && (item.title || item.subtitle || item.desktopImage),
  )
  if (configured.length > 0) {
    return configured.map((item, idx) => ({
      ...DEFAULT_HEROES[idx % DEFAULT_HEROES.length],
      ...item,
      theme: item.theme || DEFAULT_HEROES[idx % DEFAULT_HEROES.length]?.theme || 'dark',
    }))
  }
  return DEFAULT_HEROES
})

watch(
  () => heroes.value.length,
  (len) => {
    if (len === 0 || heroIndex.value >= len) {
      heroIndex.value = 0
    }
  },
)

const currentHero = computed<HomeHeroItem>(() => heroes.value[heroIndex.value] ?? heroes.value[0])

usePageMeta(() => ({
  title: currentHero.value?.title || '首页',
  description:
    currentHero.value?.subtitle?.replace(/\s*\n\s*/g, '，') ||
    '面向产业物联网与数字化转型的全场景软件服务平台。',
}))

function stopHeroRotation() {
  if (heroTimer !== null) {
    clearInterval(heroTimer)
    heroTimer = null
  }
}

function startHeroRotation() {
  stopHeroRotation()
  if (heroes.value.length <= 1) return
  heroTimer = window.setInterval(() => {
    heroIndex.value = (heroIndex.value + 1) % heroes.value.length
  }, 4000)
}

function selectHero(idx: number) {
  const len = heroes.value.length
  if (len === 0) return
  heroIndex.value = ((idx % len) + len) % len
  if (heroTimer !== null) {
    startHeroRotation()
  }
}

function prevHero() {
  const len = heroes.value.length
  if (len <= 1) return
  heroIndex.value = (heroIndex.value - 1 + len) % len
  if (heroTimer !== null) {
    startHeroRotation()
  }
}

function nextHero() {
  const len = heroes.value.length
  if (len <= 1) return
  heroIndex.value = (heroIndex.value + 1) % len
  if (heroTimer !== null) {
    startHeroRotation()
  }
}

const FIXED_HOME_SECTIONS = ['services', 'feature', 'cases', 'customers', 'news']

const sectionOrder = computed<string[]>(() => {
  return FIXED_HOME_SECTIONS
})

// ==================== 3. 核心产品与业务介绍（静态左右交错卡片式，还原截图 1 样式） ====================
export interface HomeServiceGroupItem {
  key: string
  title: string
  description: string
  tag?: string
  layout?: 'auto' | 'left' | 'right'
  image?: { url: string; alt?: string; type?: string } | null
  moreLink?: HomeLink | null
  highlights?: string[]
  items: Array<{
    id?: string | number
    title: string
    summary: string
    url?: string
    cover?: { url: string; alt?: string } | null
    categoryName?: string
  }>
}

const DEFAULT_SERVICES: HomeServiceGroupItem[] = [
  {
    key: 'grp-1',
    title: '客户与订单货代协同',
    description:
      '统一维护客户、车队、仓储供应商与货品资料，支持内贸及外贸进出口拖车报关订单自动拆分与全流程追踪。',
    layout: 'left',
    tag: '客商档案 / 委托单 / 门户下单',
    highlights: ['客户门户自助下单', '内外贸货代 ERP', '线上审批流减 35%'],
    moreLink: { type: 'PAGE', url: '/services/supply-chain' },
    items: [
      {
        id: '1',
        title: '订单接入与货代协同系统',
        summary: '兼容内贸、外贸拖车报关与仓储委托拆分流转。',
        url: '/products',
        categoryName: '供应链核心套件',
      },
    ],
  },
  {
    key: 'grp-2',
    title: '智慧仓储与运输调度',
    description:
      '兼容普货仓库、危化品清单与集装箱堆场管理，联动车队 Web 工作台与免安装短信 H5 司机端高效配载。',
    layout: 'right',
    tag: '库位一张图 / PDA / 司机短信端',
    highlights: ['库位一张图看板', 'PDA 扫码出入库', '危化品 MSDS 合规'],
    moreLink: { type: 'PAGE', url: '/services/visual' },
    items: [
      {
        id: '2',
        title: '智慧仓库与堆场管理系统',
        summary: '结合库位一张图、PDA 扫码与危化品分级管控提升作业效率 50%。',
        url: '/products',
        categoryName: '智慧仓储与运输',
      },
    ],
  },
  {
    key: 'grp-3',
    title: '物流业财一体结算',
    description:
      '按合同规则自动汇总每票物流服务费与成本流水，支持客户 H5 在线对账、发票台账追踪与合同到期预警。',
    layout: 'left',
    tag: '应收台账 / 发票 / 多维毛利',
    highlights: ['H5 在线对账', '发票与核销台账', '多维经营利润报表'],
    moreLink: { type: 'PAGE', url: '/services/digitization' },
    items: [
      {
        id: '3',
        title: '物流业财一体与对账结算系统',
        summary: '实现单票营收成本自动核算与 99.5% 结算准确率。',
        url: '/products',
        categoryName: '供应链核心套件',
      },
    ],
  },
  {
    key: 'grp-4',
    title: '工业物联与 AI 声纹质检',
    description:
      '整合 W300 融合定位手表、温振液位传感器与骨传导 AI 声纹大模型，服务城市环卫、半导体产线及电机质检。',
    layout: 'right',
    tag: 'W300 手表 / 工业传感 / AI 模型',
    highlights: ['6000+ 环卫定位派单', '格力美的声纹质检', '康诺德化工监测'],
    moreLink: { type: 'PAGE', url: '/services/iot-sensing' },
    items: [
      {
        id: '4',
        title: '工业传感监测与AI声纹质检系统',
        summary: '结合骨传导传感器与 AI 声纹大模型实现电机自动质检与设备全时监测。',
        url: '/products',
        categoryName: '工业物联与AI终端',
      },
    ],
  },
]

const servicesList = computed<HomeServiceGroupItem[]>(() => {
  if (data.value?.services && data.value.services.enabled === false) {
    return []
  }
  const customGroups = (data.value?.services?.groups ?? []) as unknown as HomeServiceGroupItem[]
  if (customGroups.length > 0) {
    return customGroups.map((g, idx) => {
      const fallback = DEFAULT_SERVICES[idx % DEFAULT_SERVICES.length]
      return {
        ...fallback,
        ...g,
        description:
          g.description?.trim()
            ? g.description
            : fallback.description || '',
        layout: g.layout || (idx % 2 === 1 ? 'right' : 'left'),
        tag: g.tag || fallback.tag || '核心产品系列',
        items: g.items && g.items.length > 0 ? g.items : [],
        highlights:
          Array.isArray(g.highlights) && g.highlights.length > 0
            ? g.highlights
            : fallback.highlights || [],
      }
    })
  }
  return DEFAULT_SERVICES
})

const DEFAULT_SERVICE_IMAGES = [
  '/images/device.jpg',
  '/images/factory.jpg',
  '/images/data.jpg',
  '/images/electronics.jpg',
]

function getGroupMediaUrl(group: HomeServiceGroupItem, gIdx = 0): string {
  if (group.image?.url) return group.image.url
  if (group.image === null) return ''
  const firstWithCover = group.items?.find((it) => it.cover?.url)
  if (firstWithCover?.cover?.url) return firstWithCover.cover.url
  return DEFAULT_SERVICE_IMAGES[gIdx % DEFAULT_SERVICE_IMAGES.length]
}

function isGroupVideo(group: HomeServiceGroupItem): boolean {
  return group.image?.type === 'VIDEO' || isVideoMediaUrl(group.image?.url)
}

function resolveLinkUrl(link?: HomeLink | null): string {
  if (!link) return ''
  if (link.url) return link.url
  if (link.type === 'CONTENT' && link.contentType && link.contentId) {
    const map: Record<string, string> = {
      PRODUCT: '/products/',
      SOLUTION: '/solutions/',
      CASE: '/cases/',
      NEWS: '/news/',
    }
    return `${map[link.contentType] || '/products/'}${link.contentId}`
  }
  return ''
}

function handleAction(link: HomeLink | null | undefined, sourcePosition = 'HOME_HERO') {
  if (!link) {
    openConsult({ sourcePosition, title: '预约产品演示与方案咨询' })
    return
  }
  if (link.type === 'CONSULT') {
    openConsult({
      sourcePosition,
      contentType: link.contentType as 'PRODUCT' | 'SOLUTION' | 'CASE' | undefined,
      contentId: link.contentId,
      title: '预约产品演示与方案咨询',
    })
    return
  }
  const targetUrl = resolveLinkUrl(link)
  if (targetUrl) {
    if (targetUrl.startsWith('http://') || targetUrl.startsWith('https://') || link.newWindow) {
      window.open(targetUrl, '_blank', 'noopener,noreferrer')
    } else {
      router.push(targetUrl)
    }
    return
  }
  openConsult({ sourcePosition, title: '预约产品演示与方案咨询' })
}

const DEFAULT_SERVICE_PATHS = [
  '/services/supply-chain',
  '/services/visual',
  '/services/digitization',
  '/services/iot-sensing',
]

function handleServiceCardClick(group: HomeServiceGroupItem, gIdx: number) {
  if (group.moreLink && group.moreLink.type !== 'NONE') {
    handleAction(group.moreLink, 'HOME_SERVICES')
    return
  }
  void router.push(DEFAULT_SERVICE_PATHS[gIdx % DEFAULT_SERVICE_PATHS.length]!)
}

// ==================== 3.5 核心能力垂向轮播展示 (优先读取后台 features，未配置时回退共享数据源) ====================
interface HomeFeatureSlideView {
  key: string
  title: string
  description: string
  buttonText: string
  url: string
  image: string
  imageAlt: string
  link: HomeLink | null
}

const featureSlides = computed<HomeFeatureSlideView[]>(() => {
  if (data.value?.features && data.value.features.enabled === false) {
    return []
  }
  const configured = (data.value?.features?.items ?? []).filter((item) => item && item.title)
  if (configured.length > 0) {
    return configured.map((item, idx) => {
      const fallback = HOME_FEATURE_ITEMS[idx % HOME_FEATURE_ITEMS.length]
      return {
        key: item.key || `feature-${idx + 1}`,
        title: item.title,
        description: item.description || fallback.description,
        buttonText: item.buttonText || fallback.buttonText || '了解更多',
        url: resolveLinkUrl(item.link) || item.url || fallback.url,
        image: item.image?.url ?? (typeof item.imageUrl === 'string' ? item.imageUrl : fallback.image),
        imageAlt: item.image?.alt || item.title,
        link: item.link ?? null,
      }
    })
  }
  return HOME_FEATURE_ITEMS.map((item) => ({
    key: item.key,
    title: item.title,
    description: item.description,
    buttonText: item.buttonText,
    url: item.url,
    image: item.image,
    imageAlt: item.imageAlt,
    link: null,
  }))
})

const featureSlideIndex = ref(0)
let featureAutoTimer: number | null = null

watch(
  () => featureSlides.value.length,
  (len) => {
    if (len === 0 || featureSlideIndex.value >= len) {
      featureSlideIndex.value = 0
    }
    startFeatureAutoplay()
  },
)

function scrollToFeatureSection() {
  requestAnimationFrame(() => {
    setTimeout(() => {
      const el = document.getElementById('feature')
      if (!el) return
      const top = Math.max(0, el.getBoundingClientRect().top + window.scrollY - 86)
      window.scrollTo({ top, behavior: 'smooth' })
    }, 60)
  })
}

function syncFeatureFromRoute() {
  const key = typeof route.query.feature === 'string' ? route.query.feature : ''
  if (!key) return
  const idx = featureSlides.value.findIndex((s) => s.key === key)
  if (idx >= 0) {
    featureSlideIndex.value = idx
    startFeatureAutoplay()
    scrollToFeatureSection()
  }
}

watch([() => route.query.feature, () => route.hash], () => {
  syncFeatureFromRoute()
})

function startFeatureAutoplay() {
  if (featureAutoTimer !== null) {
    clearInterval(featureAutoTimer)
    featureAutoTimer = null
  }
  if (featureSlides.value.length <= 1) return
  featureAutoTimer = window.setInterval(() => {
    featureSlideIndex.value = (featureSlideIndex.value + 1) % featureSlides.value.length
  }, 3000)
}

function stopFeatureAutoplay() {
  if (featureAutoTimer !== null) {
    clearInterval(featureAutoTimer)
    featureAutoTimer = null
  }
}

function selectFeatureSlide(idx: number) {
  featureSlideIndex.value = idx
  if (featureAutoTimer !== null) {
    startFeatureAutoplay()
  }
}

// ==================== 4. 客户案例 (单屏左右分栏轮播展示) ====================
const caseSlideIndex = ref(0)
let caseAutoTimer: number | null = null

function getCaseCoverUrl(item: HomeCard, _idx: number): string {
  return item.cover?.url || ''
}

function getCaseLogoUrl(item: HomeCard): string {
  if (item.logo?.url) return item.logo.url
  const cname = (item.customerName || '').trim()
  if (!cname) return ''
  const matched = customersList.value.find((c) => {
    const n = (c.name || '').trim()
    return n && (cname.includes(n) || n.includes(cname))
  })
  return matched?.logo?.url || ''
}

function getCaseParagraph(item: HomeCard): string {
  const title = (item.title || '').trim()
  const summary = (item.summary || '').trim()
  const quote = (item.quoteText || '').trim()
  if (summary && title && !summary.includes(title)) {
    const sep = /[。！？.!?]$/.test(title) ? '' : '。'
    return `${title}${sep}${summary}`
  }
  return summary || quote || title
}

const fallbackCases: HomeCard[] = [
  {
    id: 'b-101',
    title: '珠海港环通供应链: 一体化数字平台落地，订单处理提效 65%',
    summary: '打通港区货代、仓储、集卡车队调度与财务结算全链路，业务数据线上化率达 100%，准确率达 99.5%。',
    cover: { id: 'c-101', url: '/images/hero.jpg', alt: '珠海港环通', width: 800, height: 600 },
    url: '/cases/b-101',
  },
  {
    id: 'b-102',
    title: '珠海港集团与三一海工: 点到点全链条货代物流 ERP 协同',
    summary: '为大型海工装备与港口集团提供上下游协同操作界面，贯通拖车报关、仓储与结算台账。',
    cover: { id: 'c-102', url: '/images/factory.jpg', alt: '珠海港集团与三一海工', width: 800, height: 600 },
    url: '/cases/b-102',
  },
  {
    id: 'b-103',
    title: '香港公共环卫项目: 6000+ 人 W300 融合定位与智能工单',
    summary: '2024 年 6 月 30 日如期投用，满足香港环境署要求并支持千人级外勤定位调度与健康看护。',
    cover: { id: 'c-103', url: '/images/device.jpg', alt: '香港公共环卫', width: 800, height: 600 },
    url: '/cases/b-103',
  },
  {
    id: 'b-104',
    title: '台湾高雄日月光集团: 600 名产线员工智能穿戴派单回执',
    summary: '自动匹配员工在岗状态、当前任务与实时位置精准派单，手表端直接回馈执行进度。',
    cover: { id: 'c-104', url: '/images/dashboard.jpg', alt: '台湾高雄日月光集团', width: 800, height: 600 },
    url: '/cases/b-104',
  },
  {
    id: 'b-105',
    title: '格力与美的产线验证: 骨传导与 AI 声纹大模型电机质检',
    summary: '在噪声车间下自动化判别电机缺陷，摆脱易误判的人工听音与高成本声学静音室。',
    cover: { id: 'c-105', url: '/images/electronics.jpg', alt: '格力美的产线验证', width: 800, height: 600 },
    url: '/cases/b-105',
  },
  {
    id: 'b-106',
    title: '珠海康诺德化工: 多源传感器 7x24 设备运行实时监测',
    summary: '实时采集温湿度、三轴加速度、液位雷达与流量计参数，提前识别设备运转异常隐患。',
    cover: { id: 'c-106', url: '/images/chemical.jpg', alt: '珠海康诺德化工', width: 800, height: 600 },
    url: '/cases/b-106',
  },
]

const baseCases = computed<HomeCard[]>(() => {
  if (data.value?.cases && data.value.cases.enabled === false) return []
  const configured = (data.value?.cases?.items ?? []).filter((c) => c && c.title)
  if (configured.length > 0) return configured
  return fallbackCases
})

watch(
  () => baseCases.value.length,
  (len) => {
    if (len === 0) {
      caseSlideIndex.value = 0
    } else if (caseSlideIndex.value >= len) {
      caseSlideIndex.value = len - 1
    }
  },
)

function nextCase() {
  const len = baseCases.value.length
  if (len <= 1) return
  caseSlideIndex.value = (caseSlideIndex.value + 1) % len
}

function prevCase() {
  const len = baseCases.value.length
  if (len <= 1) return
  caseSlideIndex.value = (caseSlideIndex.value - 1 + len) % len
}

function startCaseAutoplay() {
  stopCaseAutoplay()
  if (baseCases.value.length <= 1) return
  caseAutoTimer = window.setInterval(() => {
    nextCase()
  }, 5000)
}

function stopCaseAutoplay() {
  if (caseAutoTimer) {
    clearInterval(caseAutoTimer)
    caseAutoTimer = null
  }
}

// ==================== 5. 客户标识墙 ====================
const customersList = computed<HomeCustomer[]>(() => {
  if (data.value?.customers && data.value.customers.enabled === false) return []
  return (data.value?.customers?.items ?? []).filter((c) => c && (c.logo?.url || c.name?.trim()))
})

const customersMarqueeEnabled = computed(() => Boolean(data.value?.customers?.marqueeEnabled))

const customersMarqueeSpeed = computed(() => {
  const s = Number(data.value?.customers?.marqueeSpeed ?? 5)
  return Number.isFinite(s) ? Math.max(1, Math.min(10, Math.round(s))) : 5
})

const marqueeGroupItems = computed<HomeCustomer[]>(() => {
  const list = customersList.value
  if (!list.length) return []
  const minTiles = Math.max(8, list.length)
  const out: HomeCustomer[] = []
  while (out.length < minTiles) {
    out.push(...list)
  }
  return out
})

const customersMarqueeDuration = computed(() => {
  const secPerTile = 6.5 - (customersMarqueeSpeed.value - 1) * 0.58
  return `${Math.max(4, Math.round(secPerTile * marqueeGroupItems.value.length * 10) / 10)}s`
})

// ==================== 6. 最新动态 (3卡片横向轮播布局) ====================
const newsList = computed<HomeNewsItem[]>(() => {
  if (data.value?.news && data.value.news.enabled === false) return []
  return data.value?.news?.items ?? []
})

function resolveNewsPerSlide(): number {
  if (typeof window === 'undefined') return 3
  if (window.innerWidth <= 767) return 1
  if (window.innerWidth <= 1199) return 2
  return 3
}

const newsPerSlide = ref<number>(resolveNewsPerSlide())
const newsSlideIndex = ref(0)

function updateNewsPerSlide() {
  newsPerSlide.value = resolveNewsPerSlide()
}

const newsSlides = computed<HomeNewsItem[][]>(() => {
  const items = newsList.value
  const size = Math.max(1, newsPerSlide.value)
  const chunks: HomeNewsItem[][] = []
  for (let i = 0; i < items.length; i += size) {
    chunks.push(items.slice(i, i + size))
  }
  return chunks
})

watch(
  () => newsSlides.value.length,
  (len) => {
    if (len === 0) {
      newsSlideIndex.value = 0
    } else if (newsSlideIndex.value >= len) {
      newsSlideIndex.value = len - 1
    }
  },
)

function prevNewsSlide() {
  const len = newsSlides.value.length
  if (len <= 1) return
  newsSlideIndex.value = (newsSlideIndex.value - 1 + len) % len
}

function nextNewsSlide() {
  const len = newsSlides.value.length
  if (len <= 1) return
  newsSlideIndex.value = (newsSlideIndex.value + 1) % len
}

async function loadHomeData() {
  try {
    const [homeRes, siteRes] = await Promise.all([
      getHome().catch(() => null),
      getSite().catch(() => null),
    ])
    if (homeRes) data.value = homeRes
    if (siteRes?.siteName) siteName.value = siteRes.siteName
    if (siteRes?.logoUrl !== undefined) siteLogoUrl.value = siteRes.logoUrl || '/images/brand-logo.png'
  } finally {
    startHeroRotation()
    startFeatureAutoplay()
    startCaseAutoplay()
  }
}

useRealtimeSync(['homeVersion', 'contentVersion', 'siteConfigVersion'], (changed, force) => {
  void loadHomeData()
  if (force || changed.includes('siteConfigVersion')) {
    void loadPublicAiConfig(true)
  }
})

watch(
  () => route.query.mode,
  (mode) => {
    if (mode === 'browse' && aiEnabled.value && aiMode.value === 'HYBRID') {
      scrollToCmsContent()
    }
  },
)

onMounted(async () => {
  syncFeatureFromRoute()
  void loadHomeData()
  await loadPublicAiConfig()
  if (isBrowseQuery.value && aiEnabled.value && aiMode.value === 'HYBRID') {
    scrollToCmsContent()
  }
  updateNewsPerSlide()
  window.addEventListener('resize', updateNewsPerSlide, { passive: true })
})

onBeforeUnmount(() => {
  stopFeatureAutoplay()
  stopCaseAutoplay()
  stopHeroRotation()
  window.removeEventListener('resize', updateNewsPerSlide)
})
</script>

<template>
  <div class="home-page" :class="{ 'home-page--with-ai': showAiStage }">
    <div v-if="!aiConfigLoaded && !isBrowseQuery" class="home-boot-shell" aria-hidden="true"></div>

    <AiHeroStage
      v-if="showAiStage && aiConfig"
      :config="aiConfig"
      :mode="aiMode"
      :site-name="siteName"
      :logo-url="siteLogoUrl"
      @browse="handleExploreBrowse"
    />

    <div v-if="showCmsContent" id="cms-home-content" class="cms-home-content">
      <!-- ==================== 1. 首屏全宽横向轮播横幅 ==================== -->
    <section
      class="wly-hero"
      aria-roledescription="carousel"
      aria-label="首屏焦点轮播"
      @mouseenter="stopHeroRotation"
      @mouseleave="startHeroRotation"
    >
      <div class="wly-hero__viewport">
        <div
          class="wly-hero__track"
          :style="{ transform: `translateX(-${heroIndex * 100}%)` }"
        >
          <div
            v-for="(item, idx) in heroes"
            :key="item.key || idx"
            class="wly-hero__slide"
            :class="{ 'is-active': idx === heroIndex }"
          >
            <div class="wly-hero__bg">
              <video
                v-if="item.desktopImage?.type === 'VIDEO' && item.desktopImage?.url"
                :src="item.desktopImage.url"
                class="wly-hero__media"
                autoplay
                muted
                loop
                playsinline
              ></video>
              <img
                v-else-if="getHeroMediaUrl(item, idx)"
                :src="getHeroMediaUrl(item, idx)"
                :alt="item.desktopImage?.alt || item.title"
                class="wly-hero__media"
                :fetchpriority="idx === 0 ? 'high' : undefined"
              />
              <div v-else class="wly-hero__media wly-media-empty wly-media-empty--hero">暂无图片</div>
              <div class="wly-hero__scrim" aria-hidden="true"></div>
            </div>

            <div class="wly-hero__content">
              <component
                :is="idx === 0 ? 'h1' : 'h2'"
                class="wly-hero__title"
                :style="item.titleColor ? { color: item.titleColor } : undefined"
              >{{ item.title }}</component>
              <p
                v-if="item.subtitle"
                class="wly-hero__desc"
                :style="item.subtitleColor ? { color: item.subtitleColor } : undefined"
              >{{ item.subtitle }}</p>
              <button
                type="button"
                class="wly-hero__btn"
                :style="{
                  backgroundColor: item.buttonBgColor || undefined,
                  color: item.buttonTextColor || undefined,
                }"
                @click="handleAction(item.link, 'HOME_HERO')"
              >
                <svg
                  width="10"
                  height="10"
                  viewBox="0 0 10 10"
                  fill="currentColor"
                  aria-hidden="true"
                >
                  <path d="M2 1.5L8.5 5L2 8.5V1.5Z" />
                </svg>
                <span>{{ item.buttonText || '了解详情' }}</span>
              </button>
            </div>
          </div>
        </div>
      </div>

      <button
        v-if="heroes.length > 1"
        type="button"
        class="wly-carousel-arrow wly-carousel-arrow--prev"
        aria-label="上一屏"
        @click="prevHero"
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <path
            d="M15 6L9 12L15 18"
            stroke="currentColor"
            stroke-width="2"
            stroke-linecap="round"
            stroke-linejoin="round"
          />
        </svg>
      </button>
      <button
        v-if="heroes.length > 1"
        type="button"
        class="wly-carousel-arrow wly-carousel-arrow--next"
        aria-label="下一屏"
        @click="nextHero"
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <path
            d="M9 6L15 12L9 18"
            stroke="currentColor"
            stroke-width="2"
            stroke-linecap="round"
            stroke-linejoin="round"
          />
        </svg>
      </button>

      <ul
        v-if="heroes.length > 1"
        class="wly-hero__indicators"
        role="tablist"
        aria-label="首屏轮播切换"
      >
        <li
          v-for="(h, idx) in heroes"
          :key="h.key || idx"
          role="presentation"
          class="wly-hero__indicator"
          :class="{ 'is-active': idx === heroIndex }"
          @mouseenter="selectHero(idx)"
          @click="selectHero(idx)"
        >
          <button
            type="button"
            role="tab"
            class="wly-hero__indicator-bar"
            :aria-selected="idx === heroIndex"
            :aria-label="`切换到第 ${idx + 1} 屏`"
          ></button>
        </li>
      </ul>
    </section>

    <!-- ==================== 按后台 sectionOrder 动态渲染其余模块 ==================== -->
    <template v-for="secKey in sectionOrder" :key="secKey">
      <!-- 2. 核心产品 (4列纵向卡片网格 + 悬浮圆形图标徽章) -->
      <section
        v-if="secKey === 'services' && servicesList.length > 0"
        id="services"
        v-reveal="80"
        class="wly-prod-section"
      >
        <h2 class="wly-sec-head">
          {{ data?.services?.title || '核心产品' }}
        </h2>

        <div class="wly-prod-grid">
          <article
            v-for="(group, gIdx) in servicesList"
            :key="group.key || gIdx"
            class="wly-prod-card"
            role="link"
            tabindex="0"
            @click="handleServiceCardClick(group, gIdx)"
            @keydown.enter.prevent="handleServiceCardClick(group, gIdx)"
            @keydown.space.prevent="handleServiceCardClick(group, gIdx)"
          >
            <div class="wly-prod-card__media">
              <video
                v-if="isGroupVideo(group) && getGroupMediaUrl(group, gIdx)"
                :src="getGroupMediaUrl(group, gIdx)"
                class="wly-prod-card__media-el"
                autoplay
                muted
                loop
                playsinline
              ></video>
              <img
                v-else-if="getGroupMediaUrl(group, gIdx)"
                :src="getGroupMediaUrl(group, gIdx)"
                :alt="group.image?.alt || group.title"
                class="wly-prod-card__media-el"
                loading="lazy"
              />
              <div v-else class="wly-prod-card__media-el wly-media-empty">暂无图片</div>
            </div>

            <div class="wly-prod-card__badge" aria-hidden="true">
              <!-- 0: IoT device / sensor -->
              <svg
                v-if="gIdx % 4 === 0"
                width="20"
                height="20"
                viewBox="0 0 24 24"
                fill="none"
              >
                <rect x="6" y="6" width="12" height="12" rx="2" stroke="currentColor" stroke-width="1.8" />
                <rect x="9.5" y="9.5" width="5" height="5" rx="1" stroke="currentColor" stroke-width="1.6" />
                <path
                  d="M9 3V6M15 3V6M9 18V21M15 18V21M3 9H6M3 15H6M18 9H21M18 15H21"
                  stroke="currentColor"
                  stroke-width="1.8"
                  stroke-linecap="round"
                />
              </svg>
              <!-- 1: Platform / network -->
              <svg
                v-else-if="gIdx % 4 === 1"
                width="20"
                height="20"
                viewBox="0 0 24 24"
                fill="none"
              >
                <circle cx="12" cy="12" r="3" stroke="currentColor" stroke-width="1.8" />
                <circle cx="5" cy="6.5" r="2" stroke="currentColor" stroke-width="1.7" />
                <circle cx="19" cy="6.5" r="2" stroke="currentColor" stroke-width="1.7" />
                <circle cx="5" cy="17.5" r="2" stroke="currentColor" stroke-width="1.7" />
                <circle cx="19" cy="17.5" r="2" stroke="currentColor" stroke-width="1.7" />
                <path
                  d="M6.7 7.8L9.6 10.1M17.3 7.8L14.4 10.1M6.7 16.2L9.6 13.9M17.3 16.2L14.4 13.9"
                  stroke="currentColor"
                  stroke-width="1.7"
                  stroke-linecap="round"
                />
              </svg>
              <!-- 2: Shield / security -->
              <svg
                v-else-if="gIdx % 4 === 2"
                width="20"
                height="20"
                viewBox="0 0 24 24"
                fill="none"
              >
                <path
                  d="M12 3L4.5 6.2V11.4C4.5 16.3 7.7 20.6 12 22C16.3 20.6 19.5 16.3 19.5 11.4V6.2L12 3Z"
                  stroke="currentColor"
                  stroke-width="1.8"
                  stroke-linejoin="round"
                />
                <path
                  d="M9 12.3L11.1 14.4L15.3 10.2"
                  stroke="currentColor"
                  stroke-width="1.8"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                />
              </svg>
              <!-- 3: Dashboard / analytics -->
              <svg
                v-else
                width="20"
                height="20"
                viewBox="0 0 24 24"
                fill="none"
              >
                <rect x="3.5" y="4" width="17" height="16" rx="2.5" stroke="currentColor" stroke-width="1.8" />
                <path
                  d="M8 15.5V12M12 15.5V8.5M16 15.5V10.5"
                  stroke="currentColor"
                  stroke-width="1.9"
                  stroke-linecap="round"
                />
              </svg>
            </div>

            <div class="wly-prod-card__body">
              <h3 class="wly-prod-card__title">{{ group.title }}</h3>
              <p class="wly-prod-card__desc">{{ group.description }}</p>
            </div>
          </article>
        </div>
      </section>

      <!-- 3. 核心能力垂向轮播展示 (Feature - 对齐参考站 .hmConTwo) -->
      <section
        v-else-if="secKey === 'feature' && featureSlides.length > 0"
        id="feature"
        v-reveal="80"
        class="wly-feature-section"
      >
        <div
          class="wly-feature-carousel"
          @mouseenter="stopFeatureAutoplay"
          @mouseleave="startFeatureAutoplay"
        >
          <ul class="wly-feature-indicators" role="tablist" aria-label="核心能力展示切换">
            <li
              v-for="(slide, idx) in featureSlides"
              :key="slide.key"
              role="presentation"
              :class="{ 'is-active': featureSlideIndex === idx }"
              @mouseenter="selectFeatureSlide(idx)"
              @click="selectFeatureSlide(idx)"
            >
              <button
                type="button"
                role="tab"
                class="wly-feature-dot"
                :aria-label="slide.title"
                :aria-selected="featureSlideIndex === idx"
              ></button>
            </li>
          </ul>

          <div class="wly-feature-viewport">
            <div
              class="wly-feature-track"
              :style="{ transform: `translateY(-${featureSlideIndex * 100}%)` }"
            >
              <div
                v-for="(slide, idx) in featureSlides"
                :key="slide.key"
                class="wly-feature-slide"
                :class="{ 'is-active': featureSlideIndex === idx }"
              >
                <div class="wly-feature-main">
                  <div class="wly-feature-left">
                    <h3 class="wly-feature-title">{{ slide.title }}</h3>
                    <p class="wly-feature-desc">{{ slide.description }}</p>
                    <button
                      v-if="slide.link && (slide.link.type === 'CONSULT' || slide.link.type === 'EXTERNAL')"
                      type="button"
                      class="wly-outline-btn wly-feature-btn"
                      @click="handleAction(slide.link, 'HOME_FEATURE')"
                    >
                      {{ slide.buttonText }}
                    </button>
                    <RouterLink v-else :to="slide.url" class="wly-outline-btn wly-feature-btn">
                      {{ slide.buttonText }}
                    </RouterLink>
                  </div>
                  <div class="wly-feature-right">
                    <video
                      v-if="slide.image && isVideoMediaUrl(slide.image)"
                      :src="slide.image"
                      class="wly-feature-img"
                      style="object-fit: cover"
                      autoplay
                      muted
                      loop
                      playsinline
                    ></video>
                    <img
                      v-else-if="slide.image"
                      :src="slide.image"
                      :alt="slide.imageAlt"
                      class="wly-feature-img"
                      loading="lazy"
                    />
                    <div v-else class="wly-feature-img wly-media-empty wly-media-empty--feature">暂无图片</div>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      <!-- 4. 客户案例 (Cases) - 对齐参考站 wlyuan.com.cn 行业案例尺寸比例 -->
      <section
        v-else-if="secKey === 'cases' && baseCases.length > 0"
        id="cases"
        v-reveal="100"
        class="wly-case-section"
      >
        <h2 class="wly-sec-head wly-case-head">
          {{ data?.cases?.title || '客户案例' }}
        </h2>

        <div
          class="wly-case-carousel"
          aria-roledescription="carousel"
          aria-label="客户案例"
          @mouseenter="stopCaseAutoplay"
          @mouseleave="startCaseAutoplay"
        >
          <div class="wly-case-viewport">
            <div
              class="wly-case-track"
              :style="{ transform: `translateX(-${caseSlideIndex * 100}%)` }"
            >
              <div
                v-for="(item, idx) in baseCases"
                :key="item.id || idx"
                class="wly-case-slide"
              >
                <div class="wly-case-main">
                  <div class="wly-case-left">
                    <div v-if="getCaseLogoUrl(item) || item.customerName" class="wly-case-logo">
                      <img
                        v-if="getCaseLogoUrl(item)"
                        :src="getCaseLogoUrl(item)"
                        :alt="item.customerName || item.title"
                        class="wly-case-logo__img"
                      />
                      <span v-else class="wly-case-logo__text">{{ item.customerName }}</span>
                    </div>
                    <p class="wly-case-text">{{ getCaseParagraph(item) }}</p>
                    <RouterLink
                      :to="item.url || `/cases/${item.id}`"
                      class="wly-case-more-btn"
                    >
                      了解更多
                    </RouterLink>
                  </div>
                  <div class="wly-case-right">
                    <video
                      v-if="(item.cover?.type === 'VIDEO' || isVideoMediaUrl(getCaseCoverUrl(item, idx))) && getCaseCoverUrl(item, idx)"
                      :src="getCaseCoverUrl(item, idx)"
                      autoplay
                      muted
                      loop
                      playsinline
                    ></video>
                    <img
                      v-else-if="getCaseCoverUrl(item, idx)"
                      :src="getCaseCoverUrl(item, idx)"
                      :alt="item.cover?.alt || item.title"
                      loading="lazy"
                    />
                    <div v-else class="wly-media-empty">暂无图片</div>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <button
            v-if="baseCases.length > 1"
            type="button"
            class="wly-carousel-arrow wly-carousel-arrow--prev"
            aria-label="上一个案例"
            @click="prevCase"
          >
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <path d="M15 6L9 12L15 18" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
          </button>
          <button
            v-if="baseCases.length > 1"
            type="button"
            class="wly-carousel-arrow wly-carousel-arrow--next"
            aria-label="下一个案例"
            @click="nextCase"
          >
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <path d="M9 6L15 12L9 18" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
          </button>
        </div>
      </section>

      <!-- 5. 客户标识墙 (Customers) -->
      <section
        v-else-if="secKey === 'customers' && customersList.length > 0"
        id="customers"
        v-reveal="100"
        class="customers-section"
      >
        <div class="customers-inner">
          <h2 class="wly-sec-head customers-sec-head">
            {{ data?.customers?.title || '客户标识' }}
          </h2>

          <div v-if="customersMarqueeEnabled" class="logo-marquee">
            <div
              class="logo-marquee__track"
              :style="{ animationDuration: customersMarqueeDuration }"
            >
              <div v-for="loop in 2" :key="loop" class="logo-marquee__group">
                <component
                  :is="cust.url ? 'a' : 'div'"
                  v-for="(cust, cIdx) in marqueeGroupItems"
                  :key="`${loop}-${cIdx}-${cust.id}`"
                  :href="cust.url || undefined"
                  :target="cust.url ? '_blank' : undefined"
                  :rel="cust.url ? 'noopener noreferrer' : undefined"
                  class="logo-tile"
                  :class="{ 'logo-tile--logo-only': !cust.name?.trim() }"
                >
                  <img
                    v-if="cust.logo?.url"
                    :src="cust.logo.url"
                    :alt="cust.logo.alt || cust.name || '客户标识'"
                  />
                  <span v-if="cust.name && cust.name.trim()" class="logo-tile__name">{{ cust.name }}</span>
                </component>
              </div>
            </div>
          </div>

          <div v-else class="logo-wall-grid">
            <component
              :is="cust.url ? 'a' : 'div'"
              v-for="cust in customersList"
              :key="cust.id"
              :href="cust.url || undefined"
              :target="cust.url ? '_blank' : undefined"
              :rel="cust.url ? 'noopener noreferrer' : undefined"
              class="logo-tile"
              :class="{ 'logo-tile--logo-only': !cust.name?.trim() }"
            >
              <img
                v-if="cust.logo?.url"
                :src="cust.logo.url"
                :alt="cust.logo.alt || cust.name || '客户标识'"
              />
              <span v-if="cust.name && cust.name.trim()" class="logo-tile__name">{{ cust.name }}</span>
            </component>
          </div>
        </div>
      </section>

      <!-- 6. 最新动态 (News - 3卡片横向轮播布局) -->
      <section
        v-else-if="secKey === 'news' && newsList.length > 0"
        id="news"
        v-reveal="100"
        class="wly-news-section"
      >
        <h2 class="wly-sec-head">
          {{ data?.news?.title || '最新动态' }}
        </h2>

        <div
          class="wly-news-carousel"
          aria-roledescription="carousel"
          aria-label="最新动态"
        >
          <div
            class="wly-news-track"
            :style="{ transform: `translateX(-${newsSlideIndex * 100}%)` }"
          >
            <div
              v-for="(slideItems, sIdx) in newsSlides"
              :key="sIdx"
              class="wly-news-slide"
            >
              <div class="wly-news-grid">
                <RouterLink
                  v-for="item in slideItems"
                  :key="item.id"
                  :to="item.url || `/news/${item.id}`"
                  class="wly-news-card"
                >
                  <div class="wly-news-card__media">
                    <img
                      v-if="item.cover?.url"
                      :src="item.cover.url"
                      :alt="item.cover?.alt || item.title"
                      loading="lazy"
                    />
                    <div v-else class="wly-media-empty">暂无图片</div>
                  </div>
                  <div class="wly-news-card__body">
                    <h3 class="wly-news-card__title">{{ item.title }}</h3>
                    <p class="wly-news-card__desc">{{ item.summary || '' }}</p>
                    <time class="wly-news-card__time">
                      <svg
                        width="14"
                        height="14"
                        viewBox="0 0 24 24"
                        fill="none"
                        aria-hidden="true"
                      >
                        <circle cx="12" cy="12" r="9" stroke="currentColor" stroke-width="1.8" />
                        <path
                          d="M12 7.5V12L15 13.8"
                          stroke="currentColor"
                          stroke-width="1.8"
                          stroke-linecap="round"
                          stroke-linejoin="round"
                        />
                      </svg>
                      <span>{{ item.displayTime }}</span>
                    </time>
                  </div>
                </RouterLink>
              </div>
            </div>
          </div>

          <button
            v-if="newsSlides.length > 1"
            type="button"
            class="wly-carousel-arrow wly-carousel-arrow--prev"
            aria-label="上一组资讯"
            @click="prevNewsSlide"
          >
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <path d="M15 6L9 12L15 18" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
          </button>
          <button
            v-if="newsSlides.length > 1"
            type="button"
            class="wly-carousel-arrow wly-carousel-arrow--next"
            aria-label="下一组资讯"
            @click="nextNewsSlide"
          >
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <path d="M9 6L15 12L9 18" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
          </button>
        </div>

        <div class="wly-news-more">
          <RouterLink to="/news" class="wly-outline-btn">查看更多</RouterLink>
        </div>
      </section>
    </template>
    </div>
  </div>
</template>

<style scoped>
.home-page {
  background: #ffffff;
  color: #1f2329;
}

.home-boot-shell {
  min-height: 100dvh;
  background: #f6f7f9;
}

.cms-home-content {
  scroll-margin-top: var(--header-height, 88px);
}

.home-page--with-ai .cms-home-content > .wly-hero {
  margin-top: 0;
}

/* ==================== 1. 首屏全宽横向轮播横幅 ==================== */
.wly-hero {
  position: relative;
  width: 100%;
  height: 850px;
  margin-top: var(--header-height, 88px);
  background: #000000;
  overflow: hidden;
}

.wly-hero__viewport {
  width: 100%;
  height: 100%;
  overflow: hidden;
}

.wly-hero__track {
  display: flex;
  width: 100%;
  height: 100%;
  transition: transform 0.4s ease-in-out;
}

.wly-hero__slide {
  position: relative;
  flex: 0 0 100%;
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  overflow: hidden;
  background: #000000;
}

.wly-hero__bg {
  position: absolute;
  inset: 0;
  z-index: 1;
}

.wly-hero__media {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  opacity: 0.78;
}

.wly-hero__scrim {
  position: absolute;
  inset: 0;
  background: linear-gradient(
    90deg,
    rgba(6, 12, 24, 0.74) 0%,
    rgba(6, 12, 24, 0.42) 52%,
    rgba(6, 12, 24, 0.18) 100%
  );
  pointer-events: none;
}

.wly-hero__content {
  position: relative;
  z-index: 3;
  max-width: min(820px, calc(100% - 120px));
  margin-left: clamp(72px, 10.4dvw, 200px);
  padding-bottom: 110px;
  color: #ffffff;
  text-align: left;
}

.wly-hero__title {
  font-size: clamp(28px, 2.4dvw, 46px);
  font-weight: 700;
  line-height: 1.42;
  color: #ffffff;
  margin: 0 0 clamp(20px, 1.8dvw, 32px);
  letter-spacing: 0.01em;
  white-space: pre-line;
}

.wly-hero__desc {
  font-size: clamp(16px, 1.35dvw, 26px);
  font-weight: 400;
  line-height: 1.75;
  color: rgba(255, 255, 255, 0.88);
  margin: 0;
  white-space: pre-line;
}

.wly-hero__btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  width: 158px;
  height: 60px;
  margin-top: clamp(28px, 2.4dvw, 44px);
  padding: 0 18px;
  border-radius: 3px;
  border: 1px solid rgba(255, 255, 255, 0.78);
  background: transparent;
  color: #ffffff;
  font-size: 18px;
  font-weight: 500;
  font-family: inherit;
  line-height: 1;
  cursor: pointer;
  box-sizing: border-box;
  transition: background-color 0.2s ease, border-color 0.2s ease, color 0.2s ease;
}

.wly-hero__btn:hover {
  background-color: var(--c-brand, #2563eb);
  border-color: var(--c-brand, #2563eb);
  color: #ffffff;
}

.wly-hero__indicators {
  position: absolute;
  left: clamp(72px, 10.4dvw, 200px);
  bottom: 178px;
  z-index: 6;
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  align-items: center;
  gap: 8px;
}

.wly-hero__indicator {
  padding: 12px 0;
  cursor: pointer;
  display: flex;
  align-items: center;
}

.wly-hero__indicator-bar {
  display: block;
  width: 60px;
  height: 2px;
  padding: 0;
  border: none;
  background-color: #ffffff;
  opacity: 0.45;
  cursor: pointer;
  transition: opacity 0.3s ease;
}

.wly-hero__indicator:hover .wly-hero__indicator-bar {
  opacity: 0.72;
}

.wly-hero__indicator.is-active .wly-hero__indicator-bar {
  opacity: 1;
}

/* ==================== 公共模块标题 / 圆形轮播箭头 / 描边按钮 ==================== */
.wly-sec-head {
  font-size: 40px;
  line-height: 50px;
  font-weight: 700;
  color: #1f2329;
  text-align: center;
  position: relative;
  margin: 0 0 120px;
}

.wly-sec-head::after {
  content: '';
  position: absolute;
  left: 50%;
  bottom: -20px;
  width: 50px;
  height: 5px;
  margin-left: -25px;
  background-color: var(--c-brand, #2563eb);
}

.wly-carousel-arrow {
  width: 46px;
  height: 46px;
  border-radius: 50%;
  border: none;
  background: rgba(31, 45, 61, 0.3);
  color: #ffffff;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  position: absolute;
  top: 50%;
  transform: translateY(-50%);
  z-index: 10;
  padding: 0;
  transition: background-color 0.3s ease;
}

.wly-carousel-arrow:hover {
  background: rgba(31, 45, 61, 0.55);
}

.wly-carousel-arrow--prev {
  left: 16px;
}

.wly-carousel-arrow--next {
  right: 16px;
}

.wly-outline-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 158px;
  height: 60px;
  font-size: 18px;
  font-weight: 500;
  color: var(--c-brand, #2563eb);
  border: 1px solid var(--c-brand, #2563eb);
  background: transparent;
  border-radius: 3px;
  text-decoration: none;
  cursor: pointer;
  box-sizing: border-box;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.wly-outline-btn:hover {
  background-color: var(--c-brand, #2563eb);
  color: #ffffff;
}

/* ==================== 2. 核心产品 (4列纵向卡片网格，桌面端总高精确900px对齐客户案例) ==================== */
.wly-prod-section {
  background: #ffffff;
  height: 900px;
  padding: 100px 10% 210px;
  box-sizing: border-box;
  overflow: visible;
}

.wly-prod-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 20px;
  width: 100%;
  margin: 0 auto;
}

.wly-prod-card {
  width: 100%;
  max-width: 320px;
  height: 420px;
  min-height: 420px;
  margin: 0 auto;
  background: #ffffff;
  border-radius: 0;
  box-shadow: 0 3px 6px rgba(0, 0, 0, 0.16);
  overflow: hidden;
  text-align: center;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  transition: transform 0.3s ease, box-shadow 0.3s ease;
}

.wly-prod-card:hover,
.wly-prod-card:focus-visible {
  transform: scale(1.08);
  box-shadow: 0 12px 28px rgba(37, 99, 235, 0.18);
  z-index: 4;
  position: relative;
  outline: none;
}

.wly-prod-card__media {
  height: 215px;
  width: 100%;
  position: relative;
  overflow: hidden;
  background: #0f172a;
}

.wly-prod-card__media-el {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  transition: transform 0.35s ease;
}

.wly-prod-card:hover .wly-prod-card__media-el,
.wly-prod-card:focus-visible .wly-prod-card__media-el {
  transform: scale(1.05);
}

.wly-prod-card__badge {
  position: relative;
  margin: -22px auto 0;
  width: 44px;
  height: 44px;
  border-radius: 50%;
  background: var(--c-brand, #2563eb);
  border: 3px solid #ffffff;
  box-shadow: 0 2px 8px rgba(37, 99, 235, 0.25);
  display: flex;
  align-items: center;
  justify-content: center;
  color: #ffffff;
  z-index: 2;
  box-sizing: border-box;
  transition: transform 0.25s ease, box-shadow 0.25s ease;
}

.wly-prod-card:hover .wly-prod-card__badge,
.wly-prod-card:focus-visible .wly-prod-card__badge {
  transform: scale(1.1);
  box-shadow: 0 4px 12px rgba(37, 99, 235, 0.35);
}

.wly-prod-card__body {
  padding: 18px 22px 28px;
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.wly-prod-card__title {
  font-size: clamp(20px, 1.35dvw, 24px);
  font-weight: 700;
  color: #333333;
  line-height: 1.35;
  margin: 0 0 16px;
}

.wly-prod-card__desc {
  font-size: clamp(14px, 0.94dvw, 16px);
  line-height: 1.75;
  color: #666666;
  margin: 0;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

/* ==================== 3. 核心能力垂向轮播展示 (桌面端总高900px对齐客户案例) ==================== */
.wly-feature-section {
  height: 900px;
  background: #eff2f7;
  padding-left: 5%;
  margin: 0;
  overflow: hidden;
  box-sizing: border-box;
}

.wly-feature-carousel {
  position: relative;
  height: 100%;
  width: 100%;
}

.wly-feature-viewport {
  width: 100%;
  height: 100%;
  overflow: hidden;
}

.wly-feature-track {
  display: flex;
  flex-direction: column;
  width: 100%;
  height: 100%;
  transition: transform 0.4s ease-in-out;
}

.wly-feature-slide {
  flex: 0 0 100%;
  width: 100%;
  height: 100%;
  box-sizing: border-box;
  display: flex;
  align-items: center;
}

.wly-feature-main {
  width: 90%;
  margin: 0 auto;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: clamp(24px, 3dvw, 56px);
  box-sizing: border-box;
}

.wly-feature-left {
  width: 40%;
  flex-shrink: 0;
  text-align: left;
}

.wly-feature-title {
  font-size: clamp(32px, 2.4dvw, 46px);
  font-weight: 700;
  line-height: 1.4;
  color: #1f2329;
  margin: 0 0 20px;
}

.wly-feature-desc {
  font-size: clamp(16px, 1.02dvw, 18px);
  line-height: 2;
  color: #666666;
  margin: 0;
}

.wly-feature-btn {
  margin-top: clamp(24px, 2.2dvw, 36px);
}

.wly-feature-right {
  width: 60%;
  min-width: 0;
  display: flex;
  align-items: center;
  justify-content: center;
}

.wly-feature-img {
  max-width: 100%;
  max-height: clamp(380px, 31dvw, 520px);
  width: auto;
  height: auto;
  object-fit: contain;
  border-radius: 0;
  box-shadow: 0 8px 28px rgba(15, 23, 42, 0.08);
  display: block;
}

.wly-feature-indicators {
  position: absolute;
  left: 0;
  top: 50%;
  transform: translateY(-50%);
  z-index: 5;
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.wly-feature-indicators li {
  position: relative;
  padding: 4px 12px;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
}

.wly-feature-dot {
  width: 10px;
  height: 10px;
  padding: 0;
  border: none;
  border-radius: 50%;
  background: #d7d9de;
  opacity: 0.48;
  cursor: pointer;
  transition: background-color 0.3s ease, opacity 0.3s ease;
}

.wly-feature-indicators li:hover .wly-feature-dot {
  opacity: 0.72;
}

.wly-feature-indicators li.is-active .wly-feature-dot {
  background-color: var(--c-brand, #2563eb);
  opacity: 1;
}

.wly-feature-indicators li.is-active::after {
  content: '';
  position: absolute;
  width: 26px;
  height: 26px;
  border: 8px solid rgba(37, 99, 235, 0.14);
  border-radius: 50%;
  left: 50%;
  top: 50%;
  transform: translate(-50%, -50%);
  box-sizing: border-box;
  pointer-events: none;
}

/* ==================== 4. 客户案例 (精确对齐 wlyuan.com.cn 行业案例尺寸比例 + 全站直角图片) ==================== */
.wly-case-section {
  background: #ffffff;
  padding: 100px 5% 68px;
  box-sizing: border-box;
  overflow: hidden;
}

.wly-case-head {
  margin-bottom: 100px;
}

.wly-case-carousel {
  position: relative;
  width: 100%;
  max-width: 1728px;
  margin: 0 auto;
  min-height: 460px;
  box-sizing: border-box;
}

.wly-case-viewport {
  width: 100%;
  overflow: hidden;
}

.wly-case-track {
  display: flex;
  transition: transform 0.45s ease-in-out;
}

.wly-case-slide {
  flex: 0 0 100%;
  width: 100%;
  box-sizing: border-box;
}

.wly-case-main {
  width: 88%;
  margin: 0 auto;
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
}

.wly-case-left {
  width: 46%;
  padding-right: clamp(40px, 5.5dvw, 80px);
  box-sizing: border-box;
  text-align: left;
}

.wly-case-logo {
  display: flex;
  align-items: center;
  margin-bottom: 22px;
  min-height: 80px;
}

.wly-case-logo__img {
  height: 80px;
  max-height: 80px;
  width: auto;
  max-width: 290px;
  object-fit: contain;
  border-radius: 0;
  display: block;
}

.wly-case-logo__text {
  display: inline-block;
  font-size: 22px;
  font-weight: 700;
  color: #1f2329;
  letter-spacing: 0.02em;
  padding: 12px 20px;
  border: 1px solid #cbd5e1;
  background: #f8fafc;
}

.wly-case-text {
  font-size: 18px;
  font-weight: 400;
  color: #666666;
  line-height: 34px;
  margin: 0;
}

.wly-case-more-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 158px;
  height: 60px;
  margin-top: 40px;
  border: 1px solid var(--c-brand, #2563eb);
  border-radius: 0;
  background: transparent;
  color: var(--c-brand, #2563eb);
  font-size: 18px;
  font-weight: 400;
  line-height: 1;
  text-decoration: none;
  box-sizing: border-box;
  transition: background-color 0.2s ease, color 0.2s ease, border-color 0.2s ease;
}

.wly-case-more-btn:hover {
  background-color: var(--c-brand, #2563eb);
  border-color: var(--c-brand, #2563eb);
  color: #ffffff;
}

.wly-case-right {
  width: 54%;
  min-width: 0;
  border-radius: 0;
  overflow: hidden;
  background: #f1f5f9;
}

.wly-case-right img,
.wly-case-right video {
  width: 100%;
  aspect-ratio: 630 / 403;
  object-fit: cover;
  display: block;
  border-radius: 0;
}

/* ==================== 5. 客户标识墙 (Customers) - 全量展示自适应居中网格 ==================== */
.customers-section {
  padding: 56px 0 84px;
  background: #ffffff;
  border-top: 1px solid #f1f5f9;
  border-bottom: 1px solid #f1f5f9;
}

.customers-inner {
  width: 92%;
  max-width: 1728px;
  margin: 0 auto;
}

.customers-sec-head {
  margin-bottom: 56px;
}

.logo-marquee {
  overflow: hidden;
  width: 100%;
  padding: 8px 0 14px;
}

.logo-marquee__track {
  display: flex;
  width: max-content;
  animation: logo-marquee-scroll 30s linear infinite;
  will-change: transform;
}

.logo-marquee__track:hover {
  animation-play-state: paused;
}

.logo-marquee__group {
  display: flex;
  align-items: stretch;
  gap: 16px;
  padding-right: 16px;
  flex-shrink: 0;
}

@keyframes logo-marquee-scroll {
  from {
    transform: translateX(0);
  }
  to {
    transform: translateX(-50%);
  }
}

.logo-wall-grid {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 16px;
  width: 100%;
}

.logo-tile {
  width: 204px;
  height: 96px;
  flex-shrink: 0;
  box-sizing: border-box;
  background: #ffffff;
  border: 1px solid #f1f5f9;
  box-shadow: 0 4px 16px rgba(15, 23, 42, 0.05);
  border-radius: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 12px 16px;
  text-decoration: none;
  transition: all 0.2s ease;
}

.logo-tile:hover {
  border-color: #cbd5e1;
  box-shadow: 0 8px 22px rgba(15, 23, 42, 0.08);
  transform: translateY(-2px);
}

.logo-tile img {
  max-width: 100%;
  max-height: 54px;
  width: auto;
  height: auto;
  object-fit: contain;
  display: block;
  border-radius: 0;
}

.logo-tile--logo-only img {
  max-height: 72px;
}

.logo-tile__name {
  font-size: 12px;
  color: #64748b;
  margin-top: 6px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 100%;
}

@media (max-width: 1199px) {
  .customers-section {
    padding: 64px 0 72px;
  }

  .customers-sec-head {
    margin-bottom: 52px;
  }

  .logo-wall-grid .logo-tile {
    width: calc((100% - 48px) / 4);
  }
}

@media (max-width: 767px) {
  .logo-wall-grid {
    gap: 12px;
  }

  .logo-marquee__group {
    gap: 12px;
    padding-right: 12px;
  }

  .logo-marquee .logo-tile {
    width: 164px;
    height: 80px;
    padding: 10px 10px;
  }

  .logo-wall-grid .logo-tile {
    width: calc((100% - 24px) / 3);
    height: 80px;
    padding: 10px 10px;
  }
}

@media (max-width: 480px) {
  .logo-wall-grid .logo-tile {
    width: calc((100% - 12px) / 2);
  }
}

/* ==================== 6. 最新动态 (3卡片横向轮播布局) ==================== */
.wly-news-section {
  background: #eff2f7;
  min-height: 900px;
  padding: 100px 5% 100px;
  box-sizing: border-box;
  overflow: hidden;
}

.wly-news-carousel {
  position: relative;
  max-width: 1728px;
  margin: 0 auto;
  overflow: hidden;
}

.wly-news-track {
  display: flex;
  transition: transform 0.4s ease-in-out;
}

.wly-news-slide {
  flex: 0 0 100%;
  width: 100%;
  padding: 0 clamp(44px, 3.6dvw, 68px);
  box-sizing: border-box;
}

.wly-news-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: clamp(18px, 2.6dvw, 48px);
}

.wly-news-card {
  background: #ffffff;
  padding: 0;
  border-radius: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  text-decoration: none;
  cursor: pointer;
  box-sizing: border-box;
}

.wly-news-card__media {
  width: 100%;
  aspect-ratio: 480 / 268;
  border-radius: 0;
  overflow: hidden;
  background: #e2e8f0;
}

.wly-news-card__media img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.wly-news-card__body {
  padding: 20px clamp(18px, 1.56dvw, 28px) 22px;
  display: flex;
  flex-direction: column;
  flex: 1;
}

.wly-news-card__title {
  font-size: clamp(16px, 0.94dvw, 18px);
  font-weight: 500;
  color: #333333;
  line-height: 1.45;
  margin: 0;
  display: -webkit-box;
  -webkit-line-clamp: 1;
  -webkit-box-orient: vertical;
  overflow: hidden;
  transition: color 0.2s ease;
}

.wly-news-card__desc {
  font-size: 14px;
  color: #666666;
  line-height: 1.5;
  min-height: 42px;
  margin: 12px 0 0;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  transition: color 0.2s ease;
}

.wly-news-card__time {
  font-size: 14px;
  color: #666666;
  margin: auto 0 0;
  padding-top: 14px;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 5px;
}

.wly-news-card:hover .wly-news-card__title,
.wly-news-card:hover .wly-news-card__desc {
  color: var(--c-brand, #2563eb);
}

.wly-news-more {
  margin-top: 40px;
  text-align: center;
}

/* ==================== 响应式适配 ==================== */
@media (max-width: 1670px) {
  .wly-prod-section {
    padding-inline: 4%;
  }
}

@media (min-width: 1670px) {
  .wly-prod-section {
    padding-inline: 10%;
  }
}

@media (max-width: 1199px) {
  .wly-hero {
    height: 540px;
  }

  .wly-hero__content {
    margin-left: 64px;
    max-width: calc(100% - 128px);
    padding-bottom: 44px;
  }

  .wly-hero__indicators {
    left: 64px;
    bottom: 48px;
  }

  .wly-sec-head {
    font-size: 32px;
    line-height: 42px;
    margin: 0 0 64px;
  }

  .wly-prod-section {
    height: auto;
    padding: 64px 4% 80px;
  }

  .wly-feature-section {
    height: auto;
    padding: 64px 4% 72px;
  }

  .wly-feature-carousel {
    height: auto;
    display: flex;
    flex-direction: column;
  }

  .wly-feature-viewport {
    overflow: visible;
  }

  .wly-feature-track {
    transform: none !important;
    transition: none;
  }

  .wly-feature-slide {
    display: none;
    height: auto;
  }

  .wly-feature-slide.is-active {
    display: flex;
  }

  .wly-feature-indicators {
    order: 2;
    position: static;
    transform: none;
    flex-direction: row;
    justify-content: center;
    margin-top: 28px;
  }

  .wly-case-section,
  .wly-news-section {
    min-height: 0;
    padding: 64px 4% 80px;
  }

  .wly-prod-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 24px;
  }

  .wly-news-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 993px) {
  .wly-feature-main {
    flex-direction: column-reverse;
    width: 100%;
    gap: 28px;
  }

  .wly-feature-left,
  .wly-feature-right {
    width: 100%;
  }

  .wly-feature-img {
    max-height: 360px;
  }

  .wly-case-carousel {
    min-height: 0;
  }

  .wly-case-main {
    flex-direction: column-reverse;
    gap: 28px;
    width: 88%;
  }

  .wly-case-left,
  .wly-case-right {
    width: 100%;
    padding-right: 0;
  }
}

@media (max-width: 767px) {
  .wly-hero {
    height: 460px;
  }

  .wly-hero__content {
    margin-left: 24px;
    margin-right: 24px;
    max-width: calc(100% - 48px);
    padding-bottom: 36px;
  }

  .wly-hero__title {
    font-size: 26px;
    margin-bottom: 14px;
  }

  .wly-hero__desc {
    font-size: 15px;
    line-height: 1.65;
  }

  .wly-hero__btn {
    width: 136px;
    height: 46px;
    font-size: 15px;
    margin-top: 24px;
  }

  .wly-hero__indicators {
    left: 24px;
    bottom: 28px;
  }

  .wly-hero__indicator-bar {
    width: 38px;
  }

  .wly-prod-section {
    padding-inline: 16px;
  }

  .wly-feature-section {
    padding: 48px 16px 56px;
  }

  .wly-feature-title {
    font-size: 26px;
    margin-bottom: 14px;
  }

  .wly-feature-desc {
    font-size: 14px;
    line-height: 1.85;
  }

  .wly-feature-btn {
    margin-top: 24px;
  }

  .wly-feature-img {
    max-height: 260px;
  }

  .wly-prod-card:hover {
    transform: translateY(-4px);
  }

  .wly-carousel-arrow {
    width: 36px;
    height: 36px;
  }

  .wly-carousel-arrow--prev {
    left: 6px;
  }

  .wly-carousel-arrow--next {
    right: 6px;
  }

  .wly-outline-btn {
    width: 136px;
    height: 46px;
    font-size: 15px;
  }

  .wly-news-slide {
    padding: 0 44px;
  }

  .wly-news-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .wly-prod-grid {
    grid-template-columns: 1fr;
    gap: 20px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .wly-hero__track,
  .wly-hero__btn,
  .wly-hero__indicator-bar {
    transition: none;
  }
}

.wly-media-empty {
  width: 100%;
  height: 100%;
  min-height: 160px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #f8fafc 0%, #eef2f6 100%);
  color: #64748b;
  font-size: 14px;
  letter-spacing: 0.04em;
  border-radius: 0;
}

.wly-media-empty--hero {
  background: linear-gradient(135deg, #0f172a 0%, #1e293b 100%);
  color: rgba(255, 255, 255, 0.72);
  border-radius: 0;
  font-size: 16px;
}

.wly-media-empty--feature {
  min-height: 360px;
  border: 1px dashed #cbd5e1;
}
</style>
