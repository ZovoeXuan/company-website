<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import ConfigPanel from '@/components/ConfigPanel.vue'
import ContentPicker from '@/components/ContentPicker.vue'
import LinkEditor, { type LinkValue } from '@/components/LinkEditor.vue'
import MediaPicker from '@/components/MediaPicker.vue'
import PageRelationBar from '@/components/PageRelationBar.vue'
import { useConfig } from '@/composables/useConfig'
import { useUnsavedGuard } from '@/composables/useUnsavedGuard'
import { adminMediaPreviewUrl, isVideoMediaUrl, pickedMediaPublicUrl } from '@/utils/format'
import type { MediaItem } from '@/api/content'

interface HeroItem {
  key?: string
  enabled: boolean
  sortOrder: number
  title: string
  subtitle: string
  theme?: 'dark' | 'light'
  titleColor?: string
  subtitleColor?: string
  kickerColor?: string
  buttonBgColor?: string
  buttonTextColor?: string
  kicker?: string
  badgeText?: string
  desktopMediaId: number | null
  mobileMediaId: number | null
  imageAlt: string
  buttonText: string
  link: LinkValue | null
}

interface ServiceGroup {
  key?: string
  sortOrder: number
  title: string
  tag?: string
  description: string
  layout?: 'auto' | 'left' | 'right'
  imageMediaId: number | null
  contentType: 'PRODUCT' | 'SOLUTION'
  contentIds: number[]
  moreLink: LinkValue | null
}

interface FeatureSlideItem {
  key?: string
  sortOrder: number
  title: string
  description: string
  buttonText: string
  imageMediaId: number | null
  imageUrl: string
  link: LinkValue | null
}

const VALID_TABS = ['hero', 'services', 'features', 'cases', 'customers', 'news']

const route = useRoute()
const router = useRouter()
const activeTab = ref('hero')
const isDirty = ref(false)
let suppressDirty = false

useUnsavedGuard(isDirty)

watch(
  () => route.query.tab,
  (t) => {
    if (t && typeof t === 'string' && VALID_TABS.includes(t)) {
      activeTab.value = t
    }
  },
  { immediate: true },
)

function onTabChange(name: unknown) {
  const tabName = typeof name === 'string' ? name : (name as { props?: { name?: string } })?.props?.name
  if (tabName && route.query.tab !== tabName) {
    void router.replace({ query: { ...route.query, tab: tabName } })
  }
}

const pickerOpen = ref(false)
const pickerKind = ref<'IMAGE' | 'VIDEO' | 'ALL'>('ALL')
const pickedMediaTypes = reactive<Record<number, 'IMAGE' | 'VIDEO'>>({})
let pickerCallback: ((media: MediaItem) => void) | null = null

const { view, loading, saving, publishing, loadError, load, save, publish } =
  useConfig<Record<string, any>>('HOME')

const form = reactive({
  hero: { items: [] as HeroItem[] },
  services: {
    enabled: true,
    title: '核心产品',
    subtitle: '',
    groups: [] as ServiceGroup[],
  },
  features: {
    enabled: true,
    items: [] as FeatureSlideItem[],
  },
  cases: { enabled: true, title: '客户案例', subtitle: '', contentIds: [] as number[] },
  customers: {
    enabled: true,
    title: '客户标识',
    subtitle: '',
    marqueeEnabled: false,
    marqueeSpeed: 5,
    contentIds: [] as number[],
  },
  news: {
    enabled: true,
    title: '新闻中心',
    subtitle: '',
    mode: 'SELECTED' as 'SELECTED' | 'LATEST',
    limit: 3,
    contentIds: [] as number[],
  },
})

watch(
  form,
  () => {
    if (!suppressDirty) isDirty.value = true
  },
  { deep: true },
)

