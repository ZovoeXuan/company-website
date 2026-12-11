<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import ConfigPanel from '@/components/ConfigPanel.vue'
import IconPickerSelect, { type IconOption } from '@/components/IconPickerSelect.vue'
import LinkEditor, { type LinkValue } from '@/components/LinkEditor.vue'
import MediaPicker from '@/components/MediaPicker.vue'
import PageRelationBar from '@/components/PageRelationBar.vue'
import { useConfig } from '@/composables/useConfig'
import { useUnsavedGuard } from '@/composables/useUnsavedGuard'
import {
  XINLIAN_PAGE_HEROES_DEFAULT,
  XINLIAN_PRODUCTS_BADGES_DEFAULT,
  XINLIAN_PRODUCTS_VALUE_CARDS_DEFAULT,
} from '@/data/xinlianDefaults'
import { adminMediaPreviewUrl, isVideoMediaUrl, pickedMediaPublicUrl } from '@/utils/format'
import { getContent, listContents, type ContentView, type MediaItem } from '@/api/content'

interface FooterLink {
  key?: string
  label: string
  enabled: boolean
  sortOrder: number
  link: LinkValue | null
}

interface FooterGroup {
  title: string
  links: FooterLink[]
}

interface QrCodeConfig {
  label: string
  mediaId?: string
  imageUrl?: string
}

interface ContactEmailConfig {
  email: string
  desc: string
}


interface PageHeroItemForm {
  title: string
  subtitle: string
  eyebrow: string
  bgType: 'default' | 'image' | 'video'
  bgImage: string
  bgVideo: string
  overlayOpacity: number
}

interface CustomerStoryForm {
  caseId: string
  quote: string
  author: string
  company: string
  logoText: string
  coverMediaId: string
  coverUrl: string
  videoUrl: string
}

const caseOptions = ref<ContentView[]>([])
const syncingStoryIdx = ref<number | null>(null)

const VALID_TABS = ['basic', 'footer', 'pageHeroes', 'customerStories']

const productBadgeIconOptions: IconOption[] = [
  {
    key: 'smart',
    label: '智能',
    group: '特性徽标',
    viewBox: '0 0 28 28',
    rawSvgInner:
      '<rect x="7" y="7" width="14" height="14" rx="2.5" /><rect x="11" y="11" width="6" height="6" rx="1" /><path d="M11 3.5V7M17 3.5V7M11 21v3.5M17 21v3.5M3.5 11H7M3.5 17H7M21 11h3.5M21 17h3.5" />',
  },
  {
    key: 'collab',
    label: '协同',
    group: '特性徽标',
    viewBox: '0 0 28 28',
    rawSvgInner:
      '<circle cx="14" cy="6.5" r="3" /><circle cx="6.5" cy="20.5" r="3" /><circle cx="21.5" cy="20.5" r="3" /><path d="M12.2 9.1L8.1 17.8M15.8 9.1l4.1 8.7M9.5 20.5h9" />',
  },
  {
    key: 'efficient',
    label: '高效',
    group: '特性徽标',
    viewBox: '0 0 28 28',
    rawSvgInner: '<path d="M15.5 3.5L6.5 15.5h7l-1 9 9-12h-7l1-9z" />',
  },
  {
    key: 'integrated',
    label: '一体化',
    group: '特性徽标',
    viewBox: '0 0 28 28',
    rawSvgInner:
      '<path d="M14 3.5L23.5 8.8v10.4L14 24.5 4.5 19.2V8.8L14 3.5z" /><path d="M4.5 8.8L14 14l9.5-5.2M14 14v10.5" />',
  },
]

const productValueIconOptions: IconOption[] = [
  {
    key: 'omni-collab',
    label: '全渠道协同',
    group: '核心价值卡',
    viewBox: '0 0 54 54',
    rawSvgInner:
      '<circle cx="27" cy="27" r="7" /><circle cx="11" cy="14" r="4" /><circle cx="43" cy="14" r="4" /><circle cx="11" cy="40" r="4" /><circle cx="43" cy="40" r="4" /><path d="M14.3 16.5l7.2 5.8M39.7 16.5l-7.2 5.8M14.3 37.5l7.2-5.8M39.7 37.5l-7.2-5.8" />',
  },
  {
    key: 'standard',
    label: '统一运作标准',
    group: '核心价值卡',
    viewBox: '0 0 54 54',
    rawSvgInner:
      '<rect x="11" y="8" width="32" height="38" rx="3" /><path d="M19 18h16M19 26h16M19 34h10" /><path d="M33 34l3 3 5-6" />',
  },
  {
    key: 'multi-scene',
    label: '多场景适用',
    group: '核心价值卡',
    viewBox: '0 0 54 54',
    rawSvgInner:
      '<rect x="9" y="9" width="15" height="15" rx="2.5" /><rect x="30" y="9" width="15" height="15" rx="2.5" /><rect x="9" y="30" width="15" height="15" rx="2.5" /><circle cx="37.5" cy="37.5" r="7.5" /><path d="M37.5 34v3.5l2.5 2" />',
  },
  {
    key: 'fast-deploy',
    label: '快速落地',
    group: '核心价值卡',
    viewBox: '0 0 54 54',
    rawSvgInner:
      '<path d="M27 8l16 9v20l-16 9-16-9V17l16-9z" /><path d="M19 27l5.5 5.5L35.5 21.5" />',
  },
]
const route = useRoute()
const router = useRouter()
const initialTab =
  typeof route.query.tab === 'string' && VALID_TABS.includes(route.query.tab)
    ? route.query.tab
    : 'basic'

const activeTab = ref(initialTab)
const activeHeroNames = ref(['news', 'cases', 'products'])
const previewHeroKey = ref<'products' | 'news' | 'cases'>('products')
const isDirty = ref(false)
let suppressDirty = false

watch(
  () => route.query.tab,
  (tab) => {
    if (typeof tab === 'string' && VALID_TABS.includes(tab)) {
      activeTab.value = tab
    }
  },
)

