<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import PaginationBar from '@/components/PaginationBar.vue'
import { getCases, getCaseCategories } from '@/api/public'
import { isVideoMediaUrl } from '@/composables/livePreviewBridge'
import { usePageMeta } from '@/composables/usePageMeta'
import { usePageHero } from '@/composables/usePageHero'
import { useRealtimeSync } from '@/composables/useRealtimeSync'
import { openVideo } from '@/composables/videoModal'
import { ALL_BENCHMARK_CASES } from '@/data/benchmarkCases'
import type { CaseSummary, Category, PageResult } from '@/data/types'

const route = useRoute()
const router = useRouter()
const { hero: heroConfig, site: siteConfig, refreshHero } = usePageHero('cases')

const industries = ref<Category[]>([])
const industry = ref<string | null>(
  typeof route.query.category === 'string' && route.query.category ? route.query.category : null,
)
const page = ref(Math.max(1, Number(route.query.page) || 1))
const result = ref<PageResult<CaseSummary> | null>(null)
const loading = ref(true)
const failed = ref(false)
let reqSeq = 0

// 客户成功故事卡片数据
interface CustomerSuccessStory {
  id: string
  caseId?: string
  quote: string
  author: string
  company: string
  coverUrl: string
  videoUrl: string
  logoText: string
}

const SUCCESS_STORIES: CustomerSuccessStory[] = [
  {
    id: 's-1',
    caseId: '60',
    quote: '打通订单、库存、调度、财务全流程数据后，业务数据实现 100% 线上化，审批节点减少 35%，管理看板一目了然。',
    author: '珠海港环通供应链项目成果总结',
    company: '珠海港环通',
    coverUrl: '/images/factory.jpg',
    videoUrl: '',
    logoText: '珠海港环通',
  },
  {
    id: 's-2',
    caseId: '62',
    quote: '面向香港 6000 余名环卫人员定制融合定位与智能工单平台，并于 2024 年 6 月 30 日如期投用，实时掌握在岗人员与派单回传。',
    author: '香港公共环卫项目团队',
    company: '香港庄臣 / 公共环卫',
    coverUrl: '/images/device.jpg',
    videoUrl: '',
    logoText: '香港公共环卫',
  },
  {
    id: 's-3',
    caseId: '63',
    quote: '为台湾高雄日月光 600 名产线工作人员配置智能定位手表，自动核对员工在岗与任务负荷，完成工单就近派发与现场回执。',
    author: '半导体产线工单协同项目组',
    company: '台湾高雄日月光集团',
    coverUrl: '/images/dashboard.jpg',
    videoUrl: '',
    logoText: '日月光集团',
  },
  {
    id: 's-4',
    caseId: '64',
    quote: '依托骨传导与超声传感器结合 AI 声纹大模型，在格力、美的产线验证中替代人工听音质检与昂贵静音室。',
    author: 'AI 声纹质检研发团队',
    company: '格力 / 美的产线验证',
    coverUrl: '/images/chemical.jpg',
    videoUrl: '',
    logoText: 'AI 声纹质检',
  },
]

const displayStories = computed<CustomerSuccessStory[]>(() => {
  const cmsStories = siteConfig.value?.customerStories
  if (cmsStories && cmsStories.length > 0) {
    return cmsStories.map((s, idx) => ({
      id: s.id || `cms-story-${idx + 1}`,
      caseId: s.caseId ? String(s.caseId) : '',
      quote: s.quote,
      author: s.author || '',
      company: s.company || '',
      coverUrl: s.coverUrl || '/images/factory.jpg',
      videoUrl: s.videoUrl || '',
      logoText: s.logoText || s.company || '客户案例',
    }))
  }
  return SUCCESS_STORIES
})

const FALLBACK_CATEGORIES: Category[] = [
  { id: 'c-logistics', name: '大物流' },
  { id: 'c-bulk', name: '大宗运输' },
  { id: 'c-coldchain', name: '食品/生鲜/医药' },
]

// 分类导航标签项：优先读取后台已发布的 CASE 行业分类
const categoryTabs = computed<Category[]>(() => {
  return industries.value.length > 0 ? industries.value : FALLBACK_CATEGORIES
})

const isServerCategory = computed(() =>
  Boolean(industry.value && industries.value.some((c) => c.id === industry.value)),
)

const activeCategoryName = computed(() => {
  if (!industry.value) return null
  return categoryTabs.value.find((c) => c.id === industry.value)?.name ?? null
})