async function fill() {
  const draft = view.value?.draft
  if (!draft) return
  suppressDirty = true

  form.hero.items = (draft.hero?.items ?? []).map((item: any, idx: number) => ({
    key: item.key || `hero-${idx + 1}`,
    enabled: item.enabled ?? true,
    sortOrder: item.sortOrder ?? (idx + 1) * 10,
    title: item.title ?? '',
    subtitle: item.subtitle ?? '',
    theme: item.theme === 'light' ? 'light' : 'dark',
    titleColor: item.titleColor ?? '',
    subtitleColor: item.subtitleColor ?? '',
    kickerColor: item.kickerColor ?? '',
    buttonBgColor: item.buttonBgColor ?? '',
    buttonTextColor: item.buttonTextColor ?? '',
    kicker: item.kicker ?? '',
    badgeText: item.badgeText ?? '',
    desktopMediaId: item.desktopMediaId != null ? Number(item.desktopMediaId) : null,
    mobileMediaId: item.mobileMediaId != null ? Number(item.mobileMediaId) : null,
    imageAlt: item.imageAlt ?? '',
    buttonText: item.buttonText ?? '',
    link: (item.link as LinkValue | null) ?? null,
  }))

  form.services = {
    enabled: draft.services?.enabled ?? true,
    title: draft.services?.title ?? '核心产品',
    subtitle: draft.services?.subtitle ?? '',
    groups: (draft.services?.groups ?? []).slice(0, 4).map((g: any, idx: number) => ({
      key: g.key || `grp-${idx + 1}`,
      sortOrder: g.sortOrder ?? (idx + 1) * 10,
      title: g.title ?? '',
      tag: g.tag ?? '',
      description: g.description ?? '',
      layout: (g.layout as 'auto' | 'left' | 'right') || 'auto',
      imageMediaId: g.imageMediaId != null ? Number(g.imageMediaId) : null,
      contentType: g.contentType === 'SOLUTION' ? 'SOLUTION' : 'PRODUCT',
      contentIds: (g.contentIds ?? []).map((id: any) => Number(id)),
      moreLink: (g.moreLink as LinkValue | null) ?? null,
    })),
  }

  form.features = {
    enabled: draft.features?.enabled ?? true,
    items: (draft.features?.items ?? []).slice(0, 6).map((f: any, idx: number) => ({
      key: f.key || `feature-${idx + 1}`,
      sortOrder: f.sortOrder ?? (idx + 1) * 10,
      title: f.title ?? '',
      description: f.description ?? '',
      buttonText: f.buttonText ?? '了解更多',
      imageMediaId: f.imageMediaId != null ? Number(f.imageMediaId) : null,
      imageUrl: f.imageUrl ?? '',
      link: (f.link as LinkValue | null) ?? { type: 'PAGE', pageCode: 'SERVICE_SUPPLY_CHAIN' },
    })),
  }

  form.cases = {
    enabled: draft.cases?.enabled ?? true,
    title: draft.cases?.title ?? '客户案例',
    subtitle: draft.cases?.subtitle ?? '',
    contentIds: (draft.cases?.contentIds ?? []).map((id: any) => Number(id)),
  }

  form.customers = {
    enabled: draft.customers?.enabled ?? true,
    title: draft.customers?.title ?? '合作伙伴',
    subtitle: draft.customers?.subtitle ?? '',
    marqueeEnabled: Boolean(draft.customers?.marqueeEnabled),
    marqueeSpeed: Math.max(1, Math.min(10, Number(draft.customers?.marqueeSpeed) || 5)),
    contentIds: (draft.customers?.contentIds ?? []).map((id: any) => Number(id)),
  }

  form.news = {
    enabled: draft.news?.enabled ?? true,
    title: draft.news?.title ?? '新闻中心',
    subtitle: draft.news?.subtitle ?? '',
    mode: draft.news?.mode === 'LATEST' ? 'LATEST' : 'SELECTED',
    limit: draft.news?.limit ?? 3,
    contentIds: (draft.news?.contentIds ?? []).map((id: any) => Number(id)),
  }

  isDirty.value = false
  await nextTick()
  suppressDirty = false
}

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

function reindexOrder<T extends { sortOrder: number }>(list: T[]) {
  list.forEach((item, idx) => {
    item.sortOrder = (idx + 1) * 10
  })
}

