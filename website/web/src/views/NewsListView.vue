<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import PaginationBar from '@/components/PaginationBar.vue'
import { getNews, getNewsCategories } from '@/api/public'
import { usePageMeta } from '@/composables/usePageMeta'
import { usePageHero } from '@/composables/usePageHero'
import { useRealtimeSync } from '@/composables/useRealtimeSync'
import type { Category, NewsSummary } from '@/data/types'

interface CategoryTab {
  id: string | null
  name: string
}

interface DisplayNewsItem {
  id: string
  title: string
  summary: string
  coverUrl: string
  coverAlt: string
  categoryName: string
  slashDate: string
  isFallback: boolean
  paragraphs: string[]
}

const PRESET_CATEGORIES: Array<{ id: string; name: string }> = [
  { id: 'cat-enterprise', name: '企业动态' },
  { id: 'cat-delivery', name: '项目交付' },
  { id: 'cat-tech', name: '技术创新' },
  { id: 'cat-ecosystem', name: '标准与生态' },
]

const RAW_CURATED: Array<[string, string, string, string, string]> = [
  ['项目交付', '2025/11/18', '/images/dashboard.jpg', '珠海港环通一体化数字管理平台投用复盘: 订单处理提效 65% 的落地方法', '自鑫链科技中标珠海港环通物流供应链系统以来，双方用一套统一平台打通高栏港区货代、仓储、集卡与财务对账，交出数据准确率 99.5% 的实测成绩。'],
  ['技术创新', '2025/10/22', '/images/device.jpg', '格力、美的产线验证通过: 鑫链 AI 声纹大模型如何解决电机质检漏判难题', '通过骨传导与超声传感器捕捉电机内部微弱异常声纹，并借助 AI 声纹大模型快速完成产线建模，帮助家用电器企业告别对昂贵静音室的依赖。'],
  ['项目交付', '2025/08/14', '/images/factory.jpg', '香港公共环卫项目稳定运行周年: 6000+ 一线工人智能手表工单与健康看护实践', '依托 W300 智能手表室内外融合定位引擎与香港运营商物联网对接能力，保障全港 6000 多名环卫工人在岗识别、即时工单回执与体征报警。'],
  ['标准与生态', '2025/05/12', '/images/data.jpg', '参编两项智能监测与车辆调度技术标准，夯实工业与物流工程规范底座', '围绕《特种机电设备智能安全监测与预警技术规范》与《车辆自动调度控制系统技术标准》，珠海鑫链科技将实战经验沉淀为行业共识。'],
]

function toSlashDate(raw?: string): string {
  if (!raw) return '2026/03/01'
  const m = raw.trim().match(/^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})/)
  return m ? `${m[1]}/${m[2].padStart(2, '0')}/${m[3].padStart(2, '0')}` : raw.replace(/-/g, '/')
}

const CURATED_ITEMS: DisplayNewsItem[] = RAW_CURATED.map(([cat, date, cover, title, summary], idx) => ({
  id: `curated-${idx + 1}`,
  title,
  summary,
  coverUrl: cover,
  coverAlt: title,
  categoryName: cat,
  slashDate: date,
  isFallback: true,
  paragraphs: [
    summary,
    `围绕「${cat}」核心业务方向，珠海鑫链科技有限公司依托供应链数字化管理系统、W300 融合定位工单终端以及骨传导 AI 声纹检测技术，打通港口货代、仓储堆场、车队调度与工业生产监测的全过程数据流转。`,
    '面向港口物流、精密制造与城市公共服务场景，鑫链科技将持续深耕软硬一体集成交付与产业大模型落地。',
  ],
}))

const route = useRoute()
const router = useRouter()
const { hero: heroConfig, refreshHero } = usePageHero('news')

const heroTitle = computed(() => {
  const raw = heroConfig.value?.title?.trim()
  if (!raw || raw === '新闻与资讯' || raw === '新闻') return '新闻中心'
  return raw
})

usePageMeta(() => ({
  title: heroTitle.value,
  description: heroConfig.value?.subtitle || '鑫链科技企业新闻、技术前沿与数字供应链行业实践资讯。',
}))