function onTabChange(name: unknown) {
  const next = typeof name === 'string' ? name : 'basic'
  if (route.query.tab !== next) {
    void router.replace({ query: { ...route.query, tab: next } })
  }
}

function goPath(path: string) {
  void router.push(path)
}

const livePreviewPath = computed(() => {
  if (activeTab.value === 'customerStories') return '/cases'
  if (activeTab.value === 'pageHeroes') return `/${previewHeroKey.value}`
  return '/'
})

const livePreviewData = computed(() => ({
  scope: 'SITE' as const,
  payload: buildPayload(),
}))

useUnsavedGuard(isDirty)

const { view, loading, saving, publishing, loadError, load, save, publish } =
  useConfig<Record<string, any>>('SITE')

const values = ref({
  siteName: '',
  slogan: '',
  copyrightText: '',
  icpText: '',
  icpUrl: 'https://beian.miit.gov.cn/',
  policeText: '',
  policeUrl: '',
  logoMediaId: '',
  logoAlt: '',
  faviconMediaId: '',
  seoTitle: '',
  seoDescription: '',
  footerGroups: [] as FooterGroup[],
  qrCodes: [
    { label: '公众号', mediaId: '', imageUrl: '' },
    { label: '视频号', mediaId: '', imageUrl: '' },
  ] as QrCodeConfig[],
  contactEmails: [] as ContactEmailConfig[],
  pageHeroes: structuredClone(XINLIAN_PAGE_HEROES_DEFAULT) as Record<string, PageHeroItemForm>,
  productsPage: {
    heroImage: '/images/dashboard.jpg',
    badges: XINLIAN_PRODUCTS_BADGES_DEFAULT.map((b) => ({ ...b })),
    valueCards: XINLIAN_PRODUCTS_VALUE_CARDS_DEFAULT.map((c) => ({ ...c })),
  },
  customerStories: [] as CustomerStoryForm[],
})

const pickerOpen = ref(false)
const pickerTarget = ref<string>('logo')
const pickerKind = ref<'IMAGE' | 'VIDEO' | 'ALL'>('IMAGE')

function emptyLink(): FooterLink {
  return { label: '', enabled: true, sortOrder: 100, link: { type: 'PAGE', pageCode: 'PRODUCTS' } }
}

watch(
  values,
  () => {
    if (!suppressDirty) isDirty.value = true
  },
  { deep: true },
)

async function fill() {
  const draft = view.value?.draft
  if (!draft) return
  suppressDirty = true
  values.value.siteName = draft.siteName ?? ''
  values.value.slogan = draft.slogan ?? ''
  values.value.copyrightText = draft.copyrightText ?? ''
  values.value.icpText = draft.icpText ?? ''
  values.value.icpUrl = draft.icpUrl ?? ''
  values.value.policeText = draft.policeText ?? ''
  values.value.policeUrl = draft.policeUrl ?? ''
  values.value.logoMediaId = draft.logoMediaId != null ? String(draft.logoMediaId) : ''
  values.value.logoAlt = draft.logoAlt ?? ''
  values.value.faviconMediaId = draft.faviconMediaId != null ? String(draft.faviconMediaId) : ''
  values.value.seoTitle = draft.defaultSeo?.title ?? ''
  values.value.seoDescription = draft.defaultSeo?.description ?? ''

  values.value.footerGroups = (draft.footerGroups ?? []).map((g: any) => ({
    title: g.title ?? '',
    links: (g.links ?? []).map((l: any) => ({
      key: l.key,
      label: l.label ?? '',
      enabled: l.enabled ?? true,
      sortOrder: l.sortOrder ?? 100,
      link: l.link ?? null,
    })),
  }))

  if (Array.isArray(draft.qrCodes) && draft.qrCodes.length > 0) {
    values.value.qrCodes = draft.qrCodes.map((q: any) => ({
      label: q.label ?? '官方二维码',
      mediaId: q.mediaId != null ? String(q.mediaId) : '',
      imageUrl: q.mediaId ? `/api/admin/media/${q.mediaId}/file` : (q.imageUrl ?? ''),
    }))
  } else {
    values.value.qrCodes = []
  }

  if (Array.isArray(draft.contactEmails)) {
    values.value.contactEmails = draft.contactEmails
      .filter((e: any) => e?.email)
      .map((e: any) => ({
        email: e.email ?? '',
        desc: e.desc ?? '',
      }))
  }

  if (draft.pageHeroes && typeof draft.pageHeroes === 'object') {
    for (const key of ['news', 'cases', 'products', 'solutions']) {
      if (draft.pageHeroes[key]) {
        values.value.pageHeroes[key] = {
          title: draft.pageHeroes[key].title ?? values.value.pageHeroes[key].title,
          subtitle: draft.pageHeroes[key].subtitle ?? values.value.pageHeroes[key].subtitle,
          eyebrow: draft.pageHeroes[key].eyebrow ?? values.value.pageHeroes[key].eyebrow,
          bgType: draft.pageHeroes[key].bgType ?? 'default',
          bgImage: draft.pageHeroes[key].bgImage ?? '',
          bgVideo: draft.pageHeroes[key].bgVideo ?? '',
          overlayOpacity: draft.pageHeroes[key].overlayOpacity ?? 0.55,
        }
      }
    }
  }
  if (draft.productsPage && typeof draft.productsPage === 'object') {
    values.value.productsPage.heroImage =
      typeof draft.productsPage.heroImage === 'string'
        ? draft.productsPage.heroImage
        : '/images/dashboard.jpg'
    values.value.productsPage.badges = Array.isArray(draft.productsPage.badges) && draft.productsPage.badges.length > 0
      ? draft.productsPage.badges.map((b: any) => ({ key: String(b.key || 'smart'), label: String(b.label || '') }))
      : XINLIAN_PRODUCTS_BADGES_DEFAULT.map((b) => ({ ...b }))
    values.value.productsPage.valueCards = Array.isArray(draft.productsPage.valueCards) && draft.productsPage.valueCards.length > 0
      ? draft.productsPage.valueCards.map((c: any) => ({
          key: String(c.key || 'omni-collab'),
          title: String(c.title || ''),
          description: String(c.description || ''),
        }))
      : XINLIAN_PRODUCTS_VALUE_CARDS_DEFAULT.map((c) => ({ ...c }))
  } else {
    values.value.productsPage = {
      heroImage: '/images/dashboard.jpg',
      badges: XINLIAN_PRODUCTS_BADGES_DEFAULT.map((b) => ({ ...b })),
      valueCards: XINLIAN_PRODUCTS_VALUE_CARDS_DEFAULT.map((c) => ({ ...c })),
    }
  }
  values.value.customerStories = Array.isArray(draft.customerStories)
    ? draft.customerStories.map((st: any) => ({
        caseId: st.caseId != null ? String(st.caseId) : '',
        quote: st.quote ?? '',
        author: st.author ?? '',
        company: st.company ?? '',
        logoText: st.logoText ?? '',
        coverMediaId: st.coverMediaId != null ? String(st.coverMediaId) : '',
        coverUrl: st.coverMediaId ? `/api/public/media/${st.coverMediaId}` : (st.coverUrl ?? ''),
        videoUrl: st.videoUrl ?? '',
      }))
    : []
  isDirty.value = false
  await nextTick()
  suppressDirty = false
}

