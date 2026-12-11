<script setup lang="ts">
import {
  computed,
  nextTick,
  onBeforeUnmount,
  onMounted,
  ref,
  watch,
  type ComponentPublicInstance,
} from 'vue'
import { getProducts } from '@/api/public'
import { isVideoMediaUrl } from '@/composables/livePreviewBridge'
import { isDraftPreviewMode } from '@/composables/previewMode'
import { openConsult } from '@/composables/consult'
import { usePageMeta } from '@/composables/usePageMeta'
import { usePageHero } from '@/composables/usePageHero'
import { useRealtimeSync } from '@/composables/useRealtimeSync'
import type { ProductSummary } from '@/data/types'

interface ShowcaseModule {
  key: string
  title: string
  bullets: string[]
  image: string
  imageAlt: string
  isVideo?: boolean
  productId?: string
}

interface ValueCardItem {
  key: string
  title: string
  description: string
}

const { hero: heroConfig, site: siteConfig, refreshHero } = usePageHero('products')

usePageMeta(() => ({
  title: heroConfig.value?.title || '全链路数字供应链服务',
  description:
    heroConfig.value?.subtitle || '打通设备感知、业务协同与经营决策，提升全链运作效率',
}))

const HERO_BADGES = [
  { key: 'smart', label: '智能' },
  { key: 'collab', label: '协同' },
  { key: 'efficient', label: '高效' },
  { key: 'integrated', label: '一体化' },
] as const

const VALUE_CARDS: ValueCardItem[] = [
  {
    key: 'omni-collab',
    title: '全渠道协同',
    description: '企业上下游与多源设备互联互通',
  },
  {
    key: 'standard',
    title: '统一运作标准',
    description: '业务可持续，数字化模式可复制',
  },
  {
    key: 'multi-scene',
    title: '多场景适用',
    description: '设备接入、能耗监测、供应链协同',
  },
  {
    key: 'fast-deploy',
    title: '快速落地',
    description: '支持模块化组合与轻量化快速部署',
  },
]

const resolvedHeroBadges = computed(() => {
  const raw = siteConfig.value?.productsPage?.badges
  if (Array.isArray(raw)) {
    if (isDraftPreviewMode()) {
      return raw
        .filter((b) => Boolean(b))
        .map((b, idx) => ({
          key: b.key?.trim() || HERO_BADGES[idx % HERO_BADGES.length].key,
          label: typeof b.label === 'string' ? b.label : '',
        }))
    }
    const custom = raw.filter((b) => b && b.label?.trim())
    if (custom.length > 0) {
      return custom.map((b, idx) => ({
        key: b.key?.trim() || HERO_BADGES[idx % HERO_BADGES.length].key,
        label: b.label.trim(),
      }))
    }
  }
  return [...HERO_BADGES]
})

const resolvedValueCards = computed<ValueCardItem[]>(() => {
  const raw = siteConfig.value?.productsPage?.valueCards
  if (Array.isArray(raw)) {
    if (isDraftPreviewMode()) {
      return raw
        .filter((c) => Boolean(c))
        .map((c, idx) => ({
          key: c.key?.trim() || VALUE_CARDS[idx % VALUE_CARDS.length].key,
          title: typeof c.title === 'string' ? c.title : '',
          description: typeof c.description === 'string' ? c.description : '',
        }))
    }
    const custom = raw.filter((c) => c && c.title?.trim())
    if (custom.length > 0) {
      return custom.map((c, idx) => ({
        key: c.key?.trim() || VALUE_CARDS[idx % VALUE_CARDS.length].key,
        title: c.title.trim(),
        description: c.description?.trim() || VALUE_CARDS[idx % VALUE_CARDS.length].description,
      }))
    }
  }
  return VALUE_CARDS
})

const heroScreenImage = computed(() => {
  const configured = siteConfig.value?.productsPage?.heroImage
  if (typeof configured === 'string') {
    return configured.trim()
  }
  return heroConfig.value?.bgImage || '/images/dashboard.jpg'
})

