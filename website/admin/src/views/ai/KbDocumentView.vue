<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createAiDocument,
  deleteAiDocument,
  getAiDocument,
  importAiDocument,
  listAiChunks,
  listAiDocuments,
  syncCmsToKb,
  updateAiDocument,
  type KbChunkItem,
  type KbDocType,
  type KbDocumentSummary,
} from '@/api/ai'
import AiReadinessBar from '@/components/ai/AiReadinessBar.vue'
import { useAuth } from '@/stores/auth'
import { formatApiError, formatTime } from '@/utils/format'
import { renderSafeMarkdown } from '@/utils/markdown'

const route = useRoute()
const router = useRouter()
const { current } = useAuth()
const isAdmin = computed(() => current.value?.role === 'ADMIN')

const readinessRef = ref<InstanceType<typeof AiReadinessBar> | null>(null)
const loading = ref(false)
const syncing = ref(false)
const rows = ref<KbDocumentSummary[]>([])
const total = ref(0)

const activeTab = ref<'ALL' | 'MANUAL' | 'FAQ' | 'CMS_SYNC'>('ALL')

const query = reactive({
  categoryTag: '',
  enabled: '' as '' | 'true' | 'false',
  keyword: '',
  page: 1,
  pageSize: 20,
})

const CATEGORY_PRESETS = ['产品能力', '公司介绍', '客户案例', '数字供应链专题', '硬件物联', '常见问答', '售前边界']

function sourceLabelMeta(row: KbDocumentSummary): { label: string; tagType: 'primary' | 'success' | 'info' | 'warning' } {
  if (row.docType === 'MANUAL') return { label: '手动文档', tagType: 'primary' }
  if (row.docType === 'FAQ') return { label: '常见问答 FAQ', tagType: 'success' }
  switch (row.sourceContentType) {
    case 'PRODUCT':
      return { label: '官网 · 产品', tagType: 'info' }
    case 'CASE':
      return { label: '官网 · 客户案例', tagType: 'info' }
    case 'NEWS':
      return { label: '官网 · 企业资讯', tagType: 'info' }
    case 'SERVICE_PAGE':
      return { label: '官网 · 数字供应链专题', tagType: 'warning' }
    case 'ABOUT':
    case 'CONTACT':
      return { label: '官网 · 关于/联系', tagType: 'info' }
    default:
      return { label: '官网自动同步', tagType: 'info' }
  }
}

// 宽屏 70% 抽屉编辑器
const editOpen = ref(false)
const editMode = ref<'create' | 'edit'>('create')
const editSaving = ref(false)
const editReadOnly = ref(false)
const previewMode = ref<'split' | 'edit' | 'preview'>('split')
const editForm = reactive({
  id: '',
  title: '',
  docType: 'MANUAL' as KbDocType,
  categoryTag: '产品能力',
  rawContent: '',
  enabled: true,
  lockVersion: 0,
})

const renderedPreviewHtml = computed(() => renderSafeMarkdown(editForm.rawContent))

const PRODUCT_TEMPLATE = `## 产品定位与适用场景
简要说明该产品解决的核心业务痛点，以及最适合哪些行业/规模的企业客户。

## 核心功能模块
- **模块一**：说明具体能力与客户价值
- **模块二**：说明协同流程、移动端/硬件集成特点
- **模块三**：说明数据分析与风控预警能力

## 典型客户成效与交付周期
- 标杆成效：例如订单处理效率提升 XX%，对账准确率 XX%
- 标准交付周期：通常为 X～X 周（支持按需分阶段上线）`

const FAQ_TEMPLATE = `## 客户常见提问
在这里写清楚客户通常会怎么问（可补充常见同义说法）。

## 标准专业答复
直接给出清晰、重点明确的官方回答，避免模糊措辞。

## 推荐引导动作
如需结合客户具体业务评估，可引导其告知车队/仓储规模或预约顾问演示。`

// 导入弹窗
const importOpen = ref(false)
const importLoading = ref(false)
const importCategoryTag = ref('产品能力')
const importFile = ref<File | null>(null)

// 片段查看抽屉
const chunkDrawerOpen = ref(false)
const chunkLoading = ref(false)
const chunkDocTitle = ref('')
const chunkItems = ref<KbChunkItem[]>([])

