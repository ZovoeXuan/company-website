<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import ScaledPreviewFrame from '@/components/ScaledPreviewFrame.vue'
import { getConfig, publishConfig, type ConfigKey, type ConfigView } from '@/api/site'
import { getContent, publishContent, type ContentView } from '@/api/content'
import { notifyPublicSitePublished } from '@/composables/useConfig'
import { SERVICE_PAGE_META } from '@/data/servicePageDefaults'
import { useAuth } from '@/stores/auth'
import { formatApiError } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const { current } = useAuth()
const isAdmin = computed(() => current.value?.role === 'ADMIN')

interface CorePageItem {
  path: string
  label: string
  configKey: ConfigKey
  editPath: string
}

const CORE_PAGES: CorePageItem[] = [
  { path: '/', label: '官网首页', configKey: 'HOME', editPath: '/home' },
  { path: '/about', label: '关于我们', configKey: 'ABOUT', editPath: '/pages/about' },
  { path: '/cases', label: '客户案例', configKey: 'SITE', editPath: '/contents/cases' },
  { path: '/news', label: '新闻中心', configKey: 'SITE', editPath: '/contents/news' },
  { path: '/products', label: '产品中心', configKey: 'SITE', editPath: '/contents/products' },
  { path: '/contact', label: '联系我们', configKey: 'CONTACT', editPath: '/pages/contact' },
  { path: '/privacy', label: '隐私说明', configKey: 'PRIVACY', editPath: '/pages/privacy' },
]

interface QuickEditItem {
  label: string
  path: string
}

const CONFIG_KEYS: ConfigKey[] = ['SITE', 'NAVIGATION', 'HOME', 'ABOUT', 'CONTACT', 'PRIVACY']

const isContentPreview = computed(() => Boolean(route.params.id))
const contentId = computed(() => String(route.params.id || ''))
const contentSlug = computed(() => String(route.params.slug || 'products'))

function resolveInitialPath(): string {
  if (isContentPreview.value) {
    if (contentSlug.value === 'products') return '/products'
    return `/${contentSlug.value}/${encodeURIComponent(contentId.value)}`
  }
  const qPath = typeof route.query.path === 'string' ? route.query.path.trim() : ''
  return qPath.startsWith('/') ? qPath : '/'
}

const activePath = ref<string>(resolveInitialPath())
const previewMode = ref<'draft' | 'live'>('draft')
const viewport = ref<'auto' | 'desktop' | 'tablet' | 'mobile'>('auto')
const railOpen = ref(true)
const iframeNonce = ref(Date.now())
const iframeLoading = ref(true)
const loadingMeta = ref(false)
const publishing = ref(false)

const configs = ref<Partial<Record<ConfigKey, ConfigView<any>>>>({})
const contentMeta = ref<ContentView | null>(null)
const previewFrameRef = ref<InstanceType<typeof ScaledPreviewFrame> | null>(null)

const webOrigin = computed(() => {
  if (typeof window === 'undefined') return ''
  return import.meta.env.DEV
    ? `${window.location.protocol}//${window.location.hostname}:5173`
    : window.location.origin
})

const iframeSrc = computed(() => {
  const path = activePath.value.startsWith('/') ? activePath.value : `/${activePath.value}`
  return `${webOrigin.value}${path}?preview=${previewMode.value}&_t=${iframeNonce.value}`
})

const externalOpenUrl = computed(() => {
  const path = activePath.value.startsWith('/') ? activePath.value : `/${activePath.value}`
  return `${webOrigin.value}${path}?preview=${previewMode.value}`
})

const targetConfigKey = computed<ConfigKey>(() => {
  if (activePath.value === '/' || activePath.value === '') return 'HOME'
  if (activePath.value.startsWith('/about')) return 'ABOUT'
  if (activePath.value.startsWith('/contact')) return 'CONTACT'
  if (activePath.value.startsWith('/privacy')) return 'PRIVACY'
  return 'SITE'
})

const activeConfigView = computed(() => configs.value[targetConfigKey.value] ?? null)

const isContentDetailPath = computed(() =>
  /^\/(products|cases|news)\/[^/]+$/.test(activePath.value),
)