const DEFAULT_MODULES: ShowcaseModule[] = [
  {
    key: 'default-1',
    title: '供应链数字化管理平台',
    image: '/images/dashboard.jpg',
    imageAlt: '供应链数字化管理平台',
    bullets: [
      '打通商务、操作、运输、安环与财务五大核心部门',
      '兼容客户端、司机短信 H5 端、车队台、员工台、PDA 与移动 APP',
    ],
  },
  {
    key: 'default-2',
    title: '客商档案与自助门户系统',
    image: '/images/device.jpg',
    imageAlt: '客商档案与自助门户系统',
    bullets: [
      '统一维护客户资质、车队仓储供应商、普货与危化品分级档案',
      '支持货主在线提交运输及仓储委托并实时查单',
    ],
  },
  {
    key: 'default-3',
    title: '订单接入与货代协同系统',
    image: '/images/factory.jpg',
    imageAlt: '订单接入与货代协同系统',
    bullets: [
      '支持内贸物流、外贸进出口拖车报关与仓储委托自动拆单',
      '多级线上审批流使整体审批节点减少 35%，处理时效提升 65%',
    ],
  },
  {
    key: 'default-4',
    title: '车队工作台与运输调度系统',
    image: '/images/data.jpg',
    imageAlt: '车队工作台与运输调度系统',
    bullets: [
      '车队网页端统一下发运输工单，调度响应周期缩短 55%',
      '外协司机通过短信 H5 免下载完成身份核验、接单与回执上传',
    ],
  },
  {
    key: 'default-5',
    title: '智慧仓库与堆场管理系统',
    image: '/images/electronics.jpg',
    imageAlt: '智慧仓库与堆场管理系统',
    bullets: [
      '配备库位一张图看板与库内 PDA 扫码出入库作业',
      '内置危化品 MSDS 安全合规校验，仓储作业效率提升 50%',
    ],
  },
  {
    key: 'default-6',
    title: '物流业财一体与对账结算系统',
    image: '/images/chemical.jpg',
    imageAlt: '物流业财一体与对账结算系统',
    bullets: [
      '自动汇总每票物流应收应付费用并支持客户 H5 在线对账',
      '沉淀发票台账、合同到期预警与多维板块经营毛利报表',
    ],
  },
  {
    key: 'default-7',
    title: 'W300 融合定位与智能工单系统',
    image: '/images/water.jpg',
    imageAlt: 'W300 融合定位与智能工单系统',
    bullets: [
      '结合室内外融合定位与在岗空闲状态智能派发工单',
      '已应用于香港 6000+ 环卫工人及台湾高雄日月光 600+ 产线员工',
    ],
  },
  {
    key: 'default-8',
    title: '工业传感监测与AI声纹质检系统',
    image: '/images/hero.jpg',
    imageAlt: '工业传感监测与AI声纹质检系统',
    bullets: [
      '集成骨传导与超声传感器，结合 AI 声纹大模型自动化完成电机质检',
      '接入温湿度、振动、液位雷达与电力能耗分析，客户数据处理效率提升 92.13%',
    ],
  },
]

const backendProducts = ref<ProductSummary[]>([])
let reqSeq = 0

function parseProductBullets(product: ProductSummary, idx: number): string[] {
  const raw = (product.summary || '').trim()
  const parts = raw
    .split(/[。；;\r\n]+/)
    .map((line) => line.replace(/^[•·\-—\d.、\s]+/, '').trim())
    .filter(Boolean)

  const bullets: string[] = [...parts.slice(0, 3)]

  if (bullets.length < 2 && raw.includes('，') && raw.length > 26) {
    const subParts = raw
      .split(/[，,]+/)
      .map((s) => s.trim())
      .filter(Boolean)
    if (subParts.length >= 2) {
      bullets.length = 0
      const mid = Math.ceil(subParts.length / 2)
      bullets.push(subParts.slice(0, mid).join('，'))
      bullets.push(subParts.slice(mid).join('，'))
    }
  }

  if (bullets.length < 2 && product.outcomes?.length) {
    for (const outcome of product.outcomes) {
      if (bullets.length >= 3) break
      if (outcome.label && outcome.displayValue) {
        bullets.push(`${outcome.label}：${outcome.displayValue}`)
      }
    }
  }

  if (bullets.length === 0) {
    return DEFAULT_MODULES[idx % DEFAULT_MODULES.length].bullets.slice(0, 3)
  }
  if (bullets.length === 1) {
    bullets.push('支持按企业业务场景模块化组合与标准化快速交付')
  }
  return bullets.slice(0, 3)
}