async function load() {
  loading.value = true
  try {
    const res = await listAiDocuments({
      docType: activeTab.value === 'ALL' ? undefined : activeTab.value,
      categoryTag: query.categoryTag.trim() || undefined,
      enabled: query.enabled === '' ? undefined : query.enabled === 'true',
      keyword: query.keyword.trim() || undefined,
      page: query.page,
      pageSize: query.pageSize,
    })
    rows.value = res.items
    total.value = res.total
  } catch (err) {
    ElMessage.error(formatApiError(err, '知识库文档加载失败'))
  } finally {
    loading.value = false
  }
}

function onTabChange() {
  query.page = 1
  void load()
}

function resetFilters() {
  query.categoryTag = ''
  query.enabled = ''
  query.keyword = ''
  query.page = 1
  void load()
}

function openCreate(defaultType: KbDocType = 'MANUAL') {
  editMode.value = 'create'
  editReadOnly.value = false
  previewMode.value = 'split'
  Object.assign(editForm, {
    id: '',
    title: '',
    docType: defaultType,
    categoryTag: defaultType === 'FAQ' ? '常见问答' : '产品能力',
    rawContent: '',
    enabled: true,
    lockVersion: 0,
  })
  editOpen.value = true
}

async function openEditById(docId: string) {
  try {
    const detail = await getAiDocument(docId)
    editMode.value = 'edit'
    editReadOnly.value = detail.docType === 'CMS_SYNC'
    previewMode.value = detail.docType === 'CMS_SYNC' ? 'preview' : 'split'
    Object.assign(editForm, {
      id: detail.id,
      title: detail.title,
      docType: detail.docType,
      categoryTag: detail.categoryTag,
      rawContent: detail.rawContent,
      enabled: detail.enabled,
      lockVersion: detail.lockVersion,
    })
    editOpen.value = true
  } catch (err) {
    ElMessage.error(formatApiError(err, '读取文档详情失败'))
  }
}

function applyTemplate(kind: 'product' | 'faq') {
  const tpl = kind === 'product' ? PRODUCT_TEMPLATE : FAQ_TEMPLATE
  if (kind === 'faq' && editMode.value === 'create') {
    editForm.docType = 'FAQ'
    editForm.categoryTag = '常见问答'
  }
  if (editForm.rawContent.trim()) {
    void ElMessageBox.confirm('当前正文已有内容，套用模板将追加到末尾，是否继续？', '套用内容模板', {
      confirmButtonText: '追加模板',
      cancelButtonText: '取消',
      type: 'info',
    })
      .then(() => {
        editForm.rawContent = `${editForm.rawContent.trim()}\n\n${tpl}`
      })
      .catch(() => {})
  } else {
    editForm.rawContent = tpl
  }
}

async function submitEdit() {
  if (editReadOnly.value) {
    editOpen.value = false
    return
  }
  if (!editForm.title.trim()) {
    ElMessage.warning('请填写文档标题')
    return
  }
  if (!editForm.rawContent.trim()) {
    ElMessage.warning('请填写文档正文内容')
    return
  }
  editSaving.value = true
  try {
    if (editMode.value === 'create') {
      await createAiDocument({
        title: editForm.title.trim(),
        docType: editForm.docType,
        categoryTag: editForm.categoryTag.trim() || '产品能力',
        rawContent: editForm.rawContent,
        enabled: editForm.enabled,
      })
      ElMessage.success('已创建知识文档并更新检索索引')
    } else {
      await updateAiDocument(editForm.id, {
        title: editForm.title.trim(),
        categoryTag: editForm.categoryTag.trim() || '产品能力',
        rawContent: editForm.rawContent,
        enabled: editForm.enabled,
        expectedLockVersion: editForm.lockVersion,
      })
      ElMessage.success('已保存更新并刷新知识索引')
    }
    editOpen.value = false
    await load()
    void readinessRef.value?.refresh()
  } catch (err) {
    ElMessage.error(formatApiError(err, '保存知识文档失败'))
  } finally {
    editSaving.value = false
  }
}

