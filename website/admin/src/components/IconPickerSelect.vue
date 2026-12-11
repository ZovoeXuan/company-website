<script setup lang="ts">
import { computed, ref } from 'vue'

export interface IconOption {
  key: string
  label: string
  group?: string
  paths?: string[]
  viewBox?: string
  rawSvgInner?: string
}

const props = defineProps<{
  modelValue: string
  options?: IconOption[]
  placeholder?: string
  compact?: boolean
}>()
const emit = defineEmits<{ (e: 'update:modelValue', v: string): void }>()

const ICON_PATHS: Record<string, string[]> = {
  smart: ['M12 3v3m0 12v3M3 12h3m12 0h3', 'M7.5 7.5h9v9h-9z', 'M10 10h4v4h-4z'],
  'control-tower': [
    'M9 3h6a1 1 0 0 1 1 1v2H8V4a1 1 0 0 1 1-1Z',
    'M8 5H6a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2',
    'M9 12l2 2 4-4M9 17h6',
  ],
  'data-asset': ['M3 3h7v7H3z', 'M14 3h7v7h-7z', 'M14 14h7v7h-7z', 'M3 14h7v7H3z'],
  efficiency: ['M12 3l8 4.5v9L12 21l-8-4.5v-9L12 3Z', 'M12 8v5m0 0l2.5-2.5M12 13L9.5 10.5'],
  warning: ['M12 2l8 3.6v6c0 5.1-3.4 9.6-8 10.9-4.6-1.3-8-5.8-8-10.9v-6L12 2Z', 'M12 9v4m0 3h.01'],
  synergy: [
    'M8 7a3 3 0 1 0 0-6 3 3 0 0 0 0 6Z',
    'M17 12a3 3 0 1 0 0-6 3 3 0 0 0 0 6Z',
    'M8 23a3 3 0 1 0 0-6 3 3 0 0 0 0 6Z',
    'M10.6 5.5l3.8 2M14.4 10.5l-3.8 7.8M8 7v10',
  ],
  efficient: ['M13 2L4 14h7l-1 8 9-12h-7l1-8Z'],
  integration: ['M12 2l9 4.5v11L12 22l-9-4.5v-11L12 2Z', 'M12 22V11', 'M21 6.5L12 11 3 6.5'],
  dependable: ['M12 2l8 3.6v6c0 5.1-3.4 9.6-8 10.9-4.6-1.3-8-5.8-8-10.9v-6L12 2Z', 'M8.5 12.2l2.4 2.4 4.8-5'],
  safety: [
    'M6 10V7a6 6 0 1 1 12 0v3',
    'M5 10h14a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1v-9a1 1 0 0 1 1-1Z',
    'M12 14v3',
  ],
  eco: ['M20 4c-7.5 0-14 4.5-14 12 0 1.8.5 3.3 1.4 4.6C14.5 20.6 20 15 20 4Z', 'M6 20c2.5-4.5 6.5-8 11-10'],
  deploy: [
    'M4.5 16.5c-1.5 1.3-2 4.5-2 4.5s3.2-.5 4.5-2c.8-.9.8-2.2 0-3-.8-.8-2.1-.8-2.5.5Z',
    'M12 15l-3-3a22 22 0 0 1 2-3.95A12.88 12.88 0 0 1 22 2c0 2.72-.78 7.5-6 11a22.35 22.35 0 0 1-4 2Z',
    'M9 12H4s.55-3.03 2-4c1.62-1.08 5 0 5 0M12 15v5s3.03-.55 4-2c1.08-1.62 0-5 0-5',
  ],
  'omni-channel': [
    'M12 12m-3 0a3 3 0 1 0 6 0 3 3 0 1 0-6 0',
    'M5 5m-2 0a2 2 0 1 0 4 0 2 2 0 1 0-4 0',
    'M19 5m-2 0a2 2 0 1 0 4 0 2 2 0 1 0-4 0',
    'M5 19m-2 0a2 2 0 1 0 4 0 2 2 0 1 0-4 0',
    'M19 19m-2 0a2 2 0 1 0 4 0 2 2 0 1 0-4 0',
    'M6.5 6.5l3.2 3.2M17.5 6.5l-3.2 3.2M6.5 17.5l3.2-3.2M17.5 17.5l-3.2-3.2',
  ],
  standard: [
    'M9 3h6a1 1 0 0 1 1 1v2H8V4a1 1 0 0 1 1-1Z',
    'M8 5H6a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2',
    'M9 12l2 2 4-4M9 17h6',
  ],
  'multi-scene': ['M3 3h7v7H3z', 'M14 3h7v7h-7z', 'M14 14h7v7h-7z', 'M3 14h7v7H3z'],
  'fast-deploy': ['M12 3l8 4.5v9L12 21l-8-4.5v-9L12 3Z', 'M12 8v5m0 0l2.5-2.5M12 13L9.5 10.5'],
  'pain-slow': ['M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20Z', 'M12 6v6l4 2'],
  'pain-cost': ['M12 2v20', 'M17 5H9.5a3.5 3.5 0 0 0 0 7h5a3.5 3.5 0 0 1 0 7H6'],
  'pain-archive': ['M3 7h18v13a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7Z', 'M2 3h20v4H2z', 'M10 12h4'],
  'pain-trace': ['M11 19a8 8 0 1 0 0-16 8 8 0 0 0 0 16Z', 'M21 21l-4.35-4.35', 'M11 8v4m0 3h.01'],
  'pain-dispatch': ['M16 3h5v5M4 20L21 3', 'M21 16v5h-5M15 15l6 6M4 4l5 5'],
  'pain-lag': ['M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v10Z', 'M8 10h.01M12 10h.01M16 10h.01'],
  'pain-control': ['M4 21v-7M4 10V3M12 21v-9M12 8V3M20 21v-5M20 12V3', 'M1 14h6M9 8h6M17 16h6'],
  'pain-sensor': ['M14 14.76V3.5a2.5 2.5 0 0 0-5 0v11.26a4.5 4.5 0 1 0 5 0Z', 'M18 6h3M18 10h2'],
  'pain-verify': ['M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8l-6-6Z', 'M14 2v6h6', 'M9 14l2 2 4-4'],
  'pain-kpi': ['M18 20V10M12 20V4M6 20v-6', 'M3 20h18'],
  'data-trust': [
    'M12 3c4.97 0 9 1.34 9 3s-4.03 3-9 3-9-1.34-9-3 4.03-3 9-3Z',
    'M3 6v6c0 1.66 4.03 3 9 3s9-1.34 9-3V6',
    'M3 12v6c0 1.66 4.03 3 9 3s9-1.34 9-3v-6',
  ],
  'cost-save': ['M3 3v18h18', 'M7 10l4 4 4-3 5 5', 'M16 16h4v-4'],
  'biz-value': ['M6 3h12l4 6-10 12L2 9l4-6Z', 'M2 9h20', 'M12 21L8 9l4-6 4 6-4 12Z'],
  'val-cost': ['M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20Z', 'M9 9l3 3 3-3M9 13h6M9 16h6M12 12v6'],
  'val-safe': ['M12 2l8 3.6v6c0 5.1-3.4 9.6-8 10.9-4.6-1.3-8-5.8-8-10.9v-6L12 2Z', 'M9 12l2 2 4-4'],
  'val-cycle': ['M21 12a9 9 0 0 0-15.4-6.4L3 8', 'M3 3v5h5', 'M3 12a9 9 0 0 0 15.4 6.4L21 16', 'M16 16h5v5'],
  'val-search': [
    'M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8l-6-6Z',
    'M11.5 15.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5ZM13.5 15l2 2',
  ],
  'val-open': [
    'M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71',
    'M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71',
  ],
  'adv-legal': ['M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8l-6-6Z', 'M14 2v6h6', 'M8 13h8M8 17h5'],
  'adv-evidence': [
    'M9 12l2 2 4-4',
    'M4 6h16M4 18h16',
    'M4 6a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6Z',
  ],
  'adv-security': ['M12 2l8 3.6v6c0 5.1-3.4 9.6-8 10.9-4.6-1.3-8-5.8-8-10.9v-6L12 2Z', 'M12 9v4m0 3h.01'],
  'adv-team': [
    'M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2',
    'M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8Z',
    'M23 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75',
  ],
}