function filterFallbackCases(): CaseSummary[] {
  const allFlattened: CaseSummary[] = []
  for (let p = 1; p <= 6; p++) {
    allFlattened.push(...(ALL_BENCHMARK_CASES[p] || []))
  }
  const catName = activeCategoryName.value
  return allFlattened.filter((c) => {
    if (catName && (c.categoryName === catName || c.industry === catName)) {
      return true
    }
    return c.categoryId === industry.value || c.industry === industry.value
  })
}

// 根据当前页码 page.value 计算呈现的 8 个案例
const displayCases = computed<CaseSummary[]>(() => {
  const serverItems = result.value?.items ?? []

  // 选中特定分类
  if (industry.value !== null) {
    if (isServerCategory.value) {
      return serverItems
    }
    const filtered = filterFallbackCases()
    const startIdx = (Math.max(1, page.value) - 1) * 8
    const slice = filtered.slice(startIdx, startIdx + 8)
    return slice.length > 0 ? slice : filtered.slice(0, 8)
  }

  // 全部行业：只要服务端已存在案例库数据，直接展示服务端分页结果
  if ((result.value?.total ?? 0) > 0 && serverItems.length > 0) {
    return serverItems
  }

  return ALL_BENCHMARK_CASES[1] || []
})

const totalCount = computed(() => {
  const serverTotal = result.value?.total ?? 0
  if (industry.value === null) {
    return serverTotal > 0 ? serverTotal : (ALL_BENCHMARK_CASES[1]?.length || 8)
  }
  if (isServerCategory.value) {
    return serverTotal
  }
  return filterFallbackCases().length || 8
})

usePageMeta(() => ({
  title: heroConfig.value?.title || '携手50000+货运经营者 - 客户案例',
  description: heroConfig.value?.subtitle || '探索真实业务场景的数字化落地实践与量化经营成效。',
}))

function syncQueryToUrl() {
  const query: Record<string, string> = {}
  if (industry.value) query.category = industry.value
  if (page.value > 1) query.page = String(page.value)
  router.replace({ path: '/cases', query }).catch(() => {})
}

async function load() {
  const currentSeq = ++reqSeq
  loading.value = true
  failed.value = false
  try {
    const res = await getCases({
      page: page.value,
      pageSize: 8,
      categoryId: isServerCategory.value ? industry.value : null,
    })
    if (currentSeq !== reqSeq) return
    result.value = res
  } catch {
    if (currentSeq !== reqSeq) return
    failed.value = true
  } finally {
    if (currentSeq === reqSeq) {
      loading.value = false
    }
  }
}

function selectIndustry(value: string | null) {
  if (industry.value === value) return
  industry.value = value
  page.value = 1
  syncQueryToUrl()
}

function onPageChange(p: number) {
  page.value = p
  syncQueryToUrl()
  // 换页时顺滑滚动到案例列表顶部
  const gridEl = document.getElementById('caseGridAnchor')
  if (gridEl) {
    gridEl.scrollIntoView({ behavior: 'smooth', block: 'start' })
  } else {
    window.scrollTo({ top: 480, behavior: 'smooth' })
  }
}

function resolveStoryCaseId(story: CustomerSuccessStory): string | null {
  const explicit = story.caseId?.trim()
  if (explicit) return explicit
  const pool = result.value?.items?.length ? result.value.items : displayCases.value
  const tokens = [story.company, story.logoText, story.author]
    .flatMap((v) => String(v || '').split(/[/、\s()（）:：]+/))
    .map((t) => t.trim())
    .filter((t) => t.length >= 2)
  for (const c of pool) {
    const haystack = `${c.customerName || ''} ${c.title || ''}`
    if (tokens.some((t) => haystack.includes(t))) {
      return String(c.id)
    }
  }
  return null
}

function handleStoryClick(story: CustomerSuccessStory) {
  const targetCaseId = resolveStoryCaseId(story)
  if (targetCaseId) {
    void router.push(`/cases/${targetCaseId}`)
    return
  }
  if (story.videoUrl) {
    handlePlayStory(story)
  }
}

function handlePlayStory(story: CustomerSuccessStory, event?: Event) {
  if (!story.videoUrl) return
  if (event) {
    event.preventDefault()
    event.stopPropagation()
  }
  openVideo({
    title: `${story.company} | ${story.author}`,
    url: story.videoUrl,
  })
}

