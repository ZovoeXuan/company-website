<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { publishCategory, publishContent } from '@/api/content'
import {
  discardConfigDraft,
  discardContentDraft,
  getAllDrafts,
  resetConfigVersion,
  resetContentVersion,
  type AllDraftsResponse,
} from '@/api/revisions'
import { publishConfig, type ConfigKey } from '@/api/site'
import RevisionHistoryDrawer from '@/components/RevisionHistoryDrawer.vue'
import { notifyPublicSitePublished } from '@/composables/useConfig'
import { useAuth } from '@/stores/auth'
import { formatApiError, formatTime } from '@/utils/format'

interface PendingRow {
  uid: string
  kind: 'CONFIG' | 'CONTENT' | 'CATEGORY'
  typeLabel: string
  tagType: 'primary' | 'success' | 'warning' | 'info'
  title: string
  adminPath: string
  draftVersion: number
  publishedVersion: number | null
  lockVersion: number
  updatedAt: string | null
  targetKey?: string
  targetId?: string
}

const route = useRoute()
const router = useRouter()
const { current } = useAuth()
const isAdmin = computed(() => current.value?.role === 'ADMIN')

const activeTab = ref<'drafts' | 'versions'>(route.query.tab === 'versions' ? 'versions' : 'drafts')
const loading = ref(false)
const actingUid = ref('')
const data = ref<AllDraftsResponse | null>(null)

const draftScope = ref<'ALL' | 'CONFIG' | 'CONTENT' | 'CATEGORY'>('ALL')
const draftKeyword = ref('')
const versionType = ref<'ALL' | 'PRODUCT' | 'CASE' | 'NEWS' | 'CUSTOMER'>('ALL')
const versionKeyword = ref('')

const drawerOpen = ref(false)
const drawerTarget = ref<{
  kind: 'CONFIG' | 'CONTENT'
  key?: string
  id?: string
  title: string
}>({ kind: 'CONFIG', key: 'HOME', title: '' })

watch(
  () => route.query.tab,
  (tab) => {
    activeTab.value = tab === 'versions' ? 'versions' : 'drafts'
  },
)

function onTabChange(name: unknown) {
  const next = name === 'versions' ? 'versions' : 'drafts'
  if (route.query.tab !== next) {
    void router.replace({ query: { ...route.query, tab: next } })
  }
}

const allPendingRows = computed<PendingRow[]>(() => {
  if (!data.value) return []
  const list: PendingRow[] = []
  for (const c of data.value.pendingConfigs ?? []) {
    list.push({
      uid: `cfg-${c.key}`,
      kind: 'CONFIG',
      typeLabel: '页面配置',
      tagType: 'primary',
      title: c.label,
      adminPath: c.adminPath,
      draftVersion: c.draftVersion,
      publishedVersion: c.publishedVersion,
      lockVersion: c.lockVersion,
      updatedAt: c.publishedAt,
      targetKey: c.key,
    })
  }
  for (const item of data.value.pendingContents ?? []) {
    list.push({
      uid: `cnt-${item.id}`,
      kind: 'CONTENT',
      typeLabel: item.typeLabel || item.contentType,
      tagType: 'success',
      title: item.title || `内容 #${item.id}`,
      adminPath: item.adminPath,
      draftVersion: item.draftVersion,
      publishedVersion: item.publishedVersion,
      lockVersion: item.lockVersion,
      updatedAt: item.updatedAt || item.publishedAt,
      targetId: item.id,
    })
  }
  for (const cat of data.value.pendingCategories ?? []) {
    list.push({
      uid: `cat-${cat.id}`,
      kind: 'CATEGORY',
      typeLabel: cat.categoryType === 'NEWS' ? '新闻分类' : '案例分类',
      tagType: 'warning',
      title: cat.name,
      adminPath: `/contents/categories?type=${cat.categoryType}`,
      draftVersion: cat.draftVersion,
      publishedVersion: cat.publishedVersion,
      lockVersion: cat.lockVersion,
      updatedAt: null,
      targetId: cat.id,
    })
  }
  return list
})