const showcaseModules = computed<ShowcaseModule[]>(() => {
  const mapped: ShowcaseModule[] = backendProducts.value.map((p, idx) => {
    const imgUrl = p.cover ? p.cover.url || '' : ''
    return {
      key: `prod-${p.id}`,
      title: p.title,
      bullets: parseProductBullets(p, idx),
      image: imgUrl,
      imageAlt: p.cover?.alt || p.coverAlt || p.title,
      isVideo: p.cover?.type === 'VIDEO' || isVideoMediaUrl(imgUrl),
      productId: String(p.id),
    }
  })

  if (mapped.length > 0) {
    return mapped
  }

  return DEFAULT_MODULES
})

function handleHeroConsult() {
  openConsult({
    sourcePosition: 'OTHER_CTA',
    title: '申请数字供应链服务体验',
  })
}

async function loadProducts() {
  const currentSeq = ++reqSeq
  try {
    const res = await getProducts({ page: 1, pageSize: 20 })
    if (currentSeq !== reqSeq) return
    backendProducts.value = Array.isArray(res?.items) ? res.items : []
  } catch {
    if (currentSeq !== reqSeq) return
  }
}

/* ── 一致单向滚动进场控制（1:1 对齐参考站 slideInLeft / slideInRight） ── */
const revealedIndices = ref<Record<number, boolean>>({})
const splitSectionRefs = ref<Array<HTMLElement | null>>([])
let splitObserver: IntersectionObserver | null = null

function setSplitSectionRef(el: Element | ComponentPublicInstance | null, idx: number) {
  splitSectionRefs.value[idx] = el instanceof HTMLElement ? el : null
}

function revealSection(idx: number) {
  if (Number.isNaN(idx) || revealedIndices.value[idx]) return
  revealedIndices.value = {
    ...revealedIndices.value,
    [idx]: true,
  }
}

function setupSplitObserver() {
  if (typeof window === 'undefined') return
  if (splitObserver) {
    splitObserver.disconnect()
    splitObserver = null
  }

  const viewportHeight = window.innerHeight || document.documentElement.clientHeight
  splitSectionRefs.value.forEach((el, idx) => {
    if (!el || revealedIndices.value[idx]) return
    const rect = el.getBoundingClientRect()
    if (rect.top < viewportHeight * 0.92 && rect.bottom > 0) {
      revealSection(idx)
    }
  })

  if (isDraftPreviewMode() || !('IntersectionObserver' in window)) {
    showcaseModules.value.forEach((_, idx) => revealSection(idx))
    return
  }

  splitObserver = new IntersectionObserver(
    (entries, observer) => {
      for (const entry of entries) {
        if (!entry.isIntersecting) continue
        const target = entry.target as HTMLElement
        const idx = Number(target.dataset.splitIndex)
        revealSection(idx)
        observer.unobserve(target)
      }
    },
    { threshold: 0.12 },
  )

  splitSectionRefs.value.forEach((el, idx) => {
    if (el && !revealedIndices.value[idx]) {
      splitObserver?.observe(el)
    }
  })
}

watch(
  () => showcaseModules.value.map((item) => item.key).join('|'),
  async () => {
    await nextTick()
    setupSplitObserver()
  },
)

useRealtimeSync(['siteConfigVersion', 'contentVersion'], async (changed, force) => {
  if (force || changed.includes('siteConfigVersion')) {
    await refreshHero()
  }
  if (force || changed.includes('contentVersion')) {
    await loadProducts()
  }
})

onMounted(async () => {
  await nextTick()
  setupSplitObserver()
  await loadProducts()
})