function getCardCover(item: CaseSummary): string {
  if (item.cover?.url) return item.cover.url
  return '/images/hero.jpg'
}

watch(
  () => [route.query.category, route.query.page],
  ([qCat, qPage]) => {
    const nextCat = typeof qCat === 'string' && qCat ? qCat : null
    const nextPage = Math.max(1, Number(qPage) || 1)
    if (nextCat !== industry.value || nextPage !== page.value) {
      industry.value = nextCat
      page.value = nextPage
    }
  },
)

watch([industry, page], load)

useRealtimeSync(['siteConfigVersion', 'contentVersion'], async (changed, force) => {
  if (force || changed.includes('siteConfigVersion')) {
    await refreshHero()
  }
  if (force || changed.includes('contentVersion')) {
    industries.value = await getCaseCategories().catch(() => industries.value)
    await load()
  }
})

onMounted(async () => {
  industries.value = await getCaseCategories().catch(() => [])
  await load()
})
</script>

<template>
  <div class="case-page">
    <!-- ==================== 1. 首屏 HERO BANNER ==================== -->
    <!-- 依据用户反馈：首屏高度适配为 400px，背景预备图/视频层，纯字展示无任何外链或按钮 -->
    <section class="case-hero">
      <div class="case-hero__media">
        <video
          v-if="heroConfig?.bgType === 'video' && heroConfig?.bgVideo"
          :src="heroConfig.bgVideo"
          class="case-hero__media-el"
          autoplay
          muted
          loop
          playsinline
        ></video>
        <img
          v-else-if="heroConfig?.bgImage"
          :src="heroConfig.bgImage"
          alt="客户案例首屏大图"
          class="case-hero__media-el"
        />
        <div v-else class="case-hero__media-fallback">
          <img src="/images/hero.jpg" alt="客户案例背景" class="case-hero__media-el" />
          <div class="case-hero__media-scrim"></div>
        </div>
      </div>

      <!-- 纯文本标题区域：只有字，不放链接与按钮 -->
      <div class="case-container case-hero__container">
        <div class="case-hero__content">
          <h1 class="case-hero__title case-fade-in-up">
            {{ heroConfig?.title && heroConfig.title !== '全球标杆客户成功故事' ? heroConfig.title : '携手50000+货运经营者' }}
          </h1>
          <p v-if="heroConfig?.subtitle && heroConfig.title !== '全球标杆客户成功故事'" class="case-hero__subtitle case-fade-in-up">
            {{ heroConfig.subtitle }}
          </p>
        </div>
      </div>
    </section>

    <!-- ==================== 2. 分类过滤导航卡片 (悬浮重叠首屏底部 -32px，间距紧凑严密) ==================== -->
    <!-- 依据用户反馈：高度由96px收紧到64px优雅高度，去除突兀下划线，平滑hover与过滤 -->
    <div class="case-nav-wrapper">
      <div class="case-container">
        <div class="case-nav-bar" role="tablist" aria-label="按行业筛选案例">
          <button
            type="button"
            role="tab"
            class="case-nav-tab"
            :class="{ 'is-active': industry === null }"
            :aria-selected="industry === null"
            @click="selectIndustry(null)"
          >
            全部行业
          </button>
          <button
            v-for="cat in categoryTabs"
            :key="cat.id"
            type="button"
            role="tab"
            class="case-nav-tab"
            :class="{ 'is-active': industry === cat.id }"
            :aria-selected="industry === cat.id"
            @click="selectIndustry(cat.id)"
          >
            {{ cat.name }}
          </button>
        </div>
      </div>
    </div>

    <!-- 滚动定位锚点 -->
    <div id="caseGridAnchor" class="case-grid-anchor"></div>

    <!-- ==================== 3. 客户案例 4 列网格区域 ==================== -->
    <!-- 整组案例以 20px 上浮 fadeInUp (1s ease 0.2s) 统一出场，切换分类或翻页时自动重新触发 -->
    <section class="case-grid-section">
      <div class="case-container">
        <div v-if="displayCases.length > 0" :key="`${industry || 'all'}-${page}`" class="case-grid case-fade-in-up">
          <article
            v-for="item in displayCases"
            :key="item.id"
            class="case-card-wrapper"
          >
            <RouterLink :to="`/cases/${item.id}`" class="case-card">
              <!-- 卡片封面与悬停图标交互 -->
              <div class="case-card__media">
                <video
                  v-if="item.cover?.type === 'VIDEO' || isVideoMediaUrl(getCardCover(item))"
                  :src="getCardCover(item)"
                  class="case-card__img"
                  style="object-fit: cover"
                  autoplay
                  muted
                  loop
                  playsinline
                ></video>
                <img
                  v-else
                  :src="getCardCover(item)"
                  :alt="item.coverAlt || item.title"
                  class="case-card__img"
                  loading="lazy"
                />
                <!-- 悬浮变暗 + 居中圆环外链图标交互 (严格对齐参考图6) -->
                <div class="case-card__overlay">
                  <div class="case-card__link-icon" aria-hidden="true">
                    <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
                      <path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71" />
                      <path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71" />
                    </svg>
                  </div>
                </div>
              </div>

              <!-- 卡片文本与标签区域 -->
              <div class="case-card__body">
                <h2 class="case-card__title" :title="item.title">
                  {{ item.title }}
                </h2>

                <div class="case-card__footer">
                  <span class="case-card__tag">
                    {{ item.categoryName || item.industry || '大物流' }}
                  </span>
                  <span class="case-card__more">
                    了解更多 &gt;
                  </span>
                </div>
              </div>
            </RouterLink>
          </article>
        </div>
        <div v-else-if="!loading" class="case-empty">当前行业暂无已发布案例</div>

        <!-- 纯数字圆点分页组件（严格实现换页/换写一段功能，对齐用户提供的 Image 3） -->
        <PaginationBar
          :page="page"
          :page-size="8"
          :total="totalCount"
          variant="circle"
          always-show
          @change="onPageChange"
        />
      </div>
    </section>

    <!-- ==================== 4. 客户成功故事 (2 列视频故事) ==================== -->
    <!-- 依据用户反馈：严格克制模块宽度，卡片限制为 560px × 285px，右侧文字区不拉宽拉伸 -->
    <section class="stories-section">
      <div class="case-container">
        <div class="stories-header">
          <h2 class="stories-title">客户成功故事</h2>
        </div>

        <div class="stories-grid">
          <div
            v-for="story in displayStories"
            :key="story.id"
            class="story-card"
            :class="{ 'is-clickable': Boolean(resolveStoryCaseId(story) || story.videoUrl) }"
            :role="resolveStoryCaseId(story) || story.videoUrl ? 'link' : undefined"
            @click="handleStoryClick(story)"
          >
            <!-- 左侧 1:1 实景封面 (285px × 285px) -->
            <div class="story-card__media">
              <video
                v-if="isVideoMediaUrl(story.coverUrl)"
                :src="story.coverUrl"
                class="story-card__img"
                style="object-fit: cover"
                autoplay
                muted
                loop
                playsinline
              ></video>
              <img
                v-else
                :src="story.coverUrl"
                :alt="story.company"
                class="story-card__img"
                loading="lazy"
              />
              <span
                v-if="story.videoUrl"
                class="story-card__play"
                role="button"
                aria-label="播放客户视频"
                @click.stop="handlePlayStory(story, $event)"
              >
                <svg viewBox="0 0 24 24" width="24" height="24" fill="#1f2329">
                  <path d="M8 5.5v13l11-6.5-11-6.5Z" />
                </svg>
              </span>
            </div>

            <!-- 右侧紧凑文字排版 (255px)：引用语 + 职务人名 + Logo -->
            <div class="story-card__content">
              <p class="story-card__quote">
                {{ story.quote }}
              </p>
              <div class="story-card__author">
                {{ story.author }}
              </div>
              <div class="story-card__footer">
                <span class="story-card__logo-text">{{ story.logoText }}</span>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