const G_BADGE = '亮点徽标'
const G_CARD = '能力卡片'
const G_PAIN = '痛点'
const G_VALUE = '价值'
const G_ADV = '保障优势'

const LABELS: Array<[string, string, string]> = [
  ['smart', '智能芯片', G_BADGE],
  ['synergy', '多方协同', G_BADGE],
  ['efficient', '高效闪电', G_BADGE],
  ['integration', '一体化立方', G_BADGE],
  ['dependable', '可靠盾牌', G_BADGE],
  ['safety', '安全锁', G_BADGE],
  ['eco', '绿色低碳', G_BADGE],
  ['deploy', '快速部署', G_BADGE],
  ['control-tower', '控制塔', G_CARD],
  ['data-asset', '数据资产', G_CARD],
  ['efficiency', '提效增益', G_CARD],
  ['warning', '风险预警', G_CARD],
  ['omni-channel', '全渠道协同', G_CARD],
  ['standard', '统一标准', G_CARD],
  ['multi-scene', '多场景适用', G_CARD],
  ['fast-deploy', '轻量落地', G_CARD],
  ['pain-slow', '响应迟缓', G_PAIN],
  ['pain-cost', '成本高企', G_PAIN],
  ['pain-archive', '单据归档', G_PAIN],
  ['pain-trace', '难以追溯', G_PAIN],
  ['pain-dispatch', '调度混乱', G_PAIN],
  ['pain-lag', '沟通滞后', G_PAIN],
  ['pain-control', '管控失衡', G_PAIN],
  ['pain-sensor', '感知缺失', G_PAIN],
  ['pain-verify', '核验繁琐', G_PAIN],
  ['pain-kpi', '指标不明', G_PAIN],
  ['data-trust', '数据可信', G_VALUE],
  ['cost-save', '降本趋势', G_VALUE],
  ['biz-value', '业务价值', G_VALUE],
  ['val-cost', '降本增效', G_VALUE],
  ['val-safe', '安全可控', G_VALUE],
  ['val-cycle', '周期循环', G_VALUE],
  ['val-search', '检索溯源', G_VALUE],
  ['val-open', '开放连接', G_VALUE],
  ['adv-legal', '合规存证', G_ADV],
  ['adv-evidence', '证据留痕', G_ADV],
  ['adv-security', '安全防护', G_ADV],
  ['adv-team', '专业团队', G_ADV],
]