function move<T extends { sortOrder: number }>(list: T[], idx: number, delta: number) {
  const target = idx + delta
  if (target < 0 || target >= list.length) return
  const [item] = list.splice(idx, 1)
  list.splice(target, 0, item!)
  reindexOrder(list)
}

function addHero() {
  if (form.hero.items.length >= 5) {
    ElMessage.warning('首屏焦点的轮播数量最多支持 5 条')
    return
  }
  form.hero.items.push({
    key: `hero-${Date.now()}`,
    enabled: true,
    sortOrder: (form.hero.items.length + 1) * 10,
    title: '新首屏标题',
    subtitle: '',
    theme: 'dark',
    titleColor: '',
    subtitleColor: '',
    kickerColor: '',
    buttonBgColor: '',
    buttonTextColor: '',
    kicker: '',
    badgeText: '',
    desktopMediaId: null,
    mobileMediaId: null,
    imageAlt: '',
    buttonText: '',
    link: null,
  })
}

function addServiceGroup() {
  if (form.services.groups.length >= 4) {
    ElMessage.warning('核心产品卡片最多支持 4 组')
    return
  }
  const nextIdx = form.services.groups.length
  form.services.groups.push({
    key: `grp-${Date.now()}`,
    sortOrder: (nextIdx + 1) * 10,
    title: `核心产品 ${nextIdx + 1}`,
    tag: '',
    description: '',
    layout: 'auto',
    imageMediaId: null,
    contentType: 'PRODUCT',
    contentIds: [],
    moreLink: { type: 'PAGE', pageCode: 'SERVICE_SUPPLY_CHAIN' },
  })
}

function addFeatureSlide() {
  if (form.features.items.length >= 6) {
    ElMessage.warning('核心服务轮播最多支持 6 屏')
    return
  }
  const nextIdx = form.features.items.length
  form.features.items.push({
    key: `feature-${nextIdx + 1}`,
    sortOrder: (nextIdx + 1) * 10,
    title: '新核心服务标题',
    description: '',
    buttonText: '了解更多',
    imageMediaId: null,
    imageUrl: '/images/hm2-slide-1.jpg',
    link: { type: 'PAGE', pageCode: 'SERVICE_SUPPLY_CHAIN' },
  })
}

function buildPayload(): Record<string, any> {
  const payload = JSON.parse(JSON.stringify(form))
  reindexOrder(payload.hero.items)
  reindexOrder(payload.services.groups)
  reindexOrder(payload.features.items)
  payload.hero.items = payload.hero.items.map((item: HeroItem) => ({
    ...item,
    desktopMediaType: item.desktopMediaId ? pickedMediaTypes[item.desktopMediaId] || undefined : undefined,
    mobileMediaType: item.mobileMediaId ? pickedMediaTypes[item.mobileMediaId] || undefined : undefined,
    link: item.link?.type === 'NONE' ? null : item.link,
  }))
  payload.services.groups = payload.services.groups.map((grp: ServiceGroup) => ({
    ...grp,
    imageMediaType: grp.imageMediaId ? pickedMediaTypes[grp.imageMediaId] || undefined : undefined,
    moreLink: grp.moreLink?.type === 'NONE' ? null : grp.moreLink,
  }))
  payload.features.items = payload.features.items.map((f: FeatureSlideItem) => ({
    ...f,
    imageMediaType: f.imageMediaId ? pickedMediaTypes[f.imageMediaId] || undefined : undefined,
    link: f.link?.type === 'NONE' ? null : f.link,
  }))
  return payload
}

const livePreviewData = computed(() => ({
  scope: 'HOME' as const,
  payload: buildPayload(),
}))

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
  await load()
  await fill()
}

onMounted(() => {
  void initLoad()
})
</script>