/* 整个页面浅灰底色 (对齐参考站 #eff2f7) */
.case-page {
  background: #eff2f7;
  min-height: 100dvh;
}

/* 5 档阶梯式响应式容器：375 手机 100% / 768 平板 750px / 993 970px / 1200 1170px / 1800+ 大屏 1530px */
.case-container {
  width: 100%;
  margin-inline: auto;
  padding-inline: 15px;
  box-sizing: border-box;
}

@media (min-width: 768px) {
  .case-container {
    max-width: 750px;
  }
}

@media (min-width: 993px) {
  .case-container {
    max-width: 970px;
  }
}

@media (min-width: 1200px) {
  .case-container {
    max-width: 1170px;
  }
}

@media (min-width: 1800px) {
  .case-container {
    max-width: 1530px;
  }
}

/* ==================== 1. 首屏 HERO ==================== */
/* 精确对齐参考图视觉高度：紧贴 86px 固定顶栏下方，桌面端 39dvw(最小 540px)，1920 屏约 740px */
.case-hero {
  position: relative;
  margin-top: var(--header-height, 86px);
  height: 39dvw;
  min-height: 540px;
  background: #efefef;
  display: flex;
  align-items: center;
  padding-bottom: 50px;
  box-sizing: border-box;
  overflow: hidden;
}

