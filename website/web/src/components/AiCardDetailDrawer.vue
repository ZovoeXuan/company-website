<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import ArticleBody from '../../../shared/ArticleBody.vue'
import { getAbout, getCase, getNewsDetail, getProduct, getServicePage, getSite } from '@/api/public'
import { SUPPLY_CHAIN_PAGES } from '@/data/supplyChainPages'
import type {
  AboutPage,
  AiRecommendedCard,
  CaseDetail,
  NewsDetail,
  ProductDetail,
} from '@/data/types'

const props = defineProps<{
  open: boolean
  card: AiRecommendedCard | null
}>()

const emit = defineEmits<{
  close: []
  consult: [card: AiRecommendedCard]
}>()

const router = useRouter()

const loading = ref(false)
const loadError = ref(false)
const productData = ref<ProductDetail | null>(null)
const caseData = ref<CaseDetail | null>(null)
const newsData = ref<NewsDetail | null>(null)
const serviceData = ref<Record<string, any> | null>(null)
const aboutData = ref<AboutPage | null>(null)

let fetchSeq = 0

function sanitizeHtml(raw?: string | null): string {
  if (!raw) return ''
  return raw
    .replace(/<script[\s\S]*?>[\s\S]*?<\/script>/gi, '')
    .replace(/<(iframe|object|embed)[\s\S]*?>[\s\S]*?<\/\1>/gi, '')
    .replace(/\son[a-z]+\s*=\s*(?:"[^"]*"|'[^']*'|[^\s>]+)/gi, '')
    .replace(/javascript\s*:/gi, 'blocked:')
}

function resetDetailState() {
  productData.value = null
  caseData.value = null
  newsData.value = null
  serviceData.value = null
  aboutData.value = null
  loadError.value = false
}

async function loadDetail() {
  const card = props.card
  if (!props.open || !card) return
  const seq = ++fetchSeq
  resetDetailState()
  loading.value = true

  try {
    if (card.contentType === 'PRODUCT') {
      const res = await getProduct(card.id)
      if (seq !== fetchSeq) return
      productData.value = res
    } else if (card.contentType === 'CASE') {
      const res = await getCase(card.id)
      if (seq !== fetchSeq) return
      caseData.value = res
    } else if (card.contentType === 'NEWS') {
      const res = await getNewsDetail(card.id)
      if (seq !== fetchSeq) return
      newsData.value = res
    } else if (card.contentType === 'SERVICE_PAGE') {
      const [spRes, siteRes] = await Promise.all([
        getServicePage(card.id).catch(() => null),
        getSite().catch(() => null),
      ])
      if (seq !== fetchSeq) return
      const siteServices = (siteRes as { servicePages?: Record<string, any> } | null)?.servicePages
      const fromSite = siteServices?.[card.id]
      const fallback = SUPPLY_CHAIN_PAGES[card.id] ?? null
      serviceData.value = (spRes?.content || fromSite || fallback) as Record<string, any> | null
    } else if (card.contentType === 'ABOUT') {
      const res = await getAbout()
      if (seq !== fetchSeq) return
      aboutData.value = res
    }
  } catch {
    if (seq === fetchSeq) {
      loadError.value = true
    }
  } finally {
    if (seq === fetchSeq) {
      loading.value = false
    }
  }
}

watch(
  () => [props.open, props.card?.contentType, props.card?.id],
  ([isOpen]) => {
    if (isOpen) {
      void loadDetail()
    } else {
      fetchSeq++
    }
  },
  { immediate: true },
)

function onKeydown(e: KeyboardEvent) {
  if (e.key === 'Escape' && props.open) {
    emit('close')
  }
}

watch(
  () => props.open,
  (isOpen) => {
    if (typeof document === 'undefined') return
    if (isOpen) {
      document.addEventListener('keydown', onKeydown)
    } else {
      document.removeEventListener('keydown', onKeydown)
    }
  },
  { immediate: true },
)

onBeforeUnmount(() => {
  if (typeof document !== 'undefined') {
    document.removeEventListener('keydown', onKeydown)
  }
})

const typeBadge = computed(() => {
  switch (props.card?.contentType) {
    case 'PRODUCT':
      return '核心产品'
    case 'SERVICE_PAGE':
      return '专题方案'
    case 'CASE':
      return '客户案例'
    case 'NEWS':
      return '企业资讯'
    case 'ABOUT':
      return '关于鑫链'
    default:
      return '方案详情'
  }
})

const resolvedTitle = computed(() => {
  if (productData.value?.title) return productData.value.title
  if (caseData.value?.title) return caseData.value.title
  if (newsData.value?.title) return newsData.value.title
  if (serviceData.value?.hero?.title) return String(serviceData.value.hero.title)
  if (serviceData.value?.heroTitle) return String(serviceData.value.heroTitle)
  if (aboutData.value?.heroTitle) return aboutData.value.heroTitle
  return props.card?.title || '方案详情'
})

const resolvedCover = computed(() => {
  if (productData.value) {
    return productData.value.hero?.url || productData.value.cover?.url || props.card?.coverUrl || ''
  }
  if (caseData.value) {
    return caseData.value.cover?.url || caseData.value.hero?.url || props.card?.coverUrl || ''
  }
  if (newsData.value) {
    return newsData.value.cover?.url || props.card?.coverUrl || ''
  }
  if (serviceData.value) {
    return (
      serviceData.value.hero?.image ||
      serviceData.value.heroImage ||
      props.card?.coverUrl ||
      ''
    )
  }
  if (aboutData.value) {
    return aboutData.value.heroBgImage || aboutData.value.introImage || props.card?.coverUrl || ''
  }
  return props.card?.coverUrl || ''
})

function goToFullPage() {
  if (!props.card?.url) return
  const target = props.card.url
  emit('close')
  void router.push(target)
}
</script>

<template>
  <Teleport to="body">
    <Transition name="ai-drawer">
      <div
        v-if="open && card"
        class="ai-drawer-backdrop"
        role="dialog"
        aria-modal="true"
        :aria-label="resolvedTitle"
        @click.self="emit('close')"
      >
        <aside class="ai-drawer-panel">
          <header class="ai-drawer__head">
            <div class="ai-drawer__head-meta">
              <span class="ai-drawer__badge">{{ typeBadge }}</span>
              <span v-if="card.reason" class="ai-drawer__reason">{{ card.reason }}</span>
            </div>
            <button
              type="button"
              class="ai-drawer__close"
              aria-label="关闭详情抽屉"
              @click="emit('close')"
            >
              ×
            </button>
          </header>

          <div class="ai-drawer__body">
            <div v-if="resolvedCover" class="ai-drawer__cover">
              <img :src="resolvedCover" :alt="resolvedTitle" />
            </div>

            <h2 class="ai-drawer__title">{{ resolvedTitle }}</h2>

            <div v-if="loading" class="ai-drawer__loading">
              正在加载完整详情…
            </div>

            <template v-else>
              <!-- PRODUCT -->
              <template v-if="card.contentType === 'PRODUCT' && productData">
                <p v-if="productData.summary" class="ai-drawer__summary">{{ productData.summary }}</p>

                <div v-if="productData.effectMetrics?.length" class="ai-drawer__metrics">
                  <div
                    v-for="(m, idx) in productData.effectMetrics"
                    :key="idx"
                    class="ai-drawer__metric"
                  >
                    <strong class="ai-drawer__metric-val">{{ m.displayValue }}</strong>
                    <span class="ai-drawer__metric-lbl">{{ m.label }}</span>
                  </div>
                </div>

                <div v-if="productData.features?.length" class="ai-drawer__section">
                  <h3 class="ai-drawer__subhead">核心能力特性</h3>
                  <ul class="ai-drawer__list">
                    <li v-for="(feat, idx) in productData.features" :key="idx">
                      <strong>{{ feat.title }}：</strong>{{ feat.description }}
                    </li>
                  </ul>
                </div>

                <div v-if="productData.bodyHtml" class="ai-drawer__prose">
                  <ArticleBody :html="sanitizeHtml(productData.bodyHtml)" :show-toc="false" />
                </div>
              </template>

              <!-- CASE -->
              <template v-else-if="card.contentType === 'CASE' && caseData">
                <div v-if="caseData.customerName || caseData.industry" class="ai-drawer__meta-row">
                  <span v-if="caseData.customerName">客户：{{ caseData.customerName }}</span>
                  <span v-if="caseData.industry">行业：{{ caseData.industry }}</span>
                </div>

                <p v-if="caseData.summary" class="ai-drawer__summary">{{ caseData.summary }}</p>

                <div v-if="caseData.outcomes?.length" class="ai-drawer__metrics">
                  <div v-for="(o, idx) in caseData.outcomes" :key="idx" class="ai-drawer__metric">
                    <strong class="ai-drawer__metric-val">{{ o.displayValue }}</strong>
                    <span class="ai-drawer__metric-lbl">{{ o.label }}</span>
                  </div>
                </div>

                <blockquote v-if="caseData.quoteText" class="ai-drawer__quote">
                  <p>“{{ caseData.quoteText }}”</p>
                  <footer v-if="caseData.quoteAuthor">— {{ caseData.quoteAuthor }}</footer>
                </blockquote>

                <div v-if="caseData.bodyHtml" class="ai-drawer__prose">
                  <ArticleBody :html="sanitizeHtml(caseData.bodyHtml)" :show-toc="false" />
                </div>
              </template>

              <!-- NEWS -->
              <template v-else-if="card.contentType === 'NEWS' && newsData">
                <div v-if="newsData.displayTime || newsData.author || newsData.sourceName" class="ai-drawer__meta-row">
                  <span v-if="newsData.displayTime">{{ newsData.displayTime }}</span>
                  <span v-if="newsData.author">作者：{{ newsData.author }}</span>
                  <span v-if="newsData.sourceName">来源：{{ newsData.sourceName }}</span>
                </div>

                <p v-if="newsData.summary" class="ai-drawer__summary">{{ newsData.summary }}</p>

                <div v-if="newsData.bodyHtml" class="ai-drawer__prose">
                  <ArticleBody :html="sanitizeHtml(newsData.bodyHtml)" :show-toc="false" />
                </div>
              </template>

              <!-- SERVICE_PAGE -->
              <template v-else-if="card.contentType === 'SERVICE_PAGE' && serviceData">
                <p
                  v-if="serviceData.hero?.subtitle || serviceData.heroSubtitle"
                  class="ai-drawer__summary"
                >
                  {{ serviceData.hero?.subtitle || serviceData.heroSubtitle }}
                </p>

                <div v-if="serviceData.overviewBanner?.heading" class="ai-drawer__section">
                  <h3 class="ai-drawer__subhead">{{ serviceData.overviewBanner.heading }}</h3>
                  <p
                    v-for="(line, idx) in serviceData.overviewBanner.lines || []"
                    :key="idx"
                    class="ai-drawer__para"
                  >
                    {{ line }}
                  </p>
                </div>

                <div v-if="serviceData.cardGrid?.items?.length" class="ai-drawer__section">
                  <h3 class="ai-drawer__subhead">核心功能模块</h3>
                  <ul class="ai-drawer__list">
                    <li v-for="(item, idx) in serviceData.cardGrid.items" :key="idx">
                      <strong>{{ item.title }}</strong>
                      <span v-if="item.description"> — {{ item.description }}</span>
                    </li>
                  </ul>
                </div>

                <div v-if="serviceData.splits?.length" class="ai-drawer__section">
                  <div v-for="(sp, idx) in serviceData.splits" :key="idx" class="ai-drawer__split">
                    <h4 class="ai-drawer__split-title">{{ sp.title }}</h4>
                    <p v-for="(line, lIdx) in sp.lines || []" :key="lIdx" class="ai-drawer__para">
                      {{ line }}
                    </p>
                  </div>
                </div>

                <div v-if="serviceData.valueGrid5?.items?.length" class="ai-drawer__section">
                  <h3 class="ai-drawer__subhead">{{ serviceData.valueGrid5.heading || '核心价值' }}</h3>
                  <ul class="ai-drawer__list">
                    <li v-for="(v, idx) in serviceData.valueGrid5.items" :key="idx">
                      <strong>{{ v.title }}：</strong>{{ v.description }}
                    </li>
                  </ul>
                </div>

                <div v-if="serviceData.advantagesList?.items?.length" class="ai-drawer__section">
                  <h3 class="ai-drawer__subhead">{{ serviceData.advantagesList.heading || '方案优势' }}</h3>
                  <ul class="ai-drawer__list">
                    <li v-for="(adv, idx) in serviceData.advantagesList.items" :key="idx">
                      <strong>{{ adv.title }}：</strong>{{ adv.description }}
                    </li>
                  </ul>
                </div>
              </template>

              <!-- ABOUT -->
              <template v-else-if="card.contentType === 'ABOUT' && aboutData">
                <p v-if="aboutData.heroSubtitle" class="ai-drawer__summary">
                  {{ aboutData.heroSubtitle }}
                </p>
                <p v-if="aboutData.intro" class="ai-drawer__para">{{ aboutData.intro }}</p>

                <div v-if="aboutData.milestones?.length" class="ai-drawer__section">
                  <h3 class="ai-drawer__subhead">发展历程</h3>
                  <ul class="ai-drawer__list">
                    <li v-for="(ms, idx) in aboutData.milestones.slice(0, 8)" :key="idx">
                      <strong>{{ ms.year }} {{ ms.title }}：</strong>{{ ms.description }}
                    </li>
                  </ul>
                </div>
              </template>

              <!-- Fallback if load failed or minimal summary -->
              <template v-else>
                <p class="ai-drawer__summary">
                  {{ card.summary || (loadError ? '暂无法加载更多扩展详情，可点击下方按钮前往完整页面查看。' : '') }}
                </p>
              </template>
            </template>
          </div>

          <footer class="ai-drawer__foot">
            <button type="button" class="ai-drawer__btn ai-drawer__btn--ghost" @click="goToFullPage">
              前往完整页面 ↗
            </button>
            <button type="button" class="ai-drawer__btn ai-drawer__btn--primary" @click="emit('consult', card)">
              预约方案演示
            </button>
          </footer>
        </aside>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.ai-drawer-backdrop {
  position: fixed;
  inset: 0;
  z-index: 88;
  background: rgba(15, 23, 42, 0.45);
  backdrop-filter: blur(4px);
  -webkit-backdrop-filter: blur(4px);
  display: flex;
  justify-content: flex-end;
}

.ai-drawer-panel {
  width: min(580px, 100vw);
  height: 100dvh;
  background: #ffffff;
  color: #0f172a;
  display: flex;
  flex-direction: column;
  box-shadow: -12px 0 40px rgba(15, 23, 42, 0.16);
}

.ai-drawer__head {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 16px 22px;
  border-bottom: 1px solid #e2e8f0;
}

.ai-drawer__head-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.ai-drawer__badge {
  flex-shrink: 0;
  white-space: nowrap;
  padding: 3px 9px;
  font-size: 12px;
  font-weight: 600;
  color: var(--c-brand, #2563eb);
  background: #eff6ff;
  border-radius: 0;
}

.ai-drawer__reason {
  font-size: 12.5px;
  color: #64748b;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ai-drawer__close {
  flex-shrink: 0;
  width: 34px;
  height: 34px;
  border: 1px solid #e2e8f0;
  background: #ffffff;
  color: #334155;
  font-size: 22px;
  line-height: 1;
  border-radius: 0;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: border-color 0.2s ease, color 0.2s ease;
}

.ai-drawer__close:hover {
  border-color: #0f172a;
  color: #0f172a;
}

.ai-drawer__body {
  flex: 1;
  overflow-y: auto;
  padding: 22px 24px 28px;
}

.ai-drawer__cover {
  width: 100%;
  aspect-ratio: 16 / 9;
  background: #f1f5f9;
  margin-bottom: 18px;
  overflow: hidden;
  border-radius: 0;
}

.ai-drawer__cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: 0;
  display: block;
}

.ai-drawer__title {
  margin: 0 0 12px;
  font-size: 22px;
  font-weight: 700;
  line-height: 1.38;
  color: #0f172a;
}

.ai-drawer__meta-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 16px;
  font-size: 13px;
  color: #64748b;
  margin-bottom: 14px;
}

