<script setup lang="ts">
import { computed, nextTick, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { createAiDocument, testAiPlayground, type AiPlaygroundResult } from '@/api/ai'
import AiReadinessBar from '@/components/ai/AiReadinessBar.vue'
import { formatApiError } from '@/utils/format'
import { renderSafeMarkdown } from '@/utils/markdown'

interface ChatTurn {
  id: number
  query: string
  result: AiPlaygroundResult
}

const router = useRouter()
const readinessRef = ref<InstanceType<typeof AiReadinessBar> | null>(null)

const QUICK_TESTS = [
  '我想搭建一套物流管理系统',
  'W300 智能手表支持哪些场景？',
  '你们有哪些标杆客户案例？',
  '你们能帮我做企业财务报税吗？',
]

const inputQuery = ref('')
const testing = ref(false)
const turns = ref<ChatTurn[]>([])
const selectedTurnId = ref<number | null>(null)
const chatScrollRef = ref<HTMLElement | null>(null)
let nextTurnSeq = 1

const selectedTurn = computed<ChatTurn | null>(() => {
  if (!turns.value.length) return null
  return turns.value.find((t) => t.id === selectedTurnId.value) ?? turns.value[turns.value.length - 1] ?? null
})

const faqOpen = ref(false)
const faqSaving = ref(false)
const faqForm = reactive({
  title: '',
  categoryTag: '常见问答',
  rawContent: '',
  enabled: true,
})

function hitStatusMeta(status: string) {
  if (status === 'HIT') return { label: '命中知识库', type: 'success' as const }
  if (status === 'OUT_OF_SCOPE') return { label: '超出业务范围', type: 'warning' as const }
  if (status === 'LOW_CONFIDENCE') return { label: '参考度偏低', type: 'warning' as const }
  return { label: '未命中', type: 'danger' as const }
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

function relevanceBadge(score: number) {
  const pct = Math.min(99, Math.max(10, Math.round(score * 100)))
  if (pct >= 75) return { text: `${pct}% 高相关`, type: 'success' as const }
  if (pct >= 45) return { text: `${pct}% 相关`, type: 'primary' as const }
  return { text: `${pct}% 弱相关`, type: 'info' as const }
}

function snippetText(content: string) {
  const clean = content.replace(/\s+/g, ' ').trim()
  return clean.length > 140 ? `${clean.slice(0, 140)}…` : clean
}

function buildApiHistory(): Array<{ role: 'user' | 'assistant'; content: string }> {
  const recent = turns.value.slice(-4)
  const list: Array<{ role: 'user' | 'assistant'; content: string }> = []
  for (const t of recent) {
    list.push({ role: 'user', content: t.query })
    list.push({ role: 'assistant', content: t.result.reply })
  }
  return list
}

async function scrollChatToBottom() {
  await nextTick()
  if (chatScrollRef.value) {
    chatScrollRef.value.scrollTop = chatScrollRef.value.scrollHeight
  }
}

async function runTest(preset?: string) {
  const q = (preset ?? inputQuery.value).trim()
  if (!q || testing.value) {
    if (!q) ElMessage.warning('请输入测试问题')
    return
  }
  inputQuery.value = ''
  testing.value = true
  try {
    const res = await testAiPlayground(q, buildApiHistory())
    const turn: ChatTurn = {
      id: nextTurnSeq++,
      query: q,
      result: res,
    }
    turns.value.push(turn)
    selectedTurnId.value = turn.id
    await scrollChatToBottom()
  } catch (err) {
    inputQuery.value = q
    ElMessage.error(formatApiError(err, '模拟对话测试失败'))
  } finally {
    testing.value = false
  }
}

function clearContext() {
  turns.value = []
  selectedTurnId.value = null
}

function openAddFaqForTurn(turn?: ChatTurn | null) {
  const target = turn ?? selectedTurn.value
  faqForm.title = target?.query || inputQuery.value.trim()
  faqForm.categoryTag = '常见问答'
  faqForm.rawContent = target?.query
    ? `## ${target.query}\n\n${target.result.reply || ''}`
    : ''
  faqForm.enabled = true
  faqOpen.value = true
}

function openKbDoc(docId: string) {
  if (!docId) return
  void router.push({ path: '/ai/knowledge', query: { docId } })
}

async function submitFaq() {
  if (!faqForm.title.trim() || !faqForm.rawContent.trim()) {
    ElMessage.warning('请填写标准问题与标准答案')
    return
  }
  faqSaving.value = true
  try {
    await createAiDocument({
      title: faqForm.title.trim(),
      docType: 'FAQ',
      categoryTag: faqForm.categoryTag.trim() || '常见问答',
      rawContent: faqForm.rawContent,
      enabled: faqForm.enabled,
    })
    ElMessage.success('已保存为常见问答 FAQ，现在即可再次提问验证效果')
    faqOpen.value = false
    void readinessRef.value?.refresh()
  } catch (err) {
    ElMessage.error(formatApiError(err, '创建 FAQ 失败'))
  } finally {
    faqSaving.value = false
  }
}
</script>

<template>
  <div class="pg-page">
    <AiReadinessBar ref="readinessRef" />

    <div class="pg-grid">
      <!-- 左侧：标准多轮聊天布局（上方对话流 + 底部固定输入栏） -->
      <el-card shadow="never" class="pg-card pg-chat-card" :body-style="{ padding: '0', display: 'flex', flexDirection: 'column', height: 'calc(100vh - 230px)', minHeight: '540px' }">
        <template #header>
          <div class="card-head">
            <div class="card-head__left">
              <span>模拟客户对话</span>
              <span class="head-tip">测试内容不会写入正式访客记录</span>
            </div>
            <div class="card-head__ops">
              <span v-if="turns.length" class="muted">共 {{ turns.length }} 轮对话</span>
              <el-button size="small" :disabled="!turns.length" @click="clearContext">清空重测</el-button>
            </div>
          </div>
        </template>

        <!-- 上方对话流 -->
        <div ref="chatScrollRef" class="chat-stream">
          <div v-if="!turns.length" class="chat-welcome">
            <div class="chat-welcome__title">输入任意客户常见问题，实时检验 AI 顾问回答质量</div>
            <div class="chat-welcome__sub">支持连续多轮追问；点击任意一条回答气泡，即可在右侧查看它参考了哪些企业知识文档</div>
          </div>

          <div v-for="t in turns" :key="t.id" class="turn-group">
            <!-- 用户气泡 -->
            <div class="msg-row msg-row--user">
              <div class="bubble bubble--user">{{ t.query }}</div>
            </div>

            <!-- AI 气泡 -->
            <div class="msg-row msg-row--ai">
              <div
                class="bubble bubble--ai"
                :class="{ 'is-selected': selectedTurn?.id === t.id }"
                @click="selectedTurnId = t.id"
              >
                <div class="bubble-meta">
                  <el-tag size="small" :type="hitStatusMeta(t.result.hitStatus).type" effect="plain">
                    {{ hitStatusMeta(t.result.hitStatus).label }}
                  </el-tag>
                  <span class="muted">{{ t.result.latencyMs }} ms</span>
                  <span v-if="selectedTurn?.id === t.id" class="selected-pill">正在查看参考依据</span>
                </div>

                <div class="md-content" v-html="renderSafeMarkdown(t.result.reply)" />

                <!-- 模拟推出的产品/案例小卡片预览 -->
                <div v-if="t.result.cards.length" class="cards-preview">
                  <div class="cards-preview__label">前台将同步弹出的推荐卡片</div>
                  <div class="rec-grid">
                    <div v-for="c in t.result.cards" :key="`${c.contentType}-${c.id}`" class="rec-card">
                      <el-tag size="small" effect="plain">{{ cardTypeLabel(c.contentType) }}</el-tag>
                      <strong class="rec-card__title">{{ c.title }}</strong>
                      <p class="rec-card__desc">{{ c.summary || c.reason }}</p>
                    </div>
                  </div>
                </div>

                <!-- 气泡底部一键闭环按钮 -->
                <div class="bubble-actions">
                  <el-button size="small" link type="primary" @click.stop="openAddFaqForTurn(t)">
                    回答不满意？存为 FAQ
                  </el-button>
                </div>
              </div>
            </div>
          </div>

          <div v-if="testing" class="msg-row msg-row--ai">
            <div class="bubble bubble--loading">AI 顾问正在检索企业知识并生成回复...</div>
          </div>
        </div>

        <!-- 底部固定输入栏 + 快捷测试题胶囊 -->
        <div class="chat-composer">
          <div class="quick-chips">
            <button
              v-for="q in QUICK_TESTS"
              :key="q"
              type="button"
              class="chip-btn"
              :disabled="testing"
              @click="runTest(q)"
            >
              {{ q }}
            </button>
          </div>
          <div class="composer-row">
            <el-input
              v-model="inputQuery"
              type="textarea"
              :autosize="{ minRows: 1, maxRows: 3 }"
              placeholder="输入客户提问（Enter 发送，Shift + Enter 换行）..."
              @keydown.enter.exact.prevent="runTest()"
            />
            <el-button type="primary" :loading="testing" @click="runTest()">发送测试</el-button>
          </div>
        </div>
      </el-card>

      <!-- 右侧：去极客化的「AI 参考依据」面板 -->
      <el-card shadow="never" class="pg-card">
        <template #header>
          <div class="card-head">
            <span>AI 参考依据</span>
            <el-button size="small" type="primary" plain @click="openAddFaqForTurn()">
              + 补充为 FAQ
            </el-button>
          </div>
        </template>

        <template v-if="selectedTurn">
          <div class="ref-summary">
            <div class="stat-pill">
              <span class="stat-pill__k">回答状态</span>
              <strong>{{ hitStatusMeta(selectedTurn.result.hitStatus).label }}</strong>
            </div>
            <div class="stat-pill">
              <span class="stat-pill__k">响应耗时</span>
              <strong>{{ selectedTurn.result.latencyMs }} ms</strong>
            </div>
            <div class="stat-pill">
              <span class="stat-pill__k">参考段落</span>
              <strong>{{ selectedTurn.result.matchedChunks.length }} 条</strong>
            </div>
          </div>

          <div class="sec-label">本次回答引用的企业知识</div>
          <el-empty
            v-if="selectedTurn.result.matchedChunks.length === 0"
            description="本次提问未匹配到相关知识文档，AI 已按兜底话术回复"
            :image-size="64"
          >
            <el-button size="small" type="primary" plain @click="openAddFaqForTurn(selectedTurn)">
              把此问题补充为 FAQ
            </el-button>
          </el-empty>

          <div v-else class="ref-list">
            <div v-for="ch in selectedTurn.result.matchedChunks" :key="ch.chunkId" class="ref-card">
              <div class="ref-card__head">
                <button type="button" class="doc-link" @click="openKbDoc(ch.documentId)">
                  {{ ch.documentTitle }}
                </button>
                <div style="display: flex; align-items: center; gap: 6px; flex-shrink: 0">
                  <el-tag
                    size="small"
                    :type="ch.sourceOrigin === 'LIVE_SITE' ? 'success' : 'info'"
                    effect="plain"
                  >
                    {{ ch.sourceOrigin === 'LIVE_SITE' ? '全站实时探索' : '知识库' }}
                  </el-tag>
                  <el-tag size="small" :type="relevanceBadge(ch.score).type" effect="light">
                    {{ relevanceBadge(ch.score).text }}
                  </el-tag>
                </div>
              </div>
              <div v-if="ch.heading" class="ref-card__sub">所在章节：{{ ch.heading }}</div>
              <p class="ref-card__body">{{ snippetText(ch.content) }}</p>
            </div>
          </div>
        </template>

        <el-empty v-else description="在左侧发送测试提问后，此处将清晰展示 AI 参考的中文知识文档与匹配度" />
      </el-card>
    </div>

    <!-- 存为 FAQ 弹窗（自动预填该轮提问） -->
    <el-dialog v-model="faqOpen" title="将此问题沉淀为常见问答 FAQ" width="600px">
      <el-form label-width="92px">
        <el-form-item label="标准问题" required>
          <el-input v-model="faqForm.title" maxlength="160" show-word-limit placeholder="客户常见提问" />
        </el-form-item>
        <el-form-item label="分类标签">
          <el-input v-model="faqForm.categoryTag" maxlength="60" />
        </el-form-item>
        <el-form-item label="立即启用">
          <el-switch v-model="faqForm.enabled" active-text="保存后立即生效" inactive-text="先存为草稿" />
        </el-form-item>
        <el-form-item label="标准答案" required>
          <el-input
            v-model="faqForm.rawContent"
            type="textarea"
            :rows="8"
            placeholder="请编辑您希望 AI 顾问回答的标准话术..."
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="faqOpen = false">取消</el-button>
        <el-button type="primary" :loading="faqSaving" @click="submitFaq">保存 FAQ 并更新知识</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.pg-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.25fr) minmax(0, 0.75fr);
  gap: 16px;
  align-items: start;
}