function buildPayload() {
  return {
    siteName: values.value.siteName.trim(),
    slogan: values.value.slogan.trim(),
    copyrightText: values.value.copyrightText.trim(),
    icpText: values.value.icpText.trim(),
    icpUrl: values.value.icpUrl.trim(),
    policeText: values.value.policeText.trim(),
    policeUrl: values.value.policeUrl.trim(),
    logoMediaId: values.value.logoMediaId ? Number(values.value.logoMediaId) : null,
    logoAlt: values.value.logoAlt.trim(),
    faviconMediaId: values.value.faviconMediaId ? Number(values.value.faviconMediaId) : null,
    defaultSeo: {
      title: values.value.seoTitle.trim(),
      description: values.value.seoDescription.trim(),
    },
    footerGroups: values.value.footerGroups,
    qrCodes: values.value.qrCodes
      .filter((q) => q.mediaId || q.imageUrl)
      .map((q) => ({
        label: q.label.trim() || '二维码',
        mediaId: q.mediaId ? Number(q.mediaId) : undefined,
        imageUrl: q.mediaId ? `/api/public/media/${q.mediaId}` : q.imageUrl || undefined,
      })),
    contactEmails: values.value.contactEmails.filter((e) => e.email.trim()),
    pageHeroes: values.value.pageHeroes,
    productsPage: {
      heroImage: values.value.productsPage.heroImage.trim(),
      badges: values.value.productsPage.badges
        .filter((b) => b.label.trim())
        .map((b) => ({ key: b.key.trim() || 'smart', label: b.label.trim() })),
      valueCards: values.value.productsPage.valueCards
        .filter((c) => c.title.trim())
        .map((c) => ({
          key: c.key.trim() || 'omni-collab',
          title: c.title.trim(),
          description: c.description.trim(),
        })),
    },
    customerStories: values.value.customerStories
      .filter((s) => s.quote.trim())
      .map((s) => ({
        ...(s.caseId.trim() ? { caseId: s.caseId.trim() } : {}),
        quote: s.quote.trim(),
        author: s.author.trim(),
        company: s.company.trim(),
        logoText: s.logoText.trim(),
        coverMediaId: s.coverMediaId ? Number(s.coverMediaId) : undefined,
        coverUrl: s.coverMediaId ? `/api/public/media/${s.coverMediaId}` : s.coverUrl.trim(),
        videoUrl: s.videoUrl.trim(),
      })),
    ...(view.value?.draft?.servicePages ? { servicePages: view.value.draft.servicePages } : {}),
  }
}

function addGroup() {
  if (values.value.footerGroups.length >= 5) {
    ElMessage.warning('页脚分组最多 5 组')
    return
  }
  values.value.footerGroups.push({ title: '新分组', links: [emptyLink()] })
}

function moveFooterGroup(idx: number, delta: number) {
  const next = idx + delta
  if (next < 0 || next >= values.value.footerGroups.length) return
  const list = [...values.value.footerGroups]
  const [item] = list.splice(idx, 1)
  if (item) {
    list.splice(next, 0, item)
    values.value.footerGroups = list
  }
}

function moveFooterLink(group: FooterGroup, idx: number, delta: number) {
  const next = idx + delta
  if (next < 0 || next >= group.links.length) return
  const list = [...group.links]
  const [item] = list.splice(idx, 1)
  if (item) {
    list.splice(next, 0, item)
    list.forEach((l, i) => {
      l.sortOrder = (i + 1) * 10
    })
    group.links = list
  }
}

function openPicker(target: string, kind: 'IMAGE' | 'VIDEO' | 'ALL' = 'IMAGE') {
  pickerTarget.value = target
  pickerKind.value = kind
  pickerOpen.value = true
}

function addQrSlot() {
  if (values.value.qrCodes.length >= 4) {
    ElMessage.warning('页脚二维码最多配置 4 个')
    return
  }
  values.value.qrCodes.push({ label: '官方二维码', mediaId: '', imageUrl: '' })
}

