<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getConfig } from '@/api/site'
import ConfigPanel from '@/components/ConfigPanel.vue'
import MediaPicker from '@/components/MediaPicker.vue'
import PageRelationBar from '@/components/PageRelationBar.vue'
import { useConfig } from '@/composables/useConfig'
import { useUnsavedGuard } from '@/composables/useUnsavedGuard'
import type { MediaItem } from '@/api/content'

interface ContactDraft {
  title: string
  companyName: string
  description: string
  formTitle: string
  successText: string
  formEnabled: boolean
  smsVerifyEnabled: boolean
  phone: string
  email: string
  address: string
  serviceHours: string
  mapUrl: string
  qrMediaId: number | null
  qrLabel: string
}

const router = useRouter()
const isDirty = ref(false)
let suppressDirty = false
const pickerOpen = ref(false)
const privacyStatus = ref<{ published: boolean; version: number | null }>({ published: false, version: null })
const officesCount = ref(0)

useUnsavedGuard(isDirty)

const { view, loading, saving, publishing, loadError, load, save, publish } =
  useConfig<ContactDraft & Record<string, unknown>>('CONTACT')

const form = ref<ContactDraft>({
  title: '联系我们',
  companyName: '',
  description: '',
  formTitle: '预约产品演示与方案咨询',
  successText: '感谢您的留言，我们的顾问将在 1 个工作日内与您联系。',
  formEnabled: false,
  smsVerifyEnabled: false,
  phone: '',
  email: '',
  address: '',
  serviceHours: '',
  mapUrl: '',
  qrMediaId: null,
  qrLabel: '',
})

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
  form.value.title = draft?.title || '联系我们'
  form.value.companyName = (draft?.companyName as string) ?? ''
  form.value.description = draft?.description ?? ''
  form.value.formTitle = (draft?.formTitle as string) || '预约产品演示与方案咨询'
  form.value.successText = draft?.successText ?? '感谢您的留言，我们的顾问将在 1 个工作日内与您联系。'
  form.value.formEnabled = Boolean(draft?.formEnabled ?? false)
  form.value.smsVerifyEnabled = Boolean(draft?.smsVerifyEnabled ?? false)
  form.value.phone = draft?.phone ?? ''
  form.value.email = draft?.email ?? ''
  form.value.address = draft?.address ?? ''
  form.value.serviceHours = (draft?.serviceHours as string) ?? (draft?.hours as string) ?? ''
  form.value.mapUrl = (draft?.mapUrl as string) ?? ''
  form.value.qrMediaId = draft?.qrMediaId != null ? Number(draft.qrMediaId) : null
  form.value.qrLabel = (draft?.qrLabel as string) ?? ''
  isDirty.value = false
  await nextTick()
  suppressDirty = false
}

function onQrPicked(media: MediaItem) {
  form.value.qrMediaId = Number(media.id)
  pickerOpen.value = false
}

function validate(): boolean {
  if (!form.value.phone.trim() && !form.value.email.trim()) {
    ElMessage.warning('联系电话与邮箱请至少填写一项')
    return false
  }
  if (form.value.email.trim() && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(form.value.email.trim())) {
    ElMessage.warning('邮箱格式不正确')
    return false
  }
  if (form.value.formEnabled) {
    if (!form.value.formTitle.trim()) {
      ElMessage.warning('开启表单时必须填写表单标题')
      return false
    }
    if (!form.value.successText.trim()) {
      ElMessage.warning('开启表单时必须填写提交成功提示语')
      return false
    }
  }
  return true
}

function buildPayload() {
  const hoursVal = form.value.serviceHours.trim()
  return {
    ...(view.value?.draft ?? {}),
    title: form.value.title.trim() || '联系我们',
    companyName: form.value.companyName.trim(),
    description: form.value.description.trim(),
    formTitle: form.value.formTitle.trim(),
    successText: form.value.successText.trim(),
    formEnabled: form.value.formEnabled,
    smsVerifyEnabled: form.value.smsVerifyEnabled,
    phone: form.value.phone.trim(),
    email: form.value.email.trim(),
    address: form.value.address.trim(),
    serviceHours: hoursVal,
    hours: hoursVal,
    mapUrl: form.value.mapUrl.trim(),
    qrMediaId: form.value.qrMediaId,
    qrLabel: form.value.qrLabel.trim(),
  } as ContactDraft & Record<string, unknown>
}

const livePreviewData = computed(() => ({
  scope: 'CONTACT',
  payload: buildPayload(),
}))

async function onSave(): Promise<boolean> {
  if (!validate()) return false
  const ok = await save(buildPayload())
  if (ok) await fill()
  return ok
}

async function onPublish() {
  if (!validate()) return
  const ok = await publish(buildPayload())
  if (ok) await fill()
}

async function initLoad() {
  const [, privacyView, aboutView] = await Promise.all([
    load(),
    getConfig('PRIVACY').catch(() => null),
    getConfig<Record<string, any>>('ABOUT').catch(() => null),
  ])
  if (privacyView) {
    privacyStatus.value = {
      published: privacyView.status === 'PUBLISHED',
      version: privacyView.publishedVersion,
    }
  }
  if (aboutView) {
    const aboutData = (aboutView.published ?? aboutView.draft ?? {}) as Record<string, any>
    officesCount.value = Array.isArray(aboutData.offices) ? aboutData.offices.length : 0
  }
  await fill()
}

