<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getConfig, publishConfig, saveConfigDraft } from '@/api/site'
import ConfigPanel from '@/components/ConfigPanel.vue'
import IconPickerSelect from '@/components/IconPickerSelect.vue'
import MediaPicker from '@/components/MediaPicker.vue'
import PageRelationBar from '@/components/PageRelationBar.vue'
import { notifyPublicSitePublished, useConfig } from '@/composables/useConfig'
import { useUnsavedGuard } from '@/composables/useUnsavedGuard'
import {
  SERVICE_PAGE_META,
  extractServiceSlug,
  normalizeServicePageDraft,
  serializeServicePageDraft,
  serializeServicePagePreview,
  type ServicePageDraft,
} from '@/data/servicePageDefaults'
import { adminMediaPreviewUrl, formatApiError, isVideoMediaUrl, pickedMediaPublicUrl } from '@/utils/format'
import type { MediaItem } from '@/api/content'

interface NavMegaSubItem {
  label: string
  path: string
  tag?: string
  isVideo?: boolean
  videoUrl?: string
  videoTitle?: string
}

interface NavMegaColumn {
  title: string
  url: string
  items: NavMegaSubItem[]
}

interface SidebarEntry {
  kind: 'service' | 'link'
  slug?: string
  path?: string
  label: string
  subLabel?: string
}

interface SidebarGroup {
  title: string
  items: SidebarEntry[]
}

const route = useRoute()
const router = useRouter()
const { view, loading, saving, publishing, loadError, load, save, publish } =
  useConfig<Record<string, any>>('SITE')

const navMegaColumns = ref<NavMegaColumn[]>([])

const rawInitialSlug = typeof route.query.slug === 'string' ? route.query.slug.trim() : ''
const activeSlug = ref<string>(rawInitialSlug || SERVICE_PAGE_META[0]!.slug)
const subTab = ref('hero')
const pagesMap = ref<Record<string, ServicePageDraft>>({})
const isDirty = ref(false)
let suppressDirty = false

useUnsavedGuard(isDirty)

const pickerOpen = ref(false)
const pickerTarget = ref('')
const pickerKind = ref<'IMAGE' | 'VIDEO' | 'ALL'>('ALL')

function resolveDisplayTitle(slug: string, fallbackTitle?: string): string {
  const pageTitle = pagesMap.value[slug]?.pageTitle?.trim()
  if (pageTitle) return pageTitle
  const cleanFallback = fallbackTitle?.trim()
  if (cleanFallback) return cleanFallback
  return SERVICE_PAGE_META.find((m) => m.slug === slug)?.title || slug
}

const sidebarGroups = computed<SidebarGroup[]>(() => {
  if (navMegaColumns.value.length > 0) {
    return navMegaColumns.value.map((col, idx) => {
      const colSlug = extractServiceSlug(col.url)
      const groupTitle = colSlug
        ? resolveDisplayTitle(colSlug, col.title)
        : col.title?.trim() || `栏目 ${idx + 1}`

      const entries: SidebarEntry[] = []
      if (colSlug) {
        entries.push({
          kind: 'service',
          slug: colSlug,
          label: resolveDisplayTitle(colSlug, col.title),
          subLabel: '分栏主专题',
        })
      } else {
        entries.push({
          kind: 'link',
          path: col.url || '/',
          label: col.title?.trim() || groupTitle,
          subLabel: col.url || '/',
        })
      }

      for (const sub of col.items ?? []) {
        const subSlug = !sub.isVideo ? extractServiceSlug(sub.path) : ''
        if (subSlug) {
          entries.push({
            kind: 'service',
            slug: subSlug,
            label: resolveDisplayTitle(subSlug, sub.label),
          })
        } else {
          entries.push({
            kind: 'link',
            path: sub.path || '/',
            label: sub.label?.trim() || '未命名链接',
            subLabel: sub.isVideo ? '视频演示弹窗' : sub.path || '/',
          })
        }
      }
      return { title: groupTitle, items: entries }
    })
  }

  const groups: SidebarGroup[] = []
  const used = new Set<string>()
  for (const meta of SERVICE_PAGE_META) {
    used.add(meta.slug)
    let g = groups.find((x) => x.title === meta.group)
    if (!g) {
      g = { title: meta.group, items: [] }
      groups.push(g)
    }
    g.items.push({
      kind: 'service',
      slug: meta.slug,
      label: resolveDisplayTitle(meta.slug, meta.title),
    })
  }
  const extraSlugs = Object.keys(pagesMap.value).filter((s) => !used.has(s))
  if (extraSlugs.length > 0) {
    groups.push({
      title: '扩展专题页',
      items: extraSlugs.map((slug) => ({
        kind: 'service' as const,
        slug,
        label: resolveDisplayTitle(slug, slug),
      })),
    })
  }
  return groups
})

