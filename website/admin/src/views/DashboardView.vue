<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { publishContent } from '@/api/content'
import { get } from '@/api/http'
import {
  discardConfigDraft,
  discardContentDraft,
  getAllDrafts,
  type AllDraftsResponse,
} from '@/api/revisions'
import { publishConfig, type ConfigKey } from '@/api/site'
import RevisionHistoryDrawer from '@/components/RevisionHistoryDrawer.vue'
import { notifyPublicSitePublished } from '@/composables/useConfig'
import { useAuth } from '@/stores/auth'
import { formatApiError, formatTime } from '@/utils/format'

interface RecentPublishedItem {
  id: string
  contentType: string
  title: string
  publishedVersion: number | null
  publishedAt: string | null
}

interface DashboardData {
  publishedContents: number
  draftContents: number
  contentsByType: Record<string, number>
  pendingLeads?: number
  userCount?: number
  recentPublished?: RecentPublishedItem[]
}

interface PendingRow {
  uid: string
  kind: 'CONFIG' | 'CONTENT'
  typeLabel: string
  title: string
  adminPath: string
  draftVersion: number
  publishedVersion: number | null
  lockVersion: number
  targetKey?: string
  targetId?: string
}

const router = useRouter()
const { current } = useAuth()
const isAdmin = computed(() => current.value?.role === 'ADMIN')
const displayName = computed(() => current.value?.displayName || current.value?.username || '管理员')

const loading = ref(true)
const actingUid = ref('')
const dashData = ref<DashboardData | null>(null)
const draftsData = ref<AllDraftsResponse | null>(null)

const drawerOpen = ref(false)
const drawerTarget = ref<{
  kind: 'CONFIG' | 'CONTENT'
  key?: string
  id?: string
  title: string
}>({ kind: 'CONTENT', id: '', title: '' })

const typeMeta: Record<string, { label: string; slug: string }> = {
  CASE: { label: '客户案例', slug: 'cases' },
  NEWS: { label: '新闻', slug: 'news' },
  PRODUCT: { label: '产品', slug: 'products' },
  CUSTOMER: { label: '客户标识', slug: 'customers' },
}

const quickEntries = [
  { label: '首页管理', path: '/home' },
  { label: '数字供应链专题', path: '/pages/services' },
  { label: '关于我们', path: '/pages/about' },
  { label: '新闻中心', path: '/contents/news' },
  { label: '客户案例', path: '/contents/cases' },
  { label: '素材管理', path: '/media' },
]

const contentBreakdown = computed(() => {
  const m = dashData.value?.contentsByType ?? {}
  return `产品 ${m.PRODUCT ?? 0} · 案例 ${m.CASE ?? 0} · 新闻 ${m.NEWS ?? 0} · 标识 ${m.CUSTOMER ?? 0}`
})

const pendingList = computed<PendingRow[]>(() => {
  if (!draftsData.value) return []
  const items: PendingRow[] = []
  for (const c of draftsData.value.pendingConfigs ?? []) {
    items.push({
      uid: `cfg-${c.key}`,
      kind: 'CONFIG',
      typeLabel: '页面配置',
      title: c.label,
      adminPath: c.adminPath,
      draftVersion: c.draftVersion,
      publishedVersion: c.publishedVersion,
      lockVersion: c.lockVersion,
      targetKey: c.key,
    })
  }
  for (const item of draftsData.value.pendingContents ?? []) {
    items.push({
      uid: `cnt-${item.id}`,
      kind: 'CONTENT',
      typeLabel: item.typeLabel || typeMeta[item.contentType]?.label || item.contentType,
      title: item.title || `内容 #${item.id}`,
      adminPath: item.adminPath,
      draftVersion: item.draftVersion,
      publishedVersion: item.publishedVersion,
      lockVersion: item.lockVersion,
      targetId: item.id,
    })
  }
  return items.slice(0, 8)
})

const recentPublishedList = computed(() =>
  (dashData.value?.recentPublished ?? [])
    .filter((item) => item.contentType !== 'SOLUTION')
    .slice(0, 5),
)

function recentItemEditPath(item: RecentPublishedItem): string {
  const slug = typeMeta[item.contentType]?.slug || 'products'
  return `/contents/${slug}/${encodeURIComponent(item.id)}/edit`
}

function openContentHistory(item: RecentPublishedItem) {
  drawerTarget.value = {
    kind: 'CONTENT',
    id: item.id,
    title: item.title || `内容 #${item.id}`,
  }
  drawerOpen.value = true
}

async function quickPublish(row: PendingRow) {
  try {
    await ElMessageBox.confirm(`确认立即发布「${row.title}」(v${row.draftVersion})？`, '发布上线', {
      confirmButtonText: '发布',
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
    }
    ElMessage.success(`「${row.title}」已发布`)
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '发布失败'))
  } finally {
    actingUid.value = ''
  }
}

