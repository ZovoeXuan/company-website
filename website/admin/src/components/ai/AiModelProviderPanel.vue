<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  activateAiProvider,
  createAiProvider,
  deleteAiProvider,
  fetchAiProviderModels,
  listAiProviders,
  testAiProviderSpeed,
  updateAiProvider,
  type AiModelProvider,
  type AiProviderProtocol,
  type AiProviderSpeedResult,
  type AiThinkingMode,
  type AiWireApi,
} from '@/api/aiProvider'
import type { AiEnvStatus } from '@/api/ai'
import { formatApiError } from '@/utils/format'

const props = defineProps<{
  isAdmin: boolean
  envStatus?: AiEnvStatus | null
}>()

const emit = defineEmits<{
  (e: 'changed'): void
}>()

const loading = ref(false)
const providers = ref<AiModelProvider[]>([])
const activatingId = ref<string | null>(null)
const testingCardId = ref<string | null>(null)

const activeProvider = computed(() => providers.value.find((p) => p.isActive) ?? null)

// 抽屉表单状态
const drawerOpen = ref(false)
const drawerMode = ref<'create' | 'edit'>('create')
const saving = ref(false)
const advancedExpanded = ref<string[]>([])
const fetchedModels = ref<string[]>([])
const fetchingModels = ref(false)
const probingSpeed = ref(false)
const probeResult = ref<AiProviderSpeedResult | null>(null)

const form = reactive({
  id: '',
  name: '',
  remark: '',
  protocolType: 'OPENAI' as AiProviderProtocol,
  baseUrl: 'https://api.openai.com',
  useFullUrl: false,
  apiKey: '',
  apiKeyMasked: '',
  hasApiKey: false,
  clearApiKey: false,
  defaultModel: 'gpt-4o-mini',
  embeddingModel: '',
  activateNow: true,
  lockVersion: 0,
  advanced: {
    wireApi: 'CHAT_COMPLETIONS' as AiWireApi,
    chatPath: '/v1/chat/completions',
    embeddingPath: '/v1/embeddings',
    customHeadersJson: '{}',
    customRequestTemplate: '',
    deltaJsonPath: 'choices[0].delta.content',
    embeddingJsonPath: 'data[0].embedding',
    thinkingMode: 'DEFAULT' as AiThinkingMode,
  },
})

const TEMPLATE_PLACEHOLDERS = [
  '{{model}}',
  '{{messages}}',
  '{{systemPrompt}}',
  '{{userMessage}}',
  '{{temperature}}',
  '{{stream}}',
]

watch(
  () => form.advanced.wireApi,
  (next) => {
    if (next === 'RESPONSES' && (form.advanced.chatPath === '/v1/chat/completions' || !form.advanced.chatPath)) {
      form.advanced.chatPath = '/v1/responses'
    } else if (next === 'CHAT_COMPLETIONS' && form.advanced.chatPath === '/v1/responses') {
      form.advanced.chatPath = '/v1/chat/completions'
    }
  },
)

watch(
  () => form.protocolType,
  (next) => {
    if (next === 'CUSTOM' && !advancedExpanded.value.includes('advanced')) {
      advancedExpanded.value = ['advanced']
    }
  },
)

async function load() {
  if (!props.isAdmin) return
  loading.value = true
  try {
    providers.value = await listAiProviders()
  } catch (err) {
    ElMessage.error(formatApiError(err, '加载模型配置列表失败'))
  } finally {
    loading.value = false
  }
}

function openCreate() {
  drawerMode.value = 'create'
  fetchedModels.value = []
  probeResult.value = null
  advancedExpanded.value = []
  Object.assign(form, {
    id: '',
    name: '',
    remark: '',
    protocolType: 'OPENAI' as AiProviderProtocol,
    baseUrl: 'https://api.openai.com',
    useFullUrl: false,
    apiKey: '',
    apiKeyMasked: '',
    hasApiKey: false,
    clearApiKey: false,
    defaultModel: 'gpt-4o-mini',
    embeddingModel: '',
    activateNow: providers.value.length === 0,
    lockVersion: 0,
    advanced: {
      wireApi: 'CHAT_COMPLETIONS' as AiWireApi,
      chatPath: '/v1/chat/completions',
      embeddingPath: '/v1/embeddings',
      customHeadersJson: '{}',
      customRequestTemplate: '',
      deltaJsonPath: 'choices[0].delta.content',
      embeddingJsonPath: 'data[0].embedding',
      thinkingMode: 'DEFAULT' as AiThinkingMode,
    },
  })
  drawerOpen.value = true
}

