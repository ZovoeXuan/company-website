<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  listRevisions,
  resetConfigVersion,
  resetContentVersion,
  restoreRevision,
  type RevisionItem,
  type RevisionListResponse,
} from '@/api/revisions'
import { getConfig, type ConfigKey } from '@/api/site'
import { getContent } from '@/api/content'
import { notifyPublicSitePublished } from '@/composables/useConfig'
import { useAuth } from '@/stores/auth'
import { formatApiError, formatTime } from '@/utils/format'

const props = defineProps<{
  modelValue: boolean
  targetKind: 'CONFIG' | 'CONTENT'
  targetKey?: string
  targetId?: string
  title?: string
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  restored: [payload: { published: boolean; fromVersion: number }]
}>()

const { current } = useAuth()
const isAdmin = computed(() => current.value?.role === 'ADMIN')

const loading = ref(false)
const loadError = ref('')
const data = ref<RevisionListResponse | null>(null)
const expandedIds = ref<Record<string, boolean>>({})
const restoringId = ref<string | null>(null)
const restoringPublish = ref(false)
const resettingVersion = ref(false)

const visible = computed({
  get: () => props.modelValue,
  set: (val: boolean) => emit('update:modelValue', val),
})

const displayTitle = computed(() => props.title?.trim() || data.value?.targetTitle || '历史版本')
const items = computed(() => data.value?.items ?? [])

async function load() {
  if (props.targetKind === 'CONFIG' && !props.targetKey) return
  if (props.targetKind === 'CONTENT' && !props.targetId) return

  loading.value = true
  loadError.value = ''
  expandedIds.value = {}
  try {
    data.value = await listRevisions({
      targetKind: props.targetKind,
      targetKey: props.targetKey,
      targetId: props.targetId,
    })
  } catch (error) {
    loadError.value = formatApiError(error, '历史版本加载失败')
  } finally {
    loading.value = false
  }
}

function toggleSnapshot(id: string) {
  expandedIds.value = {
    ...expandedIds.value,
    [id]: !expandedIds.value[id],
  }
}

function formatSnapshot(snapshot: Record<string, any> | null | undefined): string {
  try {
    return JSON.stringify(snapshot ?? {}, null, 2)
  } catch {
    return '{}'
  }
}