const validServiceSlugs = computed<string[]>(() => {
  const seen = new Set<string>()
  const list: string[] = []
  for (const g of sidebarGroups.value) {
    for (const item of g.items) {
      if (item.kind === 'service' && item.slug && !seen.has(item.slug)) {
        seen.add(item.slug)
        list.push(item.slug)
      }
    }
  }
  if (list.length === 0) {
    return Object.keys(pagesMap.value)
  }
  return list
})

watch(
  () => route.query.slug,
  (slug) => {
    if (
      typeof slug === 'string' &&
      slug.trim() &&
      slug.trim() !== activeSlug.value &&
      (validServiceSlugs.value.includes(slug.trim()) || slug.trim() in pagesMap.value)
    ) {
      activeSlug.value = slug.trim()
    }
  },
)

function selectSlug(slug: string) {
  activeSlug.value = slug
  if (route.query.slug !== slug) {
    void router.replace({ query: { ...route.query, slug } })
  }
}

const currentMeta = computed(() => ({
  slug: activeSlug.value,
  title: resolveDisplayTitle(activeSlug.value),
}))

const currentPage = computed<ServicePageDraft | null>(
  () => pagesMap.value[activeSlug.value] ?? null,
)

watch(
  pagesMap,
  () => {
    if (!suppressDirty) isDirty.value = true
  },
  { deep: true },
)

async function fill() {
  suppressDirty = true
  const rawPages = view.value?.draft?.servicePages
  const navLabels = new Map<string, string>()
  for (const col of navMegaColumns.value) {
    const colSlug = extractServiceSlug(col.url)
    if (colSlug && !navLabels.has(colSlug)) {
      navLabels.set(colSlug, col.title?.trim() || '')
    }
    for (const sub of col.items ?? []) {
      if (sub.isVideo) continue
      const subSlug = extractServiceSlug(sub.path)
      if (subSlug && !navLabels.has(subSlug)) {
        navLabels.set(subSlug, sub.label?.trim() || '')
      }
    }
  }

  const allSlugs = new Set<string>()
  if (rawPages && typeof rawPages === 'object') {
    for (const slug of Object.keys(rawPages)) {
      allSlugs.add(slug)
    }
  }
  for (const slug of navLabels.keys()) {
    allSlugs.add(slug)
  }
  if (allSlugs.size === 0) {
    for (const meta of SERVICE_PAGE_META) {
      allSlugs.add(meta.slug)
    }
  }

  const nextMap: Record<string, ServicePageDraft> = {}
  for (const slug of allSlugs) {
    const rawPage =
      rawPages && typeof rawPages === 'object' && rawPages[slug] && typeof rawPages[slug] === 'object'
        ? rawPages[slug]
        : null
    nextMap[slug] = normalizeServicePageDraft(rawPage, slug, navLabels.get(slug))
  }
  pagesMap.value = nextMap

  const orderedValid = validServiceSlugs.value
  if (orderedValid.length > 0 && !orderedValid.includes(activeSlug.value)) {
    activeSlug.value = orderedValid[0]!
  }

  isDirty.value = false
  await nextTick()
  suppressDirty = false
}

function buildPayload() {
  const baseDraft = view.value?.draft ? { ...view.value.draft } : {}
  const cleanedPages: Record<string, any> = {}
  const slugsToSave =
    validServiceSlugs.value.length > 0 ? validServiceSlugs.value : Object.keys(pagesMap.value)
  for (const slug of slugsToSave) {
    const p = pagesMap.value[slug]
    if (p) {
      cleanedPages[slug] = serializeServicePageDraft(p)
    }
  }
  return {
    ...baseDraft,
    servicePages: cleanedPages,
  }
}

