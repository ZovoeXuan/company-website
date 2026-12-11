<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getConfig, publishConfig, saveConfigDraft } from '@/api/site'
import type { MediaItem } from '@/api/content'
import ConfigPanel from '@/components/ConfigPanel.vue'
import LinkEditor, { type LinkValue } from '@/components/LinkEditor.vue'
import MediaPicker from '@/components/MediaPicker.vue'
import PageRelationBar from '@/components/PageRelationBar.vue'
import { notifyPublicSitePublished, useConfig } from '@/composables/useConfig'
import { useUnsavedGuard } from '@/composables/useUnsavedGuard'
import {
  SERVICE_PAGE_META,
  createDefaultServicePageDraft,
  extractServiceSlug,
  normalizeServicePageDraft,
  serializeServicePageDraft,
} from '@/data/servicePageDefaults'
import { XINLIAN_TOP_NAV_DEFAULT } from '@/data/xinlianDefaults'
import { adminMediaPreviewUrl, formatApiError, pickedMediaPublicUrl } from '@/utils/format'

interface NavNode {
  key?: string
  label: string
  enabled: boolean
  sortOrder: number
  link: LinkValue | null
  children?: NavNode[]
}

interface MegaSubItem {
  label: string
  path: string
  tag?: string
  isVideo?: boolean
  videoUrl?: string
  videoTitle?: string
}

interface MegaColumn {
  title: string
  url: string
  items: MegaSubItem[]
}

interface NavigationDraft {
  items: NavNode[]
  megaColumns?: MegaColumn[]
  megaCta?: { text: string; linkText: string }
}

const STATIC_ROUTE_OPTIONS = [
  { value: '/cases', label: '/cases · 客户案例' },
  { value: '/news', label: '/news · 新闻中心' },
  { value: '/about', label: '/about · 关于我们' },
  { value: '/products', label: '/products · 产品列表' },
  { value: '/contact', label: '/contact · 联系我们' },
]

function createDefaultTopNav(): NavNode[] {
  return XINLIAN_TOP_NAV_DEFAULT.map((n) => normalize(n as Partial<NavNode>))
}

const route = useRoute()
const router = useRouter()
const activeTab = ref<'main' | 'mega'>(route.query.tab === 'mega' ? 'mega' : 'main')
const isDirty = ref(false)
let suppressDirty = false

watch(
  () => route.query.tab,
  (tab) => {
    if (tab === 'mega' || tab === 'main') {
      activeTab.value = tab
    }
  },
)

function onTabChange(name: unknown) {
  const next = name === 'mega' ? 'mega' : 'main'
  if (route.query.tab !== next) {
    void router.replace({ query: { ...route.query, tab: next } })
  }
}

const headerContactMeta = ref<{ phone: string; formEnabled: boolean; status: string } | null>(null)
const knownServicePages = ref<Record<string, any>>({})

useUnsavedGuard(isDirty)

const { view, loading, saving, publishing, loadError, load, save, publish } =
  useConfig<NavigationDraft & Record<string, unknown>>('NAVIGATION')

const form = reactive<{
  items: NavNode[]
  megaColumns: MegaColumn[]
  megaCta: { text: string; linkText: string }
}>({
  items: [],
  megaColumns: [],
  megaCta: { text: '需要专业场景建议？', linkText: '联系技术专家' },
})

const serviceRouteOptions = computed(() => {
  const map = new Map<string, string>()

  for (const col of form.megaColumns) {
    const colSlug = extractServiceSlug(col.url)
    if (colSlug) {
      map.set(`/services/${colSlug}`, col.title?.trim() || colSlug)
    }
    for (const sub of col.items) {
      if (!sub.isVideo) {
        const subSlug = extractServiceSlug(sub.path)
        if (subSlug && !map.has(`/services/${subSlug}`)) {
          map.set(`/services/${subSlug}`, sub.label?.trim() || subSlug)
        }
      }
    }
  }

  for (const [slug, sp] of Object.entries(knownServicePages.value)) {
    const path = `/services/${slug}`
    if (!map.has(path)) {
      const title = typeof sp?.pageTitle === 'string' && sp.pageTitle.trim() ? sp.pageTitle.trim() : slug
      map.set(path, title)
    }
  }

  for (const meta of SERVICE_PAGE_META) {
    const path = `/services/${meta.slug}`
    if (!map.has(path)) {
      map.set(path, meta.title)
    }
  }

  const options = Array.from(map.entries()).map(([value, title]) => ({
    value,
    label: `${value} · ${title}`,
  }))
  return [...options, ...STATIC_ROUTE_OPTIONS]
})