@media (min-width: 1800px) {
  .case-hero {
    height: 38.5dvw;
    min-height: 680px;
    max-height: 780px;
    padding-bottom: 50px;
  }
}

@media (max-width: 1199px) {
  .case-hero {
    height: 440px;
    min-height: 440px;
    padding-bottom: 40px;
  }
}

@media (max-width: 767px) {
  .case-hero {
    height: 360px;
    min-height: 360px;
    padding-bottom: 30px;
  }
}

.case-hero__media {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  z-index: 1;
}

.case-hero__media-el {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.case-hero__media-fallback {
  position: relative;
  width: 100%;
  height: 100%;
}

.case-hero__media-scrim {
  position: absolute;
  inset: 0;
  background: linear-gradient(90deg, rgba(248, 250, 252, 0.94) 0%, rgba(241, 245, 249, 0.84) 45%, rgba(241, 245, 249, 0.45) 100%);
}

.case-hero__container {
  position: relative;
  z-index: 3;
  width: 100%;
}

.case-hero__content {
  max-width: min(920px, 100%);
  color: #000000;
}

/* 精确阶梯+流体字号：1920 屏 52px / 1440 屏 40px / 768 屏 28px / 375 屏 22px */
.case-hero__title {
  font-size: 40px;
  font-weight: 700;
  line-height: 52px;
  letter-spacing: 1px;
  color: #000000;
  margin: 0;
}

@media (min-width: 1800px) {
  .case-hero__title {
    font-size: 52px;
    line-height: 60px;
  }
}

@media (max-width: 1199px) {
  .case-hero__title {
    font-size: 28px;
    line-height: 46px;
  }
}

@media (max-width: 767px) {
  .case-hero__title {
    font-size: 22px;
    line-height: 36px;
  }
}

.case-hero__subtitle {
  font-size: clamp(0.9375rem, 0.78rem + 0.5vw, 1.25rem);
  line-height: 1.6;
  color: #4b5563;
  margin: 12px 0 0;
}

/* ==================== 2. 分类导航 BAR (精确对齐参考页悬浮白条样式) ==================== */
.case-nav-wrapper {
  position: relative;
  z-index: 10;
  margin-top: -40px;
}

@media (min-width: 1800px) {
  .case-nav-wrapper {
    margin-top: -50px;
  }
}

@media (max-width: 767px) {
  .case-nav-wrapper {
    margin-top: -30px;
  }
}

.case-nav-bar {
  background: #ffffff;
  box-shadow: 0 5px 15px rgba(0, 0, 0, 0.06);
  border-radius: 0;
  width: 100%;
  height: 80px;
  padding-inline: clamp(20px, 2.8dvw, 56px);
  display: flex;
  align-items: center;
  gap: clamp(24px, 3.12dvw, 60px);
  overflow-x: auto;
  scrollbar-width: none;
  box-sizing: border-box;
}

@media (min-width: 1800px) {
  .case-nav-bar {
    height: 100px;
  }
}

@media (max-width: 767px) {
  .case-nav-bar {
    height: 65px;
    padding-inline: 18px;
    gap: 20px;
  }
}

.case-nav-bar::-webkit-scrollbar {
  display: none;
}

.case-nav-tab {
  border: none;
  background: transparent;
  font-size: 18px;
  font-weight: 400;
  line-height: 40px;
  color: #1f2329;
  padding: 0;
  cursor: pointer;
  position: relative;
  white-space: nowrap;
  transition: color 0.3s ease;
}

@media (min-width: 1800px) {
  .case-nav-tab {
    font-size: 20px;
  }
}

@media (max-width: 1199px) {
  .case-nav-tab {
    font-size: 16px;
  }
}

@media (max-width: 767px) {
  .case-nav-tab {
    font-size: 13px;
  }
}

.case-nav-tab:hover,
.case-nav-tab.is-active {
  color: var(--c-brand);
}

.case-grid-anchor {
  position: relative;
  top: -40px;
  height: 0;
}

/* ==================== 3. 案例响应式网格 (精确对齐 G7 参考页 5.2vw 上下留白) ==================== */
.case-grid-section {
  padding: 5.2vw 0 5.2vw;
  background: #eff2f7;
}

@media (max-width: 767px) {
  .case-grid-section {
    padding: 45px 0 45px;
  }
}

.case-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 24px;
}