.ai-drawer__summary {
  margin: 0 0 18px;
  font-size: 15px;
  line-height: 1.72;
  color: #334155;
}

.ai-drawer__loading {
  padding: 24px 0;
  font-size: 14px;
  color: #64748b;
}

.ai-drawer__metrics {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(130px, 1fr));
  gap: 10px;
  margin-bottom: 20px;
}

.ai-drawer__metric {
  padding: 12px 14px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 0;
}

.ai-drawer__metric-val {
  display: block;
  font-size: 20px;
  font-weight: 700;
  color: var(--c-brand, #2563eb);
  line-height: 1.3;
}

.ai-drawer__metric-lbl {
  display: block;
  margin-top: 4px;
  font-size: 12.5px;
  color: #475569;
}

.ai-drawer__quote {
  margin: 0 0 20px;
  padding: 14px 16px;
  background: #f8fafc;
  border-left: 3px solid var(--c-brand, #2563eb);
  font-size: 14.5px;
  line-height: 1.7;
  color: #1e293b;
}

.ai-drawer__quote footer {
  margin-top: 8px;
  font-size: 12.5px;
  color: #64748b;
}

.ai-drawer__section {
  margin-top: 18px;
}

.ai-drawer__subhead {
  margin: 0 0 10px;
  font-size: 16px;
  font-weight: 700;
  color: #0f172a;
}

.ai-drawer__split {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid #f1f5f9;
}

.ai-drawer__split-title {
  margin: 0 0 6px;
  font-size: 15px;
  font-weight: 600;
  color: #0f172a;
}

.ai-drawer__para {
  margin: 0 0 8px;
  font-size: 14.5px;
  line-height: 1.72;
  color: #334155;
}

.ai-drawer__list {
  margin: 0;
  padding-left: 18px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 14px;
  line-height: 1.65;
  color: #334155;
}

.ai-drawer__prose {
  margin-top: 18px;
}

.ai-drawer__prose :deep(img),
.ai-drawer__prose :deep(video) {
  border-radius: 0;
}

.ai-drawer__foot {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 22px;
  border-top: 1px solid #e2e8f0;
  background: #ffffff;
}

.ai-drawer__btn {
  flex: 1;
  height: 42px;
  padding: 0 16px;
  font-family: inherit;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
  border-radius: 999px;
  transition: opacity 0.2s ease, border-color 0.2s ease;
}

.ai-drawer__btn--ghost {
  background: #ffffff;
  color: #0f172a;
  border: 1px solid #cbd5e1;
}

.ai-drawer__btn--ghost:hover {
  border-color: #0f172a;
}

.ai-drawer__btn--primary {
  background: #0a0b0f;
  color: #ffffff;
  border: none;
}

.ai-drawer__btn--primary:hover {
  opacity: 0.9;
}

.ai-drawer-enter-active,
.ai-drawer-leave-active {
  transition: opacity 0.24s ease;
}

.ai-drawer-enter-active .ai-drawer-panel,
.ai-drawer-leave-active .ai-drawer-panel {
  transition: transform 0.28s cubic-bezier(0.22, 1, 0.36, 1);
}

.ai-drawer-enter-from,
.ai-drawer-leave-to {
  opacity: 0;
}

.ai-drawer-enter-from .ai-drawer-panel,
.ai-drawer-leave-to .ai-drawer-panel {
  transform: translateX(100%);
}
</style>