function nextUniqueServiceSlug(prefix: string, extraUsed: string[] = []): string {
  const used = new Set<string>(extraUsed)
  for (const slug of Object.keys(knownServicePages.value)) {
    used.add(slug)
  }
  for (const meta of SERVICE_PAGE_META) {
    used.add(meta.slug)
  }
  for (const col of form.megaColumns) {
    const colSlug = extractServiceSlug(col.url)
    if (colSlug) used.add(colSlug)
    for (const sub of col.items) {
      const subSlug = extractServiceSlug(sub.path)
      if (subSlug) used.add(subSlug)
    }
  }
  let idx = 1
  while (used.has(`${prefix}-${idx}`)) {
    idx++
  }
  return `${prefix}-${idx}`
}

async function jumpServicePage(path?: string) {
  const slug = extractServiceSlug(path)
  if (isDirty.value) {
    const ok = await onSave()
    if (!ok) return
  }
  if (slug) {
    void router.push({ path: '/pages/services', query: { slug } })
  } else {
    void router.push('/pages/services')
  }
}

async function syncMegaTitlesFromServicePages() {
  try {
    const siteView = await getConfig<Record<string, any>>('SITE')
    const customPages = siteView?.draft?.servicePages ?? {}
    knownServicePages.value = customPages
    let updated = 0
    for (const col of form.megaColumns) {
      const colSlug = extractServiceSlug(col.url)
      if (colSlug) {
        const customTitle = customPages[colSlug]?.pageTitle
        const fallbackTitle = SERVICE_PAGE_META.find((m) => m.slug === colSlug)?.title
        const resolved = (typeof customTitle === 'string' && customTitle.trim()) || fallbackTitle
        if (resolved && col.title !== resolved) {
          col.title = resolved
          updated++
        }
      }
      for (const sub of col.items) {
        const subSlug = extractServiceSlug(sub.path)
        if (subSlug && !sub.isVideo) {
          const customTitle = customPages[subSlug]?.pageTitle
          const fallbackTitle = SERVICE_PAGE_META.find((m) => m.slug === subSlug)?.title
          const resolved = (typeof customTitle === 'string' && customTitle.trim()) || fallbackTitle
          if (resolved && sub.label !== resolved) {
            sub.label = resolved
            updated++
          }
        }
      }
    }
    ElMessage.success(updated > 0 ? `已从数字供应链专题页同步更新 ${updated} 处菜单名称` : '当前菜单标题已与专题页保持一致')
  } catch {
    ElMessage.error('读取专题页配置失败')
  }
}

