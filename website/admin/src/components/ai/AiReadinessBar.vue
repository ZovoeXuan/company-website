<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getAiReadiness, type AiReadinessStatus } from '@/api/ai'

const router = useRouter()
const status = ref<AiReadinessStatus | null>(null)
const loading = ref(false)

async function refresh() {
  loading.value = true
  try {
    status.value = await getAiReadiness()
  } catch {
    // 静默兜底，避免阻塞页面主流程
  } finally {
    loading.value = false
  }
}

const modelStep = computed(() => {
  const s = status.value
  if (!s) return { ready: false, text: '检测中...', actionLabel: '' }
  if (s.providerReady) {
    const latency = s.lastTestLatencyMs != null ? ` · ${s.lastTestLatencyMs} ms` : ''
    const label = s.activeProviderName || s.activeProviderModel || '默认模型'
    return {
      ready: true,
      text: `已就绪（${label}${latency}）`,
      actionLabel: '切换模型',
    }
  }
  if (s.lastTestStatus === 'FAILED') {
    return {
      ready: false,
      text: `${s.activeProviderName || '当前模型'}测速异常`,
      actionLabel: '去检查模型',
    }
  }
  return {
    ready: false,
    text: '未配置大模型（本地知识兜底）',
    actionLabel: '去配置模型',
  }
})

const kbStep = computed(() => {
  const s = status.value
  if (!s) return { ready: false, text: '检测中...', actionLabel: '' }
  if (s.kbEnabledCount > 0) {
    return {
      ready: true,
      text: `已启用 ${s.kbEnabledCount} 篇知识`,
      actionLabel: '管理知识',
    }
  }
  return {
    ready: false,
    text: '暂无已启用文档',
    actionLabel: '同步官网 / 新建',
  }
})

const siteStep = computed(() => {
  const s = status.value
  if (!s) return { ready: false, text: '检测中...', actionLabel: '' }
  const modeLabel = s.defaultMode === 'FULLSCREEN_AI' ? '模式 A · 全屏 AI' : '模式 B · 首屏领航'
  if (s.siteEnabled && s.sitePublished) {
    return {
      ready: true,
      text: s.hasUnpublishedChanges ? `已上线（${modeLabel} · 有待发布修改）` : `已上线 · ${modeLabel}`,
      actionLabel: s.hasUnpublishedChanges ? '去发布' : '调整展示',
    }
  }
  return {
    ready: false,
    text: s.siteEnabled ? '草稿尚未发布上线' : '前台 AI 顾问未开启',
    actionLabel: '去配置发布',
  }
})

function goModel() {
  void router.push({ path: '/ai/settings', query: { tab: 'protocol' } })
}

function goKb() {
  void router.push({ path: '/ai/knowledge' })
}

function goBasic() {
  void router.push({ path: '/ai/settings', query: { tab: 'basic' } })
}

defineExpose({ refresh })

onMounted(() => {
  void refresh()
})
</script>

<template>
  <div v-if="status || loading" class="readiness-bar" role="status">
    <div class="readiness-step" :class="modelStep.ready ? 'is-ready' : 'is-warn'">
      <span class="step-num">1</span>
      <div class="step-body">
        <div class="step-title">
          <strong>模型配置</strong>
          <span class="step-dot" />
        </div>
        <div class="step-desc">{{ modelStep.text }}</div>
      </div>
      <button type="button" class="step-link" @click="goModel">{{ modelStep.actionLabel }}</button>
    </div>

    <div class="readiness-divider" aria-hidden="true" />

    <div class="readiness-step" :class="kbStep.ready ? 'is-ready' : 'is-warn'">
      <span class="step-num">2</span>
      <div class="step-body">
        <div class="step-title">
          <strong>企业知识库</strong>
          <span class="step-dot" />
        </div>
        <div class="step-desc">{{ kbStep.text }}</div>
      </div>
      <button type="button" class="step-link" @click="goKb">{{ kbStep.actionLabel }}</button>
    </div>

    <div class="readiness-divider" aria-hidden="true" />

    <div class="readiness-step" :class="siteStep.ready ? 'is-ready' : 'is-warn'">
      <span class="step-num">3</span>
      <div class="step-body">
        <div class="step-title">
          <strong>前台展示状态</strong>
          <span class="step-dot" />
        </div>
        <div class="step-desc">{{ siteStep.text }}</div>
      </div>
      <button type="button" class="step-link" @click="goBasic">{{ siteStep.actionLabel }}</button>
    </div>
  </div>
</template>

<style scoped>
.readiness-bar {
  display: flex;
  align-items: stretch;
  gap: 12px;
  padding: 12px 16px;
  margin-bottom: 14px;
  border-radius: 10px;
  background: #ffffff;
  border: 1px solid #e2e8f0;
  flex-wrap: wrap;
}

.readiness-step {
  flex: 1 1 240px;
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.readiness-divider {
  width: 1px;
  background: #e2e8f0;
  align-self: stretch;
}

@media (max-width: 960px) {
  .readiness-divider {
    display: none;
  }
}

.step-num {
  width: 24px;
  height: 24px;
  border-radius: 999px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 700;
  flex-shrink: 0;
}

.is-ready .step-num {
  background: #dcfce7;
  color: #15803d;
}

.is-warn .step-num {
  background: #ffedd5;
  color: #c2410c;
}

.step-body {
  flex: 1;
  min-width: 0;
}

.step-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: #0f172a;
}

.step-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  display: inline-block;
}

.is-ready .step-dot {
  background: #16a34a;
}

.is-warn .step-dot {
  background: #f97316;
}

.step-desc {
  margin-top: 2px;
  font-size: 12px;
  color: #64748b;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.step-link {
  border: 1px solid #e2e8f0;
  background: #f8fafc;
  color: #334155;
  border-radius: 6px;
  padding: 4px 10px;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  white-space: nowrap;
  transition: background 0.15s ease, border-color 0.15s ease, color 0.15s ease;
}

.step-link:hover {
  background: #eff6ff;
  border-color: #bfdbfe;
  color: #1d4ed8;
}

.is-warn .step-link {
  border-color: #fed7aa;
  background: #fff7ed;
  color: #c2410c;
}

.is-warn .step-link:hover {
  background: #ffedd5;
  border-color: #fb923c;
}
</style>