const serverCategories = ref<Category[]>([])
const currentCategory = ref<string | null>(
  typeof route.query.category === 'string' && route.query.category ? route.query.category : null,
)
const page = ref(Math.max(1, Number(route.query.page) || 1))
const serverItems = ref<DisplayNewsItem[]>([])
const serverTotal = ref(0)
const hasServerLoaded = ref(false)
const menuListRef = ref<HTMLElement | null>(null)
const hasOverflowTags = ref(false)
const tagsExpanded = ref(false)
const previewArticle = ref<DisplayNewsItem | null>(null)
let menuResizeObserver: ResizeObserver | null = null
let reqSeq = 0

const categoryTabs = computed<CategoryTab[]>(() => {
  const tabs: CategoryTab[] = [{ id: null, name: '全部新闻' }]
  const seen = new Set<string>(['全部新闻'])
  if (serverCategories.value.length > 0) {
    for (const sc of serverCategories.value) {
      const n = sc.name.trim()
      if (n && !seen.has(n)) {
        tabs.push({ id: sc.id, name: n })
        seen.add(n)
      }
    }
    return tabs
  }
  for (const preset of PRESET_CATEGORIES) {
    tabs.push({ id: preset.id, name: preset.name })
  }
  return tabs
})

const activeCategoryName = computed(() => {
  if (!currentCategory.value) return null
  return categoryTabs.value.find((t) => t.id === currentCategory.value)?.name ?? null
})

const isServerCategoryId = computed(() =>
  Boolean(currentCategory.value && !currentCategory.value.startsWith('cat-')),
)

function mapServerNews(item: NewsSummary): DisplayNewsItem {
  return {
    id: item.id,
    title: item.title,
    summary: item.summary || '',
    coverUrl: item.cover?.url || '/news-banner.jpg',
    coverAlt: item.cover?.alt || item.coverAlt || item.title,
    categoryName: item.categoryName || '企业动态',
    slashDate: toSlashDate(item.displayTime),
    isFallback: false,
    paragraphs: [item.summary || ''],
  }
}

async function loadCategories() {
  try {
    serverCategories.value = await getNewsCategories()
  } catch {
    serverCategories.value = []
  }
}

async function load() {
  const seq = ++reqSeq
  try {
    const res = await getNews({
      page: page.value,
      pageSize: 13,
      categoryId: isServerCategoryId.value ? currentCategory.value : undefined,
    })
    if (seq !== reqSeq) return
    serverItems.value = (res.items || []).map(mapServerNews)
    serverTotal.value = res.total ?? 0
    hasServerLoaded.value = true
  } catch {
    if (seq !== reqSeq) return
  }
}

const usingServerPage = computed(
  () => hasServerLoaded.value && (serverTotal.value > 0 || isServerCategoryId.value),
)

const mergedItems = computed<DisplayNewsItem[]>(() => {
  if (usingServerPage.value) {
    if (isServerCategoryId.value || !currentCategory.value) {
      return serverItems.value
    }
    const catName = activeCategoryName.value
    return catName ? serverItems.value.filter((i) => i.categoryName === catName) : serverItems.value
  }
  const catName = activeCategoryName.value
  return CURATED_ITEMS.filter((c) => !catName || c.categoryName === catName)
})

const totalCount = computed(() => {
  if (usingServerPage.value) {
    return serverTotal.value
  }
  return mergedItems.value.length
})

const featuredNews = computed(() => (page.value === 1 ? mergedItems.value[0] ?? null : null))
const gridNews = computed(() => {
  const items = mergedItems.value
  if (page.value === 1) return items.slice(1, 13)
  if (usingServerPage.value) return items
  const start = (page.value - 1) * 13
  return items.slice(start, start + 13)
})

function syncQueryToUrl() {
  const query: Record<string, string> = {}
  if (currentCategory.value) query.category = currentCategory.value
  if (page.value > 1) query.page = String(page.value)
  router.replace({ path: '/news', query }).catch(() => {})
}

function selectCategory(catId: string | null) {
  if (currentCategory.value === catId) return
  serverItems.value = []
  serverTotal.value = 0
  currentCategory.value = catId
  page.value = 1
  syncQueryToUrl()
}

function onPageChange(nextPage: number) {
  if (nextPage < 1 || nextPage === page.value) return
  page.value = nextPage
  syncQueryToUrl()
  void nextTick(() => {
    document.getElementById('newsListAnchor')?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  })
}