async function quickDiscard(row: PendingRow) {
  if (row.publishedVersion == null) return
  try {
    await ElMessageBox.confirm(
      `确认放弃「${row.title}」的未发布草稿并还原为线上 v${row.publishedVersion}？`,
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
    ElMessage.success('已放弃未发布草稿')
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '放弃草稿失败'))
  } finally {
    actingUid.value = ''
  }
}

async function load() {
  loading.value = true
  try {
    const [dash, drafts] = await Promise.all([
      get<DashboardData>('/api/admin/dashboard'),
      getAllDrafts().catch(() => null),
    ])
    dashData.value = dash
    draftsData.value = drafts
  } catch (error) {
    ElMessage.error(formatApiError(error, '工作台数据加载失败'))
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div v-loading="loading" class="dash">
    <header class="dash-top">
      <div>
        <h2 class="dash-top__title">工作台</h2>
        <p class="dash-top__sub">你好，{{ displayName }} · {{ isAdmin ? '管理员' : '内容编辑' }}</p>
      </div>
      <div class="dash-top__actions">
        <el-button type="primary" plain @click="router.push('/drafts')">草稿与版本中心</el-button>
      </div>
    </header>

    <section class="kpi-grid">
      <div
        class="kpi-tile"
        :class="{ 'kpi-tile--warn': (draftsData?.counts.totalPending ?? 0) > 0 }"
        @click="router.push('/drafts')"
      >
        <span class="kpi-tile__label">待发布草稿</span>
        <strong class="kpi-tile__val">{{ draftsData?.counts.totalPending ?? 0 }}</strong>
        <span class="kpi-tile__sub">点击集中处理未发布修改</span>
      </div>

      <div
        v-if="isAdmin"
        class="kpi-tile"
        :class="{ 'kpi-tile--alert': (dashData?.pendingLeads ?? 0) > 0 }"
        @click="router.push('/leads?status=NEW')"
      >
        <div class="kpi-tile__row">
          <span class="kpi-tile__label">待跟进咨询</span>
          <span v-if="(dashData?.pendingLeads ?? 0) > 0" class="kpi-badge-red">待处理</span>
        </div>
        <strong class="kpi-tile__val">{{ dashData?.pendingLeads ?? 0 }}</strong>
        <span class="kpi-tile__sub">客户官网留资线索</span>
      </div>

      <div class="kpi-tile" @click="router.push('/drafts?tab=versions')">
        <span class="kpi-tile__label">已上线内容</span>
        <strong class="kpi-tile__val">{{ dashData?.publishedContents ?? 0 }}</strong>
        <span class="kpi-tile__sub">{{ contentBreakdown }}</span>
      </div>

      <div class="kpi-tile kpi-tile--brand" @click="router.push('/drafts?tab=versions')">
        <span class="kpi-tile__label">历史版本保护</span>
        <strong class="kpi-tile__val">前 3 次</strong>
        <span class="kpi-tile__sub">每次发布自动留存，随时一键复原</span>
      </div>
    </section>

    <section class="dash-main">
      <el-card shadow="never" class="dash-card">
        <template #header>
          <div class="card-head">
            <span>待发布草稿</span>
            <el-button link type="primary" @click="router.push('/drafts')">查看全部 →</el-button>
          </div>
        </template>

        <div v-if="pendingList.length === 0" class="calm-ok">
          <span class="calm-ok__dot"></span>
          <span>全站页面与内容均已与线上保持一致</span>
        </div>

        <ul v-else class="draft-list">
          <li v-for="row in pendingList" :key="row.uid" class="draft-row">
            <div class="draft-row__info">
              <el-tag size="small" :type="row.kind === 'CONFIG' ? 'primary' : 'info'" effect="plain">
                {{ row.typeLabel }}
              </el-tag>
              <span class="draft-row__title">{{ row.title }}</span>
              <span class="draft-row__ver">
                v{{ row.draftVersion }} / {{ row.publishedVersion != null ? `v${row.publishedVersion}` : '未上线' }}
              </span>
            </div>
            <div class="draft-row__ops">
              <el-button link type="primary" size="small" @click="router.push(row.adminPath)">去编辑</el-button>
              <el-button
                v-if="isAdmin"
                link
                type="success"
                size="small"
                :loading="actingUid === row.uid"
                @click="quickPublish(row)"
              >
                发布
              </el-button>
              <el-button
                v-if="row.publishedVersion != null"
                link
                type="warning"
                size="small"
                :loading="actingUid === row.uid"
                @click="quickDiscard(row)"
              >
                放弃草稿
              </el-button>
            </div>
          </li>
        </ul>
      </el-card>

      <div class="dash-side">
        <el-card shadow="never" class="dash-card">
          <template #header>
            <div class="card-head">
              <span>常用入口</span>
            </div>
          </template>
          <div class="quick-grid">
            <button
              v-for="entry in quickEntries"
              :key="entry.path"
              type="button"
              class="quick-btn"
              @click="router.push(entry.path)"
            >
              {{ entry.label }}
            </button>
          </div>
        </el-card>

        <el-card shadow="never" class="dash-card">
          <template #header>
            <div class="card-head">
              <span>最近发布</span>
              <el-button link type="primary" @click="router.push('/drafts?tab=versions')">版本库 →</el-button>
            </div>
          </template>

          <div v-if="recentPublishedList.length === 0" class="muted-empty">暂无最近发布记录</div>

          <ul v-else class="recent-list">
            <li v-for="item in recentPublishedList" :key="item.id" class="recent-row">
              <div class="recent-row__main">
                <div class="recent-row__top">
                  <el-tag size="small" effect="plain">{{ typeMeta[item.contentType]?.label || item.contentType }}</el-tag>
                  <span class="recent-row__title">{{ item.title }}</span>
                </div>
                <div class="recent-row__meta">
                  <span v-if="item.publishedVersion">v{{ item.publishedVersion }}</span>
                  <span>{{ formatTime(item.publishedAt) }}</span>
                </div>
              </div>
              <div class="recent-row__ops">
                <el-button link type="primary" size="small" @click="router.push(recentItemEditPath(item))">编辑</el-button>
                <el-button link size="small" @click="openContentHistory(item)">回溯</el-button>
              </div>
            </li>
          </ul>
        </el-card>
      </div>
    </section>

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
.dash {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.dash-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.dash-top__title {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
  color: #0f172a;
}

.dash-top__sub {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--a-text-muted);
}

.dash-top__actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
  gap: 14px;
}

.kpi-tile {
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-top: 3px solid #e2e8f0;
  border-radius: 10px;
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  cursor: pointer;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.kpi-tile:hover {
  border-color: #cbd5e1;
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.05);
}

.kpi-tile--warn {
  border-top-color: #f59e0b;
  background: #fffbeb;
}

.kpi-tile--alert {
  border-top-color: #ef4444;
}

.kpi-tile--brand {
  border-top-color: #2563eb;
}

.kpi-tile__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.kpi-tile__label {
  font-size: 13px;
  color: var(--a-text-muted);
  font-weight: 500;
}

.kpi-tile__val {
  font-size: 26px;
  font-weight: 700;
  color: #0f172a;
  line-height: 1.2;
  font-variant-numeric: tabular-nums;
}

.kpi-tile__sub {
  font-size: 12px;
  color: var(--a-text-muted);
}

.kpi-badge-red {
  font-size: 11px;
  padding: 1px 7px;
  border-radius: 999px;
  background: #fef2f2;
  color: #dc2626;
  font-weight: 600;
}

.dash-main {
  display: grid;
  grid-template-columns: minmax(0, 1.55fr) minmax(300px, 1fr);
  gap: 20px;
  align-items: start;
}

@media (max-width: 1040px) {
  .dash-main {
    grid-template-columns: 1fr;
  }
}

.dash-side {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.dash-card {
  border-radius: 10px;
  border-color: #e5e7eb;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-weight: 600;
  font-size: 14.5px;
  color: #0f172a;
}

.calm-ok {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 16px 14px;
  border-radius: 8px;
  background: #f0fdf4;
  border: 1px solid #bbf7d0;
  color: #166534;
  font-size: 13.5px;
}

.calm-ok__dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #16a34a;
  flex-shrink: 0;
}

.draft-list,
.recent-list {
  list-style: none;
  margin: 0;
  padding: 0;
}

.draft-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 11px 4px;
  border-bottom: 1px solid #f1f5f9;
  flex-wrap: wrap;
}

