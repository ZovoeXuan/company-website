<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageRelationBar, { type RelationLink } from '@/components/PageRelationBar.vue'
import {
  cloneContent,
  contentReferences,
  deleteContent,
  listCategories,
  listContents,
  offlineContent,
  publishContent,
  reorderContents,
  type CategoryView,
  type ContentReferenceView,
  type ContentView,
} from '@/api/content'
import { notifyPublicSitePublished } from '@/composables/useConfig'
import { useAuth } from '@/stores/auth'
import { formatApiError, formatTime } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const { current } = useAuth()
const isAdmin = computed(() => current.value?.role === 'ADMIN')

const contentType = computed(() => String(route.meta.contentType || 'PRODUCT'))
const slug = computed(() => String(route.meta.slug || 'products'))
const pageTitle = computed(() => String(route.meta.title || '内容管理'))
const hasCategory = computed(() => contentType.value === 'CASE' || contentType.value === 'NEWS')

const loading = ref(false)
const batchRunning = ref(false)
const rows = ref<ContentView[]>([])
const total = ref(0)
const categories = ref<CategoryView[]>([])
const selectedRows = ref<ContentView[]>([])
const refDialogOpen = ref(false)
const refLoading = ref(false)
const refTargetTitle = ref('')
const refItems = ref<ContentReferenceView[]>([])

const tableRef = ref<any>(null)
const reordering = ref(false)
const draggingIndex = ref<number | null>(null)
const dragOverIndex = ref<number | null>(null)
const rankPopoverId = ref<string | null>(null)
const rankInputPos = ref(1)

const RELATION_CONFIG = computed<{ webLabel: string; webPath: string; relations: RelationLink[] }>(() => {
  switch (contentType.value) {
    case 'CASE':
      return {
        webLabel: '客户案例中心 (/cases) 与官网首页',
        webPath: '/cases',
        relations: [
          { label: '首页标杆案例推荐', desc: '首页第4屏轮播', path: '/home?tab=cases' },
          { label: '案例分类筛选', desc: '行业 Tab', path: '/contents/categories?type=CASE' },
          { label: '案例首屏横幅', desc: '顶部大图/文案', path: '/settings/site?tab=pageHeroes' },
          { label: '底部客户成功故事', desc: '客户证言区', path: '/settings/site?tab=customerStories' },
        ],
      }
    case 'NEWS':
      return {
        webLabel: '新闻中心 (/news)、首页与关于我们',
        webPath: '/news',
        relations: [
          { label: '首页最新动态轮播', desc: '首页第6屏', path: '/home?tab=news' },
          { label: '关于我们·新闻资讯页签', desc: '自动实时同步', path: '/pages/about?tab=news' },
          { label: '新闻分类筛选', desc: '分类 Tab', path: '/contents/categories?type=NEWS' },
          { label: '新闻中心首屏横幅', desc: '顶部大图/文案', path: '/settings/site?tab=pageHeroes' },
        ],
      }
    case 'PRODUCT':
      return {
        webLabel: '核心产品总览页 (/products) 与首页',
        webPath: '/products',
        relations: [
          { label: '首页 4 列核心产品卡片', desc: '首页第2屏', path: '/home?tab=services' },
          { label: '产品页首屏/徽标/价值卡', desc: '总览页头部', path: '/settings/site?tab=pageHeroes' },
        ],
      }
    default:
      return {
        webLabel: '官网首页合作伙伴 Logo 墙',
        webPath: '/',
        relations: [
          { label: '首页合作伙伴墙配置', desc: '挑选顺序与开关', path: '/home?tab=customers' },
        ],
      }
  }
})

async function openRefDialog(row: ContentView) {
  refTargetTitle.value = row.title || `客户标识 #${row.id}`
  refDialogOpen.value = true
  refLoading.value = true
  try {
    refItems.value = await contentReferences(row.id)
  } catch (error) {
    ElMessage.error(formatApiError(error, '引用关系查询失败'))
    refItems.value = []
  } finally {
    refLoading.value = false
  }
}

const query = reactive({
  keyword: '',
  categoryId: '',
  publicationStatus: typeof route.query.status === 'string' ? route.query.status : '',
  hasUnpublishedChanges: route.query.unpublished === '1',
  page: 1,
  pageSize: 20,
})

const canDragSort = computed(
  () =>
    !query.keyword.trim() &&
    !query.categoryId &&
    !query.publicationStatus &&
    !query.hasUnpublishedChanges,
)