async function syncServiceTitlesToNavigation(alsoPublishNav: boolean) {
  try {
    const navView = await getConfig<Record<string, any>>('NAVIGATION')
    const draft = (navView?.draft ?? {}) as Record<string, any>
    const cols = Array.isArray(draft.megaColumns) ? (draft.megaColumns as NavMegaColumn[]) : []
    if (cols.length === 0) return

    let changed = false
    const nextCols = cols.map((col) => {
      let nextTitle = col.title
      const colSlug = extractServiceSlug(col.url)
      if (colSlug) {
        const pt = pagesMap.value[colSlug]?.pageTitle?.trim()
        if (pt && pt !== col.title?.trim()) {
          nextTitle = pt
          changed = true
        }
      }
      const nextItems = (col.items ?? []).map((sub) => {
        if (sub.isVideo) return sub
        const subSlug = extractServiceSlug(sub.path)
        if (!subSlug) return sub
        const pt = pagesMap.value[subSlug]?.pageTitle?.trim()
        if (pt && pt !== sub.label?.trim()) {
          changed = true
          return { ...sub, label: pt }
        }
        return sub
      })
      return { ...col, title: nextTitle, items: nextItems }
    })

    navMegaColumns.value = nextCols
    if (!changed && !(alsoPublishNav && navView.status === 'PUBLISHED' && navView.hasUnpublishedChanges)) {
      return
    }
    if (changed) {
      const savedNav = await saveConfigDraft<Record<string, any>>(
        'NAVIGATION',
        { ...draft, megaColumns: nextCols },
        navView.lockVersion,
      )
      window.dispatchEvent(new CustomEvent('admin_config_changed', { detail: { key: 'NAVIGATION' } }))
      if (alsoPublishNav && navView.status === 'PUBLISHED') {
        await publishConfig('NAVIGATION', savedNav.lockVersion, savedNav.draftVersion)
        notifyPublicSitePublished('NAVIGATION')
      }
    }
  } catch (error) {
    ElMessage.warning(formatApiError(error, '专题页已保存，但反向同步下拉菜单标题失败'))
  }
}

const livePreviewData = computed(() => ({
  scope: 'SERVICE_PAGE' as const,
  slug: activeSlug.value,
  payload: currentPage.value ? serializeServicePagePreview(currentPage.value) : null,
}))

function openPicker(target: string, kind: 'IMAGE' | 'VIDEO' | 'ALL' = 'ALL') {
  pickerTarget.value = target
  pickerKind.value = kind
  pickerOpen.value = true
}

function onPicked(media: MediaItem) {
  const page = currentPage.value
  if (!page) return
  const url = pickedMediaPublicUrl(media)
  if (pickerTarget.value === 'hero-img') {
    page.hero.image = url
  } else if (pickerTarget.value === 'banner-img' && page.overviewBanner) {
    page.overviewBanner.image = url
  } else if (pickerTarget.value.startsWith('split-img-')) {
    const idx = Number(pickerTarget.value.replace('split-img-', ''))
    if (page.splits[idx]) {
      page.splits[idx]!.image = url
    }
  }
  pickerOpen.value = false
}

function linesToText(lines?: string[]): string {
  return Array.isArray(lines) ? lines.join('\n') : ''
}

function textToLines(raw: string): string[] {
  return raw.split(/\r?\n/)
}

function addSplit() {
  const page = currentPage.value
  if (!page || page.splits.length >= 12) return
  const idx = page.splits.length
  page.splits.push({
    title: '新图文展示模块',
    lines: ['在此输入核心能力或场景说明，每行一条'],
    image: '',
    imageAlt: '',
    bg: idx % 2 === 0 ? 'gray' : 'white',
    imageSide: idx % 2 === 0 ? 'right' : 'left',
  })
}

function moveSplit(idx: number, delta: number) {
  const page = currentPage.value
  if (!page) return
  const next = idx + delta
  if (next < 0 || next >= page.splits.length) return
  const list = [...page.splits]
  const [item] = list.splice(idx, 1)
  if (item) {
    list.splice(next, 0, item)
    page.splits = list
  }
}

