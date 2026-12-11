<script setup lang="ts">
import ScaledPreviewFrame from './ScaledPreviewFrame.vue'
import RevisionHistoryDrawer from './RevisionHistoryDrawer.vue'
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getConfig, type ConfigKey } from '@/api/site'
import { discardConfigDraft } from '@/api/revisions'
import { useAuth } from '@/stores/auth'
import { formatApiError } from '@/utils/format'

const props = defineProps<{
  title: string
  configKey?: ConfigKey | string
  lockVersion?: number
  status?: string
  draftVersion?: number
  publishedVersion?: number | null
  hasUnpublishedChanges?: boolean
  loading?: boolean
  saving?: boolean
  publishing?: boolean
  loadError?: string
  previewPath?: string
  livePreviewPath?: string
  livePreviewData?: {
    scope: string
    slug?: string
    payload: unknown
  } | null
}>()

const emit = defineEmits<{ save: []; publish: []; retry: [] }>()
const route = useRoute()
const { current } = useAuth()
const isAdmin = computed(() => current.value?.role === 'ADMIN')

const revisionDrawerOpen = ref(false)
const discardingDraft = ref(false)

const resolvedConfigKey = computed<ConfigKey | ''>(() => {
  if (props.configKey && props.configKey.trim()) {
    return props.configKey.trim().toUpperCase() as ConfigKey
  }
  const p = route.path
  if (p.startsWith('/home')) return 'HOME'
  if (p.startsWith('/pages/about')) return 'ABOUT'
  if (p.startsWith('/pages/contact')) return 'CONTACT'
  if (p.startsWith('/pages/privacy')) return 'PRIVACY'
  if (p.startsWith('/pages/services')) return 'SITE'
  if (p.startsWith('/settings/site')) return 'SITE'
  if (p.startsWith('/settings/navigation')) return 'NAVIGATION'
  return ''
})

const canDiscardDraft = computed(
  () => Boolean(resolvedConfigKey.value && props.hasUnpublishedChanges && props.publishedVersion != null),
)

const splitPreviewOpen = ref(false)
const previewViewport = ref<'desktop' | 'mobile'>('desktop')
const iframeSeed = ref(Date.now())
const previewIframeRef = ref<InstanceType<typeof ScaledPreviewFrame> | null>(null)
let livePushRaf: number | null = null

const webOrigin = computed(() => {
  if (typeof window === 'undefined') return ''
  return import.meta.env.DEV
    ? `${window.location.protocol}//${window.location.hostname}:5173`
    : window.location.origin
})

const resolvedTargetWebPath = computed(() => {
  if (props.livePreviewPath && props.livePreviewPath.startsWith('/')) {
    return props.livePreviewPath
  }
  if (props.previewPath && props.previewPath.startsWith('/preview/home?path=')) {
    const q = props.previewPath.split('?path=')[1]
    return q ? decodeURIComponent(q) : '/'
  }
  return '/'
})

const liveIframeSrc = computed(() => {
  const raw = resolvedTargetWebPath.value
  const sep = raw.includes('?') ? '&' : '?'
  return `${webOrigin.value}${raw}${sep}preview=draft&_t=${iframeSeed.value}`
})

function reloadIframe() {
  iframeSeed.value = Date.now()
}