async function syncMegaColumnsToServicePages(alsoPublishSite: boolean) {
  try {
    const siteView = await getConfig<Record<string, any>>('SITE')
    const baseDraft = (siteView?.draft ?? {}) as Record<string, any>
    const existingPages = (baseDraft.servicePages ?? {}) as Record<string, any>

    const orderedSlugs: Array<{ slug: string; label: string }> = []
    const seen = new Set<string>()
    for (const col of form.megaColumns) {
      const colSlug = extractServiceSlug(col.url)
      if (colSlug && !seen.has(colSlug)) {
        seen.add(colSlug)
        orderedSlugs.push({ slug: colSlug, label: col.title.trim() })
      }
      for (const sub of col.items) {
        if (sub.isVideo) continue
        const subSlug = extractServiceSlug(sub.path)
        if (subSlug && !seen.has(subSlug)) {
          seen.add(subSlug)
          orderedSlugs.push({ slug: subSlug, label: sub.label.trim() })
        }
      }
    }

    const nextServicePages: Record<string, any> = {}
    for (const { slug, label } of orderedSlugs) {
      const existing = existingPages[slug]
      if (existing && typeof existing === 'object') {
        const prevTitle = typeof existing.pageTitle === 'string' ? existing.pageTitle.trim() : ''
        const normalized = normalizeServicePageDraft(existing, slug, label)
        if (label) {
          normalized.pageTitle = label
          if (!normalized.hero.title.trim() || normalized.hero.title.trim() === prevTitle) {
            normalized.hero.title = label
          }
        }
        nextServicePages[slug] = serializeServicePageDraft(normalized)
      } else {
        nextServicePages[slug] = serializeServicePageDraft(createDefaultServicePageDraft(slug, label))
      }
    }

    const nextSiteDraft = {
      ...baseDraft,
      servicePages: nextServicePages,
    }
    const savedSite = await saveConfigDraft<Record<string, any>>(
      'SITE',
      nextSiteDraft,
      siteView.lockVersion,
    )
    knownServicePages.value = nextServicePages
    window.dispatchEvent(new CustomEvent('admin_config_changed', { detail: { key: 'SITE' } }))

    if (alsoPublishSite && siteView.status === 'PUBLISHED') {
      await publishConfig('SITE', savedSite.lockVersion, savedSite.draftVersion)
      notifyPublicSitePublished('SITE')
    }
  } catch (error) {
    ElMessage.warning(formatApiError(error, '下拉菜单已保存，但同步数字供应链专题页失败'))
  }
}

function normalize(node: Partial<NavNode>): NavNode {
  return {
    key: node.key,
    label: node.label ?? '',
    enabled: node.enabled ?? true,
    sortOrder: node.sortOrder ?? 100,
    link: (node.link as LinkValue | null) ?? { type: 'NONE' },
    children: (node.children ?? []).map((child) => ({
      key: child.key,
      label: child.label ?? '',
      enabled: child.enabled ?? true,
      sortOrder: child.sortOrder ?? 100,
      link: (child.link as LinkValue | null) ?? { type: 'PAGE', pageCode: 'HOME' },
    })),
  }
}

watch(
  form,
  () => {
    if (!suppressDirty) isDirty.value = true
  },
  { deep: true },
)

async function fill() {
  suppressDirty = true
  const draft = view.value?.draft
  form.items = (draft?.items ?? []).map((item) => normalize(item))
  if (form.items.length === 0) {
    form.items = createDefaultTopNav()
  }
  form.megaColumns = (draft?.megaColumns ?? []).map((col) => ({
    title: col.title ?? '',
    url: col.url ?? '',
    items: (col.items ?? []).map((sub) => ({
      label: sub.label ?? '',
      path: sub.path ?? '',
      tag: sub.tag ?? '',
      isVideo: Boolean(sub.isVideo),
      videoUrl: sub.videoUrl ?? '',
      videoTitle: sub.videoTitle ?? '',
    })),
  }))
  form.megaCta = {
    text: draft?.megaCta?.text ?? '需要专业场景建议？',
    linkText: draft?.megaCta?.linkText ?? '联系技术专家',
  }
  isDirty.value = false
  await nextTick()
  suppressDirty = false
}

function addTop() {
  if (form.items.length >= 8) {
    ElMessage.warning('顶级导航最多 8 项')
    return
  }
  form.items.push(
    normalize({ label: '', link: { type: 'PAGE', pageCode: 'HOME' }, sortOrder: (form.items.length + 1) * 10 }),
  )
}

function addChild(item: NavNode) {
  item.children = item.children ?? []
  if (item.children.length >= 10) {
    ElMessage.warning('子菜单最多 10 项')
    return
  }
  item.children.push(
    normalize({ label: '', link: { type: 'PAGE', pageCode: 'HOME' }, sortOrder: (item.children.length + 1) * 10 }),
  )
}

function move<T extends { sortOrder: number }>(list: T[], index: number, delta: number) {
  const target = index + delta
  if (target < 0 || target >= list.length) return
  const current = list[index].sortOrder
  list[index].sortOrder = list[target].sortOrder
  list[target].sortOrder = current
  const [item] = list.splice(index, 1)
  list.splice(target, 0, item)
}

const videoPickerOpen = ref(false)
const videoTarget = ref<{ colIdx: number; itemIdx: number } | null>(null)