onBeforeUnmount(() => {
  if (splitObserver) {
    splitObserver.disconnect()
    splitObserver = null
  }
})
</script>

<template>
  <div class="mgmt-page">
    <!-- Section 1: 浅冷灰分栏首屏 Banner (无进场动画) -->
    <section class="mgmt-hero" aria-labelledby="mgmt-hero-title">
      <div class="mgmt-hero__inner">
        <div class="mgmt-hero__left">
          <h1 id="mgmt-hero-title" class="mgmt-hero__title">
            {{ heroConfig?.title || '全链路数字供应链服务' }}
          </h1>
          <p class="mgmt-hero__sub">
            {{ heroConfig?.subtitle || '打通设备感知、业务协同与经营决策，提升全链运作效率' }}
          </p>

          <div class="mgmt-hero__badges" role="list" aria-label="核心特性">
            <div
              v-for="(badge, bIdx) in resolvedHeroBadges"
              :key="`${badge.key}-${bIdx}`"
              class="mgmt-hero__badge"
              role="listitem"
            >
              <div class="mgmt-hero__badge-icon" aria-hidden="true">
                <!-- 智能 -->
                <svg
                  v-if="badge.key === 'smart'"
                  width="28"
                  height="28"
                  viewBox="0 0 28 28"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="1.75"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                >
                  <rect x="7" y="7" width="14" height="14" rx="2.5" />
                  <rect x="11" y="11" width="6" height="6" rx="1" />
                  <path d="M11 3.5V7M17 3.5V7M11 21v3.5M17 21v3.5M3.5 11H7M3.5 17H7M21 11h3.5M21 17h3.5" />
                </svg>
                <!-- 协同 -->
                <svg
                  v-else-if="badge.key === 'collab'"
                  width="28"
                  height="28"
                  viewBox="0 0 28 28"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="1.75"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                >
                  <circle cx="14" cy="6.5" r="3" />
                  <circle cx="6.5" cy="20.5" r="3" />
                  <circle cx="21.5" cy="20.5" r="3" />
                  <path d="M12.2 9.1L8.1 17.8M15.8 9.1l4.1 8.7M9.5 20.5h9" />
                </svg>
                <!-- 高效 -->
                <svg
                  v-else-if="badge.key === 'efficient'"
                  width="28"
                  height="28"
                  viewBox="0 0 28 28"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="1.75"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                >
                  <path d="M15.5 3.5L6.5 15.5h7l-1 9 9-12h-7l1-9z" />
                </svg>
                <!-- 一体化 -->
                <svg
                  v-else
                  width="28"
                  height="28"
                  viewBox="0 0 28 28"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="1.75"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                >
                  <path d="M14 3.5L23.5 8.8v10.4L14 24.5 4.5 19.2V8.8L14 3.5z" />
                  <path d="M4.5 8.8L14 14l9.5-5.2M14 14v10.5" />
                </svg>
              </div>
              <span class="mgmt-hero__badge-label">{{ badge.label }}</span>
            </div>
          </div>

          <div class="mgmt-hero__cta-row">
            <span class="mgmt-hero__note">支持按业务场景灵活组合与全栈部署</span>
            <button type="button" class="mgmt-hero__btn" @click="handleHeroConsult">
              立即体验
            </button>
          </div>
        </div>

        <div class="mgmt-hero__right">
          <div class="mgmt-hero__screen">
            <video
              v-if="(heroConfig?.bgType === 'video' && heroConfig?.bgVideo) || (heroScreenImage && isVideoMediaUrl(heroScreenImage))"
              :src="heroConfig?.bgType === 'video' && heroConfig?.bgVideo ? heroConfig.bgVideo : heroScreenImage"
              class="mgmt-hero__screen-media"
              autoplay
              muted
              loop
              playsinline
            ></video>
            <img
              v-else-if="heroScreenImage"
              :src="heroScreenImage"
              :alt="heroConfig?.title || '全链路数字供应链服务'"
              class="mgmt-hero__screen-media"
              fetchpriority="high"
            />
            <div v-else class="mgmt-media-empty">暂无图片</div>
          </div>
        </div>
      </div>
    </section>

    <!-- Section 2: 四宫格核心价值区 (无主标题、无进场动画) -->
    <section class="mgmt-cards-sec" aria-label="核心价值">
      <div class="mgmt-cards-grid">
        <article v-for="(card, cIdx) in resolvedValueCards" :key="`${card.key}-${cIdx}`" class="mgmt-value-card">
          <div class="mgmt-value-card__icon" aria-hidden="true">
            <!-- 1. 全渠道协同 -->
            <svg
              v-if="card.key === 'omni-collab'"
              width="54"
              height="54"
              viewBox="0 0 54 54"
              fill="none"
              stroke="currentColor"
              stroke-width="2"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <circle cx="27" cy="27" r="7" />
              <circle cx="11" cy="14" r="4" />
              <circle cx="43" cy="14" r="4" />
              <circle cx="11" cy="40" r="4" />
              <circle cx="43" cy="40" r="4" />
              <path d="M14.3 16.5l7.2 5.8M39.7 16.5l-7.2 5.8M14.3 37.5l7.2-5.8M39.7 37.5l-7.2-5.8" />
            </svg>
            <!-- 2. 统一运作标准 -->
            <svg
              v-else-if="card.key === 'standard'"
              width="54"
              height="54"
              viewBox="0 0 54 54"
              fill="none"
              stroke="currentColor"
              stroke-width="2"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <rect x="11" y="8" width="32" height="38" rx="3" />
              <path d="M19 18h16M19 26h16M19 34h10" />
              <path d="M33 34l3 3 5-6" />
            </svg>
            <!-- 3. 多场景适用 -->
            <svg
              v-else-if="card.key === 'multi-scene'"
              width="54"
              height="54"
              viewBox="0 0 54 54"
              fill="none"
              stroke="currentColor"
              stroke-width="2"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <rect x="9" y="9" width="15" height="15" rx="2.5" />
              <rect x="30" y="9" width="15" height="15" rx="2.5" />
              <rect x="9" y="30" width="15" height="15" rx="2.5" />
              <circle cx="37.5" cy="37.5" r="7.5" />
              <path d="M37.5 34v3.5l2.5 2" />
            </svg>
            <!-- 4. 快速落地 -->
            <svg
              v-else
              width="54"
              height="54"
              viewBox="0 0 54 54"
              fill="none"
              stroke="currentColor"
              stroke-width="2"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <path d="M27 8l16 9v20l-16 9-16-9V17l16-9z" />
              <path d="M19 27l5.5 5.5L35.5 21.5" />
            </svg>
          </div>
          <h2 class="mgmt-value-card__title">{{ card.title }}</h2>
          <p class="mgmt-value-card__desc">{{ card.description }}</p>
        </article>
      </div>
    </section>

    <!-- Sections 3-10: 8 个交替左右图文模块 (左滑入 + 右滑入滚动进场) -->
    <section
      v-for="(item, idx) in showcaseModules"
      :key="`${item.key}-${idx}`"
      :ref="(el) => setSplitSectionRef(el, idx)"
      :data-split-index="idx"
      class="mgmt-split-sec"
      :class="[
        idx % 2 === 0 ? 'mgmt-split-sec--even' : 'mgmt-split-sec--odd',
        { 'is-revealed': Boolean(revealedIndices[idx]) },
      ]"
    >
      <div
        class="mgmt-split__inner"
        :class="{ 'mgmt-split__inner--reverse': idx % 2 === 1 }"
      >
        <!-- 偶数模块 (0,2,4,6): 左=文字, 右=图片 -->
        <template v-if="idx % 2 === 0">
          <div class="mgmt-split__left mgmt-split__col--text">
            <h3 class="mgmt-split__title">{{ item.title }}</h3>
            <ul class="mgmt-split__list">
              <li v-for="(bullet, bIdx) in item.bullets" :key="bIdx">{{ bullet }}</li>
            </ul>
          </div>

          <div class="mgmt-split__right mgmt-split__col--media">
            <div class="mgmt-split__img-box">
              <video
                v-if="item.image && (item.isVideo || isVideoMediaUrl(item.image))"
                :src="item.image"
                style="width: 100%; height: 100%; object-fit: cover; display: block"
                autoplay
                muted
                loop
                playsinline
              ></video>
              <img v-else-if="item.image" :src="item.image" :alt="item.imageAlt" loading="lazy" />
              <div v-else class="mgmt-media-empty">暂无图片</div>
            </div>
          </div>
        </template>

        <!-- 奇数模块 (1,3,5,7): 左=图片, 右=文字 (DOM 始终先 left 后 right，保证左滑入/右滑入一致) -->
        <template v-else>
          <div class="mgmt-split__left mgmt-split__col--media">
            <div class="mgmt-split__img-box">
              <video
                v-if="item.image && (item.isVideo || isVideoMediaUrl(item.image))"
                :src="item.image"
                style="width: 100%; height: 100%; object-fit: cover; display: block"
                autoplay
                muted
                loop
                playsinline
              ></video>
              <img v-else-if="item.image" :src="item.image" :alt="item.imageAlt" loading="lazy" />
              <div v-else class="mgmt-media-empty">暂无图片</div>
            </div>
          </div>

          <div class="mgmt-split__right mgmt-split__col--text">
            <h3 class="mgmt-split__title">{{ item.title }}</h3>
            <ul class="mgmt-split__list">
              <li v-for="(bullet, bIdx) in item.bullets" :key="bIdx">{{ bullet }}</li>
            </ul>
          </div>
        </template>
      </div>
    </section>
  </div>