function openPreview(item: DisplayNewsItem) {
  previewArticle.value = item
}

function closePreview() {
  previewArticle.value = null
}

function onKeydown(e: KeyboardEvent) {
  if (e.key === 'Escape' && previewArticle.value) closePreview()
}

function measureTagOverflow() {
  const el = menuListRef.value
  if (!el) {
    hasOverflowTags.value = false
    return
  }
  const collapsedHeight = tagsExpanded.value
    ? (el.firstElementChild instanceof HTMLElement ? el.firstElementChild.offsetHeight : 44)
    : el.clientHeight
  const overflows = el.scrollHeight > collapsedHeight + 4 || el.scrollWidth > el.clientWidth + 2
  hasOverflowTags.value = overflows
  if (!overflows) {
    tagsExpanded.value = false
  }
}

watch(categoryTabs, () => {
  void nextTick(measureTagOverflow)
}, { flush: 'post' })

watch(() => [route.query.category, route.query.page], ([qCat, qPage]) => {
  const nextCat = typeof qCat === 'string' && qCat ? qCat : null
  const nextPage = Math.max(1, Number(qPage) || 1)
  if (nextCat !== currentCategory.value) {
    serverItems.value = []
    serverTotal.value = 0
  }
  if (nextCat !== currentCategory.value || nextPage !== page.value) {
    currentCategory.value = nextCat
    page.value = nextPage
  }
})
watch([currentCategory, page], () => { void load() })

useRealtimeSync(['siteConfigVersion', 'contentVersion'], async (changed, force) => {
  if (force || changed.includes('siteConfigVersion')) await refreshHero()
  if (force || changed.includes('contentVersion')) {
    await loadCategories()
    await load()
  }
})