function openMegaVideoPicker(colIdx: number, itemIdx: number) {
  videoTarget.value = { colIdx, itemIdx }
  videoPickerOpen.value = true
}

function onVideoPicked(media: MediaItem) {
  if (videoTarget.value) {
    const sub = form.megaColumns[videoTarget.value.colIdx]?.items[videoTarget.value.itemIdx]
    if (sub) {
      sub.videoUrl = pickedMediaPublicUrl(media)
      if (!(sub.videoTitle || '').trim()) {
        sub.videoTitle = media.originalName || sub.label || '演示视频'
      }
    }
  }
  videoPickerOpen.value = false
}

function moveMegaCol(index: number, delta: number) {
  const target = index + delta
  if (target < 0 || target >= form.megaColumns.length) return
  const [col] = form.megaColumns.splice(index, 1)
  if (col) form.megaColumns.splice(target, 0, col)
}

function addMegaCol() {
  if (form.megaColumns.length >= 8) {
    ElMessage.warning('数字供应链下拉菜单最多 8 列')
    return
  }
  const insertIndex = Math.ceil(form.megaColumns.length / 2)
  const colSlug = nextUniqueServiceSlug('svc-col')
  const subSlug1 = nextUniqueServiceSlug('svc-item', [colSlug])
  const subSlug2 = nextUniqueServiceSlug('svc-item', [colSlug, subSlug1])
  form.megaColumns.splice(insertIndex, 0, {
    title: '新业务分栏',
    url: `/services/${colSlug}`,
    items: [
      { label: '新专题功能一', path: `/services/${subSlug1}`, tag: '', isVideo: false },
      { label: '新专题功能二', path: `/services/${subSlug2}`, tag: '', isVideo: false },
    ],
  })
}

function addMegaItem(col: MegaColumn) {
  if (col.items.length >= 15) {
    ElMessage.warning('每列最多 15 个项目')
    return
  }
  const subSlug = nextUniqueServiceSlug('svc-item')
  col.items.push({ label: '新专题功能', path: `/services/${subSlug}`, tag: '', isVideo: false })
}

function isValidMegaUrl(raw: string): boolean {
  const val = raw.trim()
  if (!val) return true
  if (val.startsWith('/') && !val.startsWith('//')) return true
  return /^https?:\/\/.+/i.test(val)
}

function validateBeforeSave(): boolean {
  const topLabels = new Set<string>()
  const hasMegaMenu = form.megaColumns.length > 0
  for (let i = 0; i < form.items.length; i++) {
    const item = form.items[i]!
    const label = item.label.trim()
    if (!label) {
      ElMessage.warning(`第 ${i + 1} 个顶级导航名称不能为空`)
      return false
    }
    if (topLabels.has(label)) {
      ElMessage.warning(`顶级导航名称「${label}」重复，同级导航不能重名`)
      return false
    }
    topLabels.add(label)

    const hasChildren = (item.children?.length ?? 0) > 0
    const isMegaTriggerItem = hasMegaMenu && (label.includes('数字供应链') || label.includes('产品'))
    if (!hasChildren && !isMegaTriggerItem && (!item.link || item.link.type === 'NONE')) {
      ElMessage.warning(`叶子导航「${label}」没有子项，必须配置有效跳转链接`)
      return false
    }

    const childLabels = new Set<string>()
    for (let j = 0; j < (item.children?.length ?? 0); j++) {
      const child = item.children![j]!
      const childLabel = child.label.trim()
      if (!childLabel) {
        ElMessage.warning(`导航「${label}」的第 ${j + 1} 个子项名称不能为空`)
        return false
      }
      if (childLabels.has(childLabel)) {
        ElMessage.warning(`导航「${label}」下存在重名子项「${childLabel}」`)
        return false
      }
      childLabels.add(childLabel)
      if (!child.link || child.link.type === 'NONE') {
        ElMessage.warning(`子菜单「${childLabel}」必须配置有效跳转链接`)
        return false
      }
    }
  }
  for (let c = 0; c < form.megaColumns.length; c++) {
    const col = form.megaColumns[c]!
    if (!col.title.trim()) {
      ElMessage.warning(`下拉菜单第 ${c + 1} 列标题不能为空`)
      return false
    }
    if (!isValidMegaUrl(col.url)) {
      ElMessage.warning(`下拉菜单第 ${c + 1} 列跳转路径必须为 / 开头站内路径或 http/https 链接`)
      return false
    }
    for (let k = 0; k < col.items.length; k++) {
      if (!col.items[k]!.label.trim()) {
        ElMessage.warning(`下拉菜单「${col.title}」中第 ${k + 1} 项名称不能为空`)
        return false
      }
    }
  }
  return true
}

