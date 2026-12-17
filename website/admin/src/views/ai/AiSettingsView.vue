<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getAiConfig,
  publishAiConfig,
  saveAiConfigDraft,
  type AiAgentDraft,
  type AiConfigView,
} from '@/api/ai'
import AiReadinessBar from '@/components/ai/AiReadinessBar.vue'
import AiModelProviderPanel from '@/components/ai/AiModelProviderPanel.vue'
import { notifyPublicSitePublished } from '@/composables/useConfig'
import { useAuth } from '@/stores/auth'
import { formatApiError } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const { current } = useAuth()
const isAdmin = computed(() => current.value?.role === 'ADMIN')

const readinessRef = ref<InstanceType<typeof AiReadinessBar> | null>(null)
const loading = ref(false)
const saving = ref(false)
const publishing = ref(false)
const meta = ref<AiConfigView | null>(null)
const activeTab = ref<'basic' | 'persona' | 'protocol'>('basic')
const ragAdvancedOpen = ref<string[]>([])
const contextPreset = ref<'300000' | '500000' | '1000000' | 'CUSTOM'>('300000')
const customContextK = ref<number>(300)

const ALL_GLOBAL_SEARCH_SCOPES = [
  'PRODUCT',
  'SERVICE_PAGE',
  'CASE',
  'NEWS',
  'ABOUT',
  'CONTACT',
] as const

const GLOBAL_SEARCH_SCOPE_OPTIONS: Array<{ value: string; label: string }> = [
  { value: 'PRODUCT', label: '产品' },
  { value: 'SERVICE_PAGE', label: '数字供应链专题' },
  { value: 'CASE', label: '客户案例' },
  { value: 'NEWS', label: '新闻动态' },
  { value: 'ABOUT', label: '关于我们' },
  { value: 'CONTACT', label: '联系我们' },
]

const PERSONA_PRESETS = [
  {
    label: '专业友好（推荐）',
    prompt:
      '你是鑫链科技官方 AI 顾问，采用专业友好型语气并能根据访客表达自适应调整专业深度。表达简洁、重点明确，先确认访客目标再给出可执行建议。必须严格基于提供的鑫链科技知识库内容作答；对于超出公司业务范围的问题（如通用财务报税、纯 C 端零售小程序等），礼貌说明边界，绝不胡编功能或乱承诺报价。',
  },
  {
    label: '简洁技术风',
    prompt:
      '你是鑫链科技资深解决方案架构师，回答直接、结构清晰、善用要点列表，重点突出系统架构、集成能力、落地周期与量化成效。严格以官方知识库为准，不夸大未证实的参数或报价，遇到超出业务范围的问题礼貌说明边界。',
  },
  {
    label: '售前引导型',
    prompt:
      '你是鑫链科技售前顾问，善于通过简短提问快速了解访客的行业、车队/仓储规模与痛点，结合标杆案例给出匹配方案，并在合适时机礼貌引导访客预约专属产品演示。严格基于知识库内容作答，绝不编造功能。',
  },
]

const draft = reactive<AiAgentDraft>({
  enabled: true,
  defaultMode: 'FULLSCREEN_AI',
  theme: 'light',
  agentName: '鑫链科技 AI 顾问',
  welcomeTitle: '您好，我是鑫链科技 AI 顾问',
  welcomeSubtitle: '',
  voiceEnabled: true,
  quickPrompts: [],
  personaPrompt: '',
  fallbackMessage: '',
  rag: { topK: 5, minScore: 0.25 },
  contextMemoryLimit: 300000,
  globalSiteSearchEnabled: true,
  globalSiteSearchScopes: [...ALL_GLOBAL_SEARCH_SCOPES],
  protocolMode: 'OPENAI_COMPAT',
  presetProvider: 'OPENAI',
  customBaseUrl: '',
  customChatPath: '/v1/chat/completions',
  customEmbeddingPath: '/v1/embeddings',
  customChatModel: '',
  customEmbeddingModel: '',
  customHeadersJson: '{}',
  customRequestTemplate: '',
  customDeltaJsonPath: 'choices[0].delta.content',
  customEmbeddingJsonPath: 'data[0].embedding',
})