function rowPos(idx: number, row: ContentView): number {
  return canDragSort.value ? (query.page - 1) * query.pageSize + idx + 1 : row.sortOrder
}

function tableRowClassName({ rowIndex }: { rowIndex: number }) {
  if (draggingIndex.value === rowIndex) return 'is-dragging-row'
  if (dragOverIndex.value === rowIndex && draggingIndex.value !== rowIndex) return 'is-drag-over-row'
  return ''
}

function openRankPopover(row: ContentView, idx: number) {
  rankInputPos.value = canDragSort.value ? (query.page - 1) * query.pageSize + idx + 1 : Math.max(1, Math.min(total.value || 1, row.sortOrder))
  rankPopoverId.value = row.id
}

async function moveToPosition(id: string, targetPosition: number, successText?: string) {
  if (reordering.value) return
  const clamped = Math.max(1, Math.min(Math.max(1, total.value), Math.round(targetPosition)))
  rankPopoverId.value = null
  reordering.value = true
  try {
    await reorderContents({ contentType: contentType.value, id, targetPosition: clamped })
    notifyPublicSitePublished('CONTENT')
    ElMessage.success(successText || `已移至第 ${clamped} 位`)
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '调序失败'))
  } finally {
    reordering.value = false
  }
}

function onRowDragStart(idx: number, e: DragEvent) {
  if (!canDragSort.value || reordering.value) {
    e.preventDefault()
    return
  }
  draggingIndex.value = idx
  dragOverIndex.value = idx
  if (e.dataTransfer) {
    e.dataTransfer.effectAllowed = 'move'
    e.dataTransfer.setData('text/plain', String(idx))
  }
}

async function handleRowDrop(targetIdx: number) {
  const fromIdx = draggingIndex.value
  draggingIndex.value = null
  dragOverIndex.value = null
  if (fromIdx == null || fromIdx === targetIdx || !canDragSort.value || reordering.value) return
  const list = [...rows.value]
  const [moved] = list.splice(fromIdx, 1)
  if (!moved) return
  list.splice(targetIdx, 0, moved)
  rows.value = list
  reordering.value = true
  try {
    await reorderContents({
      contentType: contentType.value,
      orderedIds: list.map((r) => r.id),
    })
    notifyPublicSitePublished('CONTENT')
    ElMessage.success('排序已更新')
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '拖拽调序失败'))
    await load()
  } finally {
    reordering.value = false
  }
}

function bindTableRowDragEvents() {
  const tbody = tableRef.value?.$el?.querySelector('.el-table__body tbody') as HTMLElement | null
  if (!tbody) return
  Array.from(tbody.querySelectorAll('tr')).forEach((tr, idx) => {
    tr.ondragover = (e) => {
      if (draggingIndex.value == null) return
      e.preventDefault()
      if (e.dataTransfer) e.dataTransfer.dropEffect = 'move'
      dragOverIndex.value = idx
    }
    tr.ondragleave = () => {
      if (dragOverIndex.value === idx) dragOverIndex.value = null
    }
    tr.ondrop = (e) => {
      e.preventDefault()
      void handleRowDrop(idx)
    }
    tr.ondragend = () => {
      draggingIndex.value = null
      dragOverIndex.value = null
    }
  })
}