</template>

<style scoped>
.mgmt-page {
  width: 100%;
  background: #ffffff;
}

/* ──────────────────────────────────────────────────────────
   Section 1: Light Cool-Gray Hero Banner (.mgmt-hero)
   ────────────────────────────────────────────────────────── */
.mgmt-hero {
  margin-top: var(--header-height, 88px);
  height: 850px;
  width: 100%;
  background: linear-gradient(135deg, #e8ecf0 0%, #eef2f6 55%, #e2e8f0 100%);
  overflow: hidden;
  display: flex;
  align-items: center;
  box-sizing: border-box;
}

.mgmt-hero__inner {
  width: 100%;
  max-width: 1640px;
  margin: 0 auto;
  padding: 0 clamp(24px, 6dvw, 120px) 0 clamp(24px, 10.4dvw, 200px);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: clamp(32px, 4dvw, 72px);
  box-sizing: border-box;
}

.mgmt-hero__left {
  flex: 0 1 580px;
  min-width: 0;
  text-align: left;
}

.mgmt-hero__title {
  font-size: clamp(30px, 2.4dvw, 46px);
  font-weight: 700;
  line-height: 1.38;
  color: #333333;
  letter-spacing: 0;
  margin: 0;
}

.mgmt-hero__sub {
  font-size: clamp(17px, 1.35dvw, 26px);
  font-weight: 400;
  line-height: 1.5;
  color: #808080;
  margin: clamp(24px, 2.4dvw, 46px) 0;
}

.mgmt-hero__badges {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  max-width: 560px;
}

.mgmt-hero__badge {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
}

.mgmt-hero__badge-icon {
  width: 60px;
  height: 60px;
  border-radius: 50%;
  border: 1.5px solid #333333;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #333333;
  margin: 0 auto 8px;
  box-sizing: border-box;
}

.mgmt-hero__badge-label {
  font-size: 18px;
  color: #333333;
  line-height: 1.4;
}

.mgmt-hero__cta-row {
  margin-top: clamp(32px, 3.2dvw, 60px);
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 16px 24px;
}

.mgmt-hero__note {
  font-size: 16px;
  color: #808080;
  line-height: 1.5;
}

.mgmt-hero__btn {
  width: 158px;
  height: 60px;
  padding: 9px 15px;
  border-radius: 3px;
  border: 1px solid #333333;
  background: transparent;
  color: #333333;
  font-size: 18px;
  font-weight: 500;
  font-family: inherit;
  line-height: 1;
  cursor: pointer;
  transition: color 0.1s ease, border-color 0.1s ease;
  box-sizing: border-box;
}

.mgmt-hero__btn:hover {
  color: var(--c-brand, #2563eb);
  border-color: var(--c-brand, #2563eb);
  background: transparent;
}

.mgmt-hero__right {
  flex: 1 1 50%;
  max-width: 740px;
  min-width: 0;
}

.mgmt-hero__screen {
  width: 100%;
  aspect-ratio: 16 / 10;
  border-radius: 0;
  overflow: hidden;
  box-shadow: 0 24px 60px rgba(15, 23, 42, 0.16);
  background: #0f172a;
}

.mgmt-hero__screen-media {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

/* ──────────────────────────────────────────────────────────
   Section 2: 4-Card Core Value Grid (.mgmt-cards-sec)
   ────────────────────────────────────────────────────────── */
.mgmt-cards-sec {
  height: 600px;
  background: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 0 clamp(20px, 4dvw, 10%);
  margin: 0;
  overflow: visible;
  box-sizing: border-box;
}

.mgmt-cards-grid {
  width: 100%;
  max-width: 1544px;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: clamp(20px, 2.5dvw, 48px);
  margin: 0 auto;
}

.mgmt-value-card {
  width: 100%;
  height: 308px;
  background: #f5f5f5;
  border-radius: 0;
  border: none;
  box-shadow: none;
  padding: 36px 24px;
  box-sizing: border-box;
  text-align: center;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  transition: box-shadow 0.3s ease, transform 0.3s ease;
}

.mgmt-value-card:hover {
  box-shadow: 0 3px 6px rgba(0, 0, 0, 0.16);
  transform: scale(1.05);
}

.mgmt-value-card__icon {
  width: 54px;
  height: 54px;
  color: #333333;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.mgmt-value-card__title {
  font-size: clamp(20px, 1.35dvw, 26px);
  font-weight: 400;
  color: #333333;
  letter-spacing: 0;
  margin: 22px 0 18px;
  line-height: 1.3;
}

.mgmt-value-card__desc {
  font-size: clamp(14px, 0.94dvw, 18px);
  color: #666666;
  line-height: 1.5;
  margin: 0;
}

/* ──────────────────────────────────────────────────────────
   Sections 3–10: Alternating Split Modules (.mgmt-split-sec)
   ────────────────────────────────────────────────────────── */
.mgmt-split-sec {
  height: 900px;
  padding: 0 10%;
  margin: 0;
  box-sizing: border-box;
  overflow: hidden;
  display: flex;
  align-items: center;
}

.mgmt-split-sec--even {
  background: #f2f5fa;
}

.mgmt-split-sec--odd {
  background: #ffffff;
}

.mgmt-split__inner {
  width: 98%;
  max-width: 1506px;
  margin: 0 auto;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: clamp(28px, 4dvw, 72px);
}

.mgmt-split__col--text {
  width: 45%;
  min-width: 0;
  text-align: left;
}

.mgmt-split__col--media {
  width: 55%;
  min-width: 0;
  display: flex;
  justify-content: center;
}

.mgmt-split__title {
  font-size: clamp(26px, 2.4dvw, 46px);
  font-weight: 700;
  color: #000000;
  letter-spacing: 0;
  line-height: 1.38;
  margin: 0 0 28px;
  padding-left: 18px;
}

.mgmt-split__list {
  list-style: disc;
  padding-left: 40px;
  margin: 0;
}

.mgmt-split__list li {
  font-size: clamp(15px, 0.94dvw, 18px);
  line-height: 34px;
  color: #808080;
}

.mgmt-split__img-box {
  width: 100%;
  max-width: 750px;
  aspect-ratio: 750 / 420;
  border-radius: 0;
  overflow: hidden;
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.08);
  background: #e2e8f0;
  display: block;
}

.mgmt-split__img-box img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

/* ── Scroll-Triggered Left/Right Slide-In Animations ── */
@keyframes mgmtSlideInLeft {
  0% {
    opacity: 0;
    transform: translate3d(-100%, 0, 0);
  }
  100% {
    opacity: 1;
    transform: translate3d(0, 0, 0);
  }
}

@keyframes mgmtSlideInRight {
  0% {
    opacity: 0;
    transform: translate3d(100%, 0, 0);
  }
  100% {
    opacity: 1;
    transform: translate3d(0, 0, 0);
  }
}

.mgmt-split__left,
.mgmt-split__right {
  opacity: 0;
  will-change: transform, opacity;
}

.mgmt-split-sec.is-revealed .mgmt-split__left {
  animation-name: mgmtSlideInLeft;
  animation-duration: 2s;
  animation-timing-function: ease;
  animation-fill-mode: both;
}

.mgmt-split-sec.is-revealed .mgmt-split__right {
  animation-name: mgmtSlideInRight;
  animation-duration: 2s;
  animation-timing-function: ease;
  animation-fill-mode: both;
}

/* ──────────────────────────────────────────────────────────
   Responsive Adaptation (1440px / 1199px / 767px / 640px)
   ────────────────────────────────────────────────────────── */
@media (max-width: 1440px) {
  .mgmt-split-sec {
    padding: 0 6%;
  }
}

@media (max-width: 1199px) {
  .mgmt-hero {
    height: auto;
    padding: 72px 5%;
  }

  .mgmt-hero__inner {
    flex-direction: column;
    align-items: flex-start;
    padding: 0;
    gap: 40px;
  }

  .mgmt-hero__left {
    flex: none;
    width: 100%;
    max-width: 680px;
  }

  .mgmt-hero__right {
    flex: none;
    width: 100%;
    max-width: 100%;
  }

  .mgmt-cards-sec {
    height: auto;
    padding: 64px 4%;
  }

  .mgmt-cards-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 24px;
  }

  .mgmt-split-sec {
    height: auto;
    padding: 68px 5%;
  }

  .mgmt-split__inner {
    width: 100%;
    flex-direction: column;
    gap: 32px;
  }

  .mgmt-split__inner--reverse {
    flex-direction: column-reverse;
  }

  .mgmt-split__col--text,
  .mgmt-split__col--media {
    width: 100%;
  }

  .mgmt-split__title {
    padding-left: 0;
    margin-bottom: 18px;
  }

  .mgmt-split__list {
    padding-left: 22px;
  }

  .mgmt-split__more {
    padding-left: 0;
  }
}

@media (max-width: 767px) {
  .mgmt-hero {
    padding: 52px 20px;
  }

  .mgmt-hero__badges {
    display: grid;
    grid-template-columns: repeat(4, minmax(0, 1fr));
    gap: 10px;
    width: 100%;
    max-width: 100%;
  }

  .mgmt-hero__badge-icon {
    width: 48px;
    height: 48px;
  }

  .mgmt-hero__badge-icon svg {
    width: 22px;
    height: 22px;
  }

  .mgmt-hero__badge-label {
    font-size: 14px;
  }

  .mgmt-hero__note {
    font-size: 14px;
  }

  .mgmt-hero__btn {
    width: 140px;
    height: 48px;
    font-size: 16px;
  }

  .mgmt-value-card:hover {
    transform: translateY(-2px);
  }

  .mgmt-split-sec {
    padding: 52px 20px;
  }

  .mgmt-split__list li {
    line-height: 28px;
  }

  .mgmt-split__img-box {
    border-radius: 0;
  }
}

@media (max-width: 640px) {
  .mgmt-cards-sec {
    padding: 48px 20px;
  }

  .mgmt-cards-grid {
    grid-template-columns: 1fr;
    gap: 18px;
  }

  .mgmt-value-card {
    height: auto;
    min-height: 236px;
    padding: 32px 20px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .mgmt-split__left,
  .mgmt-split__right,
  .mgmt-split-sec.is-revealed .mgmt-split__left,
  .mgmt-split-sec.is-revealed .mgmt-split__right {
    opacity: 1 !important;
    transform: none !important;
    animation: none !important;
  }
}

.mgmt-media-empty {
  width: 100%;
  height: 100%;
  min-height: 240px;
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