function onPicked(media: MediaItem) {
  const url = pickedMediaPublicUrl(media)
  if (pickerTarget.value === 'logo') {
    values.value.logoMediaId = String(media.id)
  } else if (pickerTarget.value === 'favicon') {
    values.value.faviconMediaId = String(media.id)
  } else if (pickerTarget.value.startsWith('qr-')) {
    const idx = Number(pickerTarget.value.replace('qr-', ''))
    if (values.value.qrCodes[idx]) {
      values.value.qrCodes[idx]!.mediaId = String(media.id)
      values.value.qrCodes[idx]!.imageUrl = `/api/admin/media/${media.id}/file`
    }
  } else if (pickerTarget.value.startsWith('hero-img-')) {
    const col = pickerTarget.value.replace('hero-img-', '')
    if (values.value.pageHeroes[col]) {
      values.value.pageHeroes[col]!.bgImage = url
    }
  } else if (pickerTarget.value.startsWith('hero-vid-')) {
    const col = pickerTarget.value.replace('hero-vid-', '')
    if (values.value.pageHeroes[col]) {
      values.value.pageHeroes[col]!.bgVideo = url
    }
  } else if (pickerTarget.value.startsWith('story-cover-')) {
    const idx = Number(pickerTarget.value.replace('story-cover-', ''))
    const story = values.value.customerStories[idx]
    if (story) {
      story.coverMediaId = String(media.id)
      story.coverUrl = url
    }
  } else if (pickerTarget.value.startsWith('story-vid-')) {
    const idx = Number(pickerTarget.value.replace('story-vid-', ''))
    const story = values.value.customerStories[idx]
    if (story) {
      story.videoUrl = url
    }
  } else if (pickerTarget.value === 'prod-page-hero') {
    values.value.productsPage.heroImage = url
  }
  pickerOpen.value = false
}

function addCustomerStory() {
  if (values.value.customerStories.length >= 12) {
    ElMessage.warning('客户成功故事最多配置 12 条')
    return
  }
  values.value.customerStories.push({
    caseId: '',
    quote: '',
    author: '',
    company: '',
    logoText: '',
    coverMediaId: '',
    coverUrl: '',
    videoUrl: '',
  })
}

async function syncStoryFromCase(story: CustomerStoryForm, idx: number) {
  if (!story.caseId) return
  syncingStoryIdx.value = idx
  try {
    const detail = await getContent(story.caseId)
    const d = (detail.draft ?? {}) as Record<string, any>
    const quoteText = String(d.quoteText || d.summary || detail.content.title || '').trim()
    const authorText = String(d.quoteAuthor || detail.content.title || '').trim()
    const companyText = String(d.customerName || '').trim()
    if (quoteText) story.quote = quoteText
    if (authorText) story.author = authorText
    if (companyText) {
      story.company = companyText
      story.logoText = companyText
    }
    if (detail.content.coverMediaId) {
      story.coverMediaId = String(detail.content.coverMediaId)
      story.coverUrl = `/api/public/media/${detail.content.coverMediaId}`
    }
    ElMessage.success('已同步该客户案例的文案与封面')
  } catch {
    ElMessage.error('读取案例详情失败，请稍后重试')
  } finally {
    syncingStoryIdx.value = null
  }
}

function moveCustomerStory(idx: number, delta: number) {
  const next = idx + delta
  if (next < 0 || next >= values.value.customerStories.length) return
  const list = [...values.value.customerStories]
  const [item] = list.splice(idx, 1)
  if (item) {
    list.splice(next, 0, item)
    values.value.customerStories = list
  }
}

async function onSave(): Promise<boolean> {
  const ok = await save(buildPayload())
  if (ok) await fill()
  return ok
}

async function onPublish() {
  const ok = await publish(buildPayload())
  if (ok) await fill()
}

async function initLoad() {
  await Promise.all([
    load(),
    listContents({ contentType: 'CASE', page: 1, pageSize: 50 })
      .then((res) => {
        caseOptions.value = res.items ?? []
      })
      .catch(() => {
        caseOptions.value = []
      }),
  ])
  await fill()
}

onMounted(() => {
  void initLoad()
})
</script>