function toggleOverviewBanner(enable: boolean) {
  const page = currentPage.value
  if (!page) return
  if (enable) {
    page.overviewBanner = {
      heading: `${page.pageTitle}全景视图`,
      lines: ['在此输入全景能力说明，支持多行分段展示。'],
      image: '',
      imageAlt: page.pageTitle,
    }
  } else {
    page.overviewBanner = null
  }
}

function toggleValueGrid5(enable: boolean) {
  const page = currentPage.value
  if (!page) return
  page.valueGrid5 = enable
    ? {
        heading: '核心应用价值',
        items: [
          { icon: 'val-cost', title: '降本增效', lines: ['量化降低综合运营成本'] },
          { icon: 'val-safe', title: '安全可控', lines: ['全链路风控预警闭环'] },
        ],
      }
    : null
}

function toggleAdvantagesList(enable: boolean) {
  const page = currentPage.value
  if (!page) return
  page.advantagesList = enable
    ? {
        heading: '服务保障与核心优势',
        items: [
          { icon: 'adv-legal', title: '合规存证保障', description: '满足行业审计与业务溯源合规要求。' },
        ],
      }
    : null
}

async function onSave(): Promise<boolean> {
  const ok = await save(buildPayload())
  if (ok) {
    await syncServiceTitlesToNavigation(false)
    await fill()
  }
  return ok
}

async function onPublish() {
  const ok = await publish(buildPayload())
  if (ok) {
    await syncServiceTitlesToNavigation(true)
    await fill()
  }
}

async function initLoad() {
  const [, navView] = await Promise.all([
    load(),
    getConfig<Record<string, any>>('NAVIGATION').catch(() => null),
  ])
  const cols = navView?.draft?.megaColumns
  navMegaColumns.value = Array.isArray(cols) ? cols : []
  await fill()
}

onMounted(() => {
  void initLoad()
})
</script>