function buildPayload(): NavigationDraft & Record<string, unknown> {
  return {
    items: form.items,
    megaColumns: form.megaColumns,
    megaCta: form.megaCta,
  }
}

const livePreviewData = computed(() => ({
  scope: 'NAVIGATION' as const,
  payload: buildPayload(),
}))

async function onSave(): Promise<boolean> {
  if (!validateBeforeSave()) return false
  const ok = await save(buildPayload())
  if (ok) {
    await fill()
    await syncMegaColumnsToServicePages(false)
  }
  return ok
}

async function onPublish() {
  if (!validateBeforeSave()) return
  const ok = await publish(buildPayload())
  if (ok) {
    await fill()
    await syncMegaColumnsToServicePages(true)
  }
}

async function initLoad() {
  const [, contactView, siteView] = await Promise.all([
    load(),
    getConfig<Record<string, any>>('CONTACT').catch(() => null),
    getConfig<Record<string, any>>('SITE').catch(() => null),
  ])
  if (contactView) {
    const c = (contactView.published ?? contactView.draft ?? {}) as Record<string, any>
    headerContactMeta.value = {
      phone: String(c.phone || ''),
      formEnabled: Boolean(c.formEnabled),
      status: contactView.status,
    }
  }
  if (siteView?.draft?.servicePages && typeof siteView.draft.servicePages === 'object') {
    knownServicePages.value = siteView.draft.servicePages
  }
  await fill()
}

onMounted(() => {
  void initLoad()
})
</script>