function openEdit(item: AiModelProvider) {
  drawerMode.value = 'edit'
  fetchedModels.value = item.defaultModel ? [item.defaultModel] : []
  probeResult.value = null
  advancedExpanded.value = item.protocolType === 'CUSTOM' ? ['advanced'] : []
  Object.assign(form, {
    id: item.id,
    name: item.name,
    remark: item.remark || '',
    protocolType: item.protocolType,
    baseUrl: item.baseUrl,
    useFullUrl: item.useFullUrl,
    apiKey: '',
    apiKeyMasked: item.apiKeyMasked || '',
    hasApiKey: item.hasApiKey,
    clearApiKey: false,
    defaultModel: item.defaultModel,
    embeddingModel: item.embeddingModel || '',
    activateNow: item.isActive,
    lockVersion: item.lockVersion,
    advanced: {
      wireApi: (item.advancedJson?.wireApi as AiWireApi) || (item.advancedJson?.chatPath?.endsWith('/responses') ? 'RESPONSES' : 'CHAT_COMPLETIONS'),
      chatPath: item.advancedJson?.chatPath || '/v1/chat/completions',
      embeddingPath: item.advancedJson?.embeddingPath || '/v1/embeddings',
      customHeadersJson: item.advancedJson?.customHeadersJson || '{}',
      customRequestTemplate: item.advancedJson?.customRequestTemplate || '',
      deltaJsonPath: item.advancedJson?.deltaJsonPath || 'choices[0].delta.content',
      embeddingJsonPath: item.advancedJson?.embeddingJsonPath || 'data[0].embedding',
      thinkingMode: item.advancedJson?.thinkingMode || 'DEFAULT',
    },
  })
  drawerOpen.value = true
}

async function onFetchModels() {
  if (!form.baseUrl.trim()) {
    ElMessage.warning('请先填写 API 请求地址')
    return
  }
  fetchingModels.value = true
  try {
    const res = await fetchAiProviderModels({
      providerId: drawerMode.value === 'edit' && form.id ? Number(form.id) : undefined,
      protocolType: form.protocolType,
      baseUrl: form.baseUrl.trim(),
      useFullUrl: form.useFullUrl,
      apiKey: form.clearApiKey ? '' : form.apiKey.trim() || undefined,
      advancedJson: { ...form.advanced },
    })
    fetchedModels.value = res.models
    if (res.models.length === 0) {
      ElMessage.warning('接口连通但未返回可用模型列表，您可直接手动输入模型名称')
    } else {
      if (!form.defaultModel.trim()) {
        form.defaultModel = res.models[0] || ''
      }
      ElMessage.success(`已拉取 ${res.models.length} 个可用模型`)
    }
  } catch (err) {
    ElMessage.error(formatApiError(err, '获取模型列表失败，请检查地址与 API Key'))
  } finally {
    fetchingModels.value = false
  }
}

async function onProbeSpeedInDrawer() {
  if (!form.baseUrl.trim() || !form.defaultModel.trim()) {
    ElMessage.warning('请先填写 API 请求地址和默认模型')
    return
  }
  probingSpeed.value = true
  probeResult.value = null
  try {
    probeResult.value = await testAiProviderSpeed({
      providerId: drawerMode.value === 'edit' && form.id ? Number(form.id) : undefined,
      protocolType: form.protocolType,
      baseUrl: form.baseUrl.trim(),
      useFullUrl: form.useFullUrl,
      apiKey: form.clearApiKey ? '' : form.apiKey.trim() || undefined,
      defaultModel: form.defaultModel.trim(),
      advancedJson: { ...form.advanced },
    })
    if (drawerMode.value === 'edit') {
      await load()
      emit('changed')
    }
  } catch (err) {
    ElMessage.error(formatApiError(err, '测速请求失败'))
  } finally {
    probingSpeed.value = false
  }
}

async function onTestCard(item: AiModelProvider) {
  testingCardId.value = item.id
  try {
    const res = await testAiProviderSpeed({ providerId: Number(item.id) })
    if (res.ok) {
      ElMessage.success(`「${item.name}」连通成功，耗时 ${res.latencyMs} ms`)
    } else {
      ElMessage.warning(`「${item.name}」${res.message}`)
    }
    await load()
    emit('changed')
  } catch (err) {
    ElMessage.error(formatApiError(err, '测速失败'))
  } finally {
    testingCardId.value = null
  }
}