async function toggleEnabled(row: KbDocumentSummary, nextVal: boolean) {
  try {
    const detail = await getAiDocument(row.id)
    await updateAiDocument(row.id, {
      title: detail.title,
      categoryTag: detail.categoryTag,
      rawContent: detail.rawContent,
      enabled: nextVal,
      expectedLockVersion: detail.lockVersion,
    })
    row.enabled = nextVal
    ElMessage.success(nextVal ? '已启用该知识文档' : '已停用该知识文档')
    void readinessRef.value?.refresh()
  } catch (err) {
    ElMessage.error(formatApiError(err, '切换启用状态失败'))
    await load()
  }
}

async function handleDelete(row: KbDocumentSummary) {
  try {
    await ElMessageBox.confirm(`确认删除知识文档「${row.title}」？删除后 AI 将不再参考该文档。`, '删除文档', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteAiDocument(row.id)
    ElMessage.success('已删除文档')
    await load()
    void readinessRef.value?.refresh()
  } catch (err) {
    ElMessage.error(formatApiError(err, '删除文档失败'))
  }
}

async function openChunks(row: KbDocumentSummary) {
  chunkDocTitle.value = row.title
  chunkDrawerOpen.value = true
  chunkLoading.value = true
  chunkItems.value = []
  try {
    chunkItems.value = await listAiChunks(row.id)
  } catch (err) {
    ElMessage.error(formatApiError(err, '读取知识段落失败'))
  } finally {
    chunkLoading.value = false
  }
}

function onImportFileChange(e: Event) {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0] ?? null
  if (!file) {
    importFile.value = null
    return
  }
  const lower = file.name.toLowerCase()
  if (!lower.endsWith('.md') && !lower.endsWith('.txt')) {
    ElMessage.warning('仅支持导入 .md 或 .txt 文件')
    input.value = ''
    importFile.value = null
    return
  }
  if (file.size > 2 * 1024 * 1024) {
    ElMessage.warning('文件大小不能超过 2MB')
    input.value = ''
    importFile.value = null
    return
  }
  importFile.value = file
}

async function submitImport() {
  if (!importFile.value) {
    ElMessage.warning('请先选择 .md 或 .txt 文件')
    return
  }
  importLoading.value = true
  try {
    const doc = await importAiDocument(importFile.value, importCategoryTag.value)
    ElMessage.success(`导入成功：「${doc.title}」（已拆分为 ${doc.chunkCount} 段知识）`)
    importOpen.value = false
    importFile.value = null
    await load()
    void readinessRef.value?.refresh()
  } catch (err) {
    ElMessage.error(formatApiError(err, '导入文档失败'))
  } finally {
    importLoading.value = false
  }
}

async function handleSyncCms() {
  try {
    await ElMessageBox.confirm(
      '将自动同步当前官网已发布的产品、客户案例、企业资讯、数字供应链专题与公司介绍至 AI 知识库，同时清理已下线内容。确认同步？',
      '同步官网已发布内容',
      { confirmButtonText: '立即同步', cancelButtonText: '取消', type: 'info' },
    )
  } catch {
    return
  }
  syncing.value = true
  try {
    const res = await syncCmsToKb()
    ElMessage.success(`同步完成：更新 ${res.syncedCount} 篇，清理失效 ${res.disabledCount} 篇`)
    await load()
    void readinessRef.value?.refresh()
  } catch (err) {
    ElMessage.error(formatApiError(err, '同步官网内容失败'))
  } finally {
    syncing.value = false
  }
}

