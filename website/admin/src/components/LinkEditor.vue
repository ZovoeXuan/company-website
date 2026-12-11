<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { getContent, listContents, type ContentView } from '@/api/content'

export interface LinkValue {
  type: string
  pageCode?: string
  contentType?: string
  contentId?: string
  url?: string
  newWindow?: boolean
  anchorCode?: string
}

const props = withDefaults(
  defineProps<{
    modelValue: LinkValue | null
    allowNone?: boolean
    allowConsult?: boolean
    allowedTypes?: string[]
    allowedPages?: string[]
    placeholder?: string
  }>(),
  { allowNone: true, allowConsult: false, placeholder: '选择链接' },
)

const emit = defineEmits<{ 'update:modelValue': [value: LinkValue | null] }>()

const ALL_PAGES = [
  { value: 'HOME', label: '首页' },
  { value: 'SERVICE_SUPPLY_CHAIN', label: '数字供应链：打造数字供应链体系' },
  { value: 'SERVICE_TOP_DESIGN', label: '数字供应链：顶层方案设计' },
  { value: 'SERVICE_PAPERLESS', label: '数字供应链：端到端落地实施' },
  { value: 'SERVICE_VISUAL', label: '数字供应链：全链路可视化协同服务' },
  { value: 'SERVICE_IOT_SENSING', label: '数字供应链：多源物联感知' },
  { value: 'SERVICE_IN_TRANSIT', label: '数字供应链：在途可视化跟踪' },
  { value: 'SERVICE_DIGITIZATION', label: '数字供应链：企业级数智化经营底座' },
  { value: 'SERVICE_ENERGY', label: '数字供应链：设备运行与能耗监测' },
  { value: 'SERVICE_DATA_DECISION', label: '数字供应链：经营数据化决策' },
  { value: 'PRODUCTS', label: '产品列表' },
  { value: 'CASES', label: '客户案例列表' },
  { value: 'NEWS', label: '新闻中心' },
  { value: 'ABOUT', label: '关于我们' },
  { value: 'CONTACT', label: '联系我们' },
  { value: 'PRIVACY', label: '隐私说明' },
]

const pages = computed(() => {
  if (props.allowedPages && props.allowedPages.length > 0) {
    return ALL_PAGES.filter((p) => props.allowedPages!.includes(p.value))
  }
  return ALL_PAGES
})

const ANCHORS = [
  { value: 'services', label: '核心产品与服务' },
  { value: 'cases', label: '客户案例' },
  { value: 'customers', label: '合作客户' },
  { value: 'news', label: '新闻中心' },
]

const CONTENT_TYPES = [
  { value: 'PRODUCT', label: '产品' },
  { value: 'CASE', label: '客户案例' },
  { value: 'NEWS', label: '新闻' },
]

const CONSULT_CONTENT_TYPES = [
  { value: '', label: '通用咨询' },
  { value: 'PRODUCT', label: '关联具体产品' },
  { value: 'CASE', label: '关联客户案例' },
]

const typeOptions = computed(() => {
  const base = [
    { value: 'NONE', label: '无链接' },
    { value: 'PAGE', label: '站内页面' },
    { value: 'CONTENT', label: '内容详情' },
    { value: 'EXTERNAL', label: '外部链接' },
    { value: 'ANCHOR', label: '首页锚点' },
    { value: 'CONSULT', label: '咨询动作' },
  ]
  if (props.allowedTypes && props.allowedTypes.length > 0) {
    return base.filter((item) => props.allowedTypes!.includes(item.value))
  }
  return base.filter((item) => {
    if (item.value === 'NONE' && !props.allowNone) return false
    if (item.value === 'CONSULT' && !props.allowConsult) return false
    return true
  })
})

const type = computed({
  get: () => props.modelValue?.type ?? typeOptions.value[0]?.value ?? 'PAGE',
  set: (value: string) => {
    if (value === 'NONE') {
      update({ type: 'NONE' })
    } else if (value === 'PAGE') {
      const defaultPage = pages.value[0]?.value ?? 'HOME'
      const curPage = props.modelValue?.pageCode
      const validPage = curPage && pages.value.some((p) => p.value === curPage) ? curPage : defaultPage
      update({ type: 'PAGE', pageCode: validPage })
    } else if (value === 'CONTENT') {
      update({ type: 'CONTENT', contentType: CONTENT_TYPES[0]!.value, contentId: '' })
    } else if (value === 'EXTERNAL') {
      update({ type: 'EXTERNAL', url: props.modelValue?.url ?? '', newWindow: true })
    } else if (value === 'ANCHOR') {
      update({ type: 'ANCHOR', anchorCode: 'services' })
    } else if (value === 'CONSULT') {
      update({ type: 'CONSULT' })
    }
  },
})