const filteredPendingRows = computed(() => {
  const kw = draftKeyword.value.trim().toLowerCase()
  return allPendingRows.value.filter((row) => {
    if (draftScope.value !== 'ALL' && row.kind !== draftScope.value) return false
    if (kw && !row.title.toLowerCase().includes(kw) && !row.typeLabel.toLowerCase().includes(kw)) return false
    return true
  })
})

const filteredPublishedContents = computed(() => {
  const kw = versionKeyword.value.trim().toLowerCase()
  return (data.value?.publishedContents ?? []).filter((item) => {
    if (versionType.value !== 'ALL' && item.contentType !== versionType.value) return false
    if (kw && !item.title.toLowerCase().includes(kw) && !item.typeLabel.toLowerCase().includes(kw)) return false
    return true
  })
})

function openHistory(kind: 'CONFIG' | 'CONTENT', opts: { key?: string; id?: string; title: string }) {
  drawerTarget.value = { kind, key: opts.key, id: opts.id, title: opts.title }
  drawerOpen.value = true
}

async function handlePublish(row: PendingRow) {
  try {
    await ElMessageBox.confirm(`确认将「${row.title}」的草稿 v${row.draftVersion} 发布上线？`, '发布上线', {
      confirmButtonText: '立即发布',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  actingUid.value = row.uid
  try {
    if (row.kind === 'CONFIG' && row.targetKey) {
      await publishConfig(row.targetKey as ConfigKey, row.lockVersion, row.draftVersion)
      notifyPublicSitePublished(row.targetKey as ConfigKey)
    } else if (row.kind === 'CONTENT' && row.targetId) {
      await publishContent(row.targetId, row.lockVersion, row.draftVersion)
      notifyPublicSitePublished('CONTENT')
    } else if (row.kind === 'CATEGORY' && row.targetId) {
      await publishCategory(row.targetId, row.lockVersion, row.draftVersion)
      notifyPublicSitePublished('CONTENT')
    }
    ElMessage.success(`「${row.title}」已发布上线`)
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '发布失败'))
  } finally {
    actingUid.value = ''
  }
}

async function handleDiscard(row: PendingRow) {
  if (row.publishedVersion == null) return
  try {
    await ElMessageBox.confirm(
      `确认放弃「${row.title}」的未发布草稿，并还原为线上 v${row.publishedVersion}？`,
      '放弃草稿',
      { confirmButtonText: '确认放弃', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  actingUid.value = row.uid
  try {
    if (row.kind === 'CONFIG' && row.targetKey) {
      await discardConfigDraft(row.targetKey, row.lockVersion)
    } else if (row.kind === 'CONTENT' && row.targetId) {
      await discardContentDraft(row.targetId, row.lockVersion)
    }
    ElMessage.success('已放弃未发布草稿并还原至线上版本')
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '放弃草稿失败'))
  } finally {
    actingUid.value = ''
  }
}

async function handleResetVersion(
  kind: 'CONFIG' | 'CONTENT',
  opts: { uid: string; key?: string; id?: string; title: string; lockVersion: number },
) {
  try {
    await ElMessageBox.confirm(
      '重置后当前线上版本将归零为 v1（若有未发布草稿则为 v2），并清空旧版本号历史快照，内容本身不会丢失。确认重置？',
      '重置版本号',
      { type: 'warning', confirmButtonText: '确认重置', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  actingUid.value = opts.uid
  try {
    if (kind === 'CONFIG' && opts.key) {
      await resetConfigVersion(opts.key, opts.lockVersion)
    } else if (kind === 'CONTENT' && opts.id) {
      await resetContentVersion(opts.id, opts.lockVersion)
    }
    ElMessage.success(`「${opts.title}」版本号已重置`)
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '重置版本号失败'))
  } finally {
    actingUid.value = ''
  }
}

async function load() {
  loading.value = true
  try {
    data.value = await getAllDrafts()
  } catch (error) {
    ElMessage.error(formatApiError(error, '加载草稿与版本数据失败'))
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div v-loading="loading" class="dv-page">
    <div class="dv-head">
      <div>
        <h2 class="dv-head__title">草稿与版本中心</h2>
        <p class="dv-head__sub">集中管理全站未发布草稿，随时查看并复原最近 3 次已发布历史版本</p>
      </div>
      <el-button @click="load">刷新</el-button>
    </div>

    <el-card shadow="never" class="dv-card">
      <el-tabs v-model="activeTab" @tab-change="onTabChange">
        <el-tab-pane :label="`待发布草稿 (${data?.counts.totalPending ?? 0})`" name="drafts">
          <div class="dv-filters">
            <el-radio-group v-model="draftScope" size="small">
              <el-radio-button value="ALL">全部</el-radio-button>
              <el-radio-button value="CONFIG">页面配置</el-radio-button>
              <el-radio-button value="CONTENT">内容条目</el-radio-button>
              <el-radio-button value="CATEGORY">内容分类</el-radio-button>
            </el-radio-group>
            <el-input
              v-model="draftKeyword"
              size="small"
              clearable
              placeholder="搜索页面或内容标题..."
              style="width: 240px"
            />
          </div>

          <div v-if="!loading && filteredPendingRows.length === 0" class="dv-empty-calm">
            <span class="dv-empty-dot"></span>
            <span>太棒了，当前全站页面与内容均已发布同步，没有积压草稿。</span>
          </div>

          <el-table v-else :data="filteredPendingRows" border stripe>
            <el-table-column label="类型" width="110" align="center">
              <template #default="{ row }">
                <el-tag size="small" :type="row.tagType" effect="plain">{{ row.typeLabel }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="title" label="页面 / 内容名称" min-width="220" />
            <el-table-column label="版本状态" width="170" align="center">
              <template #default="{ row }">
                <span class="dv-ver">
                  草稿 v{{ row.draftVersion }} / {{ row.publishedVersion != null ? `线上 v${row.publishedVersion}` : '未上线' }}
                </span>
              </template>
            </el-table-column>
            <el-table-column label="更新时间" width="168">
              <template #default="{ row }">{{ formatTime(row.updatedAt) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="310" min-width="290" fixed="right">
              <template #default="{ row }">
                <div class="dv-ops">
                  <el-button link type="primary" @click="router.push(row.adminPath)">去编辑</el-button>
                  <el-button
                    v-if="isAdmin"
                    link
                    type="success"
                    :loading="actingUid === row.uid"
                    @click="handlePublish(row)"
                  >
                    发布上线
                  </el-button>
                  <el-button
                    v-if="row.kind !== 'CATEGORY' && row.publishedVersion != null"
                    link
                    type="warning"
                    :loading="actingUid === row.uid"
                    @click="handleDiscard(row)"
                  >
                    放弃草稿
                  </el-button>
                  <el-button
                    v-if="row.kind !== 'CATEGORY'"
                    link
                    @click="openHistory(row.kind, { key: row.targetKey, id: row.targetId, title: row.title })"
                  >
                    历史版本
                  </el-button>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="历史版本与复原" name="versions">
          <div class="dv-sec">
            <div class="dv-sec__head">
              <strong>页面与站点配置（{{ data?.configs.length ?? 0 }} 项）</strong>
              <span class="dv-sec__hint">每次发布自动保留前 3 次历史快照</span>
            </div>
            <el-table :data="data?.configs ?? []" border stripe>
              <el-table-column prop="label" label="页面 / 配置名称" min-width="180" />
              <el-table-column label="线上版本" width="150" align="center">
                <template #default="{ row }">
                  <el-tag size="small" :type="row.publishedVersion != null ? 'success' : 'info'" effect="plain">
                    {{ row.publishedVersion != null ? `线上 v${row.publishedVersion}` : '未上线' }}
                  </el-tag>
                  <el-tag v-if="row.hasUnpublishedChanges" size="small" type="warning" style="margin-left: 6px">有草稿</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="可复原版本" width="120" align="center">
                <template #default="{ row }">
                  <span class="dv-ver">可复原 {{ row.revisionCount }} 版</span>
                </template>
              </el-table-column>
              <el-table-column label="最近发布" width="168">
                <template #default="{ row }">{{ formatTime(row.publishedAt) }}</template>
              </el-table-column>
              <el-table-column label="操作" width="240" min-width="240" fixed="right">
                <template #default="{ row }">
                  <div class="dv-ops">
                    <el-button
                      link
                      type="primary"
                      @click="openHistory('CONFIG', { key: row.key, title: row.label })"
                    >
                      历史版本
                    </el-button>
                    <el-button
                      v-if="isAdmin"
                      link
                      type="warning"
                      :loading="actingUid === `reset-cfg-${row.key}`"
                      @click="handleResetVersion('CONFIG', { uid: `reset-cfg-${row.key}`, key: row.key, title: row.label, lockVersion: row.lockVersion })"
                    >
                      重置版本
                    </el-button>
                    <el-button link @click="router.push(row.adminPath)">去编辑</el-button>
                  </div>
                </template>
              </el-table-column>
            </el-table>
          </div>

          <div class="dv-sec">
            <div class="dv-sec__head">
              <strong>已发布内容</strong>
              <div class="dv-filters" style="margin-bottom: 0">
                <el-radio-group v-model="versionType" size="small">
                  <el-radio-button value="ALL">全部</el-radio-button>
                  <el-radio-button value="PRODUCT">产品</el-radio-button>
                  <el-radio-button value="CASE">客户案例</el-radio-button>
                  <el-radio-button value="NEWS">新闻</el-radio-button>
                  <el-radio-button value="CUSTOMER">客户标识</el-radio-button>
                </el-radio-group>
                <el-input
                  v-model="versionKeyword"
                  size="small"
                  clearable
                  placeholder="搜索标题..."
                  style="width: 200px"
                />
              </div>
            </div>
            <el-table :data="filteredPublishedContents" border stripe>
              <el-table-column label="类型" width="100" align="center">
                <template #default="{ row }">
                  <el-tag size="small" effect="plain">{{ row.typeLabel }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="title" label="内容标题" min-width="220" />
              <el-table-column label="线上版本" width="130" align="center">
                <template #default="{ row }">
                  <el-tag size="small" type="success" effect="plain">线上 v{{ row.publishedVersion ?? '-' }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="可复原版本" width="120" align="center">
                <template #default="{ row }">
                  <span class="dv-ver">可复原 {{ row.revisionCount }} 版</span>
                </template>
              </el-table-column>
              <el-table-column label="最近发布" width="168">
                <template #default="{ row }">{{ formatTime(row.publishedAt) }}</template>
              </el-table-column>
              <el-table-column label="操作" width="240" min-width="240" fixed="right">
                <template #default="{ row }">
                  <div class="dv-ops">
                    <el-button
                      link
                      type="primary"
                      @click="openHistory('CONTENT', { id: row.id, title: row.title })"
                    >
                      历史版本
                    </el-button>
                    <el-button
                      v-if="isAdmin"
                      link
                      type="warning"
                      :loading="actingUid === `reset-cnt-${row.id}`"
                      @click="handleResetVersion('CONTENT', { uid: `reset-cnt-${row.id}`, id: row.id, title: row.title, lockVersion: row.lockVersion })"
                    >
                      重置版本
                    </el-button>
                    <el-button link @click="router.push(row.adminPath)">去编辑</el-button>
                  </div>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <RevisionHistoryDrawer
      v-model="drawerOpen"
      :target-kind="drawerTarget.kind"
      :target-key="drawerTarget.key"
      :target-id="drawerTarget.id"
      :title="drawerTarget.title"
      @restored="load"
    />
  </div>
</template>

<style scoped>
.dv-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.dv-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.dv-head__title {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
  color: #0f172a;
}

.dv-head__sub {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--a-text-muted);
}

.dv-card {
  border-radius: 10px;
}

.dv-filters {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.dv-empty-calm {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 20px 18px;
  border-radius: 8px;
  background: #f0fdf4;
  border: 1px solid #bbf7d0;
  color: #166534;
  font-size: 13.5px;
}

.dv-empty-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #16a34a;
  flex-shrink: 0;
}

.dv-ver {
  font-size: 12.5px;
  color: #475569;
  font-variant-numeric: tabular-nums;
}

.dv-sec + .dv-sec {
  margin-top: 24px;
}

.dv-sec__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 12px;
  font-size: 14px;
  color: #0f172a;
}

.dv-sec__hint {
  font-size: 12px;
  color: var(--a-text-muted);
}

.dv-ops {
  display: inline-flex;
  align-items: center;
  flex-wrap: nowrap;
  white-space: nowrap;
  gap: 10px;
}

.dv-ops :deep(.el-button + .el-button) {
  margin-left: 0;
}
</style>
