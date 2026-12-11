<!-- 对应源码路径: website/admin/src/views/ContentEditorView.vue -->
<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import RichMediaEditor from '@/components/RichMediaEditor.vue'
import MediaPicker from '@/components/MediaPicker.vue'
import RevisionHistoryDrawer from '@/components/RevisionHistoryDrawer.vue'
import ScaledPreviewFrame from '@/components/ScaledPreviewFrame.vue'
import { discardContentDraft } from '@/api/revisions'
import {
  contentReferences,
  createContent,
  getContent,
  listCategories,
  offlineContent,
  publishContent,
  saveDraft,
  type CategoryView,
  type ContentReferenceView,
  type ContentView,
  type MediaItem,
} from '@/api/content'
import { notifyPublicSitePublished } from '@/composables/useConfig'
import { useUnsavedGuard } from '@/composables/useUnsavedGuard'
import { useAuth } from '@/stores/auth'
import { formatApiError, todayLocalDate } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const { current } = useAuth()
const isAdmin = computed(() => current.value?.role === 'ADMIN')

const contentType = computed(() => String(route.meta.contentType || 'PRODUCT'))
const slug = computed(() => String(route.meta.slug || 'products'))
const id = computed(() => (typeof route.params.id === 'string' ? route.params.id : ''))
const isEdit = computed(() => Boolean(id.value))

const loading = ref(false)
const loadFailed = ref(false)
const isDirty = ref(false)
let suppressDirtyWatch = false
const saving = ref(false)
const publishing = ref(false)
const discarding = ref(false)
const historyDrawerOpen = ref(false)
const meta = ref<ContentView | null>(null)
const rawDraftBackup = ref<Record<string, unknown>>({})
const categories = ref<CategoryView[]>([])

const splitPreviewOpen = ref(false)
const previewViewport = ref<'desktop' | 'mobile'>('desktop')
const previewIframeRef = ref<InstanceType<typeof ScaledPreviewFrame> | null>(null)
const webOrigin = computed(() => {
  const envOrigin = (import.meta.env.VITE_PUBLIC_ORIGIN as string | undefined)?.trim()
  if (envOrigin) return envOrigin.replace(/\/$/, '')
  if (typeof window === 'undefined') return ''
  return import.meta.env.DEV
    ? `${window.location.protocol}//${window.location.hostname}:5173`
    : window.location.origin
})
const refsList = ref<ContentReferenceView[]>([])

const liveContentPreviewSrc = computed(() => {
  if (contentType.value === 'CUSTOMER') return `${webOrigin.value}/?preview=draft`
  if (contentType.value === 'PRODUCT') return `${webOrigin.value}/products?preview=draft`
  return `${webOrigin.value}/${slug.value}/${encodeURIComponent(id.value || 'draft-new')}?preview=draft`
})

const livePreviewPathLabel = computed(() => {
  if (contentType.value === 'CUSTOMER') return '/'
  if (contentType.value === 'PRODUCT') return '/products'
  return `/${slug.value}/${id.value || 'draft-new'}`
})

function refreshSplitPreview() {
  try {
    previewIframeRef.value?.postMessage({ type: 'CMS_REFRESH_PREVIEW' }, '*')
  } catch {
    // ignore
  }
}

let livePushRaf: number | null = null

function pushLivePreviewState() {
  if (!splitPreviewOpen.value || !previewIframeRef.value) return
  try {
    const payload = buildDraftPayload()
    const targetContentId = isEdit.value ? String(id.value) : 'draft-new'
    if (contentType.value === 'CUSTOMER') {
      previewIframeRef.value.postMessage(
        {
          type: 'CMS_LIVE_PREVIEW_STATE',
          scope: 'CUSTOMER_ITEM',
          contentId: targetContentId,
          payload: JSON.parse(JSON.stringify(payload)),
        },
        '*',
      )
      return
    }
    const categoryName =
      categories.value.find((c) => String(c.id) === String(form.value.categoryId))?.name ?? ''
    previewIframeRef.value.postMessage(
      {
        type: 'CMS_LIVE_PREVIEW_STATE',
        scope: 'CONTENT',
        contentType: contentType.value,
        contentId: targetContentId,
        payload: JSON.parse(
          JSON.stringify({
            ...payload,
            id: isEdit.value ? Number(id.value) : 'draft-new',
            contentType: contentType.value,
            categoryName,
            coverMediaType: form.value.coverMediaId ? pickedMediaTypes[form.value.coverMediaId] || undefined : undefined,
            heroMediaType: form.value.heroMediaId ? pickedMediaTypes[form.value.heroMediaId] || undefined : undefined,
            logoMediaType: form.value.logoMediaId ? pickedMediaTypes[form.value.logoMediaId] || undefined : undefined,
          }),
        ),
      },
      '*',
    )
  } catch {
    // ignore
  }
}