const contents = ref<ContentView[]>([])
const loading = ref(false)
let searchSeq = 0

async function loadContents(contentType: string, keyword = '') {
  if (!contentType) {
    contents.value = []
    return
  }
  const seq = ++searchSeq
  loading.value = true
  try {
    const data = await listContents({
      contentType,
      publicationStatus: 'PUBLISHED',
      keyword: keyword.trim() || undefined,
      page: 1,
      pageSize: 30,
    })
    if (seq !== searchSeq) return
    const list = [...data.items]
    const currentId = props.modelValue?.contentId ? String(props.modelValue.contentId) : ''
    if (!keyword.trim() && currentId && !list.some((item) => String(item.id) === currentId)) {
      try {
        const extra = await getContent(currentId)
        if (seq === searchSeq && extra?.content) list.unshift(extra.content)
      } catch {
        // ignore missing item
      }
    }
    contents.value = list
  } catch {
    if (seq === searchSeq) contents.value = []
  } finally {
    if (seq === searchSeq) loading.value = false
  }
}

function remoteSearch(query: string) {
  const ct = props.modelValue?.contentType
  if (ct) {
    void loadContents(ct, query)
  }
}

watch(
  () => [props.modelValue?.type, props.modelValue?.contentType],
  ([currentType, contentType]) => {
    if (currentType === 'CONTENT' || currentType === 'CONSULT') {
      if (contentType) void loadContents(String(contentType))
      else contents.value = []
    }
  },
  { immediate: true },
)

function update(next: LinkValue | null) {
  emit('update:modelValue', next)
}

function patch(partial: Partial<LinkValue>) {
  update({ ...(props.modelValue ?? { type: typeOptions.value[0]?.value ?? 'NONE' }), ...partial } as LinkValue)
}
</script>

<template>
  <div class="link-editor">
    <el-select :model-value="type" style="width: 130px" @update:model-value="type = $event">
      <el-option v-for="item in typeOptions" :key="item.value" :label="item.label" :value="item.value" />
    </el-select>

    <template v-if="type === 'PAGE'">
      <el-select
        :model-value="modelValue?.pageCode"
        placeholder="选择页面"
        style="width: 180px"
        @update:model-value="(v: string) => patch({ pageCode: v })"
      >
        <el-option v-for="item in pages" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
    </template>

    <template v-else-if="type === 'CONTENT'">
      <el-select
        :model-value="modelValue?.contentType"
        style="width: 120px"
        @update:model-value="(v: string) => patch({ contentType: v, contentId: '' })"
      >
        <el-option v-for="item in CONTENT_TYPES" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-select
        :model-value="modelValue?.contentId != null ? String(modelValue.contentId) : ''"
        :loading="loading"
        filterable
        remote
        reserve-keyword
        :remote-method="remoteSearch"
        placeholder="输入标题搜索已发布内容"
        style="width: 240px"
        @update:model-value="(v: string) => patch({ contentId: v })"
      >
        <el-option v-for="item in contents" :key="item.id" :label="item.title" :value="String(item.id)" />
      </el-select>
    </template>

    <template v-else-if="type === 'EXTERNAL'">
      <el-input
        :model-value="modelValue?.url"
        placeholder="https://..."
        style="width: 240px"
        @update:model-value="(v: string) => patch({ url: v })"
      />
      <el-checkbox
        :model-value="Boolean(modelValue?.newWindow)"
        @update:model-value="(v: boolean) => patch({ newWindow: v })"
      >
        新窗口
      </el-checkbox>
    </template>

    <template v-else-if="type === 'ANCHOR'">
      <el-select
        :model-value="modelValue?.anchorCode"
        placeholder="选择锚点"
        style="width: 160px"
        @update:model-value="(v: string) => patch({ anchorCode: v })"
      >
        <el-option v-for="item in ANCHORS" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
    </template>

    <template v-else-if="type === 'CONSULT'">
      <el-select
        :model-value="modelValue?.contentType ?? ''"
        placeholder="关联咨询来源"
        style="width: 170px"
        @update:model-value="(v: string) => patch({ contentType: v || undefined, contentId: undefined })"
      >
        <el-option v-for="item in CONSULT_CONTENT_TYPES" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-select
        v-if="modelValue?.contentType"
        :model-value="modelValue?.contentId != null ? String(modelValue.contentId) : ''"
        :loading="loading"
        filterable
        remote
        reserve-keyword
        :remote-method="remoteSearch"
        placeholder="输入标题搜索已发布内容"
        style="width: 220px"
        @update:model-value="(v: string) => patch({ contentId: v || undefined })"
      >
        <el-option v-for="item in contents" :key="item.id" :label="item.title" :value="String(item.id)" />
      </el-select>
    </template>
  </div>
</template>

<style scoped>
.link-editor {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
</style>