const activeStatusInfo = computed(() => {
  if ((isContentPreview.value || isContentDetailPath.value) && contentMeta.value) {
    const c = contentMeta.value
    const label =
      c.status === 'PUBLISHED'
        ? c.hasUnpublishedChanges
          ? '已发布 有草稿修改'
          : '已发布 与线上一致'
        : c.status === 'OFFLINE'
          ? '已下线'
          : '未发布草稿'
    const type: 'success' | 'warning' | 'info' =
      c.status === 'PUBLISHED' && !c.hasUnpublishedChanges
        ? 'success'
        : c.status === 'PUBLISHED'
          ? 'warning'
          : 'info'
    return {
      moduleName: c.title || '内容详情',
      label,
      type,
      versionText: `v${c.draftVersion} / ${c.publishedVersion ? `v${c.publishedVersion}` : '未发布'}`,
    }
  }
  const cfg = activeConfigView.value
  const keyNameMap: Record<ConfigKey, string> = {
    HOME: '首页',
    ABOUT: '关于我们',
    CONTACT: '联系我们',
    PRIVACY: '隐私说明',
    SITE: '全站设置',
    NAVIGATION: '导航菜单',
  }
  if (!cfg) {
    return { moduleName: keyNameMap[targetConfigKey.value], label: '加载中', type: 'info' as const, versionText: '-' }
  }
  const label =
    cfg.status === 'PUBLISHED'
      ? cfg.hasUnpublishedChanges
        ? '已发布 有草稿修改'
        : '已发布 与线上一致'
      : '未发布草稿'
  const type: 'success' | 'warning' | 'info' =
    cfg.status === 'PUBLISHED' && !cfg.hasUnpublishedChanges
      ? 'success'
      : cfg.status === 'PUBLISHED'
        ? 'warning'
        : 'info'
  return {
    moduleName: keyNameMap[targetConfigKey.value],
    label,
    type,
    versionText: `v${cfg.draftVersion} / ${cfg.publishedVersion ? `v${cfg.publishedVersion}` : '未发布'}`,
  }
})

const currentEditPath = computed(() => {
  if (isContentPreview.value) {
    return `/contents/${contentSlug.value}/${encodeURIComponent(contentId.value)}/edit`
  }
  const detailMatch = activePath.value.match(/^\/(products|cases|news)\/([^/]+)$/)
  if (detailMatch && /^\d+$/.test(detailMatch[2]!)) {
    return `/contents/${detailMatch[1]}/${encodeURIComponent(detailMatch[2]!)}/edit`
  }
  if (activePath.value.startsWith('/services/')) return '/pages/services'
  const core = CORE_PAGES.find((p) => p.path === activePath.value)
  return core?.editPath || '/home'
})