<template>
  <ConfigPanel
    title="首页管理"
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
    <template #tips>
      <p>官网首页固定按 6 屏节奏展示：首屏焦点轮播 → 核心产品卡片 → 数字供应链垂直轮播 → 客户案例 → 合作伙伴 → 新闻动态。</p>
      <p>推荐的案例、客户标识与新闻数据直接来自内容管理模块，一处维护全站联动更新。</p>
    </template>

    <PageRelationBar
      :relations="[
        { label: '顶栏与下拉菜单', desc: '顶部联动入口', path: '/settings/navigation' },
        { label: '9大数字供应链专题页', desc: '第3屏跳转目标', path: '/pages/services' },
        { label: '客户案例库', desc: '第4屏案例来源', path: '/contents/cases' },
        { label: '合作伙伴库', desc: '第5屏墙面来源', path: '/contents/customers' },
        { label: '新闻稿件库', desc: '第6屏资讯来源', path: '/contents/news' },
      ]"
    />

    <el-tabs v-model="activeTab" class="home-tabs" @tab-change="onTabChange">
      <el-tab-pane label="1. 首屏轮播" name="hero">
        <p class="tab-hint">
          全屏焦点轮播，正式上线至少保留 1 条已启用且已配置桌面素材的首屏。
        </p>
        <div v-for="(slide, idx) in form.hero.items" :key="slide.key ?? `hero-${idx}`" class="block-card">
          <div class="block-card__head">
            <strong>首屏 #{{ idx + 1 }}</strong>
            <div class="row-actions">
              <el-switch v-model="slide.enabled" active-text="启用" />
              <el-button size="small" :disabled="idx === 0" @click="move(form.hero.items, idx, -1)">上移</el-button>
              <el-button size="small" :disabled="idx === form.hero.items.length - 1" @click="move(form.hero.items, idx, 1)">下移</el-button>
              <el-button link type="danger" @click="form.hero.items.splice(idx, 1)">删除</el-button>
            </div>
          </div>

          <el-form label-width="140px">
            <el-form-item label="主标题" required>
              <el-input v-model="slide.title" type="textarea" :rows="2" maxlength="40" show-word-limit placeholder="支持普通换行，不允许富文本" />
            </el-form-item>
            <el-form-item label="副标题">
              <el-input v-model="slide.subtitle" type="textarea" :rows="2" maxlength="100" show-word-limit />
            </el-form-item>
            <el-form-item label="桌面端图片/视频" required>
              <div class="media-pick-row">
                <video
                  v-if="slide.desktopMediaId && pickedMediaTypes[slide.desktopMediaId] === 'VIDEO'"
                  :src="`/api/admin/media/${slide.desktopMediaId}/file`"
                  muted
                  autoplay
                  loop
                  playsinline
                  class="thumb-preview"
                />
                <img v-else-if="slide.desktopMediaId" :src="`/api/admin/media/${slide.desktopMediaId}/file`" alt="桌面预览" class="thumb-preview" />
                <el-tag v-if="slide.desktopMediaId" type="success">素材 #{{ slide.desktopMediaId }}</el-tag>
                <span v-else class="muted">建议尺寸 1920×850</span>
                <el-button size="small" @click="openMedia('ALL', (m) => (slide.desktopMediaId = Number(m.id)))">
                  从素材中心选择图片/视频
                </el-button>
                <el-button v-if="slide.desktopMediaId" size="small" link type="danger" @click="slide.desktopMediaId = null">
                  清除
                </el-button>
              </div>
            </el-form-item>
            <el-form-item label="图片替代文本 Alt">
              <el-input v-model="slide.imageAlt" maxlength="120" show-word-limit placeholder="未填时默认使用首屏主标题" />
            </el-form-item>
            <el-form-item label="按钮文案">
              <el-input v-model="slide.buttonText" maxlength="12" show-word-limit style="width: 220px" placeholder="无按钮请与链接同时留空" />
            </el-form-item>
            <el-form-item label="按钮跳转动作">
              <LinkEditor v-model="slide.link" :allow-consult="true" :allow-none="true" />
            </el-form-item>
          </el-form>
        </div>
        <el-button :disabled="form.hero.items.length >= 5" @click="addHero">+ 添加首屏条目</el-button>
      </el-tab-pane>

      <el-tab-pane label="2. 核心产品卡片" name="services">
        <div class="tab-toolbar">
          <el-switch v-model="form.services.enabled" active-text="在前台启用该模块" />
          <div class="row-actions">
            <el-button type="primary" size="small" :disabled="form.services.groups.length >= 4" @click="addServiceGroup">
              + 添加产品卡片
            </el-button>
          </div>
        </div>
        <el-form label-width="140px">
          <el-form-item label="模块大标题">
            <el-input v-model="form.services.title" maxlength="40" show-word-limit placeholder="例如：核心产品" />
          </el-form-item>
        </el-form>

        <div v-for="(grp, gIdx) in form.services.groups" :key="grp.key ?? `grp-${gIdx}`" class="block-card">
          <div class="block-card__head">
            <strong>产品卡 #{{ gIdx + 1 }}：{{ grp.title || '未命名产品卡' }}</strong>
            <div class="row-actions">
              <el-button size="small" :disabled="gIdx === 0" @click="move(form.services.groups, gIdx, -1)">上移</el-button>
              <el-button size="small" :disabled="gIdx === form.services.groups.length - 1" @click="move(form.services.groups, gIdx, 1)">下移</el-button>
              <el-button size="small" type="danger" text @click="form.services.groups.splice(gIdx, 1)">删除卡片</el-button>
            </div>
          </div>

          <el-form label-width="140px">
            <el-form-item label="卡片标题" required>
              <el-input v-model="grp.title" maxlength="30" show-word-limit />
            </el-form-item>
            <el-form-item label="摘要说明" required>
              <el-input v-model="grp.description" type="textarea" :rows="2" maxlength="200" show-word-limit />
            </el-form-item>
            <el-form-item label="封面图片或视频">
              <div class="media-pick-row">
                <video
                  v-if="grp.imageMediaId && pickedMediaTypes[grp.imageMediaId] === 'VIDEO'"
                  :src="`/api/admin/media/${grp.imageMediaId}/file`"
                  muted
                  autoplay
                  loop
                  playsinline
                  class="thumb-preview"
                />
                <img v-else-if="grp.imageMediaId" :src="`/api/admin/media/${grp.imageMediaId}/file`" alt="卡片预览" class="thumb-preview" />
                <el-tag v-if="grp.imageMediaId" type="success">素材 #{{ grp.imageMediaId }}</el-tag>
                <span v-else class="muted">未选择素材，前台将显示暂无图片</span>
                <el-button size="small" @click="openMedia('ALL', (m) => (grp.imageMediaId = Number(m.id)))">
                  从素材中心选择图片/视频
                </el-button>
                <el-button v-if="grp.imageMediaId" size="small" link type="danger" @click="grp.imageMediaId = null">
                  清除
                </el-button>
              </div>
            </el-form-item>
            <el-form-item label="点击跳转项目">
              <LinkEditor
                v-model="grp.moreLink"
                :allow-none="false"
                :allow-consult="false"
                :allowed-types="['PAGE', 'EXTERNAL']"
                :allowed-pages="['SERVICE_SUPPLY_CHAIN','SERVICE_TOP_DESIGN','SERVICE_PAPERLESS','SERVICE_VISUAL','SERVICE_IOT_SENSING','SERVICE_IN_TRANSIT','SERVICE_DIGITIZATION','SERVICE_ENERGY','SERVICE_DATA_DECISION','PRODUCTS']"
              />
            </el-form-item>
          </el-form>
        </div>
      </el-tab-pane>

      <el-tab-pane label="3. 数字供应链轮播" name="features">
        <div class="tab-toolbar">
          <el-switch v-model="form.features.enabled" active-text="在前台启用该模块" />
          <div class="row-actions">
            <el-button size="small" link type="primary" @click="router.push('/pages/services')">
              编辑数字供应链专题 →
            </el-button>
            <el-button type="primary" size="small" :disabled="form.features.items.length >= 6" @click="addFeatureSlide">
              + 添加服务屏
            </el-button>
          </div>
        </div>
        <p class="tab-hint">
          对应首页第 3 屏浅灰底垂直切换轮播，与顶部数字供应链下拉菜单共同指向专题页面。
        </p>

        <div v-for="(feat, fIdx) in form.features.items" :key="feat.key ?? `feat-${fIdx}`" class="block-card">
          <div class="block-card__head">
            <strong>轮播第 {{ fIdx + 1 }} 屏：{{ feat.title || '未命名服务' }}</strong>
            <div class="row-actions">
              <el-button size="small" :disabled="fIdx === 0" @click="move(form.features.items, fIdx, -1)">上移</el-button>
              <el-button size="small" :disabled="fIdx === form.features.items.length - 1" @click="move(form.features.items, fIdx, 1)">下移</el-button>
              <el-button size="small" type="danger" text @click="form.features.items.splice(fIdx, 1)">删除</el-button>
            </div>
          </div>

          <el-form label-width="140px">
            <el-form-item label="服务标题" required>
              <el-input v-model="feat.title" maxlength="40" show-word-limit placeholder="如：打造数字供应链体系" />
            </el-form-item>
            <el-form-item label="服务介绍" required>
              <el-input v-model="feat.description" type="textarea" :rows="3" maxlength="300" show-word-limit />
            </el-form-item>
            <el-form-item label="按钮文案">
              <el-input v-model="feat.buttonText" maxlength="16" show-word-limit style="width: 220px" placeholder="默认：了解更多" />
            </el-form-item>
            <el-form-item label="右侧展示素材">
              <div class="media-pick-row">
                <video
                  v-if="(feat.imageUrl && isVideoMediaUrl(feat.imageUrl)) || (feat.imageMediaId && pickedMediaTypes[feat.imageMediaId] === 'VIDEO')"
                  :src="feat.imageMediaId ? `/api/admin/media/${feat.imageMediaId}/file` : adminMediaPreviewUrl(feat.imageUrl)"
                  muted
                  autoplay
                  loop
                  playsinline
                  class="thumb-preview"
                />
                <img
                  v-else-if="feat.imageMediaId || feat.imageUrl"
                  :src="feat.imageMediaId ? `/api/admin/media/${feat.imageMediaId}/file` : adminMediaPreviewUrl(feat.imageUrl)"
                  alt="服务配图预览"
                  class="thumb-preview"
                />
                <el-tag v-if="feat.imageMediaId" type="success">素材 #{{ feat.imageMediaId }}</el-tag>
                <span v-else class="muted">{{ feat.imageUrl ? '当前使用默认实景图' : '未选择素材，前台将显示暂无图片' }}</span>
                <el-button size="small" @click="openMedia('ALL', (m) => { feat.imageMediaId = Number(m.id); feat.imageUrl = pickedMediaPublicUrl(m) })">
                  从素材中心选择图片/视频
                </el-button>
                <el-button v-if="feat.imageMediaId || feat.imageUrl" size="small" link type="danger" @click="feat.imageMediaId = null; feat.imageUrl = ''">
                  清除素材
                </el-button>
              </div>
            </el-form-item>
            <el-form-item label="按钮跳转动作">
              <LinkEditor v-model="feat.link" :allow-consult="true" :allow-none="true" />
            </el-form-item>
          </el-form>
        </div>
        <el-empty v-if="form.features.items.length === 0" description="暂无自定义服务屏，可点击右上方按钮添加" />
      </el-tab-pane>

      <el-tab-pane label="4. 客户案例推荐" name="cases">
        <div class="tab-toolbar">
          <el-switch v-model="form.cases.enabled" active-text="在前台启用该模块" />
          <div class="row-actions">
            <el-button size="small" link type="primary" @click="router.push('/contents/cases')">管理客户案例库 →</el-button>
            <el-button size="small" link type="primary" @click="router.push('/settings/site?tab=customerStories')">配置案例页底部故事 →</el-button>
          </div>
        </div>
        <el-form label-width="140px">
          <el-form-item label="模块标题">
            <el-input v-model="form.cases.title" maxlength="40" show-word-limit />
          </el-form-item>
          <el-form-item label="精选案例">
            <ContentPicker v-model="form.cases.contentIds" content-type="CASE" :max="6" />
          </el-form-item>
        </el-form>
      </el-tab-pane>

      <el-tab-pane label="5. 客户标识墙" name="customers">
        <div class="tab-toolbar">
          <el-switch v-model="form.customers.enabled" active-text="在前台启用该模块" />
          <div class="row-actions">
            <el-button size="small" link type="primary" @click="router.push('/contents/customers')">管理客户标识 →</el-button>
          </div>
        </div>
        <p class="tab-hint">
          所有已发布的客户标识都会按排序权重在首页自动完整展示；在下方勾选条目可优先置顶排序。
        </p>
        <el-form label-width="140px">
          <el-form-item label="模块标题">
            <el-input v-model="form.customers.title" maxlength="40" show-word-limit />
          </el-form-item>
          <el-form-item label="横向流动滚动">
            <el-switch v-model="form.customers.marqueeEnabled" active-text="开启流动" inactive-text="静态平铺" />
            <span class="muted" style="margin-left: 12px">开启后首页客户标识将横向无缝循环流动，鼠标悬停自动暂停；关闭则居中平铺展示全部</span>
          </el-form-item>
          <el-form-item v-if="form.customers.marqueeEnabled" label="流动速率">
            <div style="width: 100%">
              <div style="display: flex; align-items: center; gap: 14px; width: 100%; max-width: 480px">
                <el-slider v-model="form.customers.marqueeSpeed" :min="1" :max="10" :step="1" show-input style="flex: 1" />
              </div>
              <div class="muted" style="margin-top: 4px">数值越大滚动越快（1 极慢 · 5 适中 · 10 极快），右侧预览实时生效</div>
            </div>
          </el-form-item>
          <el-form-item label="优先置顶标识">
            <ContentPicker v-model="form.customers.contentIds" content-type="CUSTOMER" :max="30" />
          </el-form-item>
        </el-form>
      </el-tab-pane>

      <el-tab-pane label="6. 最新动态推荐" name="news">
        <div class="tab-toolbar">
          <el-switch v-model="form.news.enabled" active-text="在前台启用该模块" />
          <div class="row-actions">
            <el-button size="small" link type="primary" @click="router.push('/contents/news')">管理新闻列表 →</el-button>
            <el-button size="small" link type="primary" @click="router.push('/pages/about?tab=news')">关于我们新闻页签 →</el-button>
          </div>
        </div>
        <el-form label-width="140px">
          <el-form-item label="模块标题">
            <el-input v-model="form.news.title" maxlength="40" show-word-limit />
          </el-form-item>
          <el-form-item label="展示模式">
            <el-radio-group v-model="form.news.mode">
              <el-radio value="SELECTED">人工精选推荐</el-radio>
              <el-radio value="LATEST">自动同步最新</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="展示条数">
            <el-input-number v-model="form.news.limit" :min="1" :max="6" />
          </el-form-item>
          <el-form-item v-if="form.news.mode === 'SELECTED'" label="精选新闻稿件">
            <ContentPicker v-model="form.news.contentIds" content-type="NEWS" :max="6" />
          </el-form-item>
        </el-form>
      </el-tab-pane>
    </el-tabs>

    <MediaPicker v-model="pickerOpen" :kind="pickerKind" @select="onMediaPicked" />
  </ConfigPanel>
</template>

<style scoped>
.tab-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
  flex-wrap: wrap;
}

.tab-hint {
  font-size: 12.5px;
  color: var(--a-text-muted);
  margin: 0 0 14px;
}

.block-card {
  border: 1px solid var(--a-border);
  border-radius: 10px;
  padding: 16px;
  margin-bottom: 14px;
  background: #fafbfe;
}

.block-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.row-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.media-pick-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.thumb-preview {
  width: 72px;
  height: 44px;
  object-fit: cover;
  border-radius: 6px;
  border: 1px solid var(--a-border);
  background: #ffffff;
}

.muted {
  font-size: 12px;
  color: var(--a-text-muted);
}
</style>