const DEFAULT_OPTIONS: IconOption[] = LABELS.map(([key, label, group]) => ({
  key,
  label,
  group,
  paths: ICON_PATHS[key],
  viewBox: '0 0 24 24',
}))

const list = computed(() => (props.options?.length ? props.options : DEFAULT_OPTIONS))
const open = ref(false)
const keyword = ref('')

function innerOf(o: IconOption): string {
  if (o.rawSvgInner) return o.rawSvgInner
  return (o.paths ?? []).map((d) => `<path d="${d}"/>`).join('')
}

const current = computed(() => list.value.find((o) => o.key === props.modelValue) ?? null)

const groups = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  const map = new Map<string, IconOption[]>()
  for (const o of list.value) {
    if (kw && !o.label.toLowerCase().includes(kw) && !o.key.toLowerCase().includes(kw)) continue
    const g = o.group || '全部图标'
    if (!map.has(g)) map.set(g, [])
    map.get(g)!.push(o)
  }
  return Array.from(map, ([title, items]) => ({ title, items }))
})

function pick(o: IconOption) {
  emit('update:modelValue', o.key)
  open.value = false
}
</script>

<template>
  <el-popover v-model:visible="open" :width="380" trigger="click" placement="bottom-start" popper-class="icon-picker-pop">
    <template #reference>
      <button type="button" class="ip-trigger" :class="{ 'is-compact': compact }">
        <span class="ip-circle">
          <svg
            v-if="current"
            :viewBox="current.viewBox || '0 0 24 24'"
            width="18"
            height="18"
            fill="none"
            stroke="currentColor"
            stroke-width="1.75"
            stroke-linecap="round"
            stroke-linejoin="round"
            v-html="innerOf(current)"
          />
          <span v-else class="ip-empty">?</span>
        </span>
        <span v-if="!compact" class="ip-label">{{ current?.label || modelValue || placeholder || '选择图标' }}</span>
        <svg class="ip-chevron" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M6 9l6 6 6-6" /></svg>
      </button>
    </template>
    <el-input v-model="keyword" size="small" clearable placeholder="搜索图标名称" style="margin-bottom: 10px" />
    <div class="ip-scroll">
      <div v-for="g in groups" :key="g.title" class="ip-group">
        <div class="ip-group__title">{{ g.title }}</div>
        <div class="ip-grid">
          <button
            v-for="o in g.items"
            :key="o.key"
            type="button"
            class="ip-tile"
            :class="{ 'is-active': o.key === modelValue }"
            @click="pick(o)"
          >
            <svg
              :viewBox="o.viewBox || '0 0 24 24'"
              width="22"
              height="22"
              fill="none"
              stroke="currentColor"
              stroke-width="1.75"
              stroke-linecap="round"
              stroke-linejoin="round"
              v-html="innerOf(o)"
            />
            <span>{{ o.label }}</span>
          </button>
        </div>
      </div>
      <div v-if="!groups.length" class="ip-none">没有匹配的图标</div>
    </div>
  </el-popover>
</template>

<style scoped>
.ip-trigger { display: inline-flex; align-items: center; gap: 8px; height: 32px; padding: 0 10px 0 4px; border: 1px solid #dcdfe6; border-radius: 16px; background: #fff; cursor: pointer; color: #334155; font-size: 13px; transition: border-color 0.15s; }
.ip-trigger:hover { border-color: #2563eb; }
.ip-trigger.is-compact { padding: 0 8px 0 4px; gap: 4px; }
.ip-circle { width: 24px; height: 24px; border-radius: 50%; border: 1px solid #cbd5e1; display: inline-flex; align-items: center; justify-content: center; color: #2563eb; background: #f8fafc; }
.ip-empty { font-size: 12px; color: #94a3b8; }
.ip-label { min-width: 56px; text-align: left; }
.ip-chevron { color: #94a3b8; }
.ip-scroll { max-height: 320px; overflow-y: auto; }
.ip-group + .ip-group { margin-top: 10px; }
.ip-group__title { font-size: 12px; font-weight: 600; color: #64748b; margin-bottom: 6px; }
.ip-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 6px; }
.ip-tile { display: flex; flex-direction: column; align-items: center; gap: 4px; padding: 8px 2px; border: 1px solid #e2e8f0; border-radius: 8px; background: #fff; cursor: pointer; color: #475569; font-size: 11px; line-height: 1.2; transition: all 0.15s; }
.ip-tile:hover { border-color: #93c5fd; background: #f8fafc; }
.ip-tile.is-active { border-color: #2563eb; background: #eff6ff; color: #2563eb; }
.ip-none { padding: 20px 0; text-align: center; color: #94a3b8; font-size: 12px; }
</style>