const quickEditLinks = computed<QuickEditItem[]>(() => {
  if (activePath.value === '/' || activePath.value === '') {
    return [
      { label: '1. 首屏轮播焦点图', path: '/home?tab=hero' },
      { label: '2. 核心产品卡片', path: '/home?tab=services' },
      { label: '3. 核心服务轮播', path: '/home?tab=features' },
      { label: '4. 标杆案例推荐', path: '/home?tab=cases' },
      { label: '5. 合作客户标识', path: '/home?tab=customers' },
      { label: '6. 新闻中心推荐', path: '/home?tab=news' },
      { label: '顶栏导航与下拉菜单', path: '/settings/navigation' },
      { label: '全站 Logo / 页脚 / 备案', path: '/settings/site' },
    ]
  }
  if (activePath.value.startsWith('/about')) {
    return [
      { label: '1. 品牌与核心数值', path: '/pages/about?tab=basic' },
      { label: '2. 发展历程时间轴', path: '/pages/about?tab=milestones' },
      { label: '3. 荣誉与资质证书', path: '/pages/about?tab=qualifications' },
      { label: '4. 分支机构与地图', path: '/pages/about?tab=offices' },
      { label: '5. 新闻资讯联动', path: '/pages/about?tab=news' },
      { label: '6. 招贤纳士与岗位', path: '/pages/about?tab=recruit' },
    ]
  }
  if (activePath.value.startsWith('/services/')) {
    const svcSlug = activePath.value.replace('/services/', '').split('?')[0] || ''
    return [
      {
        label: '编辑当前数字供应链专题页',
        path: svcSlug ? `/pages/services?slug=${encodeURIComponent(svcSlug)}` : '/pages/services',
      },
      { label: '编辑数字供应链下拉菜单', path: '/settings/navigation?tab=mega' },
      { label: '编辑首页核心服务轮播', path: '/home?tab=features' },
    ]
  }
  if (activePath.value.startsWith('/cases')) {
    return [
      { label: '管理客户案例列表', path: '/contents/cases' },
      { label: '管理案例行业分类', path: '/contents/categories?type=CASE' },
      { label: '配置页面底部「客户成功故事」', path: '/settings/site?tab=customerStories' },
      { label: '修改案例页首屏横幅', path: '/settings/site?tab=pageHeroes' },
    ]
  }
  if (activePath.value.startsWith('/news')) {
    return [
      { label: '管理新闻动态列表', path: '/contents/news' },
      { label: '管理新闻栏目分类', path: '/contents/categories?type=NEWS' },
      { label: '修改新闻页首屏横幅', path: '/settings/site?tab=pageHeroes' },
    ]
  }
  if (activePath.value.startsWith('/products')) {
    return [
      { label: '管理核心产品列表', path: '/contents/products' },
      { label: '修改产品页首屏横幅', path: '/settings/site?tab=pageHeroes' },
    ]
  }
  if (activePath.value.startsWith('/contact')) {
    return [
      { label: '编辑联系我们与留资开关', path: '/pages/contact' },
      { label: '管理客户咨询线索', path: '/leads' },
    ]
  }
  if (activePath.value.startsWith('/privacy')) {
    return [{ label: '编辑隐私说明正文', path: '/pages/privacy' }]
  }
  return [{ label: '全站设置与页脚', path: '/settings/site' }]
})

const customServiceSlugs = computed(() => {
  const sp = configs.value.SITE?.draft?.servicePages
  if (!sp || typeof sp !== 'object') return new Set<string>()
  return new Set(Object.keys(sp))
})

interface HealthIssue {
  module: string
  message: string
  actionPath: string
}

const healthIssues = computed<HealthIssue[]>(() => {
  const list: HealthIssue[] = []
  const siteCfg = configs.value.SITE?.draft
  const navCfg = configs.value.NAVIGATION?.draft
  const homeCfg = configs.value.HOME?.draft
  const contactCfg = configs.value.CONTACT?.draft
  const privacyView = configs.value.PRIVACY

  if (!siteCfg?.siteName?.trim()) {
    list.push({ module: '全站设置', message: '尚未填写站点名称', actionPath: '/settings/site' })
  }
  if (!Array.isArray(navCfg?.items) || navCfg.items.length === 0) {
    list.push({ module: '导航配置', message: '尚未配置顶部主导航', actionPath: '/settings/navigation' })
  }
  if (!Array.isArray(homeCfg?.hero?.items) || homeCfg.hero.items.length === 0) {
    list.push({ module: '首页管理', message: '首页尚未配置有效首屏条目', actionPath: '/home?tab=hero' })
  }
  if (contactCfg?.formEnabled && privacyView?.status !== 'PUBLISHED') {
    list.push({ module: '隐私说明', message: '开启留资前需先发布隐私说明', actionPath: '/pages/privacy' })
  }
  return list
})

async function loadMeta() {
  loadingMeta.value = true
  try {
    const cfgResults = await Promise.all(CONFIG_KEYS.map((k) => getConfig<any>(k).catch(() => null)))
    const nextMap: Partial<Record<ConfigKey, ConfigView<any>>> = {}
    CONFIG_KEYS.forEach((k, idx) => {
      if (cfgResults[idx]) nextMap[k] = cfgResults[idx]!
    })
    configs.value = nextMap

    const detailMatch = activePath.value.match(/^\/(products|cases|news)\/([^/]+)$/)
    const targetId = isContentPreview.value
      ? contentId.value
      : detailMatch && /^\d+$/.test(detailMatch[2]!)
        ? detailMatch[2]!
        : ''
    if (targetId) {
      const res = await getContent(targetId).catch(() => null)
      contentMeta.value = res?.content ?? null
    } else {
      contentMeta.value = null
    }
  } finally {
    loadingMeta.value = false
  }
}