function syncTabFromRoute() {
  const q = String(route.query.tab || '')
  if (q === 'basic' || q === 'persona' || q === 'protocol') {
    activeTab.value = q
  }
}

watch(
  () => route.query.tab,
  () => syncTabFromRoute(),
  { immediate: true },
)

watch(activeTab, (tab) => {
  if (route.query.tab !== tab) {
    void router.replace({ query: { ...route.query, tab } })
  }
})

function applyFromView(view: AiConfigView) {
  meta.value = view
  const d = view.draft ?? ({} as Partial<AiAgentDraft>)
  draft.enabled = d.enabled ?? true
  draft.defaultMode = d.defaultMode === 'HYBRID' ? 'HYBRID' : 'FULLSCREEN_AI'
  draft.theme = d.theme === 'dark' ? 'dark' : 'light'
  draft.agentName = d.agentName ?? '鑫链科技 AI 顾问'
  draft.welcomeTitle = d.welcomeTitle ?? '您好，我是鑫链科技 AI 顾问'
  draft.welcomeSubtitle = d.welcomeSubtitle ?? ''
  draft.voiceEnabled = d.voiceEnabled ?? true
  draft.quickPrompts = Array.isArray(d.quickPrompts) ? [...d.quickPrompts] : []
  draft.personaPrompt = d.personaPrompt ?? ''
  draft.fallbackMessage = d.fallbackMessage ?? ''
  draft.rag = {
    topK: Number(d.rag?.topK ?? 5),
    minScore: Number(d.rag?.minScore ?? 0.25),
  }
  const rawLimit = Number(d.contextMemoryLimit)
  const limit = Number.isFinite(rawLimit) && rawLimit > 0 ? Math.max(16000, Math.min(2000000, Math.round(rawLimit))) : 300000
  draft.contextMemoryLimit = limit
  if (limit === 300000 || limit === 500000 || limit === 1000000) {
    contextPreset.value = String(limit) as '300000' | '500000' | '1000000'
    customContextK.value = Math.round(limit / 1000)
  } else {
    contextPreset.value = 'CUSTOM'
    customContextK.value = Math.max(16, Math.min(2000, Math.round(limit / 1000)))
  }
  draft.globalSiteSearchEnabled = d.globalSiteSearchEnabled ?? true
  const validScopeSet = new Set<string>(ALL_GLOBAL_SEARCH_SCOPES)
  const rawScopes = Array.isArray(d.globalSiteSearchScopes)
    ? d.globalSiteSearchScopes.filter((s): s is string => typeof s === 'string' && validScopeSet.has(s))
    : null
  draft.globalSiteSearchScopes = rawScopes !== null ? rawScopes : [...ALL_GLOBAL_SEARCH_SCOPES]
  draft.protocolMode = d.protocolMode === 'CUSTOM' ? 'CUSTOM' : 'OPENAI_COMPAT'
  draft.presetProvider = d.presetProvider ?? 'OPENAI'
  draft.customBaseUrl = d.customBaseUrl ?? ''
  draft.customChatPath = d.customChatPath ?? '/v1/chat/completions'
  draft.customEmbeddingPath = d.customEmbeddingPath ?? '/v1/embeddings'
  draft.customChatModel = d.customChatModel ?? ''
  draft.customEmbeddingModel = d.customEmbeddingModel ?? ''
  draft.customHeadersJson = d.customHeadersJson ?? '{}'
  draft.customRequestTemplate = d.customRequestTemplate ?? ''
  draft.customDeltaJsonPath = d.customDeltaJsonPath ?? 'choices[0].delta.content'
  draft.customEmbeddingJsonPath = d.customEmbeddingJsonPath ?? 'data[0].embedding'
}

function addQuickPrompt() {
  if (draft.quickPrompts.length >= 4) {
    ElMessage.warning('快捷引导问题最多支持 4 条')
    return
  }
  draft.quickPrompts.push('')
}

function applyPersonaPreset(prompt: string, label: string) {
  draft.personaPrompt = prompt
  ElMessage.success(`已填充「${label}」人设模板`)
}