watch(
  () => route.query.docId,
  (docId) => {
    if (typeof docId === 'string' && docId.trim()) {
      void openEditById(docId.trim())
      const nextQuery = { ...route.query }
      delete nextQuery.docId
      void router.replace({ query: nextQuery })
    }
  },
  { immediate: true },
)

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="kb-page">
    <AiReadinessBar ref="readinessRef" />

    <el-card shadow="never">
      <template #header>
        <div class="head">
          <div>
            <span class="head__title">企业知识库</span>
            <span class="head__sub">维护 AI 顾问的官方资料，保存后自动生效</span>
          </div>
          <div class="head__actions">
            <el-button v-if="isAdmin" :loading="syncing" @click="handleSyncCms">一键同步官网内容</el-button>
            <el-button @click="importOpen = true">导入文件 (.md/.txt)</el-button>
            <el-button type="primary" @click="openCreate('MANUAL')">+ 新建文档</el-button>
          </div>
        </div>
      </template>

      <!-- 顶部 Tab 分类 -->
      <el-tabs v-model="activeTab" class="kb-tabs" @tab-change="onTabChange">
        <el-tab-pane label="全部" name="ALL" />
        <el-tab-pane label="业务文档" name="MANUAL" />
        <el-tab-pane label="常见问答 FAQ" name="FAQ" />
        <el-tab-pane label="官网自动同步" name="CMS_SYNC" />
      </el-tabs>

      <div class="filters">
        <el-input
          v-model="query.keyword"
          placeholder="搜索文档标题或正文关键词..."
          clearable
          style="width: 260px"
          @keyup.enter="query.page = 1; load()"
        />
        <el-select
          v-model="query.categoryTag"
          placeholder="全部分类标签"
          clearable
          filterable
          allow-create
          style="width: 160px"
          @change="query.page = 1; load()"
        >
          <el-option v-for="tag in CATEGORY_PRESETS" :key="tag" :label="tag" :value="tag" />
        </el-select>
        <el-select v-model="query.enabled" placeholder="全部状态" clearable style="width: 120px" @change="query.page = 1; load()">
          <el-option label="已启用" value="true" />
          <el-option label="已停用" value="false" />
        </el-select>
        <el-button type="primary" plain @click="query.page = 1; load()">查询</el-button>
        <el-button @click="resetFilters">重置</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column label="文档标题" min-width="260">
          <template #default="{ row }">
            <button type="button" class="title-link" @click="openEditById(row.id)">{{ row.title }}</button>
          </template>
        </el-table-column>
        <el-table-column label="来源" width="168" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="sourceLabelMeta(row).tagType" effect="plain">
              {{ sourceLabelMeta(row).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="categoryTag" label="分类标签" width="130" align="center" />
        <el-table-column label="知识段落" width="94" align="center">
          <template #default="{ row }">
            <button type="button" class="chunk-link" @click="openChunks(row)">{{ row.chunkCount }} 段</button>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tooltip v-if="row.lastError" :content="row.lastError" placement="top">
              <el-tag size="small" type="danger">异常</el-tag>
            </el-tooltip>
            <el-tag v-else-if="row.syncStatus === 'READY'" size="small" type="success" effect="plain">已就绪</el-tag>
            <el-tag v-else size="small" type="info">处理中</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="启用" width="84" align="center">
          <template #default="{ row }">
            <el-switch
              :model-value="row.enabled"
              size="small"
              @change="(v: string | number | boolean) => toggleEnabled(row, Boolean(v))"
            />
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="156">
          <template #default="{ row }">{{ formatTime(row.updatedAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <div class="row-ops">
              <el-button link type="primary" @click="openEditById(row.id)">
                {{ row.docType === 'CMS_SYNC' ? '查看' : '编辑' }}
              </el-button>
              <el-button link @click="openChunks(row)">段落</el-button>
              <el-button v-if="isAdmin" link type="danger" @click="handleDelete(row)">删除</el-button>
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
    </el-card>

    <!-- 70% 宽屏抽屉编辑器（左右 Markdown 实时预览 + 一键套用模板） -->
    <el-drawer
      v-model="editOpen"
      :title="editReadOnly ? `查看官网同步文档 · ${editForm.title}` : editMode === 'create' ? '新建知识文档' : '编辑知识文档'"
      size="70%"
      destroy-on-close
    >
      <div class="editor-drawer">
        <el-alert
          v-if="editReadOnly"
          type="info"
          :closable="false"
          show-icon
          style="margin-bottom: 14px"
          title="该文档由官网已发布内容自动同步生成。如需修改正文，请在对应官网内容页发布更新后点击「一键同步官网内容」。"
        />

        <el-form label-width="88px" class="editor-meta-form">
          <el-row :gutter="14">
            <el-col :span="12">
              <el-form-item label="文档标题" required>
                <el-input
                  v-model="editForm.title"
                  :disabled="editReadOnly"
                  maxlength="160"
                  placeholder="例如：W300 智能手表核心功能与落地场景"
                />
              </el-form-item>
            </el-col>
            <el-col :span="6">
              <el-form-item label="文档类型">
                <el-select v-model="editForm.docType" :disabled="editMode === 'edit' || editReadOnly" style="width: 100%">
                  <el-option label="业务文档" value="MANUAL" />
                  <el-option label="常见问答 FAQ" value="FAQ" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="6">
              <el-form-item label="分类标签">
                <el-select v-model="editForm.categoryTag" :disabled="editReadOnly" filterable allow-create style="width: 100%">
                  <el-option v-for="tag in CATEGORY_PRESETS" :key="tag" :label="tag" :value="tag" />
                </el-select>
              </el-form-item>
            </el-col>
          </el-row>

          <div class="editor-toolbar">
            <div class="editor-toolbar__left">
              <el-switch
                v-model="editForm.enabled"
                :disabled="editReadOnly"
                active-text="启用（参与 AI 回答）"
                inactive-text="暂不启用"
              />
              <template v-if="!editReadOnly">
                <el-button size="small" plain @click="applyTemplate('product')">套用产品介绍模板</el-button>
                <el-button size="small" plain @click="applyTemplate('faq')">套用 FAQ 模板</el-button>
              </template>
            </div>
            <el-radio-group v-if="!editReadOnly" v-model="previewMode" size="small">
              <el-radio-button value="split">左右对照</el-radio-button>
              <el-radio-button value="edit">纯编辑</el-radio-button>
              <el-radio-button value="preview">纯预览</el-radio-button>
            </el-radio-group>
          </div>
        </el-form>

        <div class="editor-workspace" :class="`mode-${editReadOnly ? 'preview' : previewMode}`">
          <div v-if="!editReadOnly && previewMode !== 'preview'" class="editor-pane editor-pane--input">
            <div class="pane-head">正文编辑（支持标题、加粗与列表）</div>
            <el-input
              v-model="editForm.rawContent"
              type="textarea"
              :rows="20"
              resize="none"
              class="content-textarea"
              placeholder="建议用 ## 分节书写产品亮点、参数或常见问答，保存后系统会自动分段整理供 AI 参考..."
            />
          </div>

          <div v-if="editReadOnly || previewMode !== 'edit'" class="editor-pane editor-pane--preview">
            <div class="pane-head">实时排版预览</div>
            <div v-if="editForm.rawContent.trim()" class="md-preview" v-html="renderedPreviewHtml" />
            <div v-else class="md-empty">在左侧输入内容，或点击上方「套用模板」快速开始</div>
          </div>
        </div>
      </div>

      <template #footer>
        <div class="drawer-footer">
          <el-button @click="editOpen = false">{{ editReadOnly ? '关闭' : '取消' }}</el-button>
          <el-button v-if="!editReadOnly" type="primary" :loading="editSaving" @click="submitEdit">
            保存并更新知识
          </el-button>
        </div>
      </template>
    </el-drawer>

    <!-- 导入弹窗 -->
    <el-dialog v-model="importOpen" title="导入本地文档 (.md / .txt)" width="480px">
      <el-form label-width="96px">
        <el-form-item label="分类标签">
          <el-select v-model="importCategoryTag" filterable allow-create style="width: 100%">
            <el-option v-for="tag in CATEGORY_PRESETS" :key="tag" :label="tag" :value="tag" />
          </el-select>
        </el-form-item>
        <el-form-item label="选择文件" required>
          <input type="file" accept=".md,.txt" @change="onImportFileChange" />
          <div class="hint">支持 UTF-8 编码的 .md 或 .txt 文件，单文件不超过 2MB。</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="importOpen = false">取消</el-button>
        <el-button type="primary" :loading="importLoading" @click="submitImport">开始导入</el-button>
      </template>
    </el-dialog>

    <!-- 段落查看抽屉 -->
    <el-drawer v-model="chunkDrawerOpen" :title="`知识段落预览 · ${chunkDocTitle}`" size="540px">
      <div v-loading="chunkLoading" class="chunk-list">
        <el-empty v-if="!chunkLoading && chunkItems.length === 0" description="该文档暂无整理段落" />
        <div v-for="c in chunkItems" :key="c.id" class="chunk-card">
          <div class="chunk-card__head">
            <div class="chunk-card__left">
              <el-tag size="small" effect="plain">第 {{ c.chunkIndex + 1 }} 段</el-tag>
              <strong>{{ c.heading || '正文段落' }}</strong>
            </div>
            <div class="chunk-card__meta">
              <span>{{ c.charCount }} 字</span>
              <el-tag size="small" :type="c.hasEmbedding ? 'success' : 'info'" effect="plain">
                {{ c.hasEmbedding ? '语义增强' : '智能全文' }}
              </el-tag>
            </div>
          </div>
          <p class="chunk-card__body">{{ c.content }}</p>
        </div>
      </div>
    </el-drawer>
  </div>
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

.head__actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.kb-tabs :deep(.el-tabs__header) {
  margin-bottom: 12px;
}

.filters {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.title-link {
  border: none;
  background: transparent;
  padding: 0;
  color: #0f172a;
  font-weight: 500;
  font-size: 13.5px;
  text-align: left;
  cursor: pointer;
}

.title-link:hover {
  color: #2563eb;
  text-decoration: underline;
}

.chunk-link {
  border: none;
  background: transparent;
  color: #2563eb;
  cursor: pointer;
  font-size: 13px;
  padding: 0;
}

.chunk-link:hover {
  text-decoration: underline;
}

.row-ops {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  white-space: nowrap;
}

.row-ops :deep(.el-button + .el-button) {
  margin-left: 0;
}

.pager {
  margin-top: 14px;
  justify-content: flex-end;
}

.editor-drawer {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.editor-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 12px;
  padding: 10px 12px;
  border-radius: 8px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
}

.editor-toolbar__left {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.editor-workspace {
  flex: 1;
  display: grid;
  gap: 14px;
  min-height: 460px;
}

.editor-workspace.mode-split {
  grid-template-columns: 1fr 1fr;
}

.editor-workspace.mode-edit,
.editor-workspace.mode-preview {
  grid-template-columns: 1fr;
}

.editor-pane {
  display: flex;
  flex-direction: column;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  overflow: hidden;
  background: #ffffff;
}

.pane-head {
  padding: 8px 12px;
  font-size: 12px;
  font-weight: 600;
  color: #475569;
  background: #f8fafc;
  border-bottom: 1px solid #e2e8f0;
}

.content-textarea {
  flex: 1;
}

.content-textarea :deep(textarea) {
  height: 100%;
  min-height: 440px;
  border: none;
  box-shadow: none;
  padding: 12px;
  font-size: 13.5px;
  line-height: 1.7;
}

.md-preview {
  flex: 1;
  padding: 14px 16px;
  overflow-y: auto;
  max-height: 520px;
  font-size: 13.5px;
  line-height: 1.75;
  color: #1e293b;
}

.md-preview :deep(h1),
.md-preview :deep(h2),
.md-preview :deep(h3),
.md-preview :deep(h4) {
  margin: 12px 0 6px;
  color: #0f172a;
  font-weight: 600;
}

.md-preview :deep(h2) {
  font-size: 15.5px;
  padding-bottom: 4px;
  border-bottom: 1px solid #f1f5f9;
}

.md-preview :deep(p) {
  margin: 6px 0;
}

.md-preview :deep(ul),
.md-preview :deep(ol) {
  margin: 6px 0;
  padding-left: 20px;
}

.md-preview :deep(li) {
  margin: 3px 0;
}

.md-preview :deep(blockquote) {
  margin: 8px 0;
  padding: 6px 12px;
  border-left: 3px solid #cbd5e1;
  background: #f8fafc;
  color: #475569;
}

.md-preview :deep(code) {
  padding: 1px 5px;
  border-radius: 4px;
  background: #f1f5f9;
  font-size: 12px;
}

.md-empty {
  padding: 40px 20px;
  text-align: center;
  color: #94a3b8;
  font-size: 13px;
}

.drawer-footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.hint {
  margin-top: 6px;
  font-size: 12px;
  color: var(--a-text-muted);
}

.chunk-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.chunk-card {
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 12px 14px;
  background: #f8fafc;
}

.chunk-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
  flex-wrap: wrap;
}

.chunk-card__left,
.chunk-card__meta {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12.5px;
}

.chunk-card__meta {
  color: var(--a-text-muted);
}

.chunk-card__body {
  margin: 0;
  font-size: 13px;
  line-height: 1.65;
  color: #334155;
  white-space: pre-wrap;
}
</style>