<template>
  <ConfigPanel
    title="全站设置"
    :status="view?.status"
    :draft-version="view?.draftVersion"
    :published-version="view?.publishedVersion"
    :has-unpublished-changes="view?.hasUnpublishedChanges"
    :loading="loading"
    :saving="saving"
    :publishing="publishing"
    :load-error="loadError"
    :live-preview-path="livePreviewPath"
    :live-preview-data="livePreviewData"
    @save="onSave"
    @publish="onPublish"
    @retry="initLoad"
  >
    <PageRelationBar
      :relations="[
        { label: '顶栏导航与下拉菜单', desc: '全站顶部菜单', path: '/settings/navigation' },
        { label: '页脚热线与总机', desc: '由联系我们页驱动', path: '/pages/contact' },
        { label: '客户案例库', desc: '驱动客户案例展示', path: '/contents/cases' },
        { label: '核心产品模块库', desc: '驱动核心产品展示', path: '/contents/products' },
      ]"
    />

    <el-tabs v-model="activeTab" @tab-change="onTabChange">
      <el-tab-pane label="1. 品牌标识与备案 SEO" name="basic">
        <el-form label-width="140px" class="form">
          <el-form-item label="站点名称" required>
            <el-input v-model="values.siteName" maxlength="60" show-word-limit />
          </el-form-item>
          <el-form-item label="品牌标语">
            <el-input v-model="values.slogan" maxlength="100" show-word-limit />
          </el-form-item>
          <el-form-item label="站点 Logo">
            <div class="pick-row">
              <img v-if="values.logoMediaId" :src="`/api/admin/media/${values.logoMediaId}/file`" alt="Logo" class="qr-thumb" />
              <span class="muted">{{ values.logoMediaId ? `素材 #${values.logoMediaId}` : '未选择站点 Logo，前台将展示站点名称文字' }}</span>
              <el-button size="small" @click="openPicker('logo')">选择图片</el-button>
              <el-button v-if="values.logoMediaId" size="small" link type="danger" @click="values.logoMediaId = ''">
                清除
              </el-button>
            </div>
          </el-form-item>
          <el-form-item label="Logo 替代文本">
            <el-input v-model="values.logoAlt" maxlength="120" placeholder="未填时默认使用站点名称" />
          </el-form-item>
          <el-form-item label="浏览器图标 Favicon">
            <div class="pick-row">
              <img v-if="values.faviconMediaId" :src="`/api/admin/media/${values.faviconMediaId}/file`" alt="Favicon" class="qr-thumb" />
              <span class="muted">{{ values.faviconMediaId ? `素材 #${values.faviconMediaId}` : '可选' }}</span>
              <el-button size="small" @click="openPicker('favicon')">选择图片</el-button>
              <el-button v-if="values.faviconMediaId" size="small" link type="danger" @click="values.faviconMediaId = ''">
                清除
              </el-button>
            </div>
          </el-form-item>
          <el-form-item label="默认 SEO 标题" required>
            <el-input v-model="values.seoTitle" maxlength="80" show-word-limit />
          </el-form-item>
          <el-form-item label="默认 SEO 描述" required>
            <el-input v-model="values.seoDescription" type="textarea" :rows="2" maxlength="200" show-word-limit />
          </el-form-item>
          <el-form-item label="页脚版权文案" required>
            <el-input v-model="values.copyrightText" maxlength="120" show-word-limit placeholder="© 2026 示例科技有限公司" />
          </el-form-item>
          <el-form-item label="ICP 备案号">
            <el-input v-model="values.icpText" maxlength="80" placeholder="如：京ICP备XXXXXXXX号" />
          </el-form-item>
          <el-form-item label="ICP 备案链接">
            <el-input v-model="values.icpUrl" maxlength="500" placeholder="https://beian.miit.gov.cn/" />
          </el-form-item>
          <el-form-item label="公安备案号">
            <el-input v-model="values.policeText" maxlength="80" placeholder="可选，如：京公网安备 XXXXXXXXXXXXXX 号" />
          </el-form-item>
          <el-form-item label="公安备案链接">
            <el-input v-model="values.policeUrl" maxlength="500" placeholder="https://www.beian.gov.cn/" />
          </el-form-item>
        </el-form>
      </el-tab-pane>

      <!-- Tab 2: 底部导航、二维码与多邮箱说明 -->
      <el-tab-pane label="2. 页脚分组、二维码与邮箱" name="footer">
        <h3 class="sec-h">页脚「联系我们」多邮箱与职能说明</h3>
        <div v-for="(em, eIdx) in values.contactEmails" :key="eIdx" class="inline-row">
          <el-input v-model="em.email" placeholder="例如：contact@company.com" style="width: 240px" />
          <el-input v-model="em.desc" placeholder="职能说明，如商务合作或媒体联系" style="width: 260px" />
          <el-button link type="danger" @click="values.contactEmails.splice(eIdx, 1)">删除</el-button>
        </div>
        <el-button size="small" @click="values.contactEmails.push({ email: '', desc: '' })">
          + 添加联系邮箱
        </el-button>

        <el-divider />
        <div class="group-head">
          <h3 class="sec-h" style="margin: 0">页脚官方二维码</h3>
          <el-button size="small" :disabled="values.qrCodes.length >= 4" @click="addQrSlot">+ 添加二维码</el-button>
        </div>
        <div class="qr-grid">
          <div v-for="(qr, idx) in values.qrCodes" :key="idx" class="qr-card">
            <el-form label-width="100px">
              <el-form-item :label="`二维码 #${idx + 1}`">
                <div class="pick-row">
                  <el-input v-model="qr.label" maxlength="16" placeholder="如：公众号 / 视频号" />
                  <el-button link type="danger" @click="values.qrCodes.splice(idx, 1)">删除</el-button>
                </div>
              </el-form-item>
              <el-form-item label="二维码图片">
                <div class="pick-row">
                  <img
                    v-if="qr.mediaId || qr.imageUrl"
                    :src="qr.mediaId ? `/api/admin/media/${qr.mediaId}/file` : adminMediaPreviewUrl(qr.imageUrl)"
                    alt="二维码预览"
                    class="qr-thumb"
                  />
                  <span v-else class="muted">未选择</span>
                  <el-button size="small" @click="openPicker(`qr-${idx}`)">选择图片</el-button>
                  <el-button
                    v-if="qr.imageUrl || qr.mediaId"
                    size="small"
                    link
                    type="danger"
                    @click="qr.mediaId = ''; qr.imageUrl = ''"
                  >
                    清除
                  </el-button>
                </div>
              </el-form-item>
            </el-form>
          </div>
        </div>

        <el-divider />
        <h3 class="sec-h">页脚链接分组</h3>
        <p class="muted" style="margin: -4px 0 12px">
          支持调整左侧页脚导航分组的展示顺序与功能跳转链接；右侧「联系我们 / 关注我们 / 网站语言与版权」为固定展示区域。
        </p>
        <div v-for="(group, gIndex) in values.footerGroups" :key="gIndex" class="group-card">
          <div class="group-head">
            <el-input v-model="group.title" maxlength="20" placeholder="分组标题" style="width: 220px" />
            <div style="display: flex; align-items: center; gap: 6px">
              <el-button size="small" :disabled="gIndex === 0" @click="moveFooterGroup(gIndex, -1)">上移</el-button>
              <el-button size="small" :disabled="gIndex === values.footerGroups.length - 1" @click="moveFooterGroup(gIndex, 1)">下移</el-button>
              <el-button link type="danger" @click="values.footerGroups.splice(gIndex, 1)">删除分组</el-button>
            </div>
          </div>
          <div v-for="(item, lIndex) in group.links" :key="item.key ?? lIndex" class="link-row">
            <el-input v-model="item.label" maxlength="20" placeholder="链接名称" style="width: 160px" />
            <LinkEditor v-model="item.link" />
            <el-button size="small" :disabled="lIndex === 0" @click="moveFooterLink(group, lIndex, -1)">上移</el-button>
            <el-button size="small" :disabled="lIndex === group.links.length - 1" @click="moveFooterLink(group, lIndex, 1)">下移</el-button>
            <el-button link type="danger" @click="group.links.splice(lIndex, 1)">删除</el-button>
          </div>
          <el-button size="small" @click="group.links.push(emptyLink())">+ 添加链接</el-button>
        </div>
        <el-button :disabled="values.footerGroups.length >= 5" @click="addGroup">+ 添加页脚分组</el-button>
      </el-tab-pane>

      <el-tab-pane label="3. 栏目首屏与横幅" name="pageHeroes">
        <el-alert
          type="info"
          :closable="false"
          title="在此统一配置新闻中心、客户案例、产品中心 3 大核心栏目的首屏标题、描述、标签及背景图片或视频，编辑时右侧实时同步预览。"
          style="margin-bottom: 20px"
        />

        <el-collapse v-model="activeHeroNames">
          <el-collapse-item title="新闻中心首屏横幅" name="news">
            <el-form label-width="140px" class="form" @focusin="previewHeroKey = 'news'">
              <el-form-item label="首屏大标题">
                <el-input v-model="values.pageHeroes.news.title" maxlength="60" show-word-limit placeholder="例如：企业新闻与行业洞察" />
              </el-form-item>
              <el-form-item label="首屏描述/副标题">
                <el-input v-model="values.pageHeroes.news.subtitle" type="textarea" :rows="2" maxlength="200" show-word-limit placeholder="例如：关注物流与供应链前沿技术、业务动态与标杆企业数字化实践。" />
              </el-form-item>
              <el-form-item label="首屏眉题/英文标签">
                <el-input v-model="values.pageHeroes.news.eyebrow" maxlength="40" placeholder="例如：NEWSROOM" style="width: 280px" />
              </el-form-item>
              <el-form-item label="首屏背景类型">
                <el-radio-group v-model="values.pageHeroes.news.bgType" @change="previewHeroKey = 'news'">
                  <el-radio-button value="default">默认光效背景</el-radio-button>
                  <el-radio-button value="image">自定义背景图片</el-radio-button>
                  <el-radio-button value="video">自定义背景视频</el-radio-button>
                </el-radio-group>
              </el-form-item>
              <el-form-item v-if="values.pageHeroes.news.bgType === 'image'" label="背景图片">
                <div class="pick-row">
                  <img v-if="values.pageHeroes.news.bgImage" :src="adminMediaPreviewUrl(values.pageHeroes.news.bgImage)" style="max-height: 72px; border-radius: 6px; border: 1px solid var(--a-border)" />
                  <span v-else class="muted">未选择背景图片</span>
                  <el-button size="small" @click="previewHeroKey = 'news'; openPicker('hero-img-news', 'IMAGE')">从素材中心选择图片</el-button>
                  <el-button v-if="values.pageHeroes.news.bgImage" link type="danger" @click="values.pageHeroes.news.bgImage = ''">清除</el-button>
                </div>
              </el-form-item>
              <el-form-item v-if="values.pageHeroes.news.bgType === 'video'" label="背景视频">
                <div class="pick-row">
                  <video v-if="values.pageHeroes.news.bgVideo" :src="adminMediaPreviewUrl(values.pageHeroes.news.bgVideo)" style="max-height: 84px; border-radius: 6px" muted autoplay loop playsinline></video>
                  <span v-else class="muted">未选择背景视频</span>
                  <el-button size="small" @click="previewHeroKey = 'news'; openPicker('hero-vid-news', 'VIDEO')">从素材中心选择视频</el-button>
                  <el-button v-if="values.pageHeroes.news.bgVideo" link type="danger" @click="values.pageHeroes.news.bgVideo = ''">清除</el-button>
                </div>
              </el-form-item>
            </el-form>
          </el-collapse-item>

          <el-collapse-item title="客户案例首屏横幅" name="cases">
            <el-form label-width="140px" class="form" @focusin="previewHeroKey = 'cases'">
              <el-form-item label="首屏大标题">
                <el-input v-model="values.pageHeroes.cases.title" maxlength="60" show-word-limit placeholder="例如：客户成功故事" />
              </el-form-item>
              <el-form-item label="首屏描述/副标题">
                <el-input v-model="values.pageHeroes.cases.subtitle" type="textarea" :rows="2" maxlength="200" show-word-limit placeholder="例如：每个案例都写清了三件事：原来什么问题、做了什么、结果怎么衡量。" />
              </el-form-item>
              <el-form-item label="首屏眉题/英文标签">
                <el-input v-model="values.pageHeroes.cases.eyebrow" maxlength="40" placeholder="例如：CUSTOMER STORIES" style="width: 280px" />
              </el-form-item>
              <el-form-item label="首屏背景类型">
                <el-radio-group v-model="values.pageHeroes.cases.bgType" @change="previewHeroKey = 'cases'">
                  <el-radio-button value="default">默认光效背景</el-radio-button>
                  <el-radio-button value="image">自定义背景图片</el-radio-button>
                  <el-radio-button value="video">自定义背景视频</el-radio-button>
                </el-radio-group>
              </el-form-item>
              <el-form-item v-if="values.pageHeroes.cases.bgType === 'image'" label="背景图片">
                <div class="pick-row">
                  <img v-if="values.pageHeroes.cases.bgImage" :src="adminMediaPreviewUrl(values.pageHeroes.cases.bgImage)" style="max-height: 72px; border-radius: 6px; border: 1px solid var(--a-border)" />
                  <span v-else class="muted">未选择背景图片</span>
                  <el-button size="small" @click="previewHeroKey = 'cases'; openPicker('hero-img-cases', 'IMAGE')">从素材中心选择图片</el-button>
                  <el-button v-if="values.pageHeroes.cases.bgImage" link type="danger" @click="values.pageHeroes.cases.bgImage = ''">清除</el-button>
                </div>
              </el-form-item>
              <el-form-item v-if="values.pageHeroes.cases.bgType === 'video'" label="背景视频">
                <div class="pick-row">
                  <video v-if="values.pageHeroes.cases.bgVideo" :src="adminMediaPreviewUrl(values.pageHeroes.cases.bgVideo)" style="max-height: 84px; border-radius: 6px" muted autoplay loop playsinline></video>
                  <span v-else class="muted">未选择背景视频</span>
                  <el-button size="small" @click="previewHeroKey = 'cases'; openPicker('hero-vid-cases', 'VIDEO')">从素材中心选择视频</el-button>
                  <el-button v-if="values.pageHeroes.cases.bgVideo" link type="danger" @click="values.pageHeroes.cases.bgVideo = ''">清除</el-button>
                </div>
              </el-form-item>
            </el-form>
          </el-collapse-item>

          <el-collapse-item title="核心产品总览页" name="products">
            <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; flex-wrap: wrap; gap: 8px">
              <span class="muted">下方图文模块由核心产品内容列表自动驱动</span>
              <el-button size="small" type="primary" plain @click="goPath('/contents/products')">管理核心产品内容 →</el-button>
            </div>
            <el-form label-width="140px" class="form" @focusin="previewHeroKey = 'products'">
              <el-form-item label="首屏大标题">
                <el-input v-model="values.pageHeroes.products.title" maxlength="60" show-word-limit placeholder="例如：全链路数字供应链服务" />
              </el-form-item>
              <el-form-item label="首屏描述/副标题">
                <el-input v-model="values.pageHeroes.products.subtitle" type="textarea" :rows="2" maxlength="200" show-word-limit placeholder="例如：打通设备感知、业务协同与经营决策，提升全链运作效率" />
              </el-form-item>
              <el-form-item label="首屏右侧展示素材">
                <div class="pick-row" style="width: 100%">
                  <video
                    v-if="values.productsPage.heroImage && isVideoMediaUrl(values.productsPage.heroImage)"
                    :src="adminMediaPreviewUrl(values.productsPage.heroImage)"
                    muted
                    autoplay
                    loop
                    playsinline
                    style="height: 52px; border-radius: 6px; background: #000"
                  />
                  <img
                    v-else-if="values.productsPage.heroImage"
                    :src="adminMediaPreviewUrl(values.productsPage.heroImage)"
                    style="height: 52px; border-radius: 6px; border: 1px solid var(--a-border)"
                  />
                  <span v-else class="muted">未选择展示素材</span>
                  <el-button size="small" @click="previewHeroKey = 'products'; openPicker('prod-page-hero', 'ALL')">从素材中心选择图片/视频</el-button>
                  <el-button v-if="values.productsPage.heroImage" size="small" link type="danger" @click="values.productsPage.heroImage = ''">清除</el-button>
                </div>
              </el-form-item>
              <el-form-item label="首屏特性徽标">
                <div style="width: 100%; display: flex; gap: 8px; flex-wrap: wrap">
                  <div v-for="(badge, bIdx) in values.productsPage.badges" :key="bIdx" style="display: flex; gap: 6px; align-items: center">
                    <IconPickerSelect v-model="badge.key" :options="productBadgeIconOptions" compact />
                    <el-input v-model="badge.label" maxlength="10" placeholder="徽标文字" style="width: 110px" />
                    <el-button v-if="values.productsPage.badges.length > 1" link type="danger" @click="values.productsPage.badges.splice(bIdx, 1)">删</el-button>
                  </div>
                  <el-button v-if="values.productsPage.badges.length < 6" size="small" @click="values.productsPage.badges.push({ key: 'smart', label: '新特性' })">+ 徽标</el-button>
                </div>
              </el-form-item>
              <el-form-item label="核心价值卡">
                <div style="width: 100%">
                  <div v-for="(card, vcIdx) in values.productsPage.valueCards" :key="vcIdx" class="inline-row">
                    <IconPickerSelect v-model="card.key" :options="productValueIconOptions" compact />
                    <el-input v-model="card.title" maxlength="24" placeholder="标题，如 全渠道协同" style="width: 180px" />
                    <el-input v-model="card.description" maxlength="80" placeholder="一句话价值描述" style="flex: 1" />
                    <el-button v-if="values.productsPage.valueCards.length > 1" link type="danger" @click="values.productsPage.valueCards.splice(vcIdx, 1)">删除</el-button>
                  </div>
                  <el-button v-if="values.productsPage.valueCards.length < 6" size="small" @click="values.productsPage.valueCards.push({ key: 'fast-deploy', title: '新价值卡片', description: '' })">+ 添加价值卡</el-button>
                </div>
              </el-form-item>
              <el-form-item label="首屏背景类型">
                <el-radio-group v-model="values.pageHeroes.products.bgType" @change="previewHeroKey = 'products'">
                  <el-radio-button value="default">默认光效背景</el-radio-button>
                  <el-radio-button value="image">自定义背景图片</el-radio-button>
                  <el-radio-button value="video">自定义背景视频</el-radio-button>
                </el-radio-group>
              </el-form-item>
              <el-form-item v-if="values.pageHeroes.products.bgType === 'image'" label="背景图片">
                <div class="pick-row">
                  <img v-if="values.pageHeroes.products.bgImage" :src="adminMediaPreviewUrl(values.pageHeroes.products.bgImage)" style="max-height: 72px; border-radius: 6px; border: 1px solid var(--a-border)" />
                  <span v-else class="muted">未选择背景图片</span>
                  <el-button size="small" @click="previewHeroKey = 'products'; openPicker('hero-img-products', 'IMAGE')">从素材中心选择图片</el-button>
                  <el-button v-if="values.pageHeroes.products.bgImage" link type="danger" @click="values.pageHeroes.products.bgImage = ''">清除</el-button>
                </div>
              </el-form-item>
              <el-form-item v-if="values.pageHeroes.products.bgType === 'video'" label="背景视频">
                <div class="pick-row">
                  <video v-if="values.pageHeroes.products.bgVideo" :src="adminMediaPreviewUrl(values.pageHeroes.products.bgVideo)" style="max-height: 84px; border-radius: 6px" muted autoplay loop playsinline></video>
                  <span v-else class="muted">未选择背景视频</span>
                  <el-button size="small" @click="previewHeroKey = 'products'; openPicker('hero-vid-products', 'VIDEO')">从素材中心选择视频</el-button>
                  <el-button v-if="values.pageHeroes.products.bgVideo" link type="danger" @click="values.pageHeroes.products.bgVideo = ''">清除</el-button>
                </div>
              </el-form-item>
            </el-form>
          </el-collapse-item>
        </el-collapse>
      </el-tab-pane>

      <el-tab-pane label="4. 客户成功故事" name="customerStories">
        <div class="group-head" style="margin-bottom: 16px">
          <span class="muted">对应客户案例页面底部的「客户成功故事」卡片区；关联客户案例后，前台点击卡片将跳转至与上方客户案例一致的案例详情页，详情内容可在「客户案例」中统一编辑。</span>
          <div style="display: flex; gap: 8px; flex-shrink: 0">
            <el-button size="small" @click="goPath('/contents/cases/create')">+ 新建客户案例</el-button>
            <el-button size="small" type="primary" :disabled="values.customerStories.length >= 12" @click="addCustomerStory">
              + 添加客户故事
            </el-button>
          </div>
        </div>

        <el-empty v-if="values.customerStories.length === 0" description="暂无自定义客户成功故事，可点击右上方按钮新增" />

        <div v-for="(story, sIdx) in values.customerStories" :key="sIdx" class="group-card">
          <div class="group-head">
            <strong>故事 #{{ sIdx + 1 }}{{ story.company ? ` · ${story.company}` : '' }}</strong>
            <div style="display: flex; gap: 6px">
              <el-button size="small" :disabled="sIdx === 0" @click="moveCustomerStory(sIdx, -1)">上移</el-button>
              <el-button size="small" :disabled="sIdx === values.customerStories.length - 1" @click="moveCustomerStory(sIdx, 1)">下移</el-button>
              <el-button size="small" link type="danger" @click="values.customerStories.splice(sIdx, 1)">删除</el-button>
            </div>
          </div>
          <el-form label-width="110px" class="form">
            <el-form-item label="关联客户案例">
              <div class="pick-row" style="width: 100%; flex-wrap: wrap">
                <el-select
                  v-model="story.caseId"
                  filterable
                  clearable
                  placeholder="选择点击后跳转的客户案例详情页"
                  style="width: 320px"
                >
                  <el-option
                    v-for="c in caseOptions"
                    :key="c.id"
                    :label="`#${c.id} · ${c.title}`"
                    :value="c.id"
                  />
                </el-select>
                <el-button
                  v-if="story.caseId"
                  size="small"
                  type="primary"
                  plain
                  @click="goPath(`/contents/cases/${story.caseId}/edit`)"
                >
                  去编辑案例详情 →
                </el-button>
                <el-button
                  v-if="story.caseId"
                  size="small"
                  :loading="syncingStoryIdx === sIdx"
                  @click="syncStoryFromCase(story, sIdx)"
                >
                  同步案例文案与封面
                </el-button>
              </div>
            </el-form-item>
            <el-form-item label="客户证言" required>
              <el-input v-model="story.quote" type="textarea" :rows="2" maxlength="400" show-word-limit placeholder="例如：“与鑫链科技的合作，对公司各项经营指标都有显著提升。”" />
            </el-form-item>
            <el-form-item label="证言人/职务">
              <el-input v-model="story.author" maxlength="60" placeholder="例如：项目运营负责人" />
            </el-form-item>
            <el-form-item label="客户公司">
              <el-input v-model="story.company" maxlength="60" placeholder="例如：珠海港环通" />
            </el-form-item>
            <el-form-item label="底部标识文字">
              <el-input v-model="story.logoText" maxlength="40" placeholder="留空时默认展示客户公司名称" />
            </el-form-item>
            <el-form-item label="故事封面图片">
              <div class="pick-row" style="width: 100%">
                <img
                  v-if="story.coverMediaId || story.coverUrl"
                  :src="story.coverMediaId ? `/api/admin/media/${story.coverMediaId}/file` : adminMediaPreviewUrl(story.coverUrl)"
                  alt="故事封面"
                  class="qr-thumb"
                />
                <span v-else class="muted">未选择封面图</span>
                <el-button size="small" @click="openPicker(`story-cover-${sIdx}`, 'IMAGE')">从素材中心选择图片</el-button>
                <el-button
                  v-if="story.coverMediaId || story.coverUrl"
                  size="small"
                  link
                  type="danger"
                  @click="story.coverMediaId = ''; story.coverUrl = ''"
                >
                  清除
                </el-button>
              </div>
            </el-form-item>
            <el-form-item label="关联演示视频">
              <div class="pick-row" style="width: 100%">
                <video
                  v-if="story.videoUrl"
                  :src="adminMediaPreviewUrl(story.videoUrl)"
                  muted
                  autoplay
                  loop
                  playsinline
                  style="height: 48px; border-radius: 6px; background: #000"
                />
                <span v-else class="muted">未选择视频</span>
                <el-button size="small" @click="openPicker(`story-vid-${sIdx}`, 'VIDEO')">从素材中心选择视频</el-button>
                <el-button
                  v-if="story.videoUrl"
                  size="small"
                  link
                  type="danger"
                  @click="story.videoUrl = ''"
                >
                  清除
                </el-button>
              </div>
            </el-form-item>
          </el-form>
        </div>
      </el-tab-pane>

    </el-tabs>

    <MediaPicker v-model="pickerOpen" :kind="pickerKind" @select="onPicked" />
  </ConfigPanel>
</template>

<style scoped>
.form {
  max-width: 780px;
}
.sec-h {
  font-size: 14.5px;
  margin: 0 0 12px;
}
.inline-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
  flex-wrap: wrap;
}
.pick-row {
  display: flex;
  align-items: center;
  gap: 10px;
}
.muted {
  color: var(--a-text-muted);
  font-size: 12.5px;
}
.qr-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(280px, 1fr));
  gap: 14px;
  margin-bottom: 12px;
}
.qr-card {
  border: 1px solid var(--a-border);
  border-radius: 10px;
  padding: 14px;
  background: #fafbfe;
}
.qr-thumb {
  width: 48px;
  height: 48px;
  object-fit: contain;
  border: 1px solid var(--a-border);
  border-radius: 6px;
  background: #fff;
}
.group-card {
  border: 1px solid var(--a-border);
  border-radius: 10px;
  padding: 14px;
  margin-bottom: 12px;
  background: #fafbfe;
}
.group-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
}
.link-row {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  margin-bottom: 10px;
  flex-wrap: wrap;
}
</style>
