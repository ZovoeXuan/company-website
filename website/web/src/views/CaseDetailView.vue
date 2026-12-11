<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import ArticleBody from '../../../shared/ArticleBody.vue'
import PageHeader from '@/components/PageHeader.vue'
import EmptyState from '@/components/EmptyState.vue'
import { getCase, getCases } from '@/api/public'
import { usePageMeta } from '@/composables/usePageMeta'
import { useRealtimeSync } from '@/composables/useRealtimeSync'
import { ApiError } from '@/api/http'
import { ALL_BENCHMARK_CASES, findBenchmarkCaseDetail } from '@/data/benchmarkCases'
import type { CaseDetail, CaseSummary, MediaRef } from '@/data/types'

const route = useRoute()
const data = ref<CaseDetail | null>(null)
const relatedCases = ref<CaseSummary[]>([])
const loading = ref(true)
const failed = ref(false)
let loadSeq = 0

const categoryLabel = computed(() => data.value?.categoryName || data.value?.industry || '')
const formattedDate = computed(() => formatDate(data.value?.displayTime))

usePageMeta(() => ({
  title: data.value ? `${data.value.title}｜客户案例` : '案例详情',
  description: data.value?.summary ?? '客户案例详情',
  noindex: !loading.value && !data.value,
}))

function formatDate(raw?: string | null): string {
  if (!raw) return ''
  const trimmed = raw.trim()
  const m = trimmed.match(/^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})/)
  if (m) {
    return `${m[1]}.${m[2].padStart(2, '0')}.${m[3].padStart(2, '0')}`
  }
  return trimmed.replace(/[-/]/g, '.')
}

function isVideo(media: MediaRef | null): boolean {
  return media?.type === 'VIDEO'
}

function pickRelated(items: CaseSummary[], currentId: string, currentCategoryId?: string | null): CaseSummary[] {
  const filtered = items.filter((item) => String(item.id) !== currentId)
  if (currentCategoryId) {
    const sameCat = filtered.filter((item) => item.categoryId === currentCategoryId)
    const others = filtered.filter((item) => item.categoryId !== currentCategoryId)
    return [...sameCat, ...others].slice(0, 3)
  }
  return filtered.slice(0, 3)
}

async function loadRelated(currentId: string, currentCategoryId: string | null | undefined, seq: number) {
  try {
    const res = await getCases({ page: 1, pageSize: 6 })
    if (seq !== loadSeq) return
    const items = Array.isArray(res?.items) ? res.items : []
    const picked = pickRelated(items, currentId, currentCategoryId)
    if (picked.length > 0) {
      relatedCases.value = picked
      return
    }
  } catch {
    // 静默回退到离线标杆案例
  }
  if (seq !== loadSeq) return
  if (currentId.startsWith('b-')) {
    const fallbackPool = Object.values(ALL_BENCHMARK_CASES).flat()
    relatedCases.value = pickRelated(fallbackPool, currentId, currentCategoryId)
  } else {
    relatedCases.value = []
  }
}

async function load() {
  const seq = ++loadSeq
  const idStr = String(route.params.id || '')
  if (!data.value || String(data.value.id) !== idStr) {
    loading.value = true
    relatedCases.value = []
  }
  failed.value = false

  if (idStr.startsWith('b-')) {
    const benchmark = findBenchmarkCaseDetail(idStr)
    if (benchmark) {
      data.value = benchmark
      loading.value = false
      void loadRelated(idStr, benchmark.categoryId, seq)
      return
    }
  }

  try {
    const detail = await getCase(idStr)
    if (seq !== loadSeq) return
    data.value = detail
    void loadRelated(idStr, detail.categoryId, seq)
  } catch (error) {
    if (seq !== loadSeq) return
    if (error instanceof ApiError && (error.status === 404 || error.status === 400)) {
      const benchmark = findBenchmarkCaseDetail(idStr)
      if (benchmark) {
        data.value = benchmark
        void loadRelated(idStr, benchmark.categoryId, seq)
        return
      }
      data.value = null
      failed.value = false
    } else {
      data.value = null
      failed.value = true
    }
  } finally {
    if (seq === loadSeq) {
      loading.value = false
    }
  }
}