.case-empty {
  padding: 72px 24px;
  text-align: center;
  font-size: 15px;
  color: #6b7280;
}

@media (max-width: 993px) {
  .case-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 24px;
  }
}

@media (max-width: 767px) {
  .case-grid {
    grid-template-columns: 1fr;
    gap: 20px;
  }
}

.case-card-wrapper {
  display: flex;
}

/* 1:1 复刻参考页出场动效：20px 上浮淡入，时长 1s，ease 缓动，延迟 0.2s */
@keyframes caseFadeInUp {
  0% {
    opacity: 0;
    transform: translate3d(0, 20px, 0);
  }
  100% {
    opacity: 1;
    transform: none;
  }
}

.case-fade-in-up {
  animation: caseFadeInUp 1s ease 0.2s both;
}

@media (prefers-reduced-motion: reduce) {
  .case-fade-in-up {
    animation: none;
  }
}

.case-card {
  display: flex;
  flex-direction: column;
  width: 100%;
  background: #ffffff;
  border-radius: 0;
  overflow: hidden;
  box-shadow: 0 10px 20px rgba(0, 0, 0, 0.1);
  text-decoration: none;
  transition: all 0.5s ease;
}

.case-card:hover {
  transform: translateY(-10px);
  box-shadow: 0 10px 20px rgba(0, 0, 0, 0.1);
}

/* 精确对齐 G7 卡片图片区高度：桌面 252px / 大屏 358px / 窄桌面 240px / 手机 16:10 */
.case-card__media {
  position: relative;
  width: 100%;
  height: 252px;
  overflow: hidden;
  background: #0f172a;
}

@media (min-width: 1800px) {
  .case-card__media {
    height: 358px;
  }
}

@media (max-width: 1379px) and (min-width: 768px) {
  .case-card__media {
    height: 240px;
  }
}

@media (max-width: 767px) {
  .case-card__media {
    height: auto;
    aspect-ratio: 16 / 10;
  }
}

.case-card__img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  border-radius: 0;
  transition: transform 0.5s ease;
}

.case-card:hover .case-card__img {
  transform: scale(1.05);
}

/* 悬停半透明深色遮罩 + 居中空心白圆环外链图标 */
.case-card__overlay {
  position: absolute;
  inset: 0;
  background: rgba(0, 0, 0, 0.6);
  display: flex;
  align-items: center;
  justify-content: center;
  opacity: 0;
  transition: opacity 0.5s ease;
  pointer-events: none;
}

.case-card:hover .case-card__overlay {
  opacity: 1;
}

.case-card__link-icon {
  width: 48px;
  height: 48px;
  border-radius: 50%;
  border: 2px solid #ffffff;
  background: transparent;
  backdrop-filter: none;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #ffffff;
  box-shadow: none;
}

.case-card__body {
  padding: 56px 20px 30px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  flex: 1;
  background: #ffffff;
}

@media (min-width: 1800px) {
  .case-card__body {
    padding: 56px 35px 30px;
  }
}

.case-card__title {
  font-size: 17px;
  font-weight: 400;
  line-height: 26px;
  height: 78px;
  min-height: 78px;
  color: #333333;
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 3;
  overflow: hidden;
  margin: 0;
  transition: color 0.2s ease;
}

@media (min-width: 1800px) {
  .case-card__title {
    font-size: 18px;
  }
}

.case-card__footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  margin-top: 10px;
  height: 25px;
  line-height: 25px;
}

.case-card__tag {
  height: 25px;
  line-height: 25px;
  padding: 0 12px;
  font-size: 14px;
  color: #999999;
  background: #ebebeb;
  border-radius: 2em;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  min-width: 0;
  max-width: 100%;
  transition: all 0.5s ease-in-out;
}

/* 鼠标交互：悬停卡片时标签变暗底白色 */
.case-card:hover .case-card__tag {
  background: #565656;
  color: #ffffff;
}