.draft-row:last-child {
  border-bottom: none;
}

.draft-row__info {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  flex: 1;
}

.draft-row__title {
  font-size: 13.5px;
  font-weight: 500;
  color: #0f172a;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.draft-row__ver {
  font-size: 12px;
  color: var(--a-text-muted);
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

.draft-row__ops {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
}

.quick-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
}

.quick-btn {
  padding: 11px 12px;
  border-radius: 8px;
  border: 1px solid #e5e7eb;
  background: #f8fafc;
  color: #1e293b;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  text-align: center;
  transition: border-color 0.15s ease, background-color 0.15s ease, color 0.15s ease;
}

.quick-btn:hover {
  border-color: #93c5fd;
  background: #eff6ff;
  color: #1d4ed8;
}

.recent-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 10px 2px;
  border-bottom: 1px solid #f1f5f9;
}

.recent-row:last-child {
  border-bottom: none;
}

.recent-row__main {
  min-width: 0;
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.recent-row__top {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.recent-row__title {
  font-size: 13px;
  font-weight: 500;
  color: #0f172a;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.recent-row__meta {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 11.5px;
  color: var(--a-text-muted);
  font-variant-numeric: tabular-nums;
}

.recent-row__ops {
  display: flex;
  align-items: center;
  gap: 2px;
  flex-shrink: 0;
}

.muted-empty {
  padding: 16px 0;
  text-align: center;
  font-size: 13px;
  color: var(--a-text-muted);
}
</style>