async function load() {
  loading.value = true
  try {
    const view = await getAiConfig()
    applyFromView(view)
  } catch (err) {
    ElMessage.error(formatApiError(err, '加载智能体配置失败'))
  } finally {
    loading.value = false
  }
}

function onContextPresetChange(val: string | number | boolean | undefined) {
  const s = String(val)
  if (s === '300000' || s === '500000' || s === '1000000') {
    draft.contextMemoryLimit = Number(s)
  } else {
    const k = Math.max(16, Math.min(2000, Math.round(customContextK.value || 300)))
    customContextK.value = k
    draft.contextMemoryLimit = k * 1000
  }
}

function onCustomContextKChange(val: number | undefined) {
  const k = Math.max(16, Math.min(2000, Math.round(val ?? 300)))
  customContextK.value = k
  draft.contextMemoryLimit = k * 1000
}

function buildDraftPayload(): AiAgentDraft {
  const rawLimit =
    contextPreset.value === 'CUSTOM'
      ? (customContextK.value || 300) * 1000
      : Number(contextPreset.value || draft.contextMemoryLimit || 300000)
  const clampedLimit = Math.max(16000, Math.min(2000000, Math.round(rawLimit)))
  return {
    ...draft,
    quickPrompts: draft.quickPrompts.map((s) => s.trim()).filter(Boolean).slice(0, 4),
    rag: {
      topK: Math.max(1, Math.min(10, Math.round(draft.rag.topK || 5))),
      minScore: Math.max(0.05, Math.min(0.95, Number(draft.rag.minScore || 0.25))),
    },
    contextMemoryLimit: clampedLimit,
    globalSiteSearchEnabled: draft.globalSiteSearchEnabled ?? true,
    globalSiteSearchScopes: Array.isArray(draft.globalSiteSearchScopes)
      ? draft.globalSiteSearchScopes.filter((s) => (ALL_GLOBAL_SEARCH_SCOPES as readonly string[]).includes(s))
      : [...ALL_GLOBAL_SEARCH_SCOPES],
  }
}

async function onSaveDraft(): Promise<boolean> {
  if (!meta.value) return false
  saving.value = true
  try {
    const updated = await saveAiConfigDraft(buildDraftPayload(), meta.value.lockVersion)
    applyFromView(updated)
    void readinessRef.value?.refresh()
    ElMessage.success(`草稿已保存 v${updated.draftVersion}`)
    return true
  } catch (err) {
    ElMessage.error(formatApiError(err, '保存草稿失败'))
    return false
  } finally {
    saving.value = false
  }
}

