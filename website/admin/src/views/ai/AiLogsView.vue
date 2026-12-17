<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { convertAiLogToFaq, listAiLogs, type AiCardItem, type AiChatLogItem } from '@/api/ai'
import AiReadinessBar from '@/components/ai/AiReadinessBar.vue'
import { formatApiError, formatTime } from '@/utils/format'
import { renderSafeMarkdown, stripMarkdownPlainText } from '@/utils/markdown'

const router = useRouter()
const readinessRef = ref<InstanceType<typeof AiReadinessBar> | null>(null)

const loading = ref(false)
const rows = ref<AiChatLogItem[]>([])
const total = ref(0)

const query = reactive({
  hitStatus: '',
  feedback: '',
  keyword: '',
  dateRange: [] as string[],
  page: 1,
  pageSize: 20,
})

// 详情抽屉
const detailOpen = ref(false)
const activeLog = ref<AiChatLogItem | null>(null)
const debugCollapse = ref<string[]>([])

// 转为 FAQ 弹窗
const faqOpen = ref(false)
const faqSaving = ref(false)
const faqForm = reactive({
  logId: '',
  title: '',
  categoryTag: '常见问答',
  answer: '',
})

const parsedActiveCards = computed<AiCardItem[]>(() => {
  const raw = activeLog.value?.recommendedCardsJson
  if (!raw) return []
  try {
    const parsed = JSON.parse(raw)
    return Array.isArray(parsed) ? parsed : []
  } catch {
    return []
  }
})

function hitStatusMeta(status: string) {
  if (status === 'HIT') return { label: '命中知识', type: 'success' as const }
  if (status === 'OUT_OF_SCOPE') return { label: '超出范围', type: 'warning' as const }
  if (status === 'LOW_CONFIDENCE') return { label: '参考度低', type: 'warning' as const }
  return { label: '异常', type: 'danger' as const }
}

function feedbackMeta(fb: string | null) {
  if (fb === 'UP') return { label: '有帮助', type: 'success' as const }
  if (fb === 'DOWN') return { label: '待改进', type: 'danger' as const }
  return { label: '-', type: 'info' as const }
}

function cardTypeLabel(contentType: string) {
  switch (contentType) {
    case 'PRODUCT':
      return '核心产品'
    case 'CASE':
      return '客户案例'
    case 'NEWS':
      return '企业资讯'
    case 'SERVICE_PAGE':
      return '数字供应链专题'
    case 'ABOUT':
      return '公司介绍'
    case 'BROWSE':
      return '原版官网入口'
    default:
      return '推荐内容'
  }
}

async function load() {
  loading.value = true
  try {
    const res = await listAiLogs({
      hitStatus: query.hitStatus || undefined,
      feedback: query.feedback || undefined,
      keyword: query.keyword.trim() || undefined,
      from: query.dateRange?.[0] || undefined,
      to: query.dateRange?.[1] || undefined,
      page: query.page,
      pageSize: query.pageSize,
    })
    rows.value = res.items
    total.value = res.total
  } catch (err) {
    ElMessage.error(formatApiError(err, '访客需求池加载失败'))
  } finally {
    loading.value = false
  }
}

function toggleQuickAttention() {
  if (query.hitStatus === 'NEEDS_ATTENTION') {
    query.hitStatus = ''
  } else {
    query.hitStatus = 'NEEDS_ATTENTION'
    query.feedback = ''
  }
  query.page = 1
  void load()
}

function filterDownVotes() {
  if (query.feedback === 'DOWN') {
    query.feedback = ''
  } else {
    query.hitStatus = ''
    query.feedback = 'DOWN'
  }
  query.page = 1
  void load()
}

function resetFilters() {
  query.hitStatus = ''
  query.feedback = ''
  query.keyword = ''
  query.dateRange = []
  query.page = 1
  void load()
}

function openDetail(row: AiChatLogItem) {
  activeLog.value = row
  debugCollapse.value = []
  detailOpen.value = true
}