async function onActivate(item: AiModelProvider) {
  if (item.isActive) return
  activatingId.value = item.id
  try {
    await activateAiProvider(item.id)
    ElMessage.success(`已切换为「${item.name}」，下一次对话立即生效`)
    await load()
    emit('changed')
  } catch (err) {
    ElMessage.error(formatApiError(err, '切换模型配置失败'))
  } finally {
    activatingId.value = null
  }
}

async function onDelete(item: AiModelProvider) {
  if (item.isActive) {
    ElMessage.warning('当前正在使用该配置，请先切换到其他配置后再删除')
    return
  }
  try {
    await ElMessageBox.confirm(`确认删除模型配置「${item.name}」？删除后无法恢复。`, '删除模型配置', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteAiProvider(item.id)
    ElMessage.success('已删除模型配置')
    await load()
    emit('changed')
  } catch (err) {
    ElMessage.error(formatApiError(err, '删除失败'))
  }
}

async function onSubmitDrawer() {
  if (!form.name.trim()) {
    ElMessage.warning('请填写配置名称')
    return
  }
  if (!form.baseUrl.trim()) {
    ElMessage.warning('请填写 API 请求地址')
    return
  }
  if (!form.defaultModel.trim()) {
    ElMessage.warning('请填写或选择默认模型')
    return
  }
  saving.value = true
  try {
    const payload = {
      name: form.name.trim(),
      remark: form.remark.trim() || undefined,
      protocolType: form.protocolType,
      baseUrl: form.baseUrl.trim(),
      useFullUrl: form.useFullUrl,
      apiKey: form.apiKey.trim() || undefined,
      clearApiKey: form.clearApiKey,
      defaultModel: form.defaultModel.trim(),
      embeddingModel: form.embeddingModel.trim() || undefined,
      advancedJson: { ...form.advanced },
      activateNow: form.activateNow,
      expectedLockVersion: drawerMode.value === 'edit' ? form.lockVersion : undefined,
    }
    if (drawerMode.value === 'create') {
      await createAiProvider(payload)
      ElMessage.success(form.activateNow ? '已创建并启用新模型配置' : '已创建模型配置')
    } else {
      await updateAiProvider(form.id, payload)
      ElMessage.success('模型配置已更新，正在使用的配置即时生效')
    }
    drawerOpen.value = false
    await load()
    emit('changed')
  } catch (err) {
    ElMessage.error(formatApiError(err, '保存模型配置失败'))
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="provider-panel">
    <div v-if="!isAdmin" class="readonly-banner">
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="模型供应商与 API Key 配置仅系统管理员可查看与修改。"
      />
    </div>

    <template v-else>
      <!-- 顶部当前生效条 -->
      <div class="active-banner">
        <div class="active-banner__info">
          <span class="active-dot" :class="activeProvider || envStatus?.apiKeyConfigured ? 'is-on' : 'is-off'" />
          <div class="active-banner__text">
            <template v-if="activeProvider">
              <strong>当前正在使用：{{ activeProvider.name }}（{{ activeProvider.defaultModel }}）</strong>
              <span>保存或切换后立即热生效，无需重启服务，下一次对话即走新设置</span>
            </template>
            <template v-else-if="envStatus?.apiKeyConfigured">
              <strong>当前使用服务端环境变量默认模型（{{ envStatus.chatModel || '已配置' }}）</strong>
              <span>新建并启用下方配置后，可随时在线一键切换模型，无需修改服务器环境变量</span>
            </template>
            <template v-else>
              <strong>暂未启用大模型配置（当前走本地知识库兜底回答）</strong>
              <span>点击右侧「+ 新建配置」录入 API Key 与模型名，保存后即可实时生效</span>
            </template>
          </div>
        </div>
        <div class="active-banner__ops">
          <el-button @click="load">刷新</el-button>
          <el-button type="primary" @click="openCreate">+ 新建配置</el-button>
        </div>
      </div>

      <!-- 配置卡片列表 -->
      <div v-loading="loading" class="provider-list">
        <el-empty
          v-if="!loading && providers.length === 0"
          description="暂无模型配置，点击右上角「+ 新建配置」快速接入 OpenAI 兼容或自定义大模型"
        >
          <el-button type="primary" @click="openCreate">+ 新建配置</el-button>
        </el-empty>

        <div
          v-for="item in providers"
          :key="item.id"
          class="provider-card"
          :class="{ 'is-active': item.isActive }"
        >
          <div class="provider-card__main">
            <div class="provider-card__head">
              <strong class="provider-card__name">{{ item.name }}</strong>
              <el-tag size="small" :type="item.protocolType === 'OPENAI' ? 'primary' : 'warning'" effect="plain">
                {{ item.protocolType === 'OPENAI' ? 'OpenAI 兼容' : '自定义' }}
              </el-tag>
              <el-tag v-if="item.isActive" size="small" type="success" effect="dark">使用中</el-tag>
              <el-tag
                v-if="item.lastTestStatus === 'SUCCESS' && item.lastTestLatencyMs != null"
                size="small"
                type="success"
                effect="plain"
              >
                {{ item.lastTestLatencyMs }} ms
              </el-tag>
              <el-tag v-else-if="item.lastTestStatus === 'FAILED'" size="small" type="danger" effect="plain">
                上次测速异常
              </el-tag>
            </div>

            <div v-if="item.remark" class="provider-card__remark">{{ item.remark }}</div>

            <div class="provider-card__meta">
              <span><strong>模型：</strong>{{ item.defaultModel }}</span>
              <span class="meta-sep">·</span>
              <span class="meta-url" :title="item.baseUrl">{{ item.baseUrl }}</span>
              <span class="meta-sep">·</span>
              <span><strong>Key：</strong>{{ item.apiKeyMasked || '未填写' }}</span>
            </div>
          </div>

          <div class="provider-card__actions">
            <el-button
              v-if="!item.isActive"
              size="small"
              type="primary"
              :loading="activatingId === item.id"
              @click="onActivate(item)"
            >
              设为当前使用
            </el-button>
            <el-button
              size="small"
              plain
              :loading="testingCardId === item.id"
              @click="onTestCard(item)"
            >
              测速
            </el-button>
            <el-button size="small" plain @click="openEdit(item)">编辑</el-button>
            <el-tooltip
              v-if="item.isActive"
              content="使用中的配置不可直接删除，请先切换其他配置"
              placement="top"
            >
              <el-button size="small" plain type="danger" disabled>删除</el-button>
            </el-tooltip>
            <el-button v-else size="small" plain type="danger" @click="onDelete(item)">删除</el-button>
          </div>
        </div>
      </div>

      <!-- 新建 / 编辑抽屉（极简 5 项 + 默认折叠高级选项） -->
      <el-drawer
        v-model="drawerOpen"
        :title="drawerMode === 'create' ? '新建模型配置' : `编辑模型配置 · ${form.name}`"
        size="560px"
        destroy-on-close
      >
        <el-form label-position="top" class="drawer-form">
          <!-- 1. 名称与备注 -->
          <el-row :gutter="12">
            <el-col :span="12">
              <el-form-item label="配置名称" required>
                <el-input v-model="form.name" maxlength="80" placeholder="例如：公司主力模型" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="备注（可选）">
                <el-input v-model="form.remark" maxlength="200" placeholder="例如：公司专用账号" />
              </el-form-item>
            </el-col>
          </el-row>

          <!-- 2. 协议类型（仅两种） -->
          <el-form-item label="协议类型">
            <el-radio-group v-model="form.protocolType" class="proto-radios">
              <el-radio-button value="OPENAI">OpenAI 兼容</el-radio-button>
              <el-radio-button value="CUSTOM">自定义</el-radio-button>
            </el-radio-group>
          </el-form-item>

          <!-- 3. API Key -->
          <el-form-item label="API Key">
            <el-input
              v-model="form.apiKey"
              type="password"
              show-password
              autocomplete="new-password"
              :disabled="form.clearApiKey"
              :placeholder="
                drawerMode === 'edit' && form.apiKeyMasked
                  ? `当前：${form.apiKeyMasked}（留空则保持原 API Key 不变）`
                  : '请输入 API Key，将使用 AES-256-GCM 加密存储'
              "
            />
            <div v-if="drawerMode === 'edit' && form.hasApiKey" class="key-foot">
              <span class="field-hint">安全保护：后端绝不回显明文 Key，仅留空不修改即可沿用原密钥</span>
              <el-checkbox v-model="form.clearApiKey" size="small">清空已保存 Key</el-checkbox>
            </div>
          </el-form-item>

          <!-- 4. API 请求地址 + 完整 URL 开关 + 测试与测速 -->
          <el-form-item required class="url-form-item">
            <template #label>
              <span class="label-with-right">
                <span>API 请求地址</span>
                <span class="full-url-switch">
                  <span class="switch-tip">完整 URL</span>
                  <el-switch v-model="form.useFullUrl" size="small" />
                </span>
              </span>
            </template>
            <div class="input-action-row">
              <el-input
                v-model="form.baseUrl"
                placeholder="https://api.openai.com 或 https://ark.cn-beijing.volces.com/api/v3"
              />
              <el-button :loading="probingSpeed" @click="onProbeSpeedInDrawer">⚡ 测试与测速</el-button>
            </div>
            <div class="field-hint">
              {{
                form.useFullUrl
                  ? '已开启完整 URL：将直接请求上方填写的完整地址，不自动拼接接口路径'
                  : `默认自动拼接 ${form.advanced.chatPath || '/v1/chat/completions'}（若地址已含 /v1 或 /v3 将自动去重）`
              }}
            </div>
            <el-alert
              v-if="probeResult"
              :type="probeResult.ok ? 'success' : 'error'"
              :closable="true"
              show-icon
              style="margin-top: 8px"
              :title="`${probeResult.ok ? '连通正常' : '连通异常'} · ${probeResult.latencyMs} ms — ${probeResult.message}`"
            />
          </el-form-item>

          <!-- 5. 默认模型 + 获取模型列表 -->
          <el-form-item label="默认模型" required>
            <div class="input-action-row">
              <el-select
                v-if="fetchedModels.length > 0"
                v-model="form.defaultModel"
                filterable
                allow-create
                default-first-option
                placeholder="选择或输入模型名称"
                style="flex: 1"
              >
                <el-option v-for="m in fetchedModels" :key="m" :label="m" :value="m" />
              </el-select>
              <el-input
                v-else
                v-model="form.defaultModel"
                placeholder="例如：gpt-4o-mini、deepseek-chat、doubao-1-5-pro-32k"
              />
              <el-button :loading="fetchingModels" @click="onFetchModels">⬇ 获取模型列表</el-button>
            </div>
          </el-form-item>

          <el-form-item v-if="drawerMode === 'create'">
            <el-checkbox v-model="form.activateNow">保存后立即设为当前使用配置</el-checkbox>
          </el-form-item>

          <!-- 高级选项（默认折叠，切为自定义时自动展开） -->
          <el-collapse v-model="advancedExpanded" class="adv-collapse">
            <el-collapse-item name="advanced">
              <template #title>
                <span class="adv-title">高级选项（可选向量模型、思考模式与自定义协议参数）</span>
              </template>

              <el-form-item label="接口格式（OpenAI 兼容模式）">
                <el-radio-group v-model="form.advanced.wireApi" size="small">
                  <el-radio-button value="CHAT_COMPLETIONS">Chat Completions（/v1/chat/completions）</el-radio-button>
                  <el-radio-button value="RESPONSES">Responses API（/v1/responses，Codex 兼容）</el-radio-button>
                </el-radio-group>
              </el-form-item>

              <el-form-item label="向量模型名（可选）">
                <el-input
                  v-model="form.embeddingModel"
                  placeholder="留空自动使用全文 + 关键词检索；如 text-embedding-3-small"
                />
              </el-form-item>

              <el-form-item label="思考模式控制">
                <el-radio-group v-model="form.advanced.thinkingMode" size="small">
                  <el-radio-button value="DEFAULT">跟随模型默认</el-radio-button>
                  <el-radio-button value="DISABLED">关闭思考（更快响应）</el-radio-button>
                  <el-radio-button value="ENABLED">开启深度思考</el-radio-button>
                </el-radio-group>
              </el-form-item>

              <el-row :gutter="12">
                <el-col :span="12">
                  <el-form-item label="对话接口路径">
                    <el-input
                      v-model="form.advanced.chatPath"
                      :disabled="form.useFullUrl"
                      placeholder="/v1/chat/completions"
                    />
                  </el-form-item>
                </el-col>
                <el-col :span="12">
                  <el-form-item label="向量接口路径">
                    <el-input v-model="form.advanced.embeddingPath" placeholder="/v1/embeddings" />
                  </el-form-item>
                </el-col>
              </el-row>

              <el-row :gutter="12">
                <el-col :span="12">
                  <el-form-item label="流式增量字段路径">
                    <el-input v-model="form.advanced.deltaJsonPath" placeholder="choices[0].delta.content" />
                  </el-form-item>
                </el-col>
                <el-col :span="12">
                  <el-form-item label="向量结果字段路径">
                    <el-input v-model="form.advanced.embeddingJsonPath" placeholder="data[0].embedding" />
                  </el-form-item>
                </el-col>
              </el-row>

              <el-form-item label="自定义请求头（JSON 对象）">
                <el-input
                  v-model="form.advanced.customHeadersJson"
                  type="textarea"
                  :rows="2"
                  class="mono-input"
                  placeholder="{}"
                />
              </el-form-item>

              <el-form-item v-if="form.protocolType === 'CUSTOM'" label="自定义请求体模板">
                <div style="width: 100%">
                  <div class="ph-bar">
                    <span class="field-hint">可用占位符：</span>
                    <code v-for="ph in TEMPLATE_PLACEHOLDERS" :key="ph" class="ph-tag">{{ ph }}</code>
                  </div>
                  <el-input
                    v-model="form.advanced.customRequestTemplate"
                    type="textarea"
                    :rows="6"
                    class="mono-input"
                    placeholder='{"model":"{{model}}","messages":{{messages}},"temperature":{{temperature}},"stream":{{stream}}}'
                  />
                </div>
              </el-form-item>
            </el-collapse-item>
          </el-collapse>
        </el-form>

        <template #footer>
          <div class="drawer-footer">
            <el-button @click="drawerOpen = false">取消</el-button>
            <el-button type="primary" :loading="saving" @click="onSubmitDrawer">保存配置</el-button>
          </div>
        </template>
      </el-drawer>
    </template>
  </div>
</template>

<style scoped>
.provider-panel {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.active-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 14px 16px;
  border-radius: 10px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
}

.active-banner__info {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.active-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  flex-shrink: 0;
}

.active-dot.is-on {
  background: #16a34a;
  box-shadow: 0 0 0 4px rgba(22, 163, 74, 0.14);
}

.active-dot.is-off {
  background: #f97316;
  box-shadow: 0 0 0 4px rgba(249, 115, 22, 0.14);
}

.active-banner__text {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.active-banner__text strong {
  font-size: 14px;
  color: #0f172a;
}

.active-banner__text span {
  font-size: 12px;
  color: #64748b;
}

.active-banner__ops {
  display: flex;
  gap: 8px;
}

.provider-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 120px;
}

.provider-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  padding: 16px 18px;
  border-radius: 10px;
  border: 1px solid #e2e8f0;
  background: #ffffff;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.provider-card:hover {
  border-color: #cbd5e1;
  box-shadow: 0 2px 10px rgba(15, 23, 42, 0.04);
}

.provider-card.is-active {
  border-color: #2563eb;
  background: #f8fbff;
}

.provider-card__main {
  flex: 1 1 380px;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.provider-card__head {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.provider-card__name {
  font-size: 15px;
  color: #0f172a;
}

.provider-card__remark {
  font-size: 12.5px;
  color: #64748b;
}

.provider-card__meta {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  font-size: 12.5px;
  color: #475569;
}

.provider-card__meta strong {
  font-weight: 500;
  color: #64748b;
}

.meta-url {
  max-width: 300px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.meta-sep {
  color: #cbd5e1;
}

.provider-card__actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.url-form-item :deep(.el-form-item__label) {
  display: inline-flex !important;
  align-items: center;
  width: 100%;
}

.label-with-right {
  flex: 1;
  display: inline-flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.full-url-switch {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.switch-tip {
  font-size: 12px;
  font-weight: 400;
  color: #64748b;
}

.input-action-row {
  width: 100%;
  display: flex;
  gap: 8px;
  align-items: center;
}

.key-foot {
  width: 100%;
  margin-top: 6px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}

.field-hint {
  font-size: 12px;
  color: #64748b;
  line-height: 1.45;
  margin-top: 4px;
}

.adv-collapse {
  margin-top: 8px;
  border-radius: 8px;
  overflow: hidden;
}

.adv-title {
  font-size: 13px;
  font-weight: 500;
  color: #334155;
}

.ph-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 6px;
}

.ph-tag {
  font-size: 11.5px;
  padding: 1px 6px;
  border-radius: 4px;
  background: #eff6ff;
  color: #1d4ed8;
}

.mono-input :deep(textarea) {
  font-family: 'JetBrains Mono', monospace;
  font-size: 12px;
}

.drawer-footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