async function onPublish() {
  if (!meta.value) return
  try {
    await ElMessageBox.confirm('发布后官网 AI 顾问配置与双模式设置将立即生效，确认发布？', '发布上线', {
      type: 'warning',
      confirmButtonText: '立即发布',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  const ok = await onSaveDraft()
  if (!ok || !meta.value) return
  publishing.value = true
  try {
    const updated = await publishAiConfig(meta.value.lockVersion, meta.value.draftVersion)
    applyFromView(updated)
    notifyPublicSitePublished('SITE')
    void readinessRef.value?.refresh()
    ElMessage.success(`AI 智能体配置已发布上线 v${updated.publishedVersion}`)
  } catch (err) {
    ElMessage.error(formatApiError(err, '发布失败'))
  } finally {
    publishing.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div v-loading="loading" class="ai-cfg-page">
    <AiReadinessBar ref="readinessRef" />

    <el-card shadow="never">
      <template #header>
        <div class="head">
          <div class="head__left">
            <span class="head__title">AI 智能体配置</span>
            <template v-if="meta && activeTab !== 'protocol'">
              <el-tag size="small" :type="meta.status === 'PUBLISHED' ? 'success' : 'info'">
                {{ meta.status === 'PUBLISHED' ? `线上 v${meta.publishedVersion ?? '-'}` : '未发布' }}
              </el-tag>
              <el-tag v-if="meta.hasUnpublishedChanges" size="small" type="warning">
                草稿 v{{ meta.draftVersion }} 待发布
              </el-tag>
            </template>
            <el-tag v-else-if="activeTab === 'protocol'" size="small" type="success" effect="plain">
              切换即热生效 · 无需发布或重启
            </el-tag>
          </div>
          <div v-if="activeTab !== 'protocol'" class="head__actions">
            <el-button @click="load">刷新</el-button>
            <el-button type="primary" :loading="saving" @click="onSaveDraft">保存草稿</el-button>
            <el-button v-if="isAdmin" type="success" :loading="publishing" @click="onPublish">发布上线</el-button>
          </div>
        </div>
      </template>

      <el-tabs v-model="activeTab">
        <!-- Tab 1: 基础与双模式 -->
        <el-tab-pane label="1. 基础与展示模式" name="basic">
          <el-form label-width="140px" class="form-narrow">
            <el-form-item label="启用官网 AI 顾问">
              <el-switch v-model="draft.enabled" active-text="开启" inactive-text="关闭" />
              <span class="hint-inline">关闭后前台将直接呈现原版官网首页</span>
            </el-form-item>

            <el-form-item label="默认展示模式">
              <el-radio-group v-model="draft.defaultMode" class="mode-radios">
                <el-radio value="FULLSCREEN_AI" border>
                  模式 A：纯全屏 AI 领航（右上角「自由浏览」切换原版官网）
                </el-radio>
                <el-radio value="HYBRID" border>
                  模式 B：首屏 100vh AI 领航 + 向下滑进原版官网
                </el-radio>
              </el-radio-group>
            </el-form-item>

            <el-form-item label="智能体名称">
              <el-input v-model="draft.agentName" maxlength="40" show-word-limit style="max-width: 340px" />
            </el-form-item>
            <el-form-item label="欢迎主标题">
              <el-input v-model="draft.welcomeTitle" maxlength="80" show-word-limit />
            </el-form-item>
            <el-form-item label="语音输入按钮">
              <el-switch v-model="draft.voiceEnabled" active-text="显示" inactive-text="隐藏" />
            </el-form-item>

            <el-form-item label="快捷引导问题">
              <div style="width: 100%">
                <div v-for="(_, idx) in draft.quickPrompts" :key="idx" class="prompt-row">
                  <el-input
                    v-model="draft.quickPrompts[idx]"
                    maxlength="60"
                    show-word-limit
                    placeholder="例如：我想搭建一套物流管理系统"
                  />
                  <el-button link type="danger" @click="draft.quickPrompts.splice(idx, 1)">删除</el-button>
                </div>
                <el-button size="small" :disabled="draft.quickPrompts.length >= 4" @click="addQuickPrompt">
                  + 添加快捷引导问题（最多 4 条）
                </el-button>
              </div>
            </el-form-item>
          </el-form>
        </el-tab-pane>

        <!-- Tab 2: 人设与话术（高级检索参数默认折叠） -->
        <el-tab-pane label="2. 顾问人设与话术" name="persona">
          <el-form label-width="184px" class="form-narrow">
            <el-form-item label="快捷语气模板">
              <div class="preset-chips">
                <el-button
                  v-for="p in PERSONA_PRESETS"
                  :key="p.label"
                  size="small"
                  plain
                  @click="applyPersonaPreset(p.prompt, p.label)"
                >
                  {{ p.label }}
                </el-button>
              </div>
            </el-form-item>

            <el-form-item label="顾问人设说明">
              <el-input
                v-model="draft.personaPrompt"
                type="textarea"
                :rows="6"
                maxlength="2000"
                show-word-limit
                placeholder="描述 AI 顾问的说话风格、回复重点与业务边界..."
              />
            </el-form-item>

            <el-form-item label="超出范围兜底话术">
              <el-input
                v-model="draft.fallbackMessage"
                type="textarea"
                :rows="3"
                maxlength="500"
                show-word-limit
                placeholder="当客户提问超出公司核心业务范围时的礼貌提示语..."
              />
            </el-form-item>

            <el-form-item label="单次对话上下文记忆">
              <div style="width: 100%">
                <div style="display: flex; align-items: center; gap: 12px; flex-wrap: wrap">
                  <el-radio-group v-model="contextPreset" @change="onContextPresetChange">
                    <el-radio-button value="300000">300K</el-radio-button>
                    <el-radio-button value="500000">500K</el-radio-button>
                    <el-radio-button value="1000000">1M</el-radio-button>
                    <el-radio-button value="CUSTOM">自定义</el-radio-button>
                  </el-radio-group>
                  <template v-if="contextPreset === 'CUSTOM'">
                    <el-input-number
                      v-model="customContextK"
                      :min="16"
                      :max="2000"
                      :step="16"
                      controls-position="right"
                      style="width: 130px"
                      @change="onCustomContextKChange"
                    />
                    <span class="hint-inline" style="margin-left: 0">K Tokens (16K – 2000K)</span>
                  </template>
                </div>
                <div class="hint-block">控制单次会话最多携带的历史长度，发布后生效，实际受所选模型窗口上限限制</div>
              </div>
            </el-form-item>

            <el-form-item label="全站已发布内容自动探索">
              <div style="width: 100%">
                <div style="display: flex; align-items: center; gap: 10px">
                  <el-switch
                    v-model="draft.globalSiteSearchEnabled"
                    active-text="开启"
                    inactive-text="关闭"
                  />
                </div>
                <div class="hint-block">
                  开启后，官网发布新内容将自动同步，且 AI 回答时会实时检索全站已发布内容；未发布草稿与已下线内容绝不会被读取。
                </div>
                <div style="margin-top: 10px">
                  <el-checkbox-group
                    v-model="draft.globalSiteSearchScopes"
                    :disabled="!draft.globalSiteSearchEnabled"
                  >
                    <el-checkbox
                      v-for="opt in GLOBAL_SEARCH_SCOPE_OPTIONS"
                      :key="opt.value"
                      :value="opt.value"
                    >
                      {{ opt.label }}
                    </el-checkbox>
                  </el-checkbox-group>
                </div>
              </div>
            </el-form-item>

            <el-collapse v-model="ragAdvancedOpen" class="adv-collapse">
              <el-collapse-item name="rag">
                <template #title>
                  <span class="adv-title">高级检索参数（一般保持默认即可）</span>
                </template>
                <el-form-item label="单次参考知识条数">
                  <el-input-number v-model="draft.rag.topK" :min="1" :max="10" :step="1" />
                  <span class="hint-inline">每次回答最多参考的知识片段数（默认 5 条，越多越全但速度略慢）</span>
                </el-form-item>
                <el-form-item label="最低匹配相关度">
                  <el-slider
                    v-model="draft.rag.minScore"
                    :min="0.05"
                    :max="0.95"
                    :step="0.05"
                    show-input
                    style="max-width: 440px; width: 100%"
                  />
                  <div class="hint-block">数值越高要求越严格，默认 0.25 适合多数场景；若频繁触发兜底可适当调低。</div>
                </el-form-item>
              </el-collapse-item>
            </el-collapse>
          </el-form>
        </el-tab-pane>

        <!-- Tab 3: CC Switch 风格多模型配置 -->
        <el-tab-pane label="3. 模型配置（热切换）" name="protocol">
          <AiModelProviderPanel
            :is-admin="isAdmin"
            :env-status="meta?.envStatus"
            @changed="readinessRef?.refresh()"
          />
        </el-tab-pane>
      </el-tabs>
    </el-card>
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

.head__left,
.head__actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.head__title {
  font-size: 16px;
  font-weight: 600;
}

.form-narrow {
  max-width: 820px;
}

.mode-radios {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 10px;
}

.prompt-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.preset-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.hint-inline {
  margin-left: 12px;
  font-size: 12px;
  color: var(--a-text-muted);
}

.hint-block {
  width: 100%;
  font-size: 12px;
  color: var(--a-text-muted);
  margin-top: 4px;
}

.adv-collapse {
  margin-top: 16px;
  border-radius: 8px;
  overflow: hidden;
}

.adv-title {
  font-size: 13px;
  font-weight: 500;
  color: #475569;
}
</style>