watch(() => route.params.id, load)
useRealtimeSync(['contentVersion', 'siteConfigVersion'], () => {
  void load()
})

onMounted(load)
</script>

<template>
  <div v-if="loading" class="detail-state" aria-busy="true">
    <div class="detail-inner">
      <div class="skeleton"></div>
    </div>
  </div>

  <div v-else-if="failed">
    <PageHeader
      title="案例加载失败"
      :crumbs="[{ label: '首页', path: '/' }, { label: '客户案例', path: '/cases' }, { label: '加载失败' }]"
    />
    <section class="section">
      <div class="container">
        <EmptyState title="内容加载失败" description="可能是网络或服务异常，请稍后重试。">
          <button type="button" class="btn btn--ghost" @click="load">重新加载</button>
        </EmptyState>
      </div>
    </section>
  </div>

  <div v-else-if="!data">
    <PageHeader
      title="案例不存在"
      :crumbs="[{ label: '首页', path: '/' }, { label: '客户案例', path: '/cases' }, { label: '未找到' }]"
    />
    <section class="section">
      <div class="container">
        <EmptyState title="该案例可能已下线或链接有误">
          <RouterLink to="/cases" class="btn btn--ghost">返回案例列表</RouterLink>
        </EmptyState>
      </div>
    </section>
  </div>

  <article v-else class="detail-page">
    <!-- Band 1: 浅冷灰顶栏 -->
    <header class="detail-top">
      <div class="detail-inner">
        <nav class="detail-crumb" aria-label="面包屑">
          <RouterLink to="/cases" class="detail-crumb__link">客户案例</RouterLink>
          <template v-if="categoryLabel">
            <span class="detail-crumb__sep" aria-hidden="true">/</span>
            <span class="detail-crumb__current">{{ categoryLabel }}</span>
          </template>
        </nav>

        <h1 class="detail-title">{{ data.title }}</h1>

        <div
          v-if="formattedDate || categoryLabel || data.logo?.url || data.customerName"
          class="detail-meta"
        >
          <time v-if="formattedDate" :datetime="data.displayTime" class="detail-meta__date">
            {{ formattedDate }}
          </time>
          <span v-if="categoryLabel" class="detail-meta__pill">{{ categoryLabel }}</span>
          <img
            v-if="data.logo?.url"
            :src="data.logo.url"
            :alt="data.customerName || data.title"
            class="detail-meta__logo"
          />
          <span v-else-if="data.customerName" class="detail-meta__customer">
            {{ data.customerName }}
          </span>
        </div>
      </div>
    </header>

    <!-- Band 2: 纯白单栏正文 -->
    <section class="detail-body">
      <div class="detail-inner">
        <ArticleBody :html="data.bodyHtml" :title="data.title" :show-toc="false" />

        <dl v-if="data.outcomes?.length" class="detail-outcomes" aria-label="关键成果">
          <div
            v-for="outcome in data.outcomes"
            :key="outcome.label"
            class="detail-outcomes__item"
          >
            <dt class="detail-outcomes__label">{{ outcome.label }}</dt>
            <dd class="detail-outcomes__value">{{ outcome.displayValue }}</dd>
          </div>
        </dl>

        <blockquote v-if="data.quoteText" class="detail-quote">
          <p class="detail-quote__text">“{{ data.quoteText }}”</p>
          <footer v-if="data.quoteAuthor" class="detail-quote__author">
            —— {{ data.quoteAuthor }}
          </footer>
        </blockquote>
      </div>
    </section>

    <!-- Band 3: 相关阅读 -->
    <section v-if="relatedCases.length" class="detail-related-wrap" aria-labelledby="related-heading">
      <div class="detail-inner">
        <div class="detail-related">
          <h2 id="related-heading" class="detail-related__heading">相关阅读</h2>
          <div class="detail-related__list">
            <RouterLink
              v-for="item in relatedCases"
              :key="item.id"
              :to="`/cases/${item.id}`"
              class="related-card"
            >
              <div class="related-card__thumb">
                <video
                  v-if="item.cover?.url && isVideo(item.cover)"
                  :src="item.cover.url"
                  muted
                  playsinline
                  preload="metadata"
                  class="related-card__img"
                ></video>
                <img
                  v-else-if="item.cover?.url"
                  :src="item.cover.url"
                  :alt="item.cover.alt || item.title"
                  loading="lazy"
                  class="related-card__img"
                />
                <div v-else class="related-card__placeholder" aria-hidden="true">
                  {{ item.categoryName || item.industry || '案例' }}
                </div>
              </div>
              <div class="related-card__body">
                <h3 class="related-card__title">{{ item.title }}</h3>
                <p v-if="item.summary" class="related-card__summary">{{ item.summary }}</p>
                <div
                  v-if="formatDate(item.displayTime) || item.categoryName || item.industry"
                  class="related-card__meta"
                >
                  <time
                    v-if="formatDate(item.displayTime)"
                    :datetime="item.displayTime"
                    class="related-card__date"
                  >
                    {{ formatDate(item.displayTime) }}
                  </time>
                  <span
                    v-if="item.categoryName || item.industry"
                    class="related-card__tag"
                  >
                    {{ item.categoryName || item.industry }}
                  </span>
                </div>
              </div>
            </RouterLink>
          </div>
        </div>
      </div>
    </section>
  </article>