function onPreviewFrameLoad() {
  pushLivePreviewState()
  setTimeout(pushLivePreviewState, 180)
  setTimeout(pushLivePreviewState, 450)
}

function schedulePushLivePreviewState() {
  if (!splitPreviewOpen.value) return
  if (livePushRaf !== null) cancelAnimationFrame(livePushRaf)
  livePushRaf = requestAnimationFrame(() => {
    livePushRaf = null
    pushLivePreviewState()
  })
}

function onPreviewWindowMessage(event: MessageEvent) {
  const win = previewIframeRef.value?.getContentWindow()
  if (win && event.source !== win) return
  const t = event.data && typeof event.data === 'object' ? event.data.type : ''
  if (t === 'cms-preview:ready' || t === 'cms-preview:route') {
    pushLivePreviewState()
  }
}

async function loadReferences() {
  if (!isEdit.value) {
    refsList.value = []
    return
  }
  try {
    refsList.value = await contentReferences(id.value)
  } catch {
    refsList.value = []
  }
}

// 素材选择器
const pickerOpen = ref(false)
const pickerKind = ref<'IMAGE' | 'VIDEO' | 'ALL'>('ALL')
const pickedMediaTypes = reactive<Record<number, 'IMAGE' | 'VIDEO'>>({})
function isPickedVideo(mediaId: number | null): boolean {
  return mediaId != null && pickedMediaTypes[mediaId] === 'VIDEO'
}
let pickerCallback: ((media: MediaItem) => void) | null = null

