<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import ConfigPanel from '@/components/ConfigPanel.vue'
import MediaPicker from '@/components/MediaPicker.vue'
import PageRelationBar from '@/components/PageRelationBar.vue'
import RichMediaEditor from '@/components/RichMediaEditor.vue'
import { useConfig } from '@/composables/useConfig'
import { useUnsavedGuard } from '@/composables/useUnsavedGuard'
import { todayLocalDate } from '@/utils/format'
import type { MediaItem } from '@/api/content'

interface PrivacyDraft {
  title: string
  updatedAt: string
  bodyHtml: string
}

const isDirty = ref(false)
let suppressDirty = false
useUnsavedGuard(isDirty)

const pickerOpen = ref(false)
const pickerKind = ref<'IMAGE' | 'VIDEO'>('IMAGE')
let richMediaCallback: ((media: MediaItem) => void) | null = null

const { view, loading, saving, publishing, loadError, load, save, publish } =
  useConfig<PrivacyDraft & Record<string, unknown>>('PRIVACY')

const form = reactive<PrivacyDraft>({
  title: '隐私说明',
  updatedAt: todayLocalDate(),
  bodyHtml: '',
})

const livePreviewData = computed(() => ({
  scope: 'PRIVACY',
  payload: buildPayload(),
}))

function openRichMedia(kind: 'IMAGE' | 'VIDEO', cb: (media: MediaItem) => void) {
  pickerKind.value = kind
  richMediaCallback = cb
  pickerOpen.value = true
}

function onMediaPicked(media: MediaItem) {
  if (richMediaCallback) {
    richMediaCallback(media)
    richMediaCallback = null
  }
  pickerOpen.value = false
}

watch(
  form,
  () => {
    if (!suppressDirty) isDirty.value = true
  },
  { deep: true },
)

async function fill() {
  suppressDirty = true
  const draft = view.value?.draft
  form.title = draft?.title || '隐私说明'
  form.updatedAt = draft?.updatedAt || todayLocalDate()
  form.bodyHtml = draft?.bodyHtml ?? ''
  isDirty.value = false
  await nextTick()
  suppressDirty = false
}

function buildPayload() {
  return {
    ...(view.value?.draft ?? {}),
    title: form.title.trim() || '隐私说明',
    updatedAt: form.updatedAt || todayLocalDate(),
    bodyHtml: form.bodyHtml,
  } as PrivacyDraft & Record<string, unknown>
}

async function onSave(): Promise<boolean> {
  const ok = await save(buildPayload())
  if (ok) await fill()
  return ok
}

async function onPublish() {
  const ok = await publish(buildPayload())
  if (ok) await fill()
}

async function initLoad() {
  await load()
  await fill()
}

onMounted(() => {
  void initLoad()
})
</script>

<template>
  <ConfigPanel
    title="隐私说明"
    :status="view?.status"
    :draft-version="view?.draftVersion"
    :published-version="view?.publishedVersion"
    :has-unpublished-changes="view?.hasUnpublishedChanges"
    :loading="loading"
    :saving="saving"
    :publishing="publishing"
    :load-error="loadError"
    preview-path="/preview/home?path=/privacy"
    live-preview-path="/privacy"
    :live-preview-data="livePreviewData"
    @save="onSave"
    @publish="onPublish"
    @retry="initLoad"
  >
    <PageRelationBar
      :relations="[
        { label: '联系我们', desc: '依赖已发布隐私协议', path: '/pages/contact' },
        { label: '咨询管理', desc: '记录隐私同意版本', path: '/leads' },
      ]"
    />
    <el-form label-width="100px">
      <el-form-item label="页面标题" required>
        <el-input v-model="form.title" maxlength="60" show-word-limit style="max-width: 380px" />
      </el-form-item>
      <el-form-item label="更新日期">
        <el-date-picker v-model="form.updatedAt" type="date" value-format="YYYY-MM-DD" />
      </el-form-item>
      <el-form-item label="正文内容" required>
        <div style="width: 100%">
          <RichMediaEditor v-model="form.bodyHtml" @pick-media="openRichMedia" />
        </div>
      </el-form-item>
    </el-form>

    <MediaPicker v-model="pickerOpen" :kind="pickerKind" @select="onMediaPicked" />

    <template #tips>
      <p>每次发布后服务端自动递增发布版本号作为留资提交的协议依据版本。</p>
      <p>正式文案须由公司负责人核对信息收集字段、用途、联系渠道与保存期限。</p>
    </template>
  </ConfigPanel>
</template>

<style scoped>
</style>