function openToFaq(row: AiChatLogItem) {
  faqForm.logId = row.id
  faqForm.title = row.userQuery
  faqForm.categoryTag = '常见问答'
  faqForm.answer = ''
  faqOpen.value = true
}

function openKbDoc(docId: string) {
  if (!docId) return
  void router.push({ path: '/ai/knowledge', query: { docId } })
}

function formatJson(raw: string | null) {
  if (!raw) return '[]'
  try {
    return JSON.stringify(JSON.parse(raw), null, 2)
  } catch {
    return raw
  }
}

async function submitToFaq() {
  if (!faqForm.title.trim()) {
    ElMessage.warning('请填写标准问题')
    return
  }
  faqSaving.value = true
  try {
    const doc = await convertAiLogToFaq(faqForm.logId, {
      title: faqForm.title.trim(),
      answer: faqForm.answer.trim(),
      categoryTag: faqForm.categoryTag.trim() || '常见问答',
    })
    ElMessage.success(`已转为 FAQ 草稿：「${doc.title}」（可在企业知识库中核对启用）`)
    faqOpen.value = false
    await load()
    if (activeLog.value && activeLog.value.id === faqForm.logId) {
      activeLog.value = rows.value.find((r) => r.id === faqForm.logId) ?? activeLog.value
    }
    void readinessRef.value?.refresh()
  } catch (err) {
    ElMessage.error(formatApiError(err, '转为 FAQ 草稿失败'))
  } finally {
    faqSaving.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="logs-page">
    <AiReadinessBar ref="readinessRef" />

    <el-card shadow="never">
      <template #header>
        <div class="head">
          <div>
            <span class="head__title">访客需求池</span>
            <span class="head__sub">查看官网客户真实提问，快速发现知识盲区并沉淀为常见问答 FAQ</span>
          </div>
          <div class="head__ops">
            <el-button
              size="small"
              :type="query.hitStatus === 'NEEDS_ATTENTION' ? 'danger' : 'default'"
              plain
              @click="toggleQuickAttention"
            >
              只看未命中 / 待补充
            </el-button>
            <el-button
              size="small"
              :type="query.feedback === 'DOWN' ? 'warning' : 'default'"
              plain
              @click="filterDownVotes"
            >
              只看点踩
            </el-button>
            <el-button size="small" @click="load">刷新</el-button>
          </div>
        </div>
      </template>

      <div class="filters">
        <el-input
          v-model="query.keyword"
          placeholder="搜索访客提问或回复关键词..."
          clearable
          style="width: 240px"
          @keyup.enter="query.page = 1; load()"
        />
        <el-select v-model="query.hitStatus" placeholder="命中状态" clearable style="width: 160px" @change="query.page = 1; load()">
          <el-option label="命中知识" value="HIT" />
          <el-option label="待补充（未命中/超范围）" value="NEEDS_ATTENTION" />
          <el-option label="参考度低" value="LOW_CONFIDENCE" />
          <el-option label="超出范围" value="OUT_OF_SCOPE" />
        </el-select>
        <el-select v-model="query.feedback" placeholder="访客反馈" clearable style="width: 120px" @change="query.page = 1; load()">
          <el-option label="有帮助" value="UP" />
          <el-option label="待改进" value="DOWN" />
        </el-select>
        <el-date-picker
          v-model="query.dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          style="width: 250px"
          @change="query.page = 1; load()"
        />
        <el-button type="primary" plain @click="query.page = 1; load()">查询</el-button>
        <el-button @click="resetFilters">重置</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column label="访客提问" min-width="220">
          <template #default="{ row }">
            <button type="button" class="query-link" @click="openDetail(row)">{{ row.userQuery }}</button>
          </template>
        </el-table-column>
        <el-table-column label="AI 回复摘要" min-width="260">
          <template #default="{ row }">
            <div class="reply-summary">{{ stripMarkdownPlainText(row.assistantReply, 90) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="命中状态" width="98" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="hitStatusMeta(row.hitStatus).type" effect="plain">
              {{ hitStatusMeta(row.hitStatus).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="反馈" width="84" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.feedback" size="small" :type="feedbackMeta(row.feedback).type" effect="plain">
              {{ feedbackMeta(row.feedback).label }}
            </el-tag>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column label="FAQ 沉淀" width="102" align="center">
          <template #default="{ row }">
            <el-tag
              v-if="row.convertedFaqDocId"
              size="small"
              type="success"
              class="clickable-tag"
              @click="openKbDoc(row.convertedFaqDocId)"
            >
              已转 FAQ
            </el-tag>
            <span v-else class="muted">未转换</span>
          </template>
        </el-table-column>
        <el-table-column label="提问时间" width="156">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="176" fixed="right">
          <template #default="{ row }">
            <div class="row-ops">
              <el-button link type="primary" @click="openDetail(row)">查看详情</el-button>
              <el-button link type="success" @click="openToFaq(row)">
                {{ row.convertedFaqDocId ? '再次转 FAQ' : '转为 FAQ' }}
              </el-button>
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

    <!-- 详情抽屉（全面去 JSON + Markdown 排版渲染 + 可视化卡片） -->
    <el-drawer v-model="detailOpen" title="对话记录详情" size="560px">
      <template v-if="activeLog">
        <div class="detail-meta">
          <el-tag size="small" :type="hitStatusMeta(activeLog.hitStatus).type">
            {{ hitStatusMeta(activeLog.hitStatus).label }}
          </el-tag>
          <el-tag v-if="activeLog.feedback" size="small" :type="feedbackMeta(activeLog.feedback).type" effect="plain">
            {{ feedbackMeta(activeLog.feedback).label }}
          </el-tag>
          <el-tag
            v-if="activeLog.convertedFaqDocId"
            size="small"
            type="success"
            class="clickable-tag"
            @click="openKbDoc(activeLog.convertedFaqDocId)"
          >
            已转 FAQ · 查看文档
          </el-tag>
          <span class="muted">响应 {{ activeLog.latencyMs }} ms</span>
          <span class="muted">{{ formatTime(activeLog.createdAt) }}</span>
        </div>

        <div class="detail-block">
          <div class="detail-label">访客提问</div>
          <div class="detail-question">{{ activeLog.userQuery }}</div>
        </div>

        <div class="detail-block">
          <div class="detail-label">AI 回复内容</div>
          <div class="detail-md" v-html="renderSafeMarkdown(activeLog.assistantReply)" />
        </div>

        <div class="detail-block">
          <div class="detail-label">引用的企业知识文档</div>
          <div v-if="activeLog.matchedDocs && activeLog.matchedDocs.length" class="doc-tags">
            <el-tag
              v-for="doc in activeLog.matchedDocs"
              :key="doc.docId"
              type="primary"
              effect="plain"
              class="clickable-tag"
              @click="openKbDoc(doc.docId)"
            >
              {{ doc.title }}
            </el-tag>
          </div>
          <div v-else class="muted">本次回答未引用特定知识文档</div>
        </div>

        <div class="detail-block">
          <div class="detail-label">前台展示的推荐卡片</div>
          <div v-if="parsedActiveCards.length" class="mini-cards">
            <div v-for="c in parsedActiveCards" :key="`${c.contentType}-${c.id}`" class="mini-card">
              <div class="mini-card__head">
                <el-tag size="small" effect="plain">{{ cardTypeLabel(c.contentType) }}</el-tag>
                <span class="mini-card__url">{{ c.url }}</span>
              </div>
              <strong class="mini-card__title">{{ c.title }}</strong>
              <p class="mini-card__desc">{{ c.summary || c.reason }}</p>
            </div>
          </div>
          <div v-else class="muted">本次对话未推送业务卡片</div>
        </div>

        <div class="detail-actions">
          <el-button type="primary" @click="openToFaq(activeLog)">一键转为 FAQ 草稿</el-button>
        </div>

        <!-- 默认折叠的开发者调试数据 -->
        <el-collapse v-model="debugCollapse" class="debug-collapse">
          <el-collapse-item name="debug">
            <template #title>
              <span class="debug-title">开发者调试数据（原始日志快照）</span>
            </template>
            <div class="debug-sec">
              <div class="debug-label">记录 ID：#{{ activeLog.id }} ｜ 会话：{{ activeLog.sessionId }}</div>
              <div class="debug-label">命中段落 ID</div>
              <pre class="detail-pre">{{ formatJson(activeLog.matchedChunkIdsJson) }}</pre>
              <div class="debug-label" style="margin-top: 10px">推荐卡片原始 JSON</div>
              <pre class="detail-pre">{{ formatJson(activeLog.recommendedCardsJson) }}</pre>
            </div>
          </el-collapse-item>
        </el-collapse>
      </template>
    </el-drawer>

    <!-- 转为 FAQ 弹窗 -->
    <el-dialog v-model="faqOpen" title="一键转为 FAQ 草稿" width="560px">
      <el-alert
        type="info"
        :closable="false"
        show-icon
        style="margin-bottom: 14px"
        title="转换后会在「企业知识库」生成一条停用状态的 FAQ 草稿，核对补充标准答案后启用即可生效。"
      />
      <el-form label-width="92px">
        <el-form-item label="标准问题" required>
          <el-input v-model="faqForm.title" maxlength="160" show-word-limit />
        </el-form-item>
        <el-form-item label="分类标签">
          <el-input v-model="faqForm.categoryTag" maxlength="60" />
        </el-form-item>
        <el-form-item label="标准答案">
          <el-input
            v-model="faqForm.answer"
            type="textarea"
            :rows="6"
            placeholder="可选：直接填写核对后的标准答复，也可留空稍后在知识库补充"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="faqOpen = false">取消</el-button>
        <el-button type="primary" :loading="faqSaving" @click="submitToFaq">生成 FAQ 草稿</el-button>
      </template>
    </el-dialog>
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

.head__ops {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.filters {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.query-link {
  border: none;
  background: transparent;
  padding: 0;
  text-align: left;
  font-weight: 500;
  font-size: 13.5px;
  color: #0f172a;
  cursor: pointer;
}

.query-link:hover {
  color: #2563eb;
  text-decoration: underline;
}

.reply-summary {
  font-size: 12.5px;
  color: #475569;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.clickable-tag {
  cursor: pointer;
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

.detail-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}

.detail-block {
  margin-bottom: 16px;
}

.detail-label {
  font-size: 12px;
  font-weight: 600;
  color: #475569;
  margin-bottom: 6px;
}

.detail-question {
  padding: 10px 14px;
  border-radius: 8px;
  background: #f1f5f9;
  font-size: 13.5px;
  font-weight: 500;
  color: #0f172a;
  line-height: 1.6;
}

.detail-md {
  padding: 12px 14px;
  border-radius: 8px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  font-size: 13px;
  line-height: 1.75;
  color: #1e293b;
}

.detail-md :deep(p) {
  margin: 5px 0;
}

.detail-md :deep(ul),
.detail-md :deep(ol) {
  margin: 6px 0;
  padding-left: 18px;
}

.detail-md :deep(strong) {
  color: #0f172a;
}

.doc-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.mini-cards {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.mini-card {
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 10px 12px;
  background: #ffffff;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.mini-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.mini-card__url {
  font-size: 11.5px;
  color: #64748b;
}

.mini-card__title {
  font-size: 13px;
  color: #0f172a;
}

.mini-card__desc {
  margin: 0;
  font-size: 12px;
  color: #64748b;
  line-height: 1.5;
}

.detail-actions {
  margin: 18px 0 16px;
}

.debug-collapse {
  margin-top: 12px;
  border-radius: 8px;
  overflow: hidden;
}

.debug-title {
  font-size: 12.5px;
  color: #64748b;
}

.debug-label {
  font-size: 11.5px;
  color: #64748b;
  margin-bottom: 4px;
}

.detail-pre {
  margin: 0;
  padding: 10px 12px;
  border-radius: 8px;
  background: #0f172a;
  color: #e2e8f0;
  font-size: 11.5px;
  line-height: 1.5;
  max-height: 180px;
  overflow: auto;
}

.muted {
  font-size: 12px;
  color: var(--a-text-muted);
}
</style>