function nowLocalDateTime(): string {
  const now = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${todayLocalDate()} ${pad(now.getHours())}:${pad(now.getMinutes())}`
}

const form = ref({
  title: '',
  summary: '',
  coverMediaId: null as number | null,
  coverAlt: '',
  heroMediaId: null as number | null,
  logoMediaId: null as number | null,
  logoAlt: '',
  websiteUrl: '',
  categoryId: '',
  sortOrder: 100,
  industry: '',
  customerName: '',
  quoteText: '',
  quoteAuthor: '',
  author: '',
  displayTime: nowLocalDateTime(),
  sourceName: '',
  sourceUrl: '',
  bodyHtml: '',
  seoTitle: '',
  seoDescription: '',
  features: [] as Array<{ key?: string; tag?: string; title: string; description: string; iconMediaId?: number | null }>,
  effectMetrics: [] as Array<{ displayValue: string; label: string }>,
  roleTabs: [] as Array<{ role: string; headline: string; bulletsText: string }>,
  terminalTools: [] as Array<{ name: string; badge: string; description: string }>,
  pains: [] as Array<{ key?: string; title: string; description: string }>,
  benefits: [] as Array<{ key?: string; title: string; description: string }>,
  outcomes: [] as Array<{ key?: string; displayValue: string; label: string }>,
  relatedCaseIds: [] as number[],
  relatedProductIds: [] as number[],
  relatedSolutionIds: [] as number[],
})

function openMedia(kind: 'IMAGE' | 'VIDEO' | 'ALL', cb: (m: MediaItem) => void) {
  pickerKind.value = kind
  pickerCallback = cb
  pickerOpen.value = true
}

function onMediaPicked(media: MediaItem) {
  pickedMediaTypes[Number(media.id)] = media.mediaType === 'VIDEO' ? 'VIDEO' : 'IMAGE'
  if (pickerCallback) {
    pickerCallback(media)
    pickerCallback = null
  }
  pickerOpen.value = false
}

async function loadCategories() {
  if (contentType.value === 'CUSTOMER' || contentType.value === 'PRODUCT') {
    categories.value = []
    return
  }
  try {
    const res = await listCategories(contentType.value)
    categories.value = res.items
  } catch {
    categories.value = []
  }
}

function fillFromDraft(draft: Record<string, any>) {
  rawDraftBackup.value = { ...draft }
  form.value.title = draft.title ?? ''
  form.value.summary = draft.summary ?? ''
  form.value.coverMediaId = draft.coverMediaId != null ? Number(draft.coverMediaId) : null
  form.value.coverAlt = draft.coverAlt ?? ''
  form.value.heroMediaId = draft.heroMediaId != null ? Number(draft.heroMediaId) : null
  form.value.logoMediaId = draft.logoMediaId != null ? Number(draft.logoMediaId) : null
  form.value.logoAlt = draft.logoAlt ?? ''
  form.value.websiteUrl = draft.websiteUrl ?? ''
  form.value.categoryId = draft.categoryId != null ? String(draft.categoryId) : ''
  form.value.sortOrder = draft.sortOrder ?? 100
  form.value.industry = draft.industry ?? ''
  form.value.customerName = draft.customerName ?? ''
  form.value.quoteText = draft.quoteText ?? ''
  form.value.quoteAuthor = draft.quoteAuthor ?? ''
  form.value.author = draft.author ?? ''
  form.value.displayTime = draft.displayTime || (contentType.value === 'NEWS' ? nowLocalDateTime() : '')
  form.value.sourceName = draft.sourceName ?? ''
  form.value.sourceUrl = draft.sourceUrl ?? ''
  form.value.bodyHtml = draft.bodyHtml ?? ''
  form.value.seoTitle = draft.seo?.title ?? ''
  form.value.seoDescription = draft.seo?.description ?? ''
  form.value.features = Array.isArray(draft.features) ? draft.features.map((f: any) => ({ ...f })) : []
  form.value.effectMetrics = Array.isArray(draft.effectMetrics) ? draft.effectMetrics.map((m: any) => ({ ...m })) : []
  form.value.roleTabs = Array.isArray(draft.roleTabs)
    ? draft.roleTabs.map((r: any) => ({
        role: r.role ?? '',
        headline: r.headline ?? '',
        bulletsText: Array.isArray(r.bullets) ? r.bullets.join('\n') : '',
      }))
    : []
  form.value.terminalTools = Array.isArray(draft.terminalTools) ? draft.terminalTools.map((t: any) => ({ ...t })) : []
  form.value.pains = Array.isArray(draft.pains) ? draft.pains.map((p: any) => ({ ...p })) : []
  form.value.benefits = Array.isArray(draft.benefits) ? draft.benefits.map((b: any) => ({ ...b })) : []
  form.value.outcomes = Array.isArray(draft.outcomes) ? draft.outcomes.map((o: any) => ({ ...o })) : []
  form.value.relatedCaseIds = Array.isArray(draft.relatedCaseIds) ? draft.relatedCaseIds.map(Number) : []
  form.value.relatedProductIds = Array.isArray(draft.relatedProductIds) ? draft.relatedProductIds.map(Number) : []
  form.value.relatedSolutionIds = Array.isArray(draft.relatedSolutionIds) ? draft.relatedSolutionIds.map(Number) : []
}

function buildDraftPayload(): Record<string, unknown> {
  if (contentType.value === 'CUSTOMER') {
    return {
      ...rawDraftBackup.value,
      title: form.value.title.trim(),
      logoMediaId: form.value.logoMediaId,
      logoAlt: form.value.logoAlt.trim() || form.value.title.trim(),
      websiteUrl: form.value.websiteUrl.trim(),
      sortOrder: form.value.sortOrder,
    }
  }

  const base: Record<string, unknown> = {
    ...rawDraftBackup.value,
    title: form.value.title.trim(),
    summary: form.value.summary.trim(),
    coverMediaId: form.value.coverMediaId,
    coverAlt: form.value.coverAlt.trim() || form.value.title.trim(),
    categoryId: form.value.categoryId ? Number(form.value.categoryId) : null,
    sortOrder: form.value.sortOrder,
    bodyHtml: form.value.bodyHtml,
    seo: {
      title: form.value.seoTitle.trim(),
      description: form.value.seoDescription.trim(),
    },
  }

  if (contentType.value === 'PRODUCT') {
    base.heroMediaId = form.value.heroMediaId
    base.features = form.value.features
    base.hardwareModules = form.value.features
    base.effectMetrics = form.value.effectMetrics.filter((m) => m.displayValue.trim() && m.label.trim())
    base.roleTabs = form.value.roleTabs
      .filter((r) => r.role.trim())
      .map((r) => ({
        role: r.role.trim(),
        headline: r.headline.trim(),
        bullets: r.bulletsText
          .split(/\n+/)
          .map((s) => s.trim())
          .filter(Boolean),
      }))
    base.terminalTools = form.value.terminalTools.filter((t) => t.name.trim())
    base.relatedSolutionIds = form.value.relatedSolutionIds
    base.relatedCaseIds = form.value.relatedCaseIds
  } else if (contentType.value === 'SOLUTION') {
    base.industry = form.value.industry.trim()
    base.heroMediaId = form.value.heroMediaId
    base.pains = form.value.pains
    base.benefits = form.value.benefits
    base.relatedProductIds = form.value.relatedProductIds
    base.relatedCaseIds = form.value.relatedCaseIds
  } else if (contentType.value === 'CASE') {
    base.customerName = form.value.customerName.trim()
    base.logoMediaId = form.value.logoMediaId
    base.industry = form.value.industry.trim()
    base.displayTime = form.value.displayTime.trim()
    base.outcomes = form.value.outcomes
    base.quoteText = form.value.quoteText.trim()
    base.quoteAuthor = form.value.quoteAuthor.trim()
    base.relatedProductIds = form.value.relatedProductIds
    base.relatedSolutionIds = form.value.relatedSolutionIds
  } else if (contentType.value === 'NEWS') {
    base.author = form.value.author.trim()
    base.displayTime = form.value.displayTime.trim()
    base.sourceName = form.value.sourceName.trim()
    base.sourceUrl = form.value.sourceUrl.trim()
  }

  return base
}

watch(
  [() => form.value, () => categories.value, () => pickedMediaTypes],
  () => {
    if (!suppressDirtyWatch) isDirty.value = true
    schedulePushLivePreviewState()
  },
  { deep: true },
)

watch(splitPreviewOpen, (open) => {
  if (open) {
    schedulePushLivePreviewState()
    setTimeout(pushLivePreviewState, 200)
  }
})

useUnsavedGuard(isDirty)

async function resetFormForNew() {
  meta.value = null
  rawDraftBackup.value = {}
  refsList.value = []
  loadFailed.value = false
  suppressDirtyWatch = true
  fillFromDraft({})
  isDirty.value = false
  await nextTick()
  suppressDirtyWatch = false
}

async function load() {
  if (!isEdit.value) {
    await resetFormForNew()
    return
  }
  loading.value = true
  loadFailed.value = false
  try {
    const detail = await getContent(id.value)
    meta.value = detail.content
    suppressDirtyWatch = true
    fillFromDraft(detail.draft)
    isDirty.value = false
    await nextTick()
    suppressDirtyWatch = false
    void loadReferences()
  } catch (error) {
    loadFailed.value = true
    ElMessage.error(formatApiError(error, '内容加载失败'))
  } finally {
    loading.value = false
  }
}

async function onSaveDraft() {
  if (isEdit.value && (loadFailed.value || !meta.value)) {
    ElMessage.error('当前内容尚未成功加载，禁止保存以免覆盖或重复创建')
    return false
  }
  if (contentType.value !== 'CUSTOMER' && !form.value.title.trim()) {
    ElMessage.warning('请先填写标题')
    return false
  }
  saving.value = true
  try {
    const payload = buildDraftPayload()
    if (isEdit.value && meta.value) {
      const updated = await saveDraft(id.value, payload, meta.value.lockVersion)
      meta.value = updated.content
      suppressDirtyWatch = true
      fillFromDraft(updated.draft)
      isDirty.value = false
      await nextTick()
      suppressDirtyWatch = false
      try {
        localStorage.setItem('admin_data_updated', String(Date.now()))
      } catch {
        // ignore
      }
      refreshSplitPreview()
      ElMessage.success(`草稿已保存 v${updated.content.draftVersion}`)
    } else {
      const created = await createContent(contentType.value, payload)
      meta.value = created.content
      suppressDirtyWatch = true
      fillFromDraft(created.draft)
      isDirty.value = false
      await nextTick()
      suppressDirtyWatch = false
      try {
        localStorage.setItem('admin_data_updated', String(Date.now()))
      } catch {
        // ignore
      }
      ElMessage.success('草稿已创建')
      await router.replace(`/contents/${slug.value}/${created.content.id}/edit`)
    }
    return true
  } catch (error) {
    ElMessage.error(formatApiError(error, '保存草稿失败'))
    return false
  } finally {
    saving.value = false
  }
}

async function onPublish() {
  if (contentType.value === 'CUSTOMER' && !form.value.logoMediaId) {
    ElMessage.warning('请先从素材中心选择客户 Logo 图片')
    return
  }
  try {
    await ElMessageBox.confirm('发布后前台立即更新为当前版本，确认发布？', '确认发布', {
      confirmButtonText: '立即发布',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  const saved = await onSaveDraft()
  if (!saved || !meta.value) return
  publishing.value = true
  try {
    await publishContent(meta.value.id, meta.value.lockVersion, meta.value.draftVersion)
    notifyPublicSitePublished('CONTENT')
    ElMessage.success('已正式发布上线')
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '发布失败'))
  } finally {
    publishing.value = false
  }
}

async function onOffline() {
  if (!meta.value) return
  try {
    await ElMessageBox.confirm('确认下线该内容？', '确认下线', { type: 'warning' })
  } catch {
    return
  }
  try {
    await offlineContent(meta.value.id, meta.value.lockVersion, meta.value.draftVersion)
    notifyPublicSitePublished('CONTENT')
    ElMessage.success('已下线')
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '下线失败'))
  }
}

async function onDiscardDraft() {
  if (!isEdit.value || !meta.value || meta.value.publishedVersion == null) return
  try {
    await ElMessageBox.confirm(
      `确认放弃当前未发布草稿，并还原为线上 v${meta.value.publishedVersion} 版本？`,
      '放弃草稿',
      { confirmButtonText: '确认放弃', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  discarding.value = true
  try {
    await discardContentDraft(id.value, meta.value.lockVersion)
    ElMessage.success('已放弃未发布草稿并还原至线上版本')
    await load()
    refreshSplitPreview()
  } catch (error) {
    ElMessage.error(formatApiError(error, '放弃草稿失败'))
  } finally {
    discarding.value = false
  }
}

function goBack() {
  void router.push(`/contents/${slug.value}`)
}

watch(
  () => [route.params.id, route.meta.contentType],
  () => {
    void loadCategories()
    void load()
  },
)

onMounted(() => {
  window.addEventListener('message', onPreviewWindowMessage)
  void loadCategories()
  void load()
})

onBeforeUnmount(() => {
  window.removeEventListener('message', onPreviewWindowMessage)
  if (livePushRaf !== null) cancelAnimationFrame(livePushRaf)
})
</script>

<template>
  <div v-loading="loading" class="editor-page">
    <!-- 顶部粘性状态与动作栏 -->
    <div class="top-bar">
      <div class="top-bar__left">
        <el-button link @click="goBack">← 返回列表</el-button>
        <strong class="top-bar__title">{{ isEdit ? `编辑 #${id}` : '新建内容' }}</strong>
        <template v-if="meta">
          <el-tag size="small" :type="meta.status === 'PUBLISHED' ? 'success' : 'info'">
            {{ meta.status === 'PUBLISHED' ? `线上 v${meta.publishedVersion}` : meta.status === 'OFFLINE' ? '已下线' : '草稿未发布' }}
          </el-tag>
          <el-tag size="small" type="info">草稿 v{{ meta.draftVersion }}</el-tag>
          <el-tag v-if="meta.hasUnpublishedChanges" size="small" type="warning">有未发布修改</el-tag>
        </template>
      </div>
      <div class="top-bar__actions">
        <el-button
          v-if="isEdit"
          :disabled="loadFailed"
          plain
          @click="historyDrawerOpen = true"
        >
          历史版本
        </el-button>
        <el-button
          v-if="isEdit && meta?.hasUnpublishedChanges && meta?.publishedVersion != null"
          type="warning"
          plain
          :disabled="loadFailed"
          :loading="discarding"
          @click="onDiscardDraft"
        >
          放弃草稿
        </el-button>
        <el-button
          :disabled="loadFailed"
          :type="splitPreviewOpen ? 'primary' : 'default'"
          plain
          @click="splitPreviewOpen = !splitPreviewOpen"
        >
          {{ splitPreviewOpen ? '关闭同屏实景' : '同屏实景预览' }}
        </el-button>
        <el-button type="primary" :disabled="loadFailed" :loading="saving" @click="onSaveDraft">保存草稿</el-button>
        <el-button v-if="isAdmin" type="success" :disabled="loadFailed" :loading="publishing" @click="onPublish">
          保存并发布
        </el-button>
        <el-button
          v-if="isAdmin && meta?.status === 'PUBLISHED'"
          type="warning"
          plain
          :disabled="loadFailed"
          @click="onOffline"
        >
          下线
        </el-button>
      </div>
    </div>

    <div v-if="isEdit && refsList.length" class="ref-banner">
      <span class="ref-banner__label">官网关联展示位置：</span>
      <el-button
        v-for="(refItem, idx) in refsList"
        :key="idx"
        size="small"
        plain
        :type="refItem.stage === 'PUBLISHED' ? 'success' : 'warning'"
        @click="refItem.adminPath && router.push(refItem.adminPath)"
      >
        {{ refItem.sourceTitle }} · {{ refItem.stage === 'PUBLISHED' ? '线上生效' : '草稿引用' }}
        <span v-if="refItem.adminPath"> ↗</span>
      </el-button>
    </div>

    <el-alert
      v-if="loadFailed"
      title="内容详情加载失败，已禁用保存与发布操作以防误覆盖。"
      type="error"
      show-icon
      :closable="false"
    >
      <el-button size="small" type="danger" plain style="margin-top: 8px" @click="load">重新加载</el-button>
    </el-alert>

    <div
      class="editor-workbench"
      :class="{ 'is-split-preview': splitPreviewOpen }"
    >
      <div class="editor-workbench__main">

    <el-card v-if="!loadFailed && contentType === 'CUSTOMER'" shadow="never" class="main-card">
      <el-form label-width="130px">
        <el-form-item label="客户名称（选填）">
          <div style="width: 100%">
            <el-input
              v-model="form.title"
              maxlength="60"
              show-word-limit
              placeholder="可留空，直接上传 Logo 图片即可；留空时前台仅展示图片"
            />
            <div class="field-hint">留空时前台仅展示纯 Logo 图片（视觉更简洁，适合 Logo 本身已带文字的图片）；填写后会在图片下方附加显示一行灰色名称。</div>
          </div>
        </el-form-item>
        <el-form-item label="客户 Logo" required>
          <div class="media-pick">
            <img v-if="form.logoMediaId" :src="`/api/admin/media/${form.logoMediaId}/file`" alt="Logo" />
            <span v-else class="media-pick__empty">未选择</span>
            <el-button size="small" @click="openMedia('IMAGE', (m) => (form.logoMediaId = Number(m.id)))">
              从素材中心选择 Logo
            </el-button>
            <el-button v-if="form.logoMediaId" size="small" link type="danger" @click="form.logoMediaId = null">
              清除
            </el-button>
          </div>
        </el-form-item>
        <el-form-item label="Logo 替代文本">
          <el-input v-model="form.logoAlt" maxlength="120" placeholder="未填时默认使用客户名称或“客户标识”" />
        </el-form-item>
        <el-form-item label="客户官网外链">
          <el-input v-model="form.websiteUrl" maxlength="500" placeholder="可选，https://..." />
        </el-form-item>
      </el-form>
    </el-card>

    <template v-else-if="!loadFailed">
      <el-card shadow="never" class="main-card">
        <el-alert
          v-if="contentType === 'PRODUCT'"
          type="info"
          :closable="false"
          show-icon
          style="margin-bottom: 16px"
          title="产品条目将按排序权重直接展示在官网「产品总览页 (/products)」的交替图文展示区。"
        />
        <el-form label-width="130px">
          <el-form-item label="标题" required>
            <el-input v-model="form.title" maxlength="100" show-word-limit placeholder="请输入标题" />
          </el-form-item>

          <el-form-item v-if="contentType !== 'PRODUCT'" label="所属分类">
            <el-select v-model="form.categoryId" clearable placeholder="请选择所属分类" style="width: 320px">
              <el-option
                v-for="c in categories"
                :key="c.id"
                :label="`${c.name}${c.status === 'PUBLISHED' ? '' : c.status === 'OFFLINE' ? ' · 已下线' : ' · 未发布'}`"
                :value="c.id"
              />
            </el-select>
          </el-form-item>

          <el-form-item label="摘要导语">
            <el-input v-model="form.summary" type="textarea" :rows="2" maxlength="300" show-word-limit />
          </el-form-item>

          <div class="form-grid-2">
            <el-form-item label="列表封面素材" required>
              <div class="media-pick">
                <video
                  v-if="isPickedVideo(form.coverMediaId)"
                  :src="`/api/admin/media/${form.coverMediaId}/file`"
                  muted
                  autoplay
                  loop
                  playsinline
                />
                <img v-else-if="form.coverMediaId" :src="`/api/admin/media/${form.coverMediaId}/file`" alt="封面" />
                <span v-else class="media-pick__empty">未选择</span>
                <el-button size="small" @click="openMedia('ALL', (m) => (form.coverMediaId = Number(m.id)))">
                  从素材中心选择
                </el-button>
                <el-button v-if="form.coverMediaId" size="small" link type="danger" @click="form.coverMediaId = null">
                  清除
                </el-button>
              </div>
            </el-form-item>
            <el-form-item label="封面替代文本 Alt">
              <el-input v-model="form.coverAlt" maxlength="120" placeholder="未填时默认使用内容标题" />
            </el-form-item>
          </div>

          <template v-if="contentType === 'CASE'">
            <div class="form-grid-2">
              <el-form-item label="客户名称" required>
                <el-input v-model="form.customerName" maxlength="60" />
              </el-form-item>
              <el-form-item label="所属行业">
                <el-input v-model="form.industry" maxlength="60" />
              </el-form-item>
            </div>

            <el-form-item label="展示日期">
              <el-input
                v-model="form.displayTime"
                maxlength="32"
                placeholder="YYYY-MM-DD，留空自动使用发布日期"
                style="width: 300px"
              />
            </el-form-item>

            <el-form-item label="客户公司标识">
              <div class="media-pick-row">
                <img
                  v-if="form.logoMediaId"
                  :src="`/api/admin/media/${form.logoMediaId}/file`"
                  alt="客户公司标识"
                  style="height: 44px; max-width: 160px; object-fit: contain; border: 1px solid #e2e8f0; padding: 4px 8px; background: #fff"
                />
                <span v-else class="muted">未选择标识，用于首页客户案例左上角展示</span>
                <el-button size="small" @click="openMedia('IMAGE', (m) => (form.logoMediaId = Number(m.id)))">
                  从素材中心选择图片
                </el-button>
                <el-button v-if="form.logoMediaId" size="small" link type="danger" @click="form.logoMediaId = null">
                  清除
                </el-button>
              </div>
            </el-form-item>
          </template>

          <template v-else-if="contentType === 'NEWS'">
            <div class="form-grid-2">
              <el-form-item label="展示日期" required>
                <el-input v-model="form.displayTime" placeholder="YYYY-MM-DD HH:mm" />
              </el-form-item>
              <el-form-item label="作者">
                <el-input v-model="form.author" maxlength="50" />
              </el-form-item>
            </div>
            <div class="form-grid-2">
              <el-form-item label="来源名称">
                <el-input v-model="form.sourceName" maxlength="100" />
              </el-form-item>
              <el-form-item label="来源外链">
                <el-input v-model="form.sourceUrl" maxlength="500" placeholder="https://..." />
              </el-form-item>
            </div>
          </template>

          <template v-if="contentType !== 'PRODUCT'">
            <el-divider content-position="left">详情正文</el-divider>
            <RichMediaEditor v-model="form.bodyHtml" @pick-media="openMedia" />
          </template>

          <el-divider content-position="left">独立 SEO 设置与搜索预览</el-divider>
          <div class="form-grid-2">
            <el-form-item label="SEO 标题">
              <el-input v-model="form.seoTitle" maxlength="80" placeholder="选填，未填时默认使用内容标题" />
            </el-form-item>
            <el-form-item label="SEO 描述">
              <el-input v-model="form.seoDescription" maxlength="200" placeholder="选填，未填时默认使用摘要" />
            </el-form-item>
          </div>
        </el-form>
      </el-card>
    </template>
      </div>

      <aside
        v-if="splitPreviewOpen"
        class="editor-workbench__preview"
      >
        <div class="preview-pane__head">
          <div>
            <strong>同屏实景预览</strong>
            <span class="preview-pane__url">{{ livePreviewPathLabel }}</span>
          </div>
          <div class="preview-pane__btns">
            <el-button-group size="small">
              <el-button
                :type="previewViewport === 'desktop' ? 'primary' : 'default'"
                @click="previewViewport = 'desktop'"
              >
                桌面
              </el-button>
              <el-button
                :type="previewViewport === 'mobile' ? 'primary' : 'default'"
                @click="previewViewport = 'mobile'"
              >
                手机
              </el-button>
            </el-button-group>
            <el-button size="small" @click="refreshSplitPreview">刷新画布</el-button>
          </div>
        </div>
        <div class="preview-pane__stage">
          <ScaledPreviewFrame
            ref="previewIframeRef"
            :src="liveContentPreviewSrc"
            :viewport="previewViewport"
            :expand-to-document-height="false"
            title="内容详情实时预览"
            @load="onPreviewFrameLoad"
          />
        </div>
      </aside>
    </div>

    <MediaPicker v-model="pickerOpen" :kind="pickerKind" @select="onMediaPicked" />
    <RevisionHistoryDrawer
      v-if="isEdit"
      v-model="historyDrawerOpen"
      target-kind="CONTENT"
      :target-id="id"
      :title="form.title || `#${id}`"
      @restored="load"
    />
  </div>
</template>

<style scoped>
.editor-page {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.ref-banner {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 10px 14px;
  background: #f8fafc;
  border: 1px solid var(--a-border);
  border-radius: 10px;
}

.ref-banner__label {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--a-text-muted);
}

.editor-workbench.is-split-preview {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(500px, 1fr);
  gap: 16px;
  align-items: start;
}

.editor-workbench__preview {
  position: sticky;
  top: 0;
  height: calc(100vh - 104px);
  max-height: calc(100vh - 104px);
  border: 1px solid var(--a-border);
  border-radius: 12px;
  overflow: hidden;
  overscroll-behavior: contain;
  background: #ffffff;
  display: flex;
  flex-direction: column;
}

.preview-pane__head {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 10px 12px;
  border-bottom: 1px solid var(--a-border);
  background: #f8fafc;
  font-size: 13px;
}

.preview-pane__stage {
  flex: 1;
  min-height: 0;
  overflow: hidden;
  overscroll-behavior: contain;
  display: flex;
  flex-direction: column;
}

.preview-pane__url {
  margin-left: 8px;
  font-size: 11.5px;
  color: var(--a-text-muted);
  font-family: 'JetBrains Mono', monospace;
}

.preview-pane__btns {
  display: flex;
  gap: 6px;
}

.preview-pane__iframe {
  width: 100%;
  flex: 1;
  border: none;
  background: #ffffff;
}

@media (max-width: 1280px) {
  .editor-workbench.is-split-preview {
    grid-template-columns: 1fr;
  }
  .editor-workbench__preview {
    position: static;
    height: 620px;
  }
}

.top-bar {
  position: sticky;
  top: 0;
  z-index: 15;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 18px;
  background: rgba(255, 255, 255, 0.96);
  backdrop-filter: blur(8px);
  border: 1px solid var(--a-border);
  border-radius: 10px;
}

.top-bar__left {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.top-bar__title {
  font-size: 15px;
}

.top-bar__actions {
  display: flex;
  gap: 8px;
}

.form-grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

@media (max-width: 900px) {
  .form-grid-2 {
    grid-template-columns: 1fr;
  }
}

.media-pick {
  display: flex;
  align-items: center;
  gap: 10px;
}

.media-pick img,
.media-pick video,
.media-pick__empty {
  width: 84px;
  height: 52px;
  border-radius: 6px;
  border: 1px solid var(--a-border);
  object-fit: cover;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  color: var(--a-text-muted);
  background: #f6f8fa;
}

.sub-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.sort-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.sort-hint,
.field-hint {
  font-size: 12px;
  color: var(--a-text-muted);
}

.field-hint {
  margin-top: 4px;
  line-height: 1.5;
}
</style>