<template>
  <ConfigPanel
    title="导航与页脚链接"
    :status="view?.status"
    :draft-version="view?.draftVersion"
    :published-version="view?.publishedVersion"
    :has-unpublished-changes="view?.hasUnpublishedChanges"
    :loading="loading"
    :saving="saving"
    :publishing="publishing"
    :load-error="loadError"
    live-preview-path="/"
    :live-preview-data="livePreviewData"
    @save="onSave"
    @publish="onPublish"
    @retry="initLoad"
  >
    <PageRelationBar
      :relations="[
        { label: '数字供应链专题页', desc: '悬停菜单落地页', path: '/pages/services' },
        { label: '顶栏热线与咨询弹窗', desc: headerContactMeta?.phone || '去配置热线', path: '/pages/contact' },
        { label: '页脚链接与版权备案', desc: '前往全站设置维护', path: '/settings/site?tab=footer' },
      ]"
    />

    <div v-if="headerContactMeta" class="header-linkage-banner">
      <span>
        <strong>顶栏右侧联动区：</strong>
        热线电话展示为 <code>{{ headerContactMeta.phone || '未配置，将隐藏' }}</code> ·
        「立即咨询」弹窗表单状态：
        <el-tag size="small" :type="headerContactMeta.formEnabled ? 'success' : 'info'">
          {{ headerContactMeta.formEnabled ? '已开启在线弹窗' : '关闭，点击跳联系页' }}
        </el-tag>
      </span>
      <div style="display: flex; gap: 12px; align-items: center; flex-wrap: wrap">
        <el-button size="small" link type="primary" @click="router.push('/settings/site?tab=footer')">
          管理页脚链接 →
        </el-button>
        <el-button size="small" link type="primary" @click="router.push('/pages/contact')">
          去修改热线与咨询开关 →
        </el-button>
      </div>
    </div>

    <el-tabs v-model="activeTab" @tab-change="onTabChange">
      <el-tab-pane label="1. 顶部主导航菜单" name="main">
        <div class="mega-toolbar">
          <el-alert
            type="info"
            :closable="false"
            style="flex: 1"
            title="最多两级，顶层最多 8 项；数字供应链服务若配置下方数字供应链下拉菜单可设为无链接，仅悬停展开面板，其余叶子导航需配置跳转链接。"
          />
        </div>

        <div v-for="(item, index) in form.items" :key="item.key ?? `top-${index}`" class="node">
          <div class="node__head">
            <el-switch v-model="item.enabled" active-text="显示" />
            <el-input v-model="item.label" maxlength="20" placeholder="导航名称" style="width: 160px" />
            <span class="node__order">排序 {{ item.sortOrder }}</span>
            <div class="node__actions">
              <el-button link :disabled="index === 0" @click="move(form.items, index, -1)">上移</el-button>
              <el-button link :disabled="index === form.items.length - 1" @click="move(form.items, index, 1)">下移</el-button>
              <el-button link @click="addChild(item)">添加子项</el-button>
              <el-button link type="danger" @click="form.items.splice(index, 1)">删除</el-button>
            </div>
          </div>

          <div class="node__link">
            <span class="label">链接</span>
            <LinkEditor v-model="item.link" :allow-none="true" :allow-consult="true" />
            <span v-if="item.children?.length" class="hint">已有子项时，这里可设为「无链接」，前台作为展开父节点</span>
          </div>

          <div v-if="item.children?.length" class="children">
            <div v-for="(child, childIndex) in item.children" :key="child.key ?? `child-${index}-${childIndex}`" class="child">
              <el-switch v-model="child.enabled" />
              <el-input v-model="child.label" maxlength="20" placeholder="子项名称" style="width: 150px" />
              <LinkEditor v-model="child.link" :allow-none="false" :allow-consult="true" />
              <el-button link :disabled="childIndex === 0" @click="move(item.children!, childIndex, -1)">上移</el-button>
              <el-button link :disabled="childIndex === (item.children?.length ?? 0) - 1" @click="move(item.children!, childIndex, 1)">下移</el-button>
              <el-button link type="danger" @click="item.children!.splice(childIndex, 1)">删除</el-button>
            </div>
          </div>
        </div>

        <el-button class="add" @click="addTop">+ 添加顶级导航项</el-button>
      </el-tab-pane>

      <el-tab-pane label="2. 数字供应链下拉菜单" name="mega">
        <div class="mega-toolbar">
          <p class="hint">
            前台悬停顶部数字供应链服务导航时，按居中对称方式展开下拉面板，每行最多展示 4 列；新增分栏默认插入到中间位置并将原有分栏向两侧推开。保存或发布后将自动同步至单页管理的数字供应链专题。
          </p>
          <div style="display: flex; gap: 8px; flex-wrap: wrap">
            <el-button size="small" type="primary" plain @click="syncMegaTitlesFromServicePages">
              从专题页同步名称
            </el-button>
          </div>
        </div>

        <div v-for="(col, cIdx) in form.megaColumns" :key="`mega-col-${cIdx}`" class="node">
          <div class="node__head">
            <strong>第 {{ cIdx + 1 }} 列</strong>
            <el-input v-model="col.title" maxlength="30" placeholder="列标题" style="width: 210px" />
            <el-select
              v-model="col.url"
              filterable
              allow-create
              default-first-option
              clearable
              placeholder="列标题总览跳转路径"
              style="width: 280px"
            >
              <el-option
                v-for="opt in serviceRouteOptions"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </el-select>
            <el-button
              v-if="extractServiceSlug(col.url)"
              size="small"
              link
              type="primary"
              @click="jumpServicePage(col.url)"
            >
              编辑该专题页 ↗
            </el-button>
            <div class="node__actions">
              <el-button link :disabled="cIdx === 0" @click="moveMegaCol(cIdx, -1)">← 左移列</el-button>
              <el-button link :disabled="cIdx === form.megaColumns.length - 1" @click="moveMegaCol(cIdx, 1)">右移列 →</el-button>
              <el-button link @click="addMegaItem(col)">+ 添加子项</el-button>
              <el-button link type="danger" @click="form.megaColumns.splice(cIdx, 1)">删除列</el-button>
            </div>
          </div>

          <div class="children">
            <div v-for="(sub, sIdx) in col.items" :key="`mega-sub-${cIdx}-${sIdx}`" class="child">
              <el-input v-model="sub.label" maxlength="40" placeholder="项目名称" style="width: 150px" />
              <el-input v-model="sub.tag" maxlength="10" placeholder="角标" style="width: 100px" />
              <el-checkbox v-model="sub.isVideo">视频演示弹窗</el-checkbox>
              <template v-if="sub.isVideo">
                <el-input v-model="sub.videoTitle" maxlength="100" placeholder="视频弹窗标题" style="width: 190px" />
                <video
                  v-if="sub.videoUrl"
                  :src="adminMediaPreviewUrl(sub.videoUrl)"
                  muted
                  autoplay
                  loop
                  playsinline
                  style="height: 36px; border-radius: 4px; background: #000"
                />
                <span v-else class="hint">未选视频</span>
                <el-button size="small" @click="openMegaVideoPicker(cIdx, sIdx)">从素材中心选择视频</el-button>
                <el-button v-if="sub.videoUrl" link type="danger" @click="sub.videoUrl = ''">清除</el-button>
              </template>
              <template v-else>
                <el-select
                  v-model="sub.path"
                  filterable
                  allow-create
                  default-first-option
                  placeholder="站内路径"
                  style="width: 260px"
                >
                  <el-option
                    v-for="opt in serviceRouteOptions"
                    :key="opt.value"
                    :label="opt.label"
                    :value="opt.value"
                  />
                </el-select>
                <el-button
                  v-if="extractServiceSlug(sub.path)"
                  size="small"
                  link
                  type="primary"
                  @click="jumpServicePage(sub.path)"
                >
                  编辑专题页 ↗
                </el-button>
              </template>
              <el-button link type="danger" @click="col.items.splice(sIdx, 1)">删除</el-button>
            </div>
          </div>
        </div>

        <el-button class="add" @click="addMegaCol">+ 添加下拉菜单列</el-button>

        <el-divider content-position="left">下拉菜单底部引导条</el-divider>
        <el-form label-width="120px">
          <el-form-item label="左侧提示文案">
            <el-input v-model="form.megaCta.text" maxlength="100" style="width: 320px" />
          </el-form-item>
          <el-form-item label="右侧按钮文字">
            <el-input v-model="form.megaCta.linkText" maxlength="50" style="width: 220px" />
          </el-form-item>
        </el-form>
      </el-tab-pane>
    </el-tabs>

    <template #tips>
      <p>页脚链接在全站设置的页脚分组里维护，不在导航中重复配置。</p>
      <p>目标内容下线后，前台会自动隐藏该导航项；父节点没有有效子项时整块隐藏。</p>
    </template>

    <MediaPicker v-model="videoPickerOpen" kind="VIDEO" @select="onVideoPicked" />
  </ConfigPanel>
</template>

<style scoped>
.err {
  margin-bottom: 12px;
}

.header-linkage-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 9px 14px;
  margin-bottom: 12px;
  border-radius: 8px;
  background: #f8fafc;
  border: 1px solid var(--a-border);
  font-size: 12.5px;
  color: #334155;
}

.header-linkage-banner code {
  background: #eff6ff;
  color: #1d4ed8;
  padding: 1px 6px;
  border-radius: 4px;
}

.mega-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
  flex-wrap: wrap;
}

.node {
  border: 1px solid var(--a-border);
  border-radius: 8px;
  padding: 14px;
  margin-bottom: 12px;
  background: #fbfcfe;
}

.node__head {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.node__order {
  font-size: 12px;
  color: var(--a-text-muted);
}

.node__actions {
  margin-left: auto;
}

.node__link {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 12px;
  flex-wrap: wrap;
}

.label {
  font-size: 13px;
  color: var(--a-text-muted);
  width: 40px;
}

.hint {
  font-size: 12px;
  color: var(--a-text-muted);
  margin: 0;
}

.children {
  margin-top: 12px;
  padding-left: 14px;
  border-left: 2px solid var(--a-border);
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.child {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.add {
  margin-top: 4px;
}
</style>