@media (max-width: 1120px) {
  .pg-grid {
    grid-template-columns: 1fr;
  }
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-weight: 600;
}

.card-head__left,
.card-head__ops {
  display: flex;
  align-items: center;
  gap: 10px;
}

.head-tip {
  font-size: 12px;
  font-weight: 400;
  color: var(--a-text-muted);
}

.chat-stream {
  flex: 1;
  overflow-y: auto;
  padding: 18px 18px 10px;
  background: #f8fafc;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.chat-welcome {
  margin: auto;
  max-width: 460px;
  text-align: center;
  padding: 32px 20px;
}

.chat-welcome__title {
  font-size: 15px;
  font-weight: 600;
  color: #0f172a;
}

.chat-welcome__sub {
  margin-top: 8px;
  font-size: 13px;
  line-height: 1.6;
  color: #64748b;
}

.turn-group {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.msg-row {
  display: flex;
}

.msg-row--user {
  justify-content: flex-end;
}

.msg-row--ai {
  justify-content: flex-start;
}

.bubble {
  max-width: 88%;
  border-radius: 12px;
  padding: 12px 15px;
  font-size: 13.5px;
  line-height: 1.7;
}

.bubble--user {
  background: #1e293b;
  color: #ffffff;
  border-bottom-right-radius: 4px;
}

.bubble--ai {
  width: 100%;
  max-width: 94%;
  background: #ffffff;
  color: #1e293b;
  border: 1px solid #e2e8f0;
  border-bottom-left-radius: 4px;
  cursor: pointer;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.bubble--ai.is-selected {
  border-color: #2563eb;
  box-shadow: 0 2px 10px rgba(37, 99, 235, 0.08);
}

.bubble--loading {
  background: #ffffff;
  border: 1px dashed #cbd5e1;
  color: #64748b;
  font-size: 13px;
}

.bubble-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.selected-pill {
  margin-left: auto;
  font-size: 11.5px;
  color: #2563eb;
  background: #eff6ff;
  padding: 1px 8px;
  border-radius: 999px;
}

.md-content :deep(p) {
  margin: 5px 0;
}

.md-content :deep(ul),
.md-content :deep(ol) {
  margin: 6px 0;
  padding-left: 18px;
}

.md-content :deep(li) {
  margin: 3px 0;
}

.md-content :deep(strong) {
  color: #0f172a;
}

.cards-preview {
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px dashed #e2e8f0;
}

.cards-preview__label {
  font-size: 11.5px;
  font-weight: 600;
  color: #64748b;
  margin-bottom: 8px;
}

.rec-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(190px, 1fr));
  gap: 8px;
}