<template>
  <ConfigPanel
    title="数字供应链专题"
    :status="view?.status"
    :draft-version="view?.draftVersion"
    :published-version="view?.publishedVersion"
    :has-unpublished-changes="view?.hasUnpublishedChanges"
    :loading="loading"
    :saving="saving"
    :publishing="publishing"
    :load-error="loadError"
    :live-preview-path="`/services/${activeSlug}`"
    :live-preview-data="livePreviewData"
    @save="onSave"
    @publish="onPublish"
    @retry="initLoad"
  >
    <PageRelationBar
      :relations="[
        { label: '数字供应链下拉菜单', desc: '悬停入口联动', path: '/settings/navigation?tab=mega' },
        { label: '首页第3屏垂直轮播', desc: '了解更多入口', path: '/home?tab=features' },
        { label: '核心产品模块库', desc: '全链路产品底座', path: '/contents/products' },
      ]"
    />

    <div class="svc-mobile-picker">
      <span class="svc-mobile-picker__label">当前专题页：</span>
      <el-select
        :model-value="activeSlug"
        style="flex: 1; min-width: 0"
        placeholder="选择数字供应链专题页"
        @update:model-value="(val: string) => selectSlug(val)"
      >
        <el-option-group
          v-for="(group, gIdx) in sidebarGroups"
          :key="`opt-g-${gIdx}`"
          :label="group.title"
        >
          <el-option
            v-for="item in group.items.filter((x) => x.kind === 'service' && x.slug)"
            :key="item.slug"
            :label="item.label"
            :value="item.slug!"
          />
        </el-option-group>
      </el-select>
    </div>

    <div class="svc-layout">
      <aside class="svc-nav">
        <div v-for="(group, gIdx) in sidebarGroups" :key="`${group.title}-${gIdx}`" class="svc-group">
          <div class="svc-group__title">{{ group.title }}</div>
          <template v-for="(item, itemIdx) in group.items" :key="`${item.slug || item.path || itemIdx}`">
            <button
              v-if="item.kind === 'service' && item.slug"
              type="button"
              class="svc-nav-item"
              :class="{ 'is-active': activeSlug === item.slug }"
              @click="selectSlug(item.slug)"
            >
              <span class="svc-nav-item__name">{{ item.label }}</span>
            </button>
            <button
              v-else
              type="button"
              class="svc-nav-item svc-nav-item--link"
              @click="router.push('/settings/navigation?tab=mega')"
            >
              <span class="svc-nav-item__name">{{ item.label }}</span>
              <span class="svc-nav-item__tag">跳转项</span>
            </button>
          </template>
        </div>
      </aside>

      <section class="svc-editor">
        <div class="svc-head">
          <div>
            <h3 class="svc-head__title">{{ currentMeta.title }}</h3>
            <div class="svc-head__sub">前台访问路径：<code>/services/{{ activeSlug }}</code></div>
          </div>
        </div>

        <el-tabs v-if="currentPage" v-model="subTab">
          <el-tab-pane label="1. 首屏" name="hero">
            <el-form label-width="110px" class="form">
              <el-form-item label="页面标题">
                <el-input v-model="currentPage.pageTitle" maxlength="60" show-word-limit />
              </el-form-item>
              <el-form-item label="SEO 描述">
                <el-input v-model="currentPage.seoDescription" type="textarea" :rows="2" maxlength="300" show-word-limit />
              </el-form-item>
              <el-divider />
              <el-form-item label="首屏大标题">
                <el-input v-model="currentPage.hero.title" maxlength="80" show-word-limit />
              </el-form-item>
              <el-form-item label="首屏副标题">
                <el-input v-model="currentPage.hero.subtitle" type="textarea" :rows="2" maxlength="200" />
              </el-form-item>
              <el-form-item label="底部补充说明">
                <el-input v-model="currentPage.hero.note" maxlength="120" />
              </el-form-item>
              <el-form-item label="CTA 按钮文案">
                <el-input v-model="currentPage.hero.ctaText" maxlength="30" style="width: 220px" />
              </el-form-item>
              <el-form-item label="首屏图片或视频">
                <div class="pick-row" style="width: 100%">
                  <video
                    v-if="currentPage.hero.image && isVideoMediaUrl(currentPage.hero.image)"
                    :src="adminMediaPreviewUrl(currentPage.hero.image)"
                    muted
                    autoplay
                    loop
                    playsinline
                    class="thumb"
                  />
                  <img
                    v-else-if="currentPage.hero.image"
                    :src="adminMediaPreviewUrl(currentPage.hero.image)"
                    alt="首屏配图"
                    class="thumb"
                  />
                  <span v-else class="muted">未选择首屏素材</span>
                  <el-button size="small" @click="openPicker('hero-img', 'ALL')">从素材中心选择图片/视频</el-button>
                  <el-button v-if="currentPage.hero.image" size="small" link type="danger" @click="currentPage.hero.image = ''">清除</el-button>
                </div>
              </el-form-item>
              <el-form-item label="亮点徽标">
                <div style="width: 100%">
                  <div v-for="(badge, bIdx) in currentPage.hero.badges" :key="bIdx" class="inline-row">
                    <IconPickerSelect v-model="badge.icon" />
                    <el-input v-model="badge.label" maxlength="30" placeholder="徽标文字，如：智能" style="width: 200px" />
                    <el-button link type="danger" @click="currentPage.hero.badges.splice(bIdx, 1)">删除</el-button>
                  </div>
                  <div class="inline-row" style="margin-bottom: 0">
                    <el-button
                      v-if="currentPage.hero.badges.length < 6"
                      size="small"
                      @click="currentPage.hero.badges.push({ icon: 'smart', label: '核心能力' })"
                    >
                      + 添加徽标
                    </el-button>
                    <span class="muted">点击图标可切换样式</span>
                  </div>
                </div>
              </el-form-item>
            </el-form>
          </el-tab-pane>

          <!-- Tab 2: 痛点/能力卡片区 -->
          <el-tab-pane label="2. 能力" name="cards">
            <el-form label-width="110px" class="form">
              <el-form-item label="区域标题">
                <el-input v-model="currentPage.cardGrid.heading" maxlength="80" placeholder="可选" />
              </el-form-item>
            </el-form>
            <div v-for="(card, cIdx) in currentPage.cardGrid.items" :key="cIdx" class="block-card">
              <div class="block-head">
                <strong>卡片 #{{ cIdx + 1 }}</strong>
                <el-button link type="danger" @click="currentPage.cardGrid.items.splice(cIdx, 1)">删除</el-button>
              </div>
              <el-form label-width="96px">
                <el-form-item label="卡片图标">
                  <div class="inline-row" style="margin-bottom: 0">
                    <IconPickerSelect v-model="card.icon" />
                    <span class="muted">点击图标可切换样式</span>
                  </div>
                </el-form-item>
                <el-form-item label="卡片标题">
                  <el-input v-model="card.title" maxlength="60" />
                </el-form-item>
                <el-form-item label="简要描述">
                  <el-input v-model="card.description" maxlength="200" placeholder="3列或4列平铺卡片模式下展示" />
                </el-form-item>
                <el-form-item label="要点清单">
                  <el-input
                    :model-value="linesToText(card.bullets)"
                    type="textarea"
                    :rows="2"
                    placeholder="痛点清单卡片模式下可选：每行一条要点"
                    @update:model-value="(val: string) => { card.bullets = textToLines(val) }"
                  />
                </el-form-item>
              </el-form>
            </div>
            <el-button
              v-if="currentPage.cardGrid.items.length < 8"
              size="small"
              @click="currentPage.cardGrid.items.push({ icon: 'omni-channel', title: '新卡片', description: '', bullets: [] })"
            >
              + 添加卡片
            </el-button>
          </el-tab-pane>

          <el-tab-pane label="3. 图文展示模块" name="splits">
            <div class="toolbar">
              <span class="muted">对应展示页「一滚一屏」交替图文区块</span>
              <el-button size="small" type="primary" :disabled="currentPage.splits.length >= 12" @click="addSplit">
                + 添加图文模块
              </el-button>
            </div>

            <div v-for="(sp, sIdx) in currentPage.splits" :key="sIdx" class="block-card">
              <div class="block-head">
                <strong>模块 #{{ sIdx + 1 }} · {{ sp.title || '未命名' }}</strong>
                <div style="display: flex; gap: 6px">
                  <el-button size="small" :disabled="sIdx === 0" @click="moveSplit(sIdx, -1)">上移</el-button>
                  <el-button size="small" :disabled="sIdx === currentPage.splits.length - 1" @click="moveSplit(sIdx, 1)">下移</el-button>
                  <el-button link type="danger" @click="currentPage.splits.splice(sIdx, 1)">删除</el-button>
                </div>
              </div>
              <el-form label-width="110px">
                <el-form-item label="模块标题">
                  <el-input v-model="sp.title" maxlength="80" />
                </el-form-item>
                <el-form-item label="文案段落">
                  <el-input
                    :model-value="linesToText(sp.lines)"
                    type="textarea"
                    :rows="3"
                    placeholder="每行一条要点或段落"
                    @update:model-value="(val: string) => { sp.lines = textToLines(val) }"
                  />
                </el-form-item>
                <el-form-item label="模块图片或视频">
                  <div class="pick-row" style="width: 100%">
                    <video
                      v-if="sp.image && isVideoMediaUrl(sp.image)"
                      :src="adminMediaPreviewUrl(sp.image)"
                      muted
                      autoplay
                      loop
                      playsinline
                      class="thumb"
                    />
                    <img v-else-if="sp.image" :src="adminMediaPreviewUrl(sp.image)" alt="模块配图" class="thumb" />
                    <span v-else class="muted">未选择配图或视频</span>
                    <el-button size="small" @click="openPicker(`split-img-${sIdx}`, 'ALL')">从素材中心选择图片/视频</el-button>
                    <el-button v-if="sp.image" size="small" link type="danger" @click="sp.image = ''">清除</el-button>
                  </div>
                </el-form-item>
                <el-form-item label="版式布局">
                  <div class="inline-row">
                    <el-radio-group v-model="sp.imageSide" size="small">
                      <el-radio-button value="left">图在左</el-radio-button>
                      <el-radio-button value="right">图在右</el-radio-button>
                    </el-radio-group>
                    <el-radio-group v-model="sp.bg" size="small">
                      <el-radio-button value="gray">浅灰底</el-radio-button>
                      <el-radio-button value="white">纯白底</el-radio-button>
                    </el-radio-group>
                  </div>
                </el-form-item>
              </el-form>
            </div>
          </el-tab-pane>

          <!-- Tab 4: 扩展区块 -->
          <el-tab-pane label="4. 添加" name="extras">
            <div class="block-card">
              <div class="block-head">
                <strong>全景概览横幅</strong>
                <el-switch :model-value="Boolean(currentPage.overviewBanner)" @change="toggleOverviewBanner" />
              </div>
              <el-form v-if="currentPage.overviewBanner" label-width="96px">
                <el-form-item label="横幅标题">
                  <el-input v-model="currentPage.overviewBanner.heading" maxlength="80" />
                </el-form-item>
                <el-form-item label="说明段落">
                  <el-input
                    :model-value="linesToText(currentPage.overviewBanner.lines)"
                    type="textarea"
                    :rows="3"
                    placeholder="每行一段"
                    @update:model-value="(val: string) => { if (currentPage?.overviewBanner) currentPage.overviewBanner.lines = textToLines(val) }"
                  />
                </el-form-item>
                <el-form-item label="横幅图片或视频">
                  <div class="pick-row" style="width: 100%">
                    <video
                      v-if="currentPage.overviewBanner.image && isVideoMediaUrl(currentPage.overviewBanner.image)"
                      :src="adminMediaPreviewUrl(currentPage.overviewBanner.image)"
                      muted
                      autoplay
                      loop
                      playsinline
                      class="thumb"
                    />
                    <img
                      v-else-if="currentPage.overviewBanner.image"
                      :src="adminMediaPreviewUrl(currentPage.overviewBanner.image)"
                      class="thumb"
                    />
                    <span v-else class="muted">未选择横幅素材</span>
                    <el-button size="small" @click="openPicker('banner-img', 'ALL')">从素材中心选择图片/视频</el-button>
                    <el-button v-if="currentPage.overviewBanner.image" size="small" link type="danger" @click="currentPage.overviewBanner.image = ''">清除</el-button>
                  </div>
                </el-form-item>
              </el-form>
            </div>

            <div class="block-card">
              <div class="block-head">
                <strong>核心应用价值网格</strong>
                <el-switch :model-value="Boolean(currentPage.valueGrid5)" @change="toggleValueGrid5" />
              </div>
              <template v-if="currentPage.valueGrid5">
                <el-form label-width="96px">
                  <el-form-item label="区块标题">
                    <el-input v-model="currentPage.valueGrid5.heading" maxlength="80" />
                  </el-form-item>
                </el-form>
                <div v-for="(v, vIdx) in currentPage.valueGrid5.items" :key="vIdx" class="inline-row" style="align-items: flex-start">
                  <IconPickerSelect v-model="v.icon" compact />
                  <el-input v-model="v.title" placeholder="价值标题" style="width: 180px" />
                  <el-input
                    :model-value="linesToText(v.lines)"
                    type="textarea"
                    :rows="2"
                    placeholder="每行一条说明"
                    style="flex: 1"
                    @update:model-value="(val: string) => { v.lines = textToLines(val) }"
                  />
                  <el-button link type="danger" @click="currentPage.valueGrid5!.items.splice(vIdx, 1)">删除</el-button>
                </div>
                <el-button
                  v-if="currentPage.valueGrid5.items.length < 8"
                  size="small"
                  @click="currentPage.valueGrid5.items.push({ icon: 'val-cost', title: '新价值项', lines: [] })"
                >
                  + 添加价值项
                </el-button>
              </template>
            </div>

            <div class="block-card">
              <div class="block-head">
                <strong>核心保障与服务优势</strong>
                <el-switch :model-value="Boolean(currentPage.advantagesList)" @change="toggleAdvantagesList" />
              </div>
              <template v-if="currentPage.advantagesList">
                <el-form label-width="96px">
                  <el-form-item label="区块标题">
                    <el-input v-model="currentPage.advantagesList.heading" maxlength="80" />
                  </el-form-item>
                </el-form>
                <div v-for="(adv, aIdx) in currentPage.advantagesList.items" :key="aIdx" class="inline-row" style="align-items: flex-start">
                  <IconPickerSelect v-model="adv.icon" compact />
                  <el-input v-model="adv.title" placeholder="优势标题" style="width: 180px" />
                  <el-input v-model="adv.description" type="textarea" :rows="2" placeholder="优势说明" style="flex: 1" />
                  <el-button link type="danger" @click="currentPage.advantagesList!.items.splice(aIdx, 1)">删除</el-button>
                </div>
                <el-button
                  v-if="currentPage.advantagesList.items.length < 8"
                  size="small"
                  @click="currentPage.advantagesList.items.push({ icon: 'adv-legal', title: '新优势项', description: '' })"
                >
                  + 添加优势项
                </el-button>
              </template>
            </div>
          </el-tab-pane>
        </el-tabs>
      </section>
    </div>

    <MediaPicker v-model="pickerOpen" :kind="pickerKind" @select="onPicked" />
  </ConfigPanel>