.case-card__more {
  font-size: 15px;
  letter-spacing: 1px;
  color: #999999;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  white-space: nowrap;
  transition: all 0.5s ease-in-out;
}

@media (min-width: 1800px) {
  .case-card__more {
    font-size: 16px;
  }
}

/* 悬停时“了解更多”变为品牌色 */
.case-card:hover .case-card__more {
  color: var(--c-brand);
}

/* ==================== 4. 客户成功故事 (精确对齐 G7 2 列 285px/366px 卡片) ==================== */
.stories-section {
  background: #ffffff;
  margin-top: 0;
  padding: 5.2vw 0;
  border-top: none;
}

.stories-header {
  margin-bottom: 2.08vw;
}

.stories-title {
  font-size: 38px;
  line-height: 42px;
  letter-spacing: 2px;
  font-weight: 700;
  color: #333333;
  margin: 0;
}

@media (min-width: 1800px) {
  .stories-title {
    font-size: 44px;
  }
}

@media (max-width: 1379px) {
  .stories-title {
    font-size: 30px;
  }
}

.stories-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 30px;
}

@media (max-width: 993px) {
  .stories-grid {
    grid-template-columns: 1fr;
    gap: 24px;
  }
}

.story-card {
  container-type: inline-size;
  display: flex;
  width: 100%;
  height: 285px;
  background: #ffffff;
  border-radius: 0;
  overflow: hidden;
  border: none;
  box-shadow: 0 6px 12px rgba(0, 0, 0, 0.1);
  transition: all 0.5s ease;
}

@media (min-width: 1800px) {
  .story-card {
    height: 366px;
  }
}

.story-card.is-clickable {
  cursor: pointer;
}

.story-card:hover {
  transform: translateY(-10px);
  box-shadow: 0 6px 12px rgba(0, 0, 0, 0.1);
}

.story-card__media {
  position: relative;
  width: 285px;
  height: 285px;
  flex-shrink: 0;
  background: #0f172a;
  overflow: hidden;
}

@media (min-width: 1800px) {
  .story-card__media {
    width: 365px;
    height: 366px;
  }
}

.story-card__img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  border-radius: 0;
  transition: transform 0.5s ease;
}

.story-card:hover .story-card__img {
  transform: scale(1.05);
}

.story-card__play {
  position: absolute;
  left: 14px;
  bottom: 14px;
  width: 62px;
  height: 62px;
  background: rgba(255, 255, 255, 0.9);
  border-radius: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  pointer-events: none;
}

.story-card__content {
  flex: 1;
  min-width: 0;
  padding: 30px 20px 0;
  display: flex;
  flex-direction: column;
  justify-content: flex-start;
}

@media (min-width: 1800px) {
  .story-card__content {
    padding: 35px 30px 0;
  }
}

.story-card__quote {
  font-size: 16px;
  font-weight: 400;
  line-height: 24px;
  height: 72px;
  color: #333333;
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 3;
  overflow: hidden;
  margin: 0;
}

@media (min-width: 1800px) {
  .story-card__quote {
    font-size: 18px;
  }
}

.story-card__author {
  font-size: 16px;
  font-weight: 400;
  line-height: 24px;
  height: 48px;
  color: #999999;
  margin: 20px 0 32px;
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  overflow: hidden;
}

@media (min-width: 1800px) {
  .story-card__author {
    font-size: 18px;
  }
}

.story-card__footer {
  margin-top: 0;
  padding-top: 0;
  height: 42px;
  display: flex;
  align-items: center;
}

.story-card__logo-text {
  font-size: 15px;
  font-weight: 700;
  color: #333333;
  letter-spacing: 0.5px;
  background: transparent;
  padding: 0;
  border-radius: 0;
  border: none;
}

/* 当单张故事卡片自身宽度不足 460px 时自动转为上下结构 */
@container (max-width: 460px) {
  .story-card {
    flex-direction: column;
    height: auto;
  }

  .story-card__media {
    width: 100%;
    height: auto;
    aspect-ratio: 16 / 10;
  }

  .story-card__content {
    padding: 20px;
  }
}

@media (max-width: 640px) {
  .story-card {
    flex-direction: column;
    height: auto;
  }

  .story-card__media {
    width: 100%;
    height: auto;
    aspect-ratio: 16 / 10;
  }

  .story-card__content {
    padding: 20px;
  }
}
</style>