async function loadCategories() {
  if (!hasCategory.value) {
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

async function load() {
  loading.value = true
  try {
    const data = await listContents({
      contentType: contentType.value,
      keyword: query.keyword.trim() || undefined,
      categoryId: query.categoryId || undefined,
      publicationStatus: query.publicationStatus || undefined,
      hasUnpublishedChanges: query.hasUnpublishedChanges || undefined,
      page: query.page,
      pageSize: query.pageSize,
    })
    rows.value = data.items
    total.value = data.total
    selectedRows.value = []
    await nextTick()
    bindTableRowDragEvents()
  } catch (error) {
    ElMessage.error(formatApiError(error, '内容列表加载失败'))
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.keyword = ''
  query.categoryId = ''
  query.publicationStatus = ''
  query.hasUnpublishedChanges = false
  query.page = 1
  void load()
}

function onSelectionChange(val: ContentView[]) {
  selectedRows.value = val
}

function goCreate() {
  void router.push(`/contents/${slug.value}/create`)
}

function goEdit(row: ContentView) {
  void router.push(`/contents/${slug.value}/${encodeURIComponent(row.id)}/edit`)
}

function goPreview(row: ContentView) {
  void router.push(`/preview/${slug.value}/${encodeURIComponent(row.id)}`)
}

async function handleClone(row: ContentView) {
  try {
    const created = await cloneContent(row.id)
    ElMessage.success(`已克隆生成新草稿：#${created.content.id}`)
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '克隆失败'))
  }
}

async function handlePublish(row: ContentView) {
  try {
    await ElMessageBox.confirm(`确认将「${row.title}」(v${row.draftVersion}) 正式发布到线上官网？`, '确认发布', {
      confirmButtonText: '立即发布',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await publishContent(row.id, row.lockVersion, row.draftVersion)
    notifyPublicSitePublished('CONTENT')
    ElMessage.success('发布成功')
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '发布失败'))
  }
}

async function checkReferencesWarning(row: ContentView): Promise<string> {
  try {
    const refs = await contentReferences(row.id)
    if (!refs || refs.length === 0) return ''
    const summary = refs
      .slice(0, 5)
      .map((r) => `「${r.sourceTitle || `#${r.sourceId}`}」(${r.stage === 'PUBLISHED' ? '线上生效中' : '草稿引用'})`)
      .join('、')
    return `\n\n检测到以下官网引用：${summary}${refs.length > 5 ? ` 等共 ${refs.length} 处` : ''}。若存在线上引用，系统将拦截下线/删除。`
  } catch {
    return ''
  }
}

async function handleOffline(row: ContentView) {
  const refNote = await checkReferencesWarning(row)
  try {
    await ElMessageBox.confirm(`下线后「${row.title}」将从公开列表中移除，确认下线？${refNote}`, '确认下线', {
      type: 'warning',
      confirmButtonText: '确认下线',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await offlineContent(row.id, row.lockVersion, row.draftVersion)
    notifyPublicSitePublished('CONTENT')
    ElMessage.success('已下线')
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '下线失败'))
  }
}

async function handleDelete(row: ContentView) {
  const refNote = await checkReferencesWarning(row)
  try {
    await ElMessageBox.confirm(`删除后不可恢复，确认删除「${row.title}」？${refNote}`, '确认删除', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteContent(row.id, row.lockVersion)
    ElMessage.success('已删除')
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '删除失败'))
  }
}

async function batchPublish() {
  const candidates = selectedRows.value.filter((r) => r.status !== 'PUBLISHED' || r.hasUnpublishedChanges)
  if (!candidates.length) {
    ElMessage.info('所选条目均已处于最新线上发布状态，无需重复发布')
    return
  }
  try {
    await ElMessageBox.confirm(`确认批量发布 ${candidates.length} 条待发布内容？`, '批量发布', {
      confirmButtonText: '批量发布',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  batchRunning.value = true
  let ok = 0
  const failures: string[] = []
  for (const row of candidates) {
    try {
      await publishContent(row.id, row.lockVersion, row.draftVersion)
      ok++
    } catch (err) {
      failures.push(`#${row.id}「${row.title}」：${formatApiError(err, '发布校验未通过')}`)
    }
  }
  batchRunning.value = false
  if (ok > 0) notifyPublicSitePublished('CONTENT')
  if (failures.length > 0) {
    await ElMessageBox.alert(`成功发布 ${ok} 条，失败 ${failures.length} 条：\n${failures.join('\n')}`, '批量发布结果', {
      type: 'warning',
    })
  } else {
    ElMessage.success(`批量发布完成：成功发布 ${ok} 条`)
  }
  await load()
}

async function batchOffline() {
  const pubRows = selectedRows.value.filter((r) => r.status === 'PUBLISHED')
  if (!pubRows.length) {
    ElMessage.warning('所选条目中没有处于「已发布」状态的内容')
    return
  }
  try {
    await ElMessageBox.confirm(`确认批量下线已勾选的 ${pubRows.length} 条已发布内容？`, '批量下线', {
      type: 'warning',
      confirmButtonText: '批量下线',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  batchRunning.value = true
  let ok = 0
  const failures: string[] = []
  for (const row of pubRows) {
    try {
      await offlineContent(row.id, row.lockVersion, row.draftVersion)
      ok++
    } catch (err) {
      failures.push(`#${row.id}「${row.title}」：${formatApiError(err, '被其他线上模块引用，无法下线')}`)
    }
  }
  batchRunning.value = false
  if (ok > 0) notifyPublicSitePublished('CONTENT')
  if (failures.length > 0) {
    await ElMessageBox.alert(`成功下线 ${ok} 条，失败 ${failures.length} 条：\n${failures.join('\n')}`, '批量下线结果', {
      type: 'warning',
    })
  } else {
    ElMessage.success(`已批量下线 ${ok} 条内容`)
  }
  await load()
}

watch(
  () => [route.path, route.query.unpublished, route.query.status],
  () => {
    query.keyword = ''
    query.categoryId = ''
    query.publicationStatus = typeof route.query.status === 'string' ? route.query.status : ''
    query.hasUnpublishedChanges = route.query.unpublished === '1'
    query.page = 1
    void loadCategories()
    void load()
  },
)

onMounted(() => {
  void loadCategories()
  void load()
})
</script>

<template>
  <el-card shadow="never">
    <template #header>
      <div class="head">
        <div>
          <span class="head__title">{{ pageTitle }}</span>
          <span class="head__sub">草稿修改与线上发布快照双版本隔离保护</span>
        </div>
        <div class="actions">
          <el-button
            v-if="hasCategory"
            @click="router.push({ path: '/contents/categories', query: { type: contentType } })"
          >
            管理栏目分类
          </el-button>
          <el-button
            v-if="contentType === 'CASE'"
            @click="router.push('/settings/site?tab=customerStories')"
          >
            配置底部「客户成功故事」
          </el-button>
          <el-button @click="load">刷新</el-button>
          <el-button type="primary" @click="goCreate">+ 新建内容</el-button>
        </div>
      </div>
    </template>

    <PageRelationBar
      :web-label="RELATION_CONFIG.webLabel"
      :web-path="RELATION_CONFIG.webPath"
      :relations="RELATION_CONFIG.relations"
    />

    <div class="filters">
      <el-input
        v-model="query.keyword"
        placeholder="按标题搜索..."
        clearable
        style="width: 220px"
        @keyup.enter="query.page = 1; load()"
      />
      <el-select
        v-if="hasCategory"
        v-model="query.categoryId"
        placeholder="全部分类"
        clearable
        style="width: 160px"
        @change="query.page = 1; load()"
      >
        <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
      </el-select>
      <el-select
        v-model="query.publicationStatus"
        placeholder="全部状态"
        clearable
        style="width: 140px"
        @change="query.page = 1; load()"
      >
        <el-option label="草稿未发布" value="UNPUBLISHED" />
        <el-option label="已发布线上" value="PUBLISHED" />
        <el-option label="已下线" value="OFFLINE" />
      </el-select>
      <el-checkbox v-model="query.hasUnpublishedChanges" @change="query.page = 1; load()">
        仅看有未发布修改
      </el-checkbox>
      <el-button type="primary" plain @click="query.page = 1; load()">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </div>

    <div v-if="selectedRows.length > 0 && isAdmin" class="batch-bar">
      <span>已选择 <strong>{{ selectedRows.length }}</strong> 项</span>
      <div class="batch-bar__btns">
        <el-button size="small" type="success" :loading="batchRunning" @click="batchPublish">
          批量发布待发布项
        </el-button>
        <el-button size="small" type="warning" :loading="batchRunning" @click="batchOffline">
          批量下线选中项
        </el-button>
      </div>
    </div>

    <el-table
      ref="tableRef"
      v-loading="loading"
      :data="rows"
      row-key="id"
      :row-class-name="tableRowClassName"
      border
      stripe
      @selection-change="onSelectionChange"
    >
      <el-table-column v-if="isAdmin" type="selection" width="46" />
      <el-table-column label="排序位次" width="196" align="center" class-name="sort-col-cell">
        <template #default="{ row, $index }">
          <div class="rank-cell">
            <span
              class="drag-handle"
              :class="{ 'is-disabled': !canDragSort || reordering }"
              :draggable="canDragSort && !reordering"
              :title="canDragSort ? '按住上下拖拽调整顺序' : '清空筛选条件后可拖拽调序'"
              @dragstart="onRowDragStart($index, $event)"
            >
              ⋮⋮
            </span>
            <el-popover
              :visible="rankPopoverId === row.id"
              :width="220"
              trigger="click"
              @update:visible="(v: boolean) => { if (!v && rankPopoverId === row.id) rankPopoverId = null }"
            >
              <template #reference>
                <button
                  type="button"
                  class="rank-pill"
                  :disabled="reordering"
                  title="点击输入目标位次"
                  @click="openRankPopover(row, $index)"
                >
                  #{{ rowPos($index, row) }}
                </button>
              </template>
              <div class="rank-pop">
                <div class="rank-pop__row">
                  <span>移到第</span>
                  <el-input-number
                    v-model="rankInputPos"
                    size="small"
                    :min="1"
                    :max="Math.max(1, total)"
                    :step="1"
                    controls-position="right"
                    style="width: 96px"
                    @keyup.enter="moveToPosition(row.id, rankInputPos)"
                  />
                  <span>位</span>
                </div>
                <div class="rank-pop__actions">
                  <el-button size="small" @click="rankPopoverId = null">取消</el-button>
                  <el-button size="small" type="primary" :loading="reordering" @click="moveToPosition(row.id, rankInputPos)">
                    确定
                  </el-button>
                </div>
              </div>
            </el-popover>
            <el-button
              link
              size="small"
              type="primary"
              :disabled="reordering || (canDragSort && rowPos($index, row) <= 1)"
              @click="moveToPosition(row.id, 1, '已置顶至第 1 位')"
            >
              置顶
            </el-button>
            <el-button
              link
              size="small"
              :disabled="reordering || (canDragSort ? rowPos($index, row) <= 1 : row.sortOrder <= 1)"
              @click="moveToPosition(row.id, Math.max(1, (canDragSort ? rowPos($index, row) : row.sortOrder) - 1))"
            >
              ↑
            </el-button>
            <el-button
              link
              size="small"
              :disabled="reordering || (canDragSort && rowPos($index, row) >= total)"
              @click="moveToPosition(row.id, (canDragSort ? rowPos($index, row) : row.sortOrder) + 1)"
            >
              ↓
            </el-button>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="id" label="ID" width="68" />
      <el-table-column label="封面/Logo" width="96" align="center">
        <template #default="{ row }">
          <img
            v-if="row.coverMediaId"
            :src="`/api/admin/media/${row.coverMediaId}/file`"
            :alt="row.title"
            class="thumb-img"
            loading="lazy"
          />
          <span v-else class="thumb-empty">无图</span>
        </template>
      </el-table-column>
      <el-table-column label="标题与发布状态" min-width="240">
        <template #default="{ row }">
          <div class="title-cell">
            <span class="title-cell__text">{{ row.title || (contentType === 'CUSTOMER' ? `客户标识 #${row.id}` : '未命名') }}</span>
            <el-tag v-if="row.hasUnpublishedChanges" size="small" type="warning">有未发布修改</el-tag>
          </div>
          <div
            v-if="row.status === 'PUBLISHED' && row.publishedTitle && row.publishedTitle !== row.title"
            class="online-sub"
          >
            线上标题：{{ row.publishedTitle }}
          </div>
        </template>
      </el-table-column>
      <el-table-column v-if="hasCategory" label="分类" width="140">
        <template #default="{ row }">
          <div>{{ row.categoryName || '-' }}</div>
          <div
            v-if="row.status === 'PUBLISHED' && row.publishedCategoryName && row.publishedCategoryName !== row.categoryName"
            class="online-sub"
          >
            线上：{{ row.publishedCategoryName }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag
            size="small"
            :type="row.status === 'PUBLISHED' ? 'success' : row.status === 'OFFLINE' ? 'warning' : 'info'"
          >
            {{ row.status === 'PUBLISHED' ? '已发布' : row.status === 'OFFLINE' ? '已下线' : '草稿' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="草稿与线上版本" width="140" align="center">
        <template #default="{ row }">
          v{{ row.draftVersion }} / {{ row.publishedVersion ? `v${row.publishedVersion}` : '-' }}
        </template>
      </el-table-column>
      <el-table-column label="最后更新" width="154">
        <template #default="{ row }">{{ formatTime(row.updatedAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="250" fixed="right">
        <template #default="{ row }">
          <div class="row-ops">
            <el-button link type="primary" @click="goEdit(row)">编辑</el-button>
            <el-button v-if="contentType !== 'CUSTOMER'" link type="info" @click="goPreview(row)">预览</el-button>
            <el-button link type="primary" @click="openRefDialog(row)">引用</el-button>
            <el-button link @click="handleClone(row)">克隆</el-button>
            <template v-if="isAdmin">
              <el-button
                v-if="row.hasUnpublishedChanges || row.status !== 'PUBLISHED'"
                link
                type="success"
                @click="handlePublish(row)"
              >
                发布
              </el-button>
              <el-button v-if="row.status === 'PUBLISHED'" link type="warning" @click="handleOffline(row)">
                下线
              </el-button>
              <el-button v-if="row.status !== 'PUBLISHED'" link type="danger" @click="handleDelete(row)">
                删除
              </el-button>
            </template>
          </div>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="pager"
      layout="total, prev, pager, next"
      :total="total"
      :page-size="query.pageSize"
      :current-page="query.page"
      @current-change="(p: number) => { query.page = p; load() }"
    />

    <el-dialog v-model="refDialogOpen" :title="`跨页引用追踪：${refTargetTitle}`" width="640px">
      <div v-loading="refLoading">
        <el-alert
          type="info"
          :closable="false"
          style="margin-bottom: 12px"
          title="下方列出了官网首页或其他关联内容中显式引用了本条记录的位置；存在「线上生效」引用时需先解除引用方可下线或删除。"
        />
        <el-table v-if="refItems.length > 0" :data="refItems" border size="small">
          <el-table-column prop="sourceTitle" label="引用来源" min-width="180" />
          <el-table-column label="状态" width="110" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="row.stage === 'PUBLISHED' ? 'success' : 'warning'">
                {{ row.stage === 'PUBLISHED' ? '线上生效' : '草稿引用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="fieldPath" label="位置路径" min-width="130" />
          <el-table-column label="直达" width="100" align="center">
            <template #default="{ row }">
              <el-button
                v-if="row.adminPath"
                link
                type="primary"
                size="small"
                @click="refDialogOpen = false; router.push(row.adminPath)"
              >
                去编辑 →
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-else description="暂未被首页或其他内容固定引用，发布后仍会自动出现在对应栏目列表页" />
      </div>
    </el-dialog>
  </el-card>
</template>

<style scoped>
.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.head__title {
  font-size: 16px;
  font-weight: 600;
}

.head__sub {
  margin-left: 10px;
  font-size: 12px;
  color: var(--a-text-muted);
}

.actions {
  display: flex;
  gap: 8px;
}

.filters {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.batch-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 16px;
  margin-bottom: 12px;
  background: var(--a-brand-soft);
  border: 1px solid #bfdbfe;
  border-radius: 8px;
  font-size: 13px;
  color: #1e40af;
}

.batch-bar__btns {
  display: flex;
  gap: 8px;
}

.thumb-img {
  width: 56px;
  height: 36px;
  object-fit: cover;
  border-radius: 4px;
  border: 1px solid var(--a-border);
  display: block;
  margin: 0 auto;
}

.thumb-empty {
  font-size: 11px;
  color: var(--a-text-muted);
}

.title-cell {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.title-cell__text {
  font-weight: 600;
}

.online-sub {
  font-size: 12px;
  color: #64748b;
  margin-top: 2px;
}

.pager {
  margin-top: 14px;
  justify-content: flex-end;
}

:deep(.el-table th .cell) {
  white-space: nowrap;
}

.row-ops {
  display: inline-flex;
  align-items: center;
  flex-wrap: nowrap;
  white-space: nowrap;
  gap: 10px;
}

.row-ops :deep(.el-button + .el-button) {
  margin-left: 0;
}

.drag-handle {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 24px;
  border-radius: 4px;
  color: #64748b;
  cursor: grab;
  user-select: none;
  font-weight: 700;
  letter-spacing: 0;
  flex-shrink: 0;
}

:deep(.sort-col-cell .cell) {
  padding-left: 8px;
  padding-right: 8px;
  overflow: visible;
  text-overflow: clip;
}

.drag-handle:hover:not(.is-disabled) {
  background: #eff6ff;
  color: #2563eb;
}

.drag-handle.is-disabled {
  color: #cbd5e1;
  cursor: not-allowed;
}

:deep(.el-table__row.is-dragging-row) {
  opacity: 0.55;
  background: #eff6ff !important;
}

:deep(.el-table__row.is-drag-over-row td) {
  border-top: 2px solid #2563eb !important;
}

.rank-cell {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  white-space: nowrap;
}

.rank-cell :deep(.el-button + .el-button) {
  margin-left: 0;
}

.rank-pill {
  border: 1px solid #bfdbfe;
  background: #eff6ff;
  color: #1d4ed8;
  border-radius: 999px;
  padding: 1px 9px;
  font-size: 12px;
  font-weight: 600;
  line-height: 20px;
  cursor: pointer;
  font-variant-numeric: tabular-nums;
}

.rank-pill:hover:not(:disabled) {
  background: #dbeafe;
  border-color: #2563eb;
}

.rank-pop__row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: #334155;
  margin-bottom: 10px;
}

.rank-pop__actions {
  display: flex;
  justify-content: flex-end;
  gap: 6px;
}
</style>