</template>

<style scoped>
.svc-mobile-picker {
  display: none;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
  padding: 10px 12px;
  border: 1px solid var(--a-border);
  border-radius: 10px;
  background: #fafbfe;
}

.svc-mobile-picker__label {
  font-size: 13px;
  font-weight: 600;
  color: var(--a-text-muted);
  flex-shrink: 0;
}

.svc-layout {
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}

@media (max-width: 960px) {
  .svc-mobile-picker {
    display: flex;
  }
  .svc-nav {
    display: none;
  }
  .svc-layout {
    grid-template-columns: 1fr;
  }
}

@container editor-pane (max-width: 860px) {
  .svc-mobile-picker {
    display: flex;
  }
  .svc-nav {
    display: none;
  }
  .svc-layout {
    grid-template-columns: 1fr;
  }
  .form {
    max-width: 100%;
  }
}

@media (max-width: 1480px) {
  :global(.is-split-preview) .svc-mobile-picker {
    display: flex;
  }
  :global(.is-split-preview) .svc-nav {
    display: none;
  }
  :global(.is-split-preview) .svc-layout {
    grid-template-columns: 1fr;
  }
  :global(.is-split-preview) .form {
    max-width: 100%;
  }
}

.svc-nav {
  border: 1px solid var(--a-border);
  border-radius: 10px;
  background: #fafbfe;
  padding: 12px;
}