async function handleDiscardDraft() {
  const key = resolvedConfigKey.value
  if (!key || props.publishedVersion == null) return
  try {
    await ElMessageBox.confirm(
      `确认放弃当前未发布草稿，并还原为线上 v${props.publishedVersion} 版本？`,
      '放弃草稿',
      {
        confirmButtonText: '确认放弃',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )
  } catch {
    return
  }

  discardingDraft.value = true
  try {
    let lockVer = props.lockVersion
    if (typeof lockVer !== 'number') {
      const latest = await getConfig(key)
      lockVer = latest.lockVersion
    }
    await discardConfigDraft(key, lockVer)
    ElMessage.success(`已放弃未发布草稿，并还原为线上 v${props.publishedVersion} 版本`)
    notifyIframeRefresh()
    emit('retry')
  } catch (error) {
    ElMessage.error(formatApiError(error, '放弃草稿失败'))
  } finally {
    discardingDraft.value = false
  }
}

function onRevisionRestored() {
  notifyIframeRefresh()
  emit('retry')
}

function pushLiveState() {
  if (!splitPreviewOpen.value || !props.livePreviewData) return
  try {
    const cloned = JSON.parse(JSON.stringify(props.livePreviewData))
    previewIframeRef.value?.postMessage(
      {
        type: 'CMS_LIVE_PREVIEW_STATE',
        scope: cloned.scope,
        slug: cloned.slug,
        payload: cloned.payload,
      },
      '*',
    )
  } catch {
    // 忽略跨域沙箱异常
  }
}

function scheduleLivePush() {
  if (!splitPreviewOpen.value || !props.livePreviewData) return
  if (livePushRaf !== null) {
    window.cancelAnimationFrame(livePushRaf)
  }
  livePushRaf = window.requestAnimationFrame(() => {
    livePushRaf = null
    pushLiveState()
  })
}

function onPreviewFrameLoad() {
  pushLiveState()
  scheduleLivePush()
}

function notifyIframeRefresh() {
  if (!splitPreviewOpen.value) return
  previewIframeRef.value?.postMessage({ type: 'CMS_REFRESH_PREVIEW' }, '*')
}

watch(
  () => resolvedTargetWebPath.value,
  () => {
    if (splitPreviewOpen.value) {
      iframeSeed.value = Date.now()
    }
  },
)

watch(
  () => props.livePreviewData,
  () => {
    scheduleLivePush()
  },
  { deep: true },
)

watch(splitPreviewOpen, (open) => {
  if (open) {
    scheduleLivePush()
  }
})

function onAdminConfigChanged() {
  notifyIframeRefresh()
}

function onWindowMessage(event: MessageEvent) {
  if (!splitPreviewOpen.value) return
  if (!event.data || typeof event.data !== 'object') return
  const win = previewIframeRef.value?.getContentWindow()
  if (win && event.source !== win) return
  if (event.data.type === 'cms-preview:ready' || event.data.type === 'cms-preview:route') {
    pushLiveState()
  }
}

onMounted(() => {
  window.addEventListener('admin_config_changed', onAdminConfigChanged)
  window.addEventListener('message', onWindowMessage)
})

onUnmounted(() => {
  if (livePushRaf !== null) window.cancelAnimationFrame(livePushRaf)
  window.removeEventListener('admin_config_changed', onAdminConfigChanged)
  window.removeEventListener('message', onWindowMessage)
})
</script>

<template>
  <div v-loading="loading" class="shell" :class="{ 'is-split-preview': splitPreviewOpen }">
    <el-card shadow="never" class="main editor-pane">
      <template #header>
        <div class="head">
          <div class="head__left">
            <span class="head__title">{{ title }}</span>
            <el-tag size="small" :type="status === 'PUBLISHED' ? 'success' : 'info'">
              {{ status === 'PUBLISHED' ? `线上 v${publishedVersion ?? '-'}` : '未发布' }}
            </el-tag>
            <el-tag v-if="hasUnpublishedChanges" size="small" type="warning">
              草稿 v{{ draftVersion ?? '-' }} 待发布
            </el-tag>
          </div>
          <div class="head__actions">
            <slot name="header-actions" />
            <el-button
              v-if="livePreviewPath || previewPath"
              size="small"
              :type="splitPreviewOpen ? 'primary' : 'default'"
              plain
              @click="splitPreviewOpen = !splitPreviewOpen"
            >
              {{ splitPreviewOpen ? '关闭同屏实景预览' : '同屏实景预览' }}
            </el-button>
            <template v-if="splitPreviewOpen">
              <el-button
                v-if="resolvedConfigKey"
                size="small"
                :disabled="Boolean(loadError)"
                @click="revisionDrawerOpen = true"
              >
                历史版本
              </el-button>
              <el-button
                v-if="canDiscardDraft"
                size="small"
                type="warning"
                plain
                :disabled="Boolean(loadError)"
                :loading="discardingDraft"
                @click="handleDiscardDraft"
              >
                放弃草稿
              </el-button>
              <el-button
                size="small"
                type="primary"
                :disabled="Boolean(loadError)"
                :loading="saving"
                @click="emit('save')"
              >
                保存草稿
              </el-button>
              <el-button
                v-if="isAdmin"
                size="small"
                type="success"
                :disabled="Boolean(loadError)"
                :loading="publishing"
                @click="emit('publish')"
              >
                发布上线
              </el-button>
            </template>
          </div>
        </div>
      </template>

      <el-alert
        v-if="loadError"
        :title="loadError"
        type="error"
        show-icon
        :closable="false"
        class="load-err"
      >
        <template #default>
          <el-button size="small" type="danger" plain style="margin-top: 8px" @click="emit('retry')">
            重新加载
          </el-button>
        </template>
      </el-alert>

      <slot v-else />
    </el-card>

    <!-- 同屏实景预览栏（开启时替代右侧窄栏，呈现 1:1 实时草稿官网界面） -->
    <aside v-if="splitPreviewOpen" class="live-pane">
      <div class="live-pane__bar">
        <div class="live-pane__title">
          <span class="live-dot"></span>
          <strong>实时草稿实景</strong>
          <code>{{ resolvedTargetWebPath }}</code>
        </div>
        <div class="live-pane__controls">
          <el-radio-group v-model="previewViewport" size="small">
            <el-radio-button value="desktop">桌面</el-radio-button>
            <el-radio-button value="mobile">手机</el-radio-button>
          </el-radio-group>
          <el-button size="small" @click="reloadIframe">刷新</el-button>
        </div>
      </div>

      <div class="live-pane__body">
        <ScaledPreviewFrame
          ref="previewIframeRef"
          :src="liveIframeSrc"
          :viewport="previewViewport"
          :expand-to-document-height="false"
          title="同屏实景草稿预览"
          @load="onPreviewFrameLoad"
        />
        <p class="live-pane__foot">实时同步左侧修改（未保存亦立即生效）· 发布上线前不影响正式前台</p>
      </div>
    </aside>

    <aside v-else class="side">
      <el-card shadow="never">
        <template #header>发布状态与实时预览</template>
        <div class="status">
          <p class="row">
            <span>发布状态</span>
            <el-tag size="small" :type="status === 'PUBLISHED' ? 'success' : 'info'">
              {{ status === 'PUBLISHED' ? '已发布' : '未发布' }}
            </el-tag>
          </p>
          <p class="row"><span>草稿版本</span><span>v{{ draftVersion ?? '-' }}</span></p>
          <p class="row"><span>线上版本</span><span>v{{ publishedVersion ?? '-' }}</span></p>
          <p v-if="hasUnpublishedChanges" class="warn">● 有未发布的草稿修改</p>
        </div>

        <div class="actions">
          <el-button
            type="primary"
            :disabled="Boolean(loadError)"
            :loading="saving"
            @click="emit('save')"
          >
            保存草稿
          </el-button>
          <el-button
            v-if="isAdmin"
            type="success"
            :disabled="Boolean(loadError)"
            :loading="publishing"
            @click="emit('publish')"
          >
            发布上线
          </el-button>
          <el-button
            v-if="livePreviewPath || previewPath"
            :disabled="Boolean(loadError)"
            @click="splitPreviewOpen = !splitPreviewOpen"
          >
            {{ splitPreviewOpen ? '关闭同屏实景预览' : '开启同屏实景预览' }}
          </el-button>
          <el-button
            v-if="resolvedConfigKey"
            :disabled="Boolean(loadError)"
            @click="revisionDrawerOpen = true"
          >
            历史版本
          </el-button>
          <el-button
            v-if="canDiscardDraft"
            type="warning"
            plain
            :disabled="Boolean(loadError)"
            :loading="discardingDraft"
            @click="handleDiscardDraft"
          >
            放弃草稿
          </el-button>
          <p v-if="!isAdmin" class="role-hint">当前为编辑角色，保存草稿后请由管理员审核发布</p>
        </div>
      </el-card>

      <el-card v-if="$slots.tips" shadow="never" class="tips">
        <template #header>联动说明</template>
        <slot name="tips" />
      </el-card>
    </aside>

    <RevisionHistoryDrawer
      v-if="resolvedConfigKey"
      v-model="revisionDrawerOpen"
      target-kind="CONFIG"
      :target-key="resolvedConfigKey"
      :title="title"
      @restored="onRevisionRestored"
    />
  </div>
</template>

<style scoped>
.shell {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 280px;
  gap: 16px;
  align-items: start;
}

.shell.is-split-preview {
  grid-template-columns: minmax(480px, 1.05fr) minmax(420px, 0.95fr);
  align-items: start;
}

.editor-pane {
  container-type: inline-size;
  container-name: editor-pane;
  min-width: 0;
}

.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.head__left {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.head__title {
  font-weight: 700;
  font-size: 15.5px;
}

.head__actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.load-err {
  margin-bottom: 12px;
}

.side {
  position: sticky;
  top: 16px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.live-pane {
  position: sticky;
  top: 0;
  height: calc(100vh - 104px);
  max-height: calc(100vh - 104px);
  overflow: hidden;
  overscroll-behavior: contain;
  background: #ffffff;
  border: 1px solid var(--a-border);
  border-radius: 12px;
  display: flex;
  flex-direction: column;
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.08);
}

.live-pane__bar {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 10px 12px;
  border-bottom: 1px solid var(--a-border);
  background: #f8fafc;
  flex-wrap: wrap;
}

.live-pane__title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
}

.live-pane__title code {
  font-size: 11.5px;
  padding: 1px 6px;
  border-radius: 4px;
  background: #eff6ff;
  color: #1d4ed8;
}

.live-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #10b981;
  box-shadow: 0 0 0 3px rgba(16, 185, 129, 0.18);
}

.live-pane__controls {
  display: flex;
  align-items: center;
  gap: 6px;
}

.live-pane__body {
  flex: 1;
  min-height: 0;
  overflow: hidden;
  overscroll-behavior: contain;
  display: flex;
  flex-direction: column;
}

.live-pane__foot {
  flex: none;
  margin: 0;
  padding: 6px 12px;
  font-size: 11.5px;
  color: var(--a-text-muted);
  background: #f8fafc;
  border-top: 1px solid var(--a-border);
}

.status .row {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  padding: 6px 0;
  color: var(--a-text-muted);
}

.warn {
  margin-top: 8px;
  font-size: 12px;
  font-weight: 500;
  color: #b26a00;
}

.actions {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 16px;
}

.actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

.role-hint {
  font-size: 12px;
  color: var(--a-text-muted);
  line-height: 1.5;
  margin-top: 4px;
}

.tips {
  font-size: 12px;
  color: var(--a-text-muted);
  line-height: 1.8;
}

@media (max-width: 1180px) {
  .shell,
  .shell.is-split-preview {
    grid-template-columns: 1fr;
  }

  .live-pane {
    position: static;
    height: 620px;
    max-height: 620px;
  }
}
</style>