function selectPage(path: string) {
  if (activePath.value === path) {
    refreshCanvas()
    return
  }
  activePath.value = path
  iframeLoading.value = true
  iframeNonce.value = Date.now()
  if (isContentPreview.value) {
    void router.replace({ path: '/preview/home', query: path === '/' ? undefined : { path } })
  }
}

function refreshCanvas() {
  iframeLoading.value = true
  iframeNonce.value = Date.now()
  void loadMeta()
}

async function handlePublishCurrent() {
  if (!isAdmin.value) return
  try {
    await ElMessageBox.confirm(
      `确认发布「${activeStatusInfo.value.moduleName}」的最新草稿至公开官网？`,
      '确认发布',
      {
        confirmButtonText: '确认发布',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )
  } catch {
    return
  }

  publishing.value = true
  try {
    if ((isContentPreview.value || isContentDetailPath.value) && contentMeta.value) {
      await publishContent(
        contentMeta.value.id,
        contentMeta.value.lockVersion,
        contentMeta.value.draftVersion,
      )
      notifyPublicSitePublished('CONTENT')
      ElMessage.success(`内容「${contentMeta.value.title}」已发布上线`)
    } else {
      const cfg = activeConfigView.value
      if (!cfg) return
      await publishConfig(targetConfigKey.value, cfg.lockVersion, cfg.draftVersion)
      notifyPublicSitePublished(targetConfigKey.value)
      ElMessage.success(`模块「${targetConfigKey.value}」已发布上线`)
    }
    refreshCanvas()
  } catch (error) {
    ElMessage.error(formatApiError(error, '发布失败'))
  } finally {
    publishing.value = false
  }
}

function handleStudioMessage(event: MessageEvent) {
  const win = previewFrameRef.value?.getContentWindow()
  if (win && event.source !== win) return
  if (event.data?.type === 'cms-preview:route' && typeof event.data.path === 'string') {
    const nextPath = event.data.path.trim()
    if (nextPath && nextPath.startsWith('/') && nextPath !== activePath.value) {
      activePath.value = nextPath
    }
  }
}

watch(
  () => [route.params.id, route.params.slug, route.query.path],
  () => {
    const nextPath = resolveInitialPath()
    if (nextPath !== activePath.value) {
      activePath.value = nextPath
      iframeLoading.value = true
      iframeNonce.value = Date.now()
    }
    void loadMeta()
  },
)

watch(activePath, () => {
  void loadMeta()
})

watch(previewMode, () => {
  iframeLoading.value = true
  iframeNonce.value = Date.now()
})

onMounted(async () => {
  window.addEventListener('message', handleStudioMessage)
  await loadMeta()
})

onBeforeUnmount(() => {
  window.removeEventListener('message', handleStudioMessage)
})
</script>

<template>
  <div class="studio-shell">
    <!-- 顶部实景预演控制条 -->
    <header class="studio-bar">
      <div class="studio-bar__left">
        <el-button size="small" @click="router.push('/dashboard')">← 返回后台</el-button>
        <button
          type="button"
          class="rail-toggle-btn"
          :title="railOpen ? '收起页面目录' : '展开页面目录'"
          @click="railOpen = !railOpen"
        >
          {{ railOpen ? '隐藏目录' : '展开目录' }}
        </button>
        <span class="studio-badge">1:1 实景预演工作台</span>
        <div class="studio-status">
          <span class="studio-status__mod">{{ activeStatusInfo.moduleName }}</span>
          <el-tag size="small" :type="activeStatusInfo.type">{{ activeStatusInfo.label }}</el-tag>
          <span class="studio-status__ver">{{ activeStatusInfo.versionText }}</span>
        </div>
      </div>

      <div class="studio-bar__center">
        <el-radio-group v-model="previewMode" size="small">
          <el-radio-button value="draft">草稿预演</el-radio-button>
          <el-radio-button value="live">线上对比</el-radio-button>
        </el-radio-group>

        <el-radio-group v-model="viewport" size="small">
          <el-radio-button value="auto">铺满自适应</el-radio-button>
          <el-radio-button value="desktop">桌面 1440px</el-radio-button>
          <el-radio-button value="tablet">平板 820px</el-radio-button>
          <el-radio-button value="mobile">手机 390px</el-radio-button>
        </el-radio-group>
      </div>

      <div class="studio-bar__right">
        <el-button size="small" :loading="loadingMeta" @click="refreshCanvas">刷新画布</el-button>
        <el-button size="small" type="primary" plain @click="router.push(currentEditPath)">
          编辑当前页
        </el-button>
        <a :href="externalOpenUrl" target="_blank" rel="noopener noreferrer" class="ext-open-btn">
          新窗口打开 ↗
        </a>
        <el-button
          v-if="isAdmin"
          size="small"
          type="success"
          :loading="publishing"
          @click="handlePublishCurrent"
        >
          发布当前模块
        </el-button>
      </div>
    </header>

    <div class="studio-body">
      <!-- 左侧页面地图 + 当前页快捷编辑 -->
      <aside v-show="railOpen" class="studio-rail">
        <div v-if="healthIssues.length > 0" class="rail-alert-box">
          <div class="rail-alert-title">待完善项 {{ healthIssues.length }}</div>
          <button
            v-for="(issue, idx) in healthIssues"
            :key="idx"
            type="button"
            class="rail-alert-item"
            @click="router.push(issue.actionPath)"
          >
            <strong>{{ issue.module }}：</strong>{{ issue.message }} →
          </button>
        </div>

        <div class="rail-section">
          <div class="rail-title">核心页面实景切换</div>
          <button
            v-for="item in CORE_PAGES"
            :key="item.path"
            type="button"
            class="rail-link"
            :class="{ 'is-active': activePath === item.path }"
            @click="selectPage(item.path)"
          >
            <span>{{ item.label }}</span>
            <span
              v-if="configs[item.configKey]"
              class="status-dot"
              :class="
                configs[item.configKey]?.status === 'PUBLISHED'
                  ? configs[item.configKey]?.hasUnpublishedChanges
                    ? 'dot-warn'
                    : 'dot-ok'
                  : 'dot-draft'
              "
              :title="
                configs[item.configKey]?.hasUnpublishedChanges
                  ? '有未发布草稿修改'
                  : configs[item.configKey]?.status === 'PUBLISHED'
                    ? '已发布'
                    : '未发布'
              "
            ></span>
          </button>
        </div>

        <div class="rail-section">
          <div class="rail-title">数字供应链展示页</div>
          <button
            v-for="svc in SERVICE_PAGE_META"
            :key="svc.slug"
            type="button"
            class="rail-link"
            :class="{ 'is-active': activePath === `/services/${svc.slug}` }"
            @click="selectPage(`/services/${svc.slug}`)"
          >
            <span class="rail-link__text">{{ svc.title }}</span>
            <span v-if="customServiceSlugs.has(svc.slug)" class="mini-badge">已自定义</span>
          </button>
        </div>

        <div class="rail-section">
          <div class="rail-title">当前页直达编辑</div>
          <button
            v-for="q in quickEditLinks"
            :key="q.path"
            type="button"
            class="rail-edit-btn"
            @click="router.push(q.path)"
          >
            <span>{{ q.label }}</span>
            <span class="rail-edit-arrow">编辑 →</span>
          </button>
        </div>
      </aside>

      <!-- 右侧真实官网 iframe 预演舞台 -->
      <main class="studio-stage" :class="`viewport-${viewport}`">
        <div v-if="iframeLoading" class="iframe-loading">正在渲染真实官网页面...</div>
        <ScaledPreviewFrame
          ref="previewFrameRef"
          :src="iframeSrc"
          :viewport="viewport"
          :expand-to-document-height="false"
          title="官网实景预演画布"
          @load="iframeLoading = false"
        />
      </main>
    </div>
  </div>
</template>

<style scoped>
.studio-shell {
  height: 100vh;
  display: flex;
  flex-direction: column;
  background: #e2e8f0;
  overflow: hidden;
}

.studio-bar {
  flex: none;
  min-height: 54px;
  background: #0b1120;
  color: #f8fafc;
  padding: 8px 16px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  border-bottom: 1px solid rgba(255, 255, 255, 0.12);
}

.studio-bar__left,
.studio-bar__center,
.studio-bar__right {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.rail-toggle-btn {
  border: 1px solid rgba(255, 255, 255, 0.22);
  background: rgba(255, 255, 255, 0.08);
  color: #e2e8f0;
  font-size: 12px;
  padding: 4px 10px;
  border-radius: 6px;
  cursor: pointer;
}

.rail-toggle-btn:hover {
  background: rgba(255, 255, 255, 0.16);
}

.studio-badge {
  background: #f59e0b;
  color: #0b1120;
  font-size: 12px;
  font-weight: 700;
  padding: 2px 10px;
  border-radius: 999px;
}

.studio-status {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 12.5px;
}

.studio-status__mod {
  font-weight: 600;
  color: #f1f5f9;
  max-width: 180px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.studio-status__ver {
  color: #94a3b8;
  font-size: 12px;
}

.ext-open-btn {
  display: inline-flex;
  align-items: center;
  padding: 5px 11px;
  border-radius: 6px;
  border: 1px solid rgba(255, 255, 255, 0.22);
  color: #e2e8f0;
  text-decoration: none;
  font-size: 12px;
}

.ext-open-btn:hover {
  border-color: #60a5fa;
  color: #ffffff;
}

.studio-body {
  flex: 1;
  min-height: 0;
  display: flex;
}

.studio-rail {
  width: 268px;
  flex: none;
  background: #ffffff;
  border-right: 1px solid #cbd5e1;
  overflow-y: auto;
  padding: 14px 12px 24px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.rail-alert-box {
  background: #fffbeb;
  border: 1px solid #fde68a;
  border-radius: 8px;
  padding: 10px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.rail-alert-title {
  font-size: 12px;
  font-weight: 700;
  color: #92400e;
}

.rail-alert-item {
  border: none;
  background: #ffffff;
  border-radius: 6px;
  padding: 6px 8px;
  text-align: left;
  font-size: 12px;
  color: #92400e;
  cursor: pointer;
}

.rail-alert-item:hover {
  background: #fef3c7;
}

.rail-section {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.rail-title {
  font-size: 11.5px;
  font-weight: 700;
  color: #64748b;
  padding: 0 8px 4px;
  text-transform: uppercase;
}

.rail-link {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 7px 10px;
  border: none;
  border-radius: 7px;
  background: transparent;
  color: #1e293b;
  font-size: 13px;
  cursor: pointer;
  text-align: left;
}

.rail-link:hover {
  background: #f1f5f9;
}

.rail-link.is-active {
  background: #eff6ff;
  color: #1d4ed8;
  font-weight: 600;
}

.rail-link__text {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.status-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex: none;
}

.dot-ok {
  background: #10b981;
}

.dot-warn {
  background: #f59e0b;
}

.dot-draft {
  background: #94a3b8;
}

.mini-badge {
  font-size: 10.5px;
  padding: 1px 6px;
  border-radius: 4px;
  background: #dbeafe;
  color: #1d4ed8;
  flex: none;
}

.rail-edit-btn {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  padding: 7px 10px;
  border: 1px solid #e2e8f0;
  border-radius: 7px;
  background: #f8fafc;
  color: #334155;
  font-size: 12.5px;
  cursor: pointer;
  text-align: left;
}

.rail-edit-btn:hover {
  border-color: #2563eb;
  color: #1d4ed8;
  background: #eff6ff;
}

.rail-edit-arrow {
  font-size: 11.5px;
  color: #2563eb;
  flex: none;
}

.studio-stage {
  position: relative;
  flex: 1;
  min-width: 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  padding: 0;
  overflow: hidden;
  background: #cbd5e1;
}

.iframe-loading {
  position: absolute;
  inset: 37px 0 0 0;
  z-index: 12;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(255, 255, 255, 0.85);
  color: #475569;
  font-size: 14px;
  font-weight: 500;
  pointer-events: none;
}
</style>