onMounted(() => {
  void initLoad()
})
</script>

<template>
  <ConfigPanel
    title="联系我们与全站咨询留资配置"
    :status="view?.status"
    :draft-version="view?.draftVersion"
    :published-version="view?.publishedVersion"
    :has-unpublished-changes="view?.hasUnpublishedChanges"
    :loading="loading"
    :saving="saving"
    :publishing="publishing"
    :load-error="loadError"
    preview-path="/preview/home?path=/contact"
    live-preview-path="/contact"
    :live-preview-data="livePreviewData"
    @save="onSave"
    @publish="onPublish"
    @retry="initLoad"
  >
    <template #tips>
      <p>此处电话与弹窗开关同时驱动全站 3 处位置：顶栏服务热线、页脚联系方式、全站立即咨询弹窗及联系我们独立页。</p>
      <p>首次开启在线咨询表单前，必须先发布隐私说明；服务分支网络与关于我们全国网点共享。</p>
    </template>

    <PageRelationBar
      :relations="[
        { label: '隐私说明', desc: privacyStatus.published ? `已发布 v${privacyStatus.version}` : '未发布 · 开启表单前置条件', path: '/pages/privacy' },
        { label: '全国服务分支网络', desc: `来自关于我们 · ${officesCount || 4} 城`, path: '/pages/about?tab=offices' },
        { label: '导航与页脚链接', desc: '顶部与页脚热线同步', path: '/settings/navigation' },
        { label: '咨询管理', desc: '查看已提交咨询线索', path: '/leads' },
      ]"
    />

    <el-alert
      v-if="form.formEnabled && !privacyStatus.published"
      type="warning"
      show-icon
      :closable="false"
      style="margin-bottom: 16px"
      title="当前隐私说明尚未正式发布，发布开启咨询表单时后端将拦截，请先发布隐私说明。"
    >
      <template #default>
        <el-button size="small" type="warning" plain style="margin-top: 6px" @click="router.push('/pages/privacy')">
          立即前往发布隐私说明 →
        </el-button>
      </template>
    </el-alert>

    <el-form label-width="140px">
      <el-form-item label="页面标题">
        <el-input v-model="form.title" maxlength="50" show-word-limit style="width: 320px" />
      </el-form-item>
      <el-form-item label="公司全称" required>
        <el-input v-model="form.companyName" maxlength="100" show-word-limit style="width: 420px" />
      </el-form-item>
      <el-form-item label="页面导语说明">
        <el-input v-model="form.description" type="textarea" :rows="2" maxlength="300" show-word-limit />
      </el-form-item>
      <el-form-item label="联系电话" required>
        <el-input v-model="form.phone" maxlength="32" placeholder="支持座机、400 或手机号" style="width: 280px" />
      </el-form-item>
      <el-form-item label="联系邮箱" required>
        <el-input v-model="form.email" maxlength="120" placeholder="contact@company.com" style="width: 300px" />
      </el-form-item>
      <el-form-item label="办公地址" required>
        <el-input v-model="form.address" maxlength="200" show-word-limit />
      </el-form-item>
      <el-form-item label="服务时间">
        <el-input v-model="form.serviceHours" maxlength="100" placeholder="工作日 09:00 - 18:00" style="width: 320px" />
      </el-form-item>
      <el-form-item label="地图外部链接">
        <el-input v-model="form.mapUrl" maxlength="500" placeholder="https://..." />
      </el-form-item>
      <el-form-item label="联系二维码">
        <div class="pick-row">
          <img v-if="form.qrMediaId" :src="`/api/admin/media/${form.qrMediaId}/file`" alt="联系二维码" class="qr-thumb" />
          <span v-else class="muted">可选，用于联系页及右侧悬浮扫码</span>
          <el-button size="small" @click="pickerOpen = true">选择图片</el-button>
          <el-button v-if="form.qrMediaId" size="small" link type="danger" @click="form.qrMediaId = null">清除</el-button>
        </div>
      </el-form-item>
      <el-form-item label="二维码文案">
        <el-input v-model="form.qrLabel" maxlength="20" show-word-limit style="width: 240px" placeholder="如：微信扫码咨询" />
      </el-form-item>

      <el-divider content-position="left">在线咨询表单控制</el-divider>
      <el-form-item label="开启在线咨询表单">
        <el-switch v-model="form.formEnabled" active-text="开启" inactive-text="关闭" />
      </el-form-item>
      <el-form-item label="表单标题" :required="form.formEnabled">
        <el-input v-model="form.formTitle" maxlength="40" show-word-limit style="width: 320px" />
      </el-form-item>
      <el-form-item label="提交成功回执语" :required="form.formEnabled">
        <el-input v-model="form.successText" type="textarea" :rows="2" maxlength="100" show-word-limit />
      </el-form-item>
    </el-form>

    <MediaPicker v-model="pickerOpen" kind="IMAGE" @select="onQrPicked" />
  </ConfigPanel>
</template>

<style scoped>
.pick-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.qr-thumb {
  width: 64px;
  height: 64px;
  object-fit: contain;
  border-radius: 6px;
  border: 1px solid var(--a-border);
  background: #ffffff;
}

.muted {
  font-size: 12px;
  color: var(--a-text-muted);
}
</style>