onMounted(async () => {
  window.addEventListener('keydown', onKeydown)
  window.addEventListener('resize', measureTagOverflow)
  await loadCategories()
  await load()
  await nextTick()
  measureTagOverflow()
  if (typeof ResizeObserver !== 'undefined' && menuListRef.value) {
    menuResizeObserver = new ResizeObserver(() => measureTagOverflow())
    menuResizeObserver.observe(menuListRef.value)
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  window.removeEventListener('resize', measureTagOverflow)
  menuResizeObserver?.disconnect()
})
</script>

<template>
  <div class="m2news-root">
    <section class="m2banner">
      <div class="m2banner__media" aria-hidden="true">
        <template v-if="heroConfig?.bgType === 'video' && heroConfig?.bgVideo">
          <video :src="heroConfig.bgVideo" class="m2banner__media-el" autoplay muted loop playsinline></video>
          <div class="m2banner__scrim"></div>
        </template>
        <template v-else-if="heroConfig?.bgImage">
          <img :src="heroConfig.bgImage" :alt="heroTitle" class="m2banner__media-el" />
          <div class="m2banner__scrim"></div>
        </template>
        <div v-else class="m2banner__globe">
          <svg class="m2banner__svg" viewBox="0 0 1440 540" fill="none" preserveAspectRatio="xMidYMid slice">
            <defs>
              <radialGradient id="m2Glow" cx="38%" cy="48%" r="52%">
                <stop offset="0%" stop-color="#1e40af" stop-opacity="0.38" />
                <stop offset="55%" stop-color="#0f2854" stop-opacity="0.18" />
                <stop offset="100%" stop-color="#081224" stop-opacity="0" />
              </radialGradient>
            </defs>
            <rect width="1440" height="540" fill="url(#m2Glow)" />
            <g stroke="#cbd5e1" stroke-opacity="0.2" stroke-width="0.9">
              <circle cx="520" cy="270" r="218" />
              <circle cx="520" cy="270" r="168" stroke-dasharray="2 5" stroke-opacity="0.28" />
              <ellipse cx="520" cy="270" rx="218" ry="82" />
              <ellipse cx="520" cy="270" rx="218" ry="152" />
              <ellipse cx="520" cy="270" rx="86" ry="218" />
              <ellipse cx="520" cy="270" rx="156" ry="218" />
              <path d="M235 330 Q520 140 815 210" stroke-opacity="0.34" />
              <path d="M275 185 Q535 370 795 295" stroke-opacity="0.26" />
              <path d="M405 148 L512 188 L628 156 L685 248 L585 332 L456 346 L362 268 Z" stroke-opacity="0.22" />
              <path d="M512 188 L560 264 L456 346 M560 264 L685 248 M560 264 L362 268" stroke-opacity="0.18" />
              <path d="M980 120 L1085 186 L1220 150 L1275 268 L1132 342 L995 290 Z" stroke-opacity="0.18" />
            </g>
            <g fill="#ffffff" fill-opacity="0.72">
              <circle cx="405" cy="148" r="2.2" /><circle cx="512" cy="188" r="2.8" />
              <circle cx="628" cy="156" r="2.4" /><circle cx="685" cy="248" r="2.6" />
              <circle cx="585" cy="332" r="2.2" /><circle cx="456" cy="346" r="2.5" />
              <circle cx="362" cy="268" r="2.3" /><circle cx="560" cy="264" r="3.2" />
              <circle cx="468" cy="112" r="1.6" /><circle cx="552" cy="96" r="1.5" />
              <circle cx="655" cy="118" r="1.8" /><circle cx="716" cy="196" r="1.7" />
              <circle cx="722" cy="304" r="1.8" /><circle cx="642" cy="388" r="1.6" />
              <circle cx="518" cy="422" r="1.8" /><circle cx="395" cy="384" r="1.5" />
              <circle cx="326" cy="312" r="1.6" /><circle cx="332" cy="194" r="1.7" />
            </g>
            <g fill="#cbd5e1" fill-opacity="0.48">
              <circle cx="436" cy="222" r="1.3" /><circle cx="488" cy="252" r="1.4" />
              <circle cx="614" cy="224" r="1.5" /><circle cx="536" cy="312" r="1.4" />
              <circle cx="418" cy="296" r="1.3" /><circle cx="645" cy="292" r="1.3" />
              <circle cx="980" cy="120" r="1.8" /><circle cx="1085" cy="186" r="2.2" />
              <circle cx="1220" cy="150" r="1.7" /><circle cx="1275" cy="268" r="2.1" />
              <circle cx="1132" cy="342" r="1.8" /><circle cx="995" cy="290" r="1.6" />
              <circle cx="1352" cy="192" r="1.5" /><circle cx="185" cy="145" r="1.6" />
            </g>
          </svg>
        </div>
      </div>
      <div class="container m2banner__inner">
        <h1 class="m2banner__title m2-fade-up">{{ heroTitle }}</h1>
      </div>
    </section>

    <div class="m2menuWpr">
      <div class="container">
        <div class="m2menu-card">
          <div ref="menuListRef" class="m2menu-list" :class="{ 'is-expanded': tagsExpanded }" role="tablist" aria-label="新闻分类">
            <button
              v-for="tab in categoryTabs"
              :key="tab.id ?? 'all'"
              type="button"
              role="tab"
              class="m2menu-item"
              :class="{ 'is-active': currentCategory === tab.id }"
              :aria-selected="currentCategory === tab.id"
              @click="selectCategory(tab.id)"
            >{{ tab.name }}</button>
          </div>
          <button
            v-if="hasOverflowTags"
            type="button"
            class="m2menu-more"
            :aria-expanded="tagsExpanded"
            @click="tagsExpanded = !tagsExpanded"
          >
            <span>{{ tagsExpanded ? '收起' : '更多标签' }}</span>
            <svg class="m2menu-more__icon" :class="{ 'is-open': tagsExpanded }" viewBox="0 0 12 12" width="12" height="12" aria-hidden="true">
              <path d="M2.2 4.3L6 8.1l3.8-3.8" fill="none" stroke="currentColor" stroke-width="1.5" />
            </svg>
          </button>
        </div>
      </div>
    </div>

    <section id="newsListAnchor" class="m2nPage">
      <div class="container">
        <div v-if="page === 1 && featuredNews" :key="(currentCategory || 'all') + '-featured'" class="m2nFir_wpr m2-fade-up">
          <RouterLink v-if="!featuredNews.isFallback" :to="'/news/' + featuredNews.id" class="m2nFir_aBox">
            <div class="m2nFir_body">
              <div class="m2n_time">
                <svg viewBox="0 0 16 16" width="14" height="14" fill="none" stroke="currentColor" stroke-width="1.4" aria-hidden="true"><circle cx="8" cy="8" r="6.3" /><path d="M8 4.5v3.8l2.5 1.5" /></svg>
                <span>{{ featuredNews.slashDate }}</span>
              </div>
              <h2 class="m2nFir_title">{{ featuredNews.title }}</h2>
              <p class="m2nFir_desc">{{ featuredNews.summary }}</p>
              <span class="m2nFir_btn">了解更多</span>
            </div>
            <div class="m2nFir_media">
              <img :src="featuredNews.coverUrl" :alt="featuredNews.coverAlt" />
            </div>
          </RouterLink>
          <a v-else href="javascript:void(0)" class="m2nFir_aBox" @click.prevent="openPreview(featuredNews)">
            <div class="m2nFir_body">
              <div class="m2n_time">
                <svg viewBox="0 0 16 16" width="14" height="14" fill="none" stroke="currentColor" stroke-width="1.4" aria-hidden="true"><circle cx="8" cy="8" r="6.3" /><path d="M8 4.5v3.8l2.5 1.5" /></svg>
                <span>{{ featuredNews.slashDate }}</span>
              </div>
              <h2 class="m2nFir_title">{{ featuredNews.title }}</h2>
              <p class="m2nFir_desc">{{ featuredNews.summary }}</p>
              <span class="m2nFir_btn">了解更多</span>
            </div>
            <div class="m2nFir_media">
              <img :src="featuredNews.coverUrl" :alt="featuredNews.coverAlt" />
            </div>
          </a>
        </div>

        <ul
          v-if="gridNews.length > 0"
          :key="(currentCategory || 'all') + '-' + page"
          class="m2nul m2-grid-fade-up"
          :class="{ 'm2nul--subpage': page > 1 || !featuredNews }"
        >
          <li v-for="item in gridNews" :key="item.id" class="m2nli">
            <RouterLink v-if="!item.isFallback" :to="'/news/' + item.id" class="m2naBox">
              <div class="m2n_imgBox">
                <img :src="item.coverUrl" :alt="item.coverAlt" loading="lazy" />
                <div class="m2n_mask" aria-hidden="true">
                  <span class="m2n_maskIcon">
                    <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71" /><path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71" /></svg>
                  </span>
                </div>
              </div>
              <div class="m2n_txtBox">
                <h3 class="m2n_title">{{ item.title }}</h3>
                <div class="m2n_time">
                  <svg viewBox="0 0 16 16" width="14" height="14" fill="none" stroke="currentColor" stroke-width="1.4" aria-hidden="true"><circle cx="8" cy="8" r="6.3" /><path d="M8 4.5v3.8l2.5 1.5" /></svg>
                  <span>{{ item.slashDate }}</span>
                </div>
              </div>
            </RouterLink>
            <a v-else href="javascript:void(0)" class="m2naBox" @click.prevent="openPreview(item)">
              <div class="m2n_imgBox">
                <img :src="item.coverUrl" :alt="item.coverAlt" loading="lazy" />
                <div class="m2n_mask" aria-hidden="true">
                  <span class="m2n_maskIcon">
                    <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71" /><path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71" /></svg>
                  </span>
                </div>
              </div>
              <div class="m2n_txtBox">
                <h3 class="m2n_title">{{ item.title }}</h3>
                <div class="m2n_time">
                  <svg viewBox="0 0 16 16" width="14" height="14" fill="none" stroke="currentColor" stroke-width="1.4" aria-hidden="true"><circle cx="8" cy="8" r="6.3" /><path d="M8 4.5v3.8l2.5 1.5" /></svg>
                  <span>{{ item.slashDate }}</span>
                </div>
              </div>
            </a>
          </li>
        </ul>
        <div v-else-if="usingServerPage && !featuredNews" class="m2n-empty">当前分类暂无已发布新闻</div>

        <PaginationBar
          :page="page"
          :page-size="13"
          :total="totalCount"
          variant="circle"
          always-show
          @change="onPageChange"
        />
      </div>
    </section>

    <Teleport to="body">
      <div v-if="previewArticle" class="m2modal-backdrop" role="dialog" aria-modal="true" :aria-label="previewArticle.title" @click.self="closePreview">
        <article class="m2modal-panel">
          <button type="button" class="m2modal-close" aria-label="关闭正文弹窗" @click="closePreview">×</button>
          <div class="m2modal-meta">
            <span class="m2modal-tag">{{ previewArticle.categoryName }}</span>
            <time class="m2modal-date">{{ previewArticle.slashDate }}</time>
          </div>
          <h2 class="m2modal-title">{{ previewArticle.title }}</h2>
          <div class="m2modal-cover">
            <img :src="previewArticle.coverUrl" :alt="previewArticle.coverAlt" />
          </div>
          <div class="m2modal-body">
            <p v-for="(para, idx) in previewArticle.paragraphs" :key="idx">{{ para }}</p>
          </div>
        </article>
      </div>
    </Teleport>
  </div>
</template>

<style scoped>
@keyframes m2FadeInUp {
  0% { opacity: 0; transform: translate3d(0, 20px, 0); }
  100% { opacity: 1; transform: none; }
}
@keyframes m2FadeIn {
  0% { opacity: 0; }
  100% { opacity: 1; }
}
.m2-fade-up,
.m2-grid-fade-up {
  animation: m2FadeInUp 1s ease 0.2s both;
}
.m2nFir_wpr.m2-fade-up {
  animation-delay: 0.1s;
}

.m2banner {
  margin-top: var(--header-height, 88px);
  height: 35dvw;
  min-height: 460px;
  padding-bottom: 50px;
  background: #081224;
  display: flex;
  align-items: center;
  position: relative;
  overflow: hidden;
}
.m2banner__media,
.m2banner__globe,
.m2banner__svg {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
}
.m2banner__globe {
  background: linear-gradient(115deg, #060e1d 0%, #0b1d3b 52%, #0f2952 100%);
}
.m2banner__media-el {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.m2banner__scrim {
  position: absolute;
  inset: 0;
  background: linear-gradient(90deg, rgba(8, 18, 36, 0.85) 0%, rgba(10, 25, 52, 0.65) 55%, rgba(8, 18, 36, 0.48) 100%);
}
.m2banner__inner {
  position: relative;
  z-index: 2;
}
.m2banner__title {
  margin: 0;
  color: #ffffff;
  font-weight: 700;
  font-size: 40px;
  line-height: 52px;
  text-align: left;
}

.m2menuWpr {
  position: relative;
  z-index: 5;
  margin-top: -40px;
}
.m2menu-card {
  background: #ffffff;
  border-radius: 0;
  box-shadow: 0 5px 15px rgba(0, 0, 0, 0.06);
  min-height: 80px;
  padding: 18px 30px;
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
}
.m2menu-list {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 34px;
  flex: 1;
  min-width: 0;
  max-height: 44px;
  overflow: hidden;
  transition: max-height 0.35s ease;
}
.m2menu-list.is-expanded {
  max-height: 240px;
}
.m2menu-item {
  border: none;
  background: transparent;
  padding: 0;
  height: 44px;
  line-height: 44px;
  font-family: inherit;
  font-size: 18px;
  font-weight: 400;
  color: #333333;
  cursor: pointer;
  white-space: nowrap;
  transition: color 0.25s ease;
}
.m2menu-item:hover,
.m2menu-item.is-active {
  color: var(--c-brand, #2563eb);
  font-weight: 400;
}
.m2menu-more {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 42px;
  padding: 0 16px;
  border: 1px solid #555555;
  border-radius: 0;
  background: #ffffff;
  color: #333333;
  font-family: inherit;
  font-size: 14px;
  cursor: pointer;
  white-space: nowrap;
  transition: border-color 0.25s ease, color 0.25s ease;
}
.m2menu-more:hover {
  border-color: var(--c-brand, #2563eb);
  color: var(--c-brand, #2563eb);
}
.m2menu-more__icon {
  transition: transform 0.25s ease;
}
.m2menu-more__icon.is-open {
  transform: rotate(180deg);
}

.m2nPage {
  background: #ffffff;
  padding: 5.2dvw 0;
  scroll-margin-top: var(--header-height, 88px);
}
.m2nFir_aBox {
  display: flex;
  align-items: stretch;
  background: #eff2f7;
  height: 410px;
  border-radius: 0;
  overflow: hidden;
  color: #333333;
  text-decoration: none;
}
.m2nFir_body {
  flex: 1;
  min-width: 0;
  padding: 0 48px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}
.m2nFir_body .m2n_time {
  font-size: 16px;
  color: #999999;
}
.m2nFir_title {
  margin: 14px 0 16px;
  font-size: 25px;
  line-height: 40px;
  font-weight: 700;
  color: #333333;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.m2nFir_desc {
  margin: 0 0 32px;
  font-size: 15px;
  line-height: 28px;
  color: #969696;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.m2nFir_btn {
  align-self: flex-start;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 150px;
  height: 50px;
  border: 2px solid #000000;
  border-radius: 0;
  font-size: 16px;
  font-weight: 500;
  color: #000000;
  transition: opacity 0.5s ease-in-out;
}
.m2nFir_media {
  width: 50%;
  flex-shrink: 0;
  overflow: hidden;
  background: #0f172a;
}
.m2nFir_media img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.5s ease;
}
.m2nFir_aBox:hover .m2nFir_media img {
  transform: scale(1.05);
}
.m2nFir_aBox:hover .m2nFir_btn {
  opacity: 0.7;
}

.m2nul {
  list-style: none;
  padding: 0;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 24px;
  margin: 5.2dvw 0 2.6dvw;
}
.m2nul--subpage {
  margin-top: 0;
}
.m2nli {
  display: flex;
}
.m2naBox {
  display: flex;
  flex-direction: column;
  width: 100%;
  background: #ffffff;
  border-radius: 0;
  box-shadow: 0 10px 20px rgba(0, 0, 0, 0.1);
  overflow: hidden;
  color: #333333;
  text-decoration: none;
  transition: transform 0.5s ease, box-shadow 0.5s ease;
}
.m2naBox:hover {
  transform: translateY(-10px);
  box-shadow: 0 16px 28px rgba(0, 0, 0, 0.14);
}
.m2n_imgBox {
  position: relative;
  width: 100%;
  height: 252px;
  overflow: hidden;
  background: #0f172a;
}
.m2n_imgBox img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.5s ease;
}
.m2naBox:hover .m2n_imgBox img {
  transform: scale(1.05);
}
.m2n_mask {
  position: absolute;
  inset: 0;
  background: rgba(0, 0, 0, 0.6);
  display: flex;
  align-items: center;
  justify-content: center;
  opacity: 0;
  transition: opacity 0.5s ease;
}
.m2naBox:hover .m2n_mask {
  opacity: 1;
}
.m2n_maskIcon {
  width: 48px;
  height: 48px;
  border-radius: 50%;
  border: 2px solid rgba(255, 255, 255, 0.92);
  color: #ffffff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.m2n_txtBox {
  flex: 1;
  padding: 25px 20px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
}
.m2n_title,
.m2naBox:hover .m2n_title {
  margin: 0;
  font-size: 17px;
  line-height: 26px;
  height: 78px;
  font-weight: 400;
  color: #333333;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.m2n_time {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 14px;
  line-height: 26px;
  color: #cccccc;
}
.m2n_txtBox .m2n_time {
  margin-top: 10px;
}

.m2n-empty {
  padding: 72px 24px;
  text-align: center;
  font-size: 15px;
  color: #6b7280;
}

.m2modal-backdrop {
  position: fixed;
  inset: 0;
  z-index: 120;
  background: rgba(8, 18, 36, 0.68);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
}
.m2modal-panel {
  position: relative;
  width: 100%;
  max-width: 780px;
  max-height: 88dvh;
  overflow-y: auto;
  background: #ffffff;
  border-radius: 0;
  padding: 36px 40px;
  box-shadow: 0 20px 50px rgba(0, 0, 0, 0.28);
}
.m2modal-close {
  position: absolute;
  top: 18px;
  right: 18px;
  width: 36px;
  height: 36px;
  border: 1px solid #d1d5db;
  border-radius: 0;
  background: #ffffff;
  font-size: 22px;
  line-height: 1;
  color: #333333;
  cursor: pointer;
}
.m2modal-meta { display: flex; align-items: center; gap: 14px; margin-bottom: 14px; }
.m2modal-tag { padding: 3px 10px; background: var(--c-brand, #2563eb); color: #ffffff; font-size: 12px; }
.m2modal-date { font-size: 13px; color: #888888; }
.m2modal-title { margin: 0 0 20px; font-size: 24px; line-height: 1.4; font-weight: 700; color: #111827; padding-right: 32px; }
.m2modal-cover { width: 100%; height: 320px; overflow: hidden; margin-bottom: 22px; background: #0f172a; }
.m2modal-cover img { width: 100%; height: 100%; object-fit: cover; }
.m2modal-body p { margin: 0 0 16px; font-size: 15px; line-height: 1.85; color: #374151; }

@media (min-width: 1800px) {
  .m2banner { height: 37.08dvw; min-height: 660px; max-height: 740px; }
  .m2banner__title { font-size: 52px; line-height: 60px; }
  .m2menuWpr { margin-top: -50px; }
  .m2menu-card { min-height: 100px; padding: 28px 40px; }
  .m2menu-item { font-size: 20px; }
  .m2nFir_aBox { height: 530px; }
  .m2nFir_body { padding: 0 65px; }
  .m2nFir_body .m2n_time { font-size: 18px; }
  .m2nFir_title { font-size: 34px; line-height: 48px; }
  .m2nFir_desc { font-size: 18px; line-height: 30px; margin-bottom: 36px; }
  .m2nFir_btn { width: 160px; height: 56px; }
  .m2n_imgBox { height: 358px; }
  .m2n_txtBox { padding: 30px 35px; }
  .m2n_title, .m2naBox:hover .m2n_title { font-size: 18px; }
  .m2n_txtBox .m2n_time { margin-top: 15px; }
}
@media (max-width: 1379px) {
  .m2n_imgBox { height: 240px; }
}
@media (max-width: 1199px) {
  .m2banner { height: 380px; min-height: 380px; padding-bottom: 40px; }
  .m2banner__title { font-size: 32px; line-height: 46px; }
  .m2menu-list { gap: 8px 24px; }
  .m2menu-item { font-size: 16px; }
  .m2nFir_body { padding: 0 35px; }
  .m2nFir_body .m2n_time { font-size: 15px; }
  .m2nFir_title { font-size: 22px; line-height: 38px; }
  .m2nFir_desc { font-size: 14px; line-height: 24px; }
  .m2n_title, .m2naBox:hover .m2n_title { font-size: 14px; }
}
@media (max-width: 993px) {
  .m2banner__title { font-size: 28px; line-height: 46px; }
  .m2nFir_aBox { height: 410px; }
  .m2nul { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 20px; }
}
@media (max-width: 767px) {
  .m2banner { height: 350px; min-height: 350px; padding-bottom: 30px; }
  .m2banner__title { font-size: 22px; line-height: 36px; }
  .m2menuWpr { margin-top: -30px; }
  .m2menu-card { min-height: 60px; padding: 12px 15px; gap: 10px; }
  .m2menu-list { gap: 6px 14px; max-height: 36px; }
  .m2menu-item { font-size: 13px; height: 36px; line-height: 36px; }
  .m2menu-more { height: 36px; padding: 0 10px; font-size: 12px; gap: 4px; }
  .m2nPage { padding: 50px 0; }
  .m2nFir_aBox { flex-direction: column-reverse; height: auto; }
  .m2nFir_media { width: 100%; height: 220px; }
  .m2nFir_body { padding: 20px 15px 36px; }
  .m2nFir_title { font-size: 18px; line-height: 30px; margin: 10px 0 12px; }
  .m2nFir_desc { font-size: 14px; line-height: 24px; margin-bottom: 18px; }
  .m2nFir_btn { width: 120px; height: 44px; font-size: 14px; }
  .m2nul { grid-template-columns: 1fr; margin: 40px 0 28px; }
  .m2nul--subpage { margin-top: 0; }
  .m2n_imgBox { height: 240px; }
  .m2n_txtBox { padding: 15px 15px 25px; }
  .m2modal-panel { padding: 24px 18px; }
  .m2modal-title { font-size: 19px; }
  .m2modal-cover { height: 200px; }
}
@media (prefers-reduced-motion: reduce) {
  .m2-fade-up, .m2-grid-fade-up { animation: none !important; }
  .m2menu-list, .m2menu-item, .m2menu-more, .m2menu-more__icon, .m2nFir_media img, .m2nFir_btn, .m2naBox, .m2n_imgBox img, .m2n_mask {
    transition: none !important;
  }
}
</style>