</template>

<style scoped>
.detail-page {
  background: #ffffff;
}

.detail-inner {
  max-width: 1000px;
  margin: 0 auto;
}

/* Band 1: 顶栏 */
.detail-top {
  background: #f5f7fa;
  margin-top: var(--header-height, 88px);
  padding: 48px 20px 52px;
}

.detail-crumb {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  font-size: 14px;
  line-height: 1.5;
  color: #8a94a6;
}

.detail-crumb__link {
  color: #64748b;
  text-decoration: none;
  transition: color 0.2s ease;
}

.detail-crumb__link:hover {
  color: var(--c-brand, #2563eb);
  text-decoration: underline;
  text-underline-offset: 4px;
}

.detail-crumb__sep {
  color: #cbd5e1;
}

.detail-crumb__current {
  color: #8a94a6;
}

.detail-title {
  margin: 22px 0 0;
  font-size: clamp(26px, 2.35vw, 34px);
  font-weight: 700;
  line-height: 1.45;
  letter-spacing: -0.015em;
  color: #111827;
  text-align: left;
}

.detail-meta {
  margin-top: 20px;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 14px;
}

.detail-meta__date {
  font-size: 14px;
  line-height: 1.5;
  color: #8a94a6;
  font-variant-numeric: tabular-nums;
}

.detail-meta__pill {
  display: inline-flex;
  align-items: center;
  background: #e8ecf2;
  color: #64748b;
  font-size: 13px;
  line-height: 1.4;
  padding: 3px 14px;
  border-radius: 999px;
}

.detail-meta__logo {
  height: 24px;
  width: auto;
  max-width: 110px;
  object-fit: contain;
  border-radius: 0;
  display: block;
}

.detail-meta__customer {
  font-size: 14px;
  line-height: 1.5;
  color: #64748b;
}

/* Band 2: 正文 */
.detail-body {
  background: #ffffff;
  padding: 56px 20px 72px;
}

.detail-cover {
  margin: 0 0 40px;
  border-radius: 0;
  overflow: hidden;
  background: #f8fafc;
}

.detail-cover__media {
  width: 100%;
  max-height: 540px;
  object-fit: cover;
  display: block;
  border-radius: 0;
}

/* 关键成果指标（克制直角） */
.detail-outcomes {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 1px;
  margin: 48px 0 0;
  background: #e5e7eb;
  border: 1px solid #e5e7eb;
  border-radius: 0;
}

.detail-outcomes__item {
  background: #f8fafc;
  padding: 24px 26px;
}

.detail-outcomes__label {
  font-size: 13px;
  line-height: 1.5;
  color: #64748b;
}

.detail-outcomes__value {
  margin: 8px 0 0;
  font-size: clamp(26px, 2.8vw, 36px);
  font-weight: 700;
  letter-spacing: -0.03em;
  color: var(--c-brand, #2563eb);
  line-height: 1.15;
  font-variant-numeric: tabular-nums;
}

/* 客户证言（编辑感直角引文） */
.detail-quote {
  margin: 40px 0 0;
  padding: 28px 32px;
  background: #f8fafc;
  border-left: 3px solid var(--c-brand, #2563eb);
  border-radius: 0;
}

.detail-quote__text {
  font-size: 17px;
  line-height: 1.85;
  font-weight: 500;
  color: #1f2937;
}

.detail-quote__author {
  margin-top: 14px;
  font-size: 13px;
  color: #64748b;
}

/* Band 3: 相关阅读 */
.detail-related-wrap {
  background: #ffffff;
  padding: 0 20px;
}

.detail-related {
  border-top: 1px solid #e5e7eb;
  padding: 48px 0 80px;
}

.detail-related__heading {
  font-size: 22px;
  font-weight: 700;
  line-height: 1.4;
  color: #111827;
  margin: 0 0 28px;
}

.detail-related__list {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.related-card {
  display: grid;
  grid-template-columns: 220px minmax(0, 1fr);
  min-height: 200px;
  background: #f6f7f9;
  border-radius: 0;
  overflow: hidden;
  text-decoration: none;
  transition: background-color 0.2s ease;
}

.related-card:hover {
  background: #f0f3f7;
}

.related-card__thumb {
  position: relative;
  width: 220px;
  min-height: 200px;
  overflow: hidden;
  background: #e8ecf2;
  border-radius: 0;
}

.related-card__img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  border-radius: 0;
  transition: transform 0.35s ease;
}

.related-card:hover .related-card__img {
  transform: scale(1.04);
}

.related-card__placeholder {
  width: 100%;
  height: 100%;
  min-height: 200px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
  text-align: center;
  font-size: 13px;
  color: #8a94a6;
  background: #e8ecf2;
}

.related-card__body {
  padding: 28px 36px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 10px;
  min-width: 0;
}

.related-card__title {
  margin: 0;
  font-size: 19px;
  font-weight: 700;
  line-height: 1.5;
  color: #111827;
  transition: color 0.2s ease;
}

.related-card:hover .related-card__title {
  color: var(--c-brand, #2563eb);
}

.related-card__summary {
  margin: 0;
  font-size: 14px;
  line-height: 1.7;
  color: #64748b;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.related-card__meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 4px;
}

.related-card__date {
  font-size: 13px;
  color: #8a94a6;
  font-variant-numeric: tabular-nums;
}

.related-card__tag {
  display: inline-flex;
  align-items: center;
  padding: 2px 12px;
  border-radius: 999px;
  background: #e8ecf2;
  color: #64748b;
  font-size: 12px;
  line-height: 1.4;
}

/* 加载骨架 */
.detail-state {
  margin-top: var(--header-height, 88px);
  padding: 56px 20px 80px;
}

.skeleton {
  height: 360px;
  border-radius: 0;
  background: linear-gradient(100deg, #f1f5f9 20%, #f8fafc 40%, #f1f5f9 60%);
  background-size: 200% 100%;
}

@media (max-width: 767px) {
  .detail-top {
    padding: 36px 20px 40px;
  }

  .detail-body {
    padding: 40px 20px 56px;
  }

  .detail-quote {
    padding: 22px 20px;
  }

  .detail-related {
    padding: 36px 0 60px;
  }
}

@media (max-width: 640px) {
  .related-card {
    grid-template-columns: 1fr;
    min-height: 0;
  }

  .related-card__thumb {
    width: 100%;
    height: 200px;
    min-height: 200px;
  }

  .related-card__body {
    padding: 20px 22px;
  }

  .related-card__title {
    font-size: 17px;
  }
}
</style>