async function handleRestore(item: RevisionItem, alsoPublish: boolean) {
  const confirmTitle = alsoPublish ? '确认复原并上线' : '确认复原到草稿'
  const confirmMessage = alsoPublish
    ? `确认立即复原至历史版本 v${item.versionNo} 并直接发布上线？公开官网将立即切换为该版本。`
    : `确认将历史版本 v${item.versionNo} 复原为当前草稿？现有未发布草稿内容将被覆盖（不影响已上线页面）。`

  try {
    await ElMessageBox.confirm(confirmMessage, confirmTitle, {
      confirmButtonText: alsoPublish ? '复原并上线' : '复原到草稿',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }

  restoringId.value = item.id
  restoringPublish.value = alsoPublish
  try {
    await restoreRevision(item.id, alsoPublish)
    if (alsoPublish) {
      notifyPublicSitePublished(
        props.targetKind === 'CONFIG' ? (props.targetKey || item.targetKey || 'SITE') : 'CONTENT',
      )
      ElMessage.success(`已复原历史版本 v${item.versionNo} 并发布上线`)
    } else {
      ElMessage.success(`已将历史版本 v${item.versionNo} 复原到草稿`)
    }
    emit('restored', { published: alsoPublish, fromVersion: item.versionNo })
    visible.value = false
  } catch (error) {
    ElMessage.error(formatApiError(error, alsoPublish ? '复原并上线失败' : '复原到草稿失败'))
  } finally {
    restoringId.value = null
    restoringPublish.value = false
  }
}

async function handleResetVersion() {
  if (!isAdmin.value) return
  try {
    await ElMessageBox.confirm(
      '重置后当前线上版本将归零为 v1（若有未发布草稿则为 v2），并清空旧版本号历史快照，内容本身不会丢失。确认重置？',
      '重置版本号',
      {
        type: 'warning',
        confirmButtonText: '确认重置',
        cancelButtonText: '取消',
      },
    )
  } catch {
    return
  }

  resettingVersion.value = true
  try {
    if (props.targetKind === 'CONFIG') {
      const key = (props.targetKey || data.value?.targetKey || '') as ConfigKey
      if (!key) return
      const latest = await getConfig(key)
      await resetConfigVersion(key, latest.lockVersion)
    } else {
      const id = String(props.targetId || data.value?.targetId || '')
      if (!id) return
      const latest = await getContent(id)
      await resetContentVersion(id, latest.content.lockVersion)
    }
    await load()
    ElMessage.success('版本号已重置')
    emit('restored', { published: true, fromVersion: 1 })
  } catch (error) {
    ElMessage.error(formatApiError(error, '重置版本号失败'))
  } finally {
    resettingVersion.value = false
  }
}

watch(
  () => [props.modelValue, props.targetKind, props.targetKey, props.targetId] as const,
  ([open]) => {
    if (open) {
      void load()
    }
  },
)

onMounted(() => {
  if (props.modelValue) {
    void load()
  }
})
</script>

<template>
  <el-drawer
    v-model="visible"
    size="480px"
    destroy-on-close
    append-to-body
    class="rev-drawer"
  >
    <template #header>
      <div class="rev-head">
        <div class="rev-head__top">
          <div class="rev-head__left">
            <span class="rev-head__title">{{ displayTitle }} · 历史版本</span>
            <el-tag
              v-if="data?.currentPublishedVersion != null"
              size="small"
              type="success"
              effect="light"
            >
              当前线上 v{{ data.currentPublishedVersion }}
            </el-tag>
            <el-tag v-else-if="data" size="small" type="info" effect="light">尚未发布</el-tag>
          </div>
          <el-button
            v-if="isAdmin"
            size="small"
            type="warning"
            plain
            :disabled="loading || restoringId !== null"
            :loading="resettingVersion"
            @click="handleResetVersion"
          >
            重置版本号
          </el-button>
        </div>
        <p class="rev-head__desc">
          系统自动保留最近 3 次已发布的历史版本，可随时复原到草稿或直接上线
        </p>
      </div>
    </template>

    <div v-loading="loading" class="rev-body">
      <el-alert
        v-if="loadError"
        :title="loadError"
        type="error"
        show-icon
        :closable="false"
        class="rev-alert"
      >
        <template #default>
          <el-button size="small" type="danger" plain style="margin-top: 8px" @click="load">
            重新加载
          </el-button>
        </template>
      </el-alert>

      <div v-else-if="!loading && items.length === 0" class="rev-empty">
        <div class="rev-empty__icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" width="28" height="28" fill="none" stroke="currentColor" stroke-width="1.6">
            <path d="M3 12a9 9 0 1 0 3-6.7L3 8" stroke-linecap="round" stroke-linejoin="round" />
            <path d="M3 3v5h5" stroke-linecap="round" stroke-linejoin="round" />
            <path d="M12 7v5l3 2" stroke-linecap="round" stroke-linejoin="round" />
          </svg>
        </div>
        <p class="rev-empty__text">
          暂无更早的历史版本。每次点击发布上线后，系统都会自动保留最近 3 次历史快照供随时复原。
        </p>
      </div>

      <div v-else class="rev-list">
        <article v-for="(item, idx) in items" :key="item.id" class="rev-card">
          <div class="rev-card__head">
            <div class="rev-card__badges">
              <el-tag size="small" type="primary" effect="plain">v{{ item.versionNo }}</el-tag>
              <el-tag size="small" type="info" effect="light">上 {{ idx + 1 }} 版</el-tag>
            </div>
            <span class="rev-card__meta">
              {{ formatTime(item.publishedAt) }} · {{ item.publishedByName || '系统' }}
            </span>
          </div>

          <p class="rev-card__summary">
            {{ item.summary || item.title || '历史发布快照' }}
          </p>

          <div class="rev-card__snapshot">
            <button
              type="button"
              class="rev-toggle-btn"
              @click="toggleSnapshot(item.id)"
            >
              <span>{{ expandedIds[item.id] ? '收起快照数据' : '查看快照数据' }}</span>
              <span class="rev-toggle-btn__arrow">{{ expandedIds[item.id] ? '▲' : '▼' }}</span>
            </button>
            <pre v-if="expandedIds[item.id]" class="rev-json">{{ formatSnapshot(item.snapshot) }}</pre>
          </div>

          <div class="rev-card__actions">
            <el-button
              size="small"
              plain
              :disabled="restoringId !== null"
              :loading="restoringId === item.id && !restoringPublish"
              @click="handleRestore(item, false)"
            >
              复原到草稿
            </el-button>
            <el-button
              v-if="isAdmin"
              size="small"
              type="primary"
              :disabled="restoringId !== null"
              :loading="restoringId === item.id && restoringPublish"
              @click="handleRestore(item, true)"
            >
              复原并上线
            </el-button>
          </div>
        </article>
      </div>
    </div>
  </el-drawer>
</template>

<style scoped>
.rev-head {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.rev-head__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}

.rev-head__left {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.rev-head__title {
  font-size: 15.5px;
  font-weight: 700;
  color: #0f172a;
}

.rev-head__desc {
  margin: 0;
  font-size: 12px;
  line-height: 1.5;
  color: #64748b;
}

.rev-body {
  min-height: 220px;
}

.rev-alert {
  margin-bottom: 12px;
}

.rev-empty {
  padding: 40px 20px;
  text-align: center;
  background: #f8fafc;
  border: 1px dashed #cbd5e1;
  border-radius: 10px;
}

.rev-empty__icon {
  width: 48px;
  height: 48px;
  margin: 0 auto 12px;
  border-radius: 50%;
  background: #eff6ff;
  color: #2563eb;
  display: flex;
  align-items: center;
  justify-content: center;
}

.rev-empty__text {
  margin: 0;
  font-size: 13px;
  line-height: 1.7;
  color: #475569;
}

.rev-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.rev-card {
  padding: 14px 16px;
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.rev-card:hover {
  border-color: #cbd5e1;
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.05);
}

.rev-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}

.rev-card__badges {
  display: flex;
  align-items: center;
  gap: 6px;
}

.rev-card__meta {
  font-size: 12px;
  color: #64748b;
  font-variant-numeric: tabular-nums;
}

.rev-card__summary {
  margin: 0;
  font-size: 13px;
  line-height: 1.6;
  color: #1e293b;
  word-break: break-word;
}

.rev-card__snapshot {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.rev-toggle-btn {
  align-self: flex-start;
  border: none;
  padding: 2px 0;
  background: transparent;
  color: #2563eb;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.rev-toggle-btn:hover {
  color: #1d4ed8;
  text-decoration: underline;
}

.rev-toggle-btn__arrow {
  font-size: 10px;
}

.rev-json {
  margin: 0;
  padding: 10px 12px;
  max-height: 240px;
  overflow: auto;
  border-radius: 8px;
  background: #0f172a;
  color: #e2e8f0;
  font-size: 11.5px;
  line-height: 1.55;
  font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  white-space: pre-wrap;
  word-break: break-all;
}

.rev-card__actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 6px;
  border-top: 1px solid #f1f5f9;
}
</style>