.svc-group + .svc-group {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px dashed var(--a-border);
}

.svc-group__title {
  font-size: 12px;
  font-weight: 700;
  color: var(--a-text-muted);
  margin-bottom: 8px;
  padding: 0 6px;
}

.svc-nav-item {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 8px 10px;
  border: none;
  border-radius: 8px;
  background: transparent;
  cursor: pointer;
  text-align: left;
  font-size: 13px;
  color: var(--a-text);
  transition: background-color 0.15s ease;
}

.svc-nav-item:hover {
  background: #eef2ff;
}

.svc-nav-item.is-active {
  background: #dbeafe;
  color: #1d4ed8;
  font-weight: 600;
}

.svc-nav-item__name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.svc-nav-item--link {
  color: var(--a-text-muted);
}

.svc-nav-item__tag {
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 4px;
  background: #f1f5f9;
  color: #64748b;
  flex-shrink: 0;
}

.svc-editor {
  min-width: 0;
}

.svc-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  padding-bottom: 12px;
  margin-bottom: 12px;
  border-bottom: 1px solid var(--a-border);
  flex-wrap: wrap;
}

.svc-head__title {
  margin: 0;
  font-size: 16px;
}

.svc-head__sub {
  font-size: 12.5px;
  color: var(--a-text-muted);
  margin-top: 4px;
}

.svc-head__actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.svc-ext-link {
  font-size: 12.5px;
  color: var(--a-brand, #2563eb);
  text-decoration: none;
}

.form {
  max-width: 780px;
}

.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}

.muted {
  color: var(--a-text-muted);
  font-size: 12.5px;
}

.block-card {
  border: 1px solid var(--a-border);
  border-radius: 10px;
  padding: 14px;
  margin-bottom: 12px;
  background: #fafbfe;
}

.block-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
}

.pick-row,
.inline-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 8px;
}

.thumb {
  width: 64px;
  height: 44px;
  object-fit: cover;
  border-radius: 6px;
  border: 1px solid var(--a-border);
}
</style>