.rec-card {
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  padding: 9px 10px;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
}

.rec-card__title {
  font-size: 12.5px;
  color: #0f172a;
}

.rec-card__desc {
  margin: 0;
  font-size: 11.5px;
  color: #64748b;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.bubble-actions {
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px solid #f1f5f9;
  display: flex;
  justify-content: flex-end;
}

.chat-composer {
  border-top: 1px solid #e2e8f0;
  background: #ffffff;
  padding: 12px 16px 14px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.quick-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.chip-btn {
  border: 1px solid #e2e8f0;
  background: #f8fafc;
  color: #334155;
  border-radius: 999px;
  padding: 4px 11px;
  font-size: 12px;
  cursor: pointer;
  transition: background 0.15s ease, border-color 0.15s ease, color 0.15s ease;
}

.chip-btn:hover:not(:disabled) {
  background: #eff6ff;
  border-color: #bfdbfe;
  color: #1d4ed8;
}

.composer-row {
  display: flex;
  align-items: flex-end;
  gap: 10px;
}

.ref-summary {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
  margin-bottom: 14px;
}

.stat-pill {
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 10px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.stat-pill__k {
  font-size: 11.5px;
  color: var(--a-text-muted);
}

.sec-label {
  font-size: 12.5px;
  font-weight: 600;
  color: #334155;
  margin-bottom: 10px;
}

.ref-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-height: calc(100vh - 380px);
  overflow-y: auto;
}

.ref-card {
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 12px;
  background: #ffffff;
}

.ref-card__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
}

.doc-link {
  border: none;
  background: transparent;
  padding: 0;
  text-align: left;
  font-size: 13px;
  font-weight: 600;
  color: #1d4ed8;
  cursor: pointer;
}

.doc-link:hover {
  text-decoration: underline;
}

.ref-card__sub {
  margin-top: 4px;
  font-size: 11.5px;
  color: #64748b;
}

.ref-card__body {
  margin: 6px 0 0;
  font-size: 12.5px;
  line-height: 1.6;
  color: #334155;
}

.muted {
  font-size: 12px;
  color: var(--a-text-muted);
}
</style>
