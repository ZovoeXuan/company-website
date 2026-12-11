<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import RichMediaEditor from '@/components/RichMediaEditor.vue'
import ConfigPanel from '@/components/ConfigPanel.vue'
import IconPickerSelect, { type IconOption } from '@/components/IconPickerSelect.vue'
import MediaPicker from '@/components/MediaPicker.vue'
import PageRelationBar from '@/components/PageRelationBar.vue'
import { listContents, type ContentView, type MediaItem } from '@/api/content'
import { useConfig } from '@/composables/useConfig'
import { useUnsavedGuard } from '@/composables/useUnsavedGuard'
import { adminMediaPreviewUrl, isVideoMediaUrl, pickedMediaPublicUrl } from '@/utils/format'

interface Milestone {
  year: string
  title: string
  description: string
  sortOrder: number
}

interface Qualification {
  name: string
  description: string
  mediaId: number | null
}

interface CertificateItem {
  category: string
  title: string
  code: string
  mediaId: number | null
}

interface OfficeItem {
  city: string
  phone: string
  address: string
  image: string
  workplaceImage: string
  mapX: number
  mapY: number
  landmark: string
  riverLabel: string
  roadsText: string
}

interface WelfareFormItem {
  key: string
  title: string
  iconImage: string
}

interface JobOpeningFormItem {
  key: string
  title: string
  location: string
  icon: string
  iconImage: string
  dutiesText: string
  requirementsText: string
}

const WELFARE_ICON_PICKER_OPTIONS: IconOption[] = [
  {
    key: 'salary',
    label: '薪酬礼包',
    group: '内置福利图标',
    viewBox: '0 0 64 64',
    rawSvgInner:
      '<rect x="8" y="16" width="48" height="34" rx="6" fill="#eff6ff" stroke="#334155" stroke-width="2.4" /><path d="M20 16V12C20 9.8 21.8 8 24 8H40C42.2 8 44 9.8 44 12V16" stroke="#334155" stroke-width="2.4" /><circle cx="32" cy="33" r="10" fill="#2563eb" /><path d="M28.5 29.5L32 33L35.5 29.5M28 33.5H36M28 36.8H36M32 33V39.5" stroke="#ffffff" stroke-width="2" stroke-linecap="round" />',
  },
  {
    key: 'leave',
    label: '带薪年假',
    group: '内置福利图标',
    viewBox: '0 0 64 64',
    rawSvgInner:
      '<rect x="10" y="14" width="44" height="40" rx="6" fill="#eff6ff" stroke="#334155" stroke-width="2.4" /><line x1="10" y1="25" x2="54" y2="25" stroke="#334155" stroke-width="2.4" /><line x1="22" y1="9" x2="22" y2="18" stroke="#2563eb" stroke-width="3" stroke-linecap="round" /><line x1="42" y1="9" x2="42" y2="18" stroke="#2563eb" stroke-width="3" stroke-linecap="round" /><path d="M24 39L29.5 44.5L41 33" stroke="#2563eb" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round" />',
  },
  {
    key: 'overtime',
    label: '加班关怀',
    group: '内置福利图标',
    viewBox: '0 0 64 64',
    rawSvgInner:
      '<path d="M14 26H44V40C44 47.7 37.7 54 30 54H28C20.3 54 14 47.7 14 40V26Z" fill="#eff6ff" stroke="#334155" stroke-width="2.4" /><path d="M44 30H49C52.3 30 55 32.7 55 36C55 39.3 52.3 42 49 42H44" stroke="#2563eb" stroke-width="2.6" /><path d="M23 18C23 15 25 13 25 10M31 18C31 15 33 13 33 10M39 18C39 15 41 13 41 10" stroke="#2563eb" stroke-width="2.4" stroke-linecap="round" /><circle cx="29" cy="39" r="5" fill="#2563eb" />',
  },
  {
    key: 'teambuild',
    label: '团建活动',
    group: '内置福利图标',
    viewBox: '0 0 64 64',
    rawSvgInner:
      '<circle cx="32" cy="21" r="7" fill="#2563eb" /><circle cx="17" cy="25" r="5.5" fill="#cbd5e1" stroke="#334155" stroke-width="2.2" /><circle cx="47" cy="25" r="5.5" fill="#cbd5e1" stroke="#334155" stroke-width="2.2" /><path d="M20 48C20 40.8 25.4 35 32 35C38.6 35 44 40.8 44 48" fill="#eff6ff" stroke="#2563eb" stroke-width="2.6" stroke-linecap="round" /><path d="M8 48C8 42.8 11.8 38.5 16.8 38M56 48C56 42.8 52.2 38.5 47.2 38" stroke="#334155" stroke-width="2.4" stroke-linecap="round" />',
  },
  {
    key: 'festival',
    label: '节日礼盒',
    group: '内置福利图标',
    viewBox: '0 0 64 64',
    rawSvgInner:
      '<rect x="12" y="28" width="40" height="26" rx="4" fill="#eff6ff" stroke="#334155" stroke-width="2.4" /><rect x="9" y="20" width="46" height="9" rx="3" fill="#ffffff" stroke="#334155" stroke-width="2.4" /><rect x="29" y="20" width="6" height="34" fill="#2563eb" /><path d="M32 20C26 20 21 16.5 21 13C21 10.2 23.5 8.5 26.2 9.5C28.8 10.5 31 15 32 20Z" fill="#2563eb" /><path d="M32 20C38 20 43 16.5 43 13C43 10.2 40.5 8.5 37.8 9.5C35.2 10.5 33 15 32 20Z" fill="#2563eb" />',
  },
  {
    key: 'checkup',
    label: '健康体检',
    group: '内置福利图标',
    viewBox: '0 0 64 64',
    rawSvgInner:
      '<path d="M32 53C32 53 11 40.2 11 24.5C11 17.6 16.4 12 23 12C27 12 30.4 14.1 32 17.2C33.6 14.1 37 12 41 12C47.6 12 53 17.6 53 24.5C53 40.2 32 53 32 53Z" fill="#eff6ff" stroke="#334155" stroke-width="2.4" /><path d="M19 30H26L29.5 22L34.5 37L38 30H45" stroke="#2563eb" stroke-width="2.8" stroke-linecap="round" stroke-linejoin="round" />',
  },
  {
    key: 'bonus',
    label: '绩效奖金',
    group: '扩展福利图标',
    viewBox: '0 0 24 24',
    paths: ['M6 9H4.5a2.5 2.5 0 0 1 0-5H6', 'M18 9h1.5a2.5 2.5 0 0 0 0-5H18', 'M4 22h16', 'M10 14.66V17c0 .55-.47.98-.97 1.21C7.85 18.75 7 20.24 7 22', 'M14 14.66V17c0 .55.47.98.97 1.21C16.15 18.75 17 20.24 17 22', 'M18 2H6v7a6 6 0 0 0 12 0V2Z'],
  },
  {
    key: 'training',
    label: '培训成长',
    group: '扩展福利图标',
    viewBox: '0 0 24 24',
    paths: ['M22 10v6M2 10l10-5 10 5-10 5z', 'M6 12v5c3 3 9 3 12 0v-5'],
  },
  {
    key: 'meal',
    label: '餐补津贴',
    group: '扩展福利图标',
    viewBox: '0 0 24 24',
    paths: ['M3 2v7c0 1.1.9 2 2 2h4a2 2 0 0 0 2-2V2', 'M7 2v20', 'M21 15V2a5 5 0 0 0-5 5v6c0 1.1.9 2 2 2h3Zm0 0v7'],
  },
  {
    key: 'housing',
    label: '住房补贴',
    group: '扩展福利图标',
    viewBox: '0 0 24 24',
    paths: ['M3 10.5L12 3l9 7.5', 'M5 9.5V21h14V9.5', 'M9 21v-6h6v6'],
  },
  {
    key: 'transport',
    label: '交通补贴',
    group: '扩展福利图标',
    viewBox: '0 0 24 24',
    paths: ['M5 11l1.5-4.5A2 2 0 0 1 8.4 5h7.2a2 2 0 0 1 1.9 1.5L19 11', 'M3 11h18v6a1 1 0 0 1-1 1h-1v2h-2v-2H7v2H5v-2H4a1 1 0 0 1-1-1v-6Z', 'M7 14h.01M17 14h.01'],
  },
  {
    key: 'stock',
    label: '期权激励',
    group: '扩展福利图标',
    viewBox: '0 0 24 24',
    paths: ['M3 3v18h18', 'M7 15l4-4 3 3 6-7', 'M16 7h4v4'],
  },
]

const JOB_ICON_PICKER_OPTIONS: IconOption[] = [
  {
    key: 'default',
    label: '通用岗位',
    group: '职位图标',
    viewBox: '0 0 24 24',
    paths: ['M12 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8Z', 'M4 21v-2a5 5 0 0 1 5-5h6a5 5 0 0 1 5 5v2'],
  },
  {
    key: 'backend',
    label: '后端研发',
    group: '职位图标',
    viewBox: '0 0 24 24',
    paths: ['M4 4h16v6H4z', 'M4 14h16v6H4z', 'M8 7h.01M8 17h.01'],
  },
  {
    key: 'frontend',
    label: '前端架构',
    group: '职位图标',
    viewBox: '0 0 24 24',
    paths: ['M3 4h18v12H3z', 'M8 20h8M12 16v4', 'M9 9l-2 2 2 2M15 9l2 2-2 2'],
  },
  {
    key: 'iot',
    label: '物联网/硬件',
    group: '职位图标',
    viewBox: '0 0 24 24',
    paths: ['M7 7h10v10H7z', 'M10 10h4v4h-4z', 'M9 3v4M15 3v4M9 17v4M15 17v4M3 9h4M3 15h4M17 9h4M17 15h4'],
  },
  {
    key: 'ai',
    label: 'AI算法',
    group: '职位图标',
    viewBox: '0 0 24 24',
    paths: ['M12 2a4 4 0 0 1 4 4v2a4 4 0 0 1-8 0V6a4 4 0 0 1 4-4Z', 'M6 12h12', 'M8 16l-2 5M16 16l2 5M12 12v9'],
  },
  {
    key: 'product',
    label: '产品经理',
    group: '职位图标',
    viewBox: '0 0 24 24',
    paths: ['M12 2l9 5-9 5-9-5 9-5Z', 'M3 12l9 5 9-5', 'M3 17l9 5 9-5'],
  },
  {
    key: 'solution',
    label: '方案顾问',
    group: '职位图标',
    viewBox: '0 0 24 24',
    paths: ['M12 3a6 6 0 0 0-3 11.2V17h6v-2.8A6 6 0 0 0 12 3Z', 'M9 21h6'],
  },
  {
    key: 'ops',
    label: '运营管理',
    group: '职位图标',
    viewBox: '0 0 24 24',
    paths: ['M3 3v18h18', 'M7 16v-5M12 16V8M17 16v-3'],
  },
]

const VALID_TABS = ['basic', 'milestones', 'qualifications', 'offices', 'news', 'recruit']
const LEGACY_TAB_MAP: Record<string, string> = {
  intro: 'basic',
  careers: 'recruit',
}
const route = useRoute()
const router = useRouter()

function normalizeTabParam(raw: unknown): string {
  const s = typeof raw === 'string' ? raw.trim() : ''
  const mapped = LEGACY_TAB_MAP[s] || s
  return VALID_TABS.includes(mapped) ? mapped : 'basic'
}

const activeTab = ref(normalizeTabParam(route.query.tab))
const bodyCollapse = ref<string[]>([])
const isDirty = ref(false)
let suppressDirty = false
const linkedNews = ref<ContentView[]>([])
const loadingNews = ref(false)

watch(
  () => route.query.tab,
  (tab) => {
    const target = normalizeTabParam(tab)
    if (target !== activeTab.value) {
      activeTab.value = target
    }
  },
)

function onTabChange(name: unknown) {
  const target = normalizeTabParam(name)
  if (route.query.tab !== target) {
    void router.replace({ query: { ...route.query, tab: target } })
  }
}

const liveAboutPreviewPath = computed(() => {
  if (activeTab.value === 'news') return '/about?activeIndex=2'
  if (activeTab.value === 'recruit') return '/about?activeIndex=3'
  return '/about'
})

async function loadLinkedNews() {
  loadingNews.value = true
  try {
    const res = await listContents({ contentType: 'NEWS', page: 1, pageSize: 6 })
    linkedNews.value = res.items
  } catch {
    linkedNews.value = []
  } finally {
    loadingNews.value = false
  }
}

useUnsavedGuard(isDirty)

const { view, loading, saving, publishing, loadError, load, save, publish } =
  useConfig<Record<string, any>>('ABOUT')

const form = reactive({
  title: '关于我们',
  heroTitle: '前沿科技与产业深度融合 为企业打造数字化供应链生态',
  tabLabel1: '公司概况',
  tabLabel2: '新闻资讯',
  tabLabel3: '招贤纳士',
  coverMediaId: null as number | null,
  introImage: '/images/hm2-slide-3.jpg',
  intro: '',
  vision: '',
  mission: '',
  valuesText: '',
  bodyHtml: '',
  seoTitle: '',
  seoDescription: '',
  milestonesImage: '',
  milestones: [] as Milestone[],
  qualifications: [] as Qualification[],
  certificates: [] as CertificateItem[],
  offices: [] as OfficeItem[],
  hrEmail: 'hr@xinlian-tech.com',
  welfareTitle: '薪酬与福利 极具竞争力',
  welfareSubtitle: '优厚的薪酬与福利，是你追梦路上的坚强后盾，为你扫除后顾之忧。',
  recruitSloganTitle: '无限可能 等你探索',
  recruitSloganSubtitle: '在这里，与优秀团队携手重塑产业物联网与数字供应链未来',
  welfareItems: [] as WelfareFormItem[],
  jobOpenings: [] as JobOpeningFormItem[],
})

const mediaPickerOpen = ref(false)
const mediaPickerTarget = ref<string>('cover')
const mediaPickerKind = ref<'IMAGE' | 'VIDEO' | 'ALL'>('ALL')
let richMediaCallback: ((media: MediaItem) => void) | null = null

watch(
  form,
  () => {
    if (!suppressDirty) isDirty.value = true
  },
  { deep: true },
)

async function fill() {
  const draft = view.value?.draft
  if (!draft) return
  suppressDirty = true
  form.title = draft.title ?? '关于我们'
  form.heroTitle =
    draft.heroTitle ?? draft.title ?? '前沿科技与产业深度融合 为企业打造数字化供应链生态'
  const tLabels = Array.isArray(draft.tabLabels) ? draft.tabLabels : []
  form.tabLabel1 = String(tLabels[0] || '').trim() || '公司概况'
  form.tabLabel2 = String(tLabels[1] || '').trim() || '新闻资讯'
  form.tabLabel3 = String(tLabels[2] || '').trim() || '招贤纳士'
  form.welfareTitle = draft.welfareTitle || '薪酬与福利 极具竞争力'
  form.welfareSubtitle = draft.welfareSubtitle || '优厚的薪酬与福利，是你追梦路上的坚强后盾，为你扫除后顾之忧。'
  form.recruitSloganTitle = draft.recruitSloganTitle || '无限可能 等你探索'
  form.recruitSloganSubtitle = draft.recruitSloganSubtitle || '在这里，与优秀团队携手重塑产业物联网与数字供应链未来'
  form.coverMediaId = draft.coverMediaId != null ? Number(draft.coverMediaId) : null
  form.introImage = draft.introImage ?? '/images/hm2-slide-3.jpg'
  form.intro = draft.intro ?? ''
  form.vision = draft.vision ?? ''
  form.mission = draft.mission ?? ''
  form.valuesText = Array.isArray(draft.values)
    ? draft.values
        .map((v: any) => String(v?.title ?? '').trim())
        .filter(Boolean)
        .join('、')
    : ''
  form.bodyHtml = draft.bodyHtml ?? ''
  form.seoTitle = draft.seo?.title ?? ''
  form.seoDescription = draft.seo?.description ?? ''
  form.milestonesImage = draft.milestonesImage ?? ''

  form.milestones = Array.isArray(draft.milestones)
    ? draft.milestones.map((m: any, idx: number) => ({
        year: String(m.year ?? ''),
        title: m.title ?? '',
        description: m.description ?? '',
        sortOrder: m.sortOrder ?? (idx + 1) * 10,
      }))
    : []

  form.qualifications = Array.isArray(draft.qualifications)
    ? draft.qualifications.map((q: any) => ({
        name: q.name ?? '',
        description: q.description ?? '',
        mediaId: q.mediaId != null ? Number(q.mediaId) : null,
      }))
    : []

  form.certificates = Array.isArray(draft.certificates)
    ? draft.certificates.map((c: any) => ({
        category: c.category ?? '',
        title: c.title ?? '',
        code: c.code ?? '',
        mediaId: c.mediaId != null ? Number(c.mediaId) : null,
      }))
    : []

  form.offices = Array.isArray(draft.offices)
    ? draft.offices.map((o: any, idx: number) => ({
        city: o.city ?? '',
        phone: o.phone ?? '',
        address: o.address ?? '',
        image: o.image ?? '',
        workplaceImage: o.workplaceImage ?? '',
        mapX: typeof o.mapX === 'number' ? o.mapX : 68 + idx * 3,
        mapY: typeof o.mapY === 'number' ? o.mapY : 45 + idx * 10,
        landmark: o.landmark ?? '',
        riverLabel: o.riverLabel ?? '',
        roadsText: Array.isArray(o.roads) ? o.roads.join('、') : '',
      }))
    : []

  form.hrEmail = draft.hrEmail ?? ''
  form.welfareItems = Array.isArray(draft.welfareItems)
    ? draft.welfareItems.map((w: any, idx: number) => ({
        key: w.key || `salary-${idx}`,
        title: w.title ?? '',
        iconImage: w.iconImage ?? '',
      }))
    : []
  form.jobOpenings = Array.isArray(draft.jobOpenings)
    ? draft.jobOpenings.map((j: any, idx: number) => ({
        key: j.key || `job-${idx + 1}`,
        title: j.title ?? '',
        location: j.location ?? '',
        icon: j.icon || 'default',
        iconImage: j.iconImage ?? '',
        dutiesText: Array.isArray(j.duties) ? j.duties.join('\n') : '',
        requirementsText: Array.isArray(j.requirements) ? j.requirements.join('\n') : '',
      }))
    : []

  isDirty.value = false
  await nextTick()
  suppressDirty = false
}

function openRichMedia(kind: 'IMAGE' | 'VIDEO', cb: (media: MediaItem) => void) {
  mediaPickerTarget.value = 'rich-editor'
  mediaPickerKind.value = kind
  richMediaCallback = cb
  mediaPickerOpen.value = true
}

function openPicker(target: string, kind: 'IMAGE' | 'VIDEO' | 'ALL' = 'ALL') {
  mediaPickerTarget.value = target
  mediaPickerKind.value = kind
  mediaPickerOpen.value = true
}

function onMediaPicked(media: MediaItem) {
  const target = mediaPickerTarget.value
  const url = pickedMediaPublicUrl(media)
  if (target === 'rich-editor') {
    if (richMediaCallback) {
      richMediaCallback(media)
      richMediaCallback = null
    }
    mediaPickerOpen.value = false
    return
  }
  if (target === 'cover') {
    form.coverMediaId = Number(media.id)
  } else if (target === 'introImage') {
    form.introImage = url
  } else if (target === 'milestonesImage') {
    form.milestonesImage = url
  } else if (target === 'body') {
    const tag = `<p><img data-media-id="${media.id}" alt="${media.originalName.replace(/"/g, '')}" /></p>`
    form.bodyHtml = (form.bodyHtml ? `${form.bodyHtml}\n` : '') + tag
    ElMessage.success(`已插入素材图片 #${media.id}`)
  } else if (target === 'bodyVideo') {
    const tag = `<p><video data-media-id="${media.id}" src="${url}" controls playsinline preload="metadata"></video></p>`
    form.bodyHtml = (form.bodyHtml ? `${form.bodyHtml}\n` : '') + tag
    ElMessage.success(`已插入素材视频 #${media.id}`)
  } else if (target.startsWith('qual-')) {
    const idx = Number(target.replace('qual-', ''))
    if (form.qualifications[idx]) {
      form.qualifications[idx]!.mediaId = Number(media.id)
    }
  } else if (target.startsWith('cert-')) {
    const idx = Number(target.replace('cert-', ''))
    if (form.certificates[idx]) {
      form.certificates[idx]!.mediaId = Number(media.id)
    }
  } else if (target.startsWith('office-')) {
    const idx = Number(target.replace('office-', ''))
    if (form.offices[idx]) {
      form.offices[idx]!.image = url
    }
  } else if (target.startsWith('workplace-')) {
    const idx = Number(target.replace('workplace-', ''))
    if (form.offices[idx]) {
      form.offices[idx]!.workplaceImage = url
    }
  } else if (target.startsWith('welfare-img-')) {
    const idx = Number(target.replace('welfare-img-', ''))
    if (form.welfareItems[idx]) {
      form.welfareItems[idx]!.iconImage = url
    }
  } else if (target.startsWith('job-img-')) {
    const idx = Number(target.replace('job-img-', ''))
    if (form.jobOpenings[idx]) {
      form.jobOpenings[idx]!.iconImage = url
    }
  }
  mediaPickerOpen.value = false
}

function addMilestone() {
  if (form.milestones.length >= 20) {
    ElMessage.warning('发展历程节点最多支持 20 条')
    return
  }
  form.milestones.push({
    year: String(new Date().getFullYear()),
    title: '',
    description: '',
    sortOrder: (form.milestones.length + 1) * 10,
  })
}

function addQualification() {
  if (form.qualifications.length >= 12) {
    ElMessage.warning('荣誉牌匾最多支持 12 条')
    return
  }
  form.qualifications.push({ name: '', description: '', mediaId: null })
}

function addCertificate() {
  if (form.certificates.length >= 12) {
    ElMessage.warning('资质证书墙最多 12 条')
    return
  }
  form.certificates.push({ category: '发明专利证书', title: '', code: '', mediaId: null })
}

function addOffice() {
  if (form.offices.length >= 20) {
    ElMessage.warning('分支机构最多 20 条')
    return
  }
  form.offices.push({
    city: '',
    phone: '',
    address: '',
    image: '',
    workplaceImage: '',
    mapX: 68,
    mapY: 60,
    landmark: '',
    riverLabel: '',
    roadsText: '',
  })
}

function addWelfare() {
  if (form.welfareItems.length >= 12) {
    ElMessage.warning('员工福利最多 12 项')
    return
  }
  form.welfareItems.push({ key: 'salary', title: '', iconImage: '' })
}

function addJobOpening() {
  if (form.jobOpenings.length >= 20) {
    ElMessage.warning('招聘岗位最多 20 个')
    return
  }
  form.jobOpenings.push({
    key: `job-${Date.now()}`,
    title: '',
    location: '珠海 / 上海',
    icon: 'default',
    iconImage: '',
    dutiesText: '',
    requirementsText: '',
  })
}

function moveJob(idx: number, delta: number) {
  const target = idx + delta
  if (target < 0 || target >= form.jobOpenings.length) return
  const [item] = form.jobOpenings.splice(idx, 1)
  if (item) form.jobOpenings.splice(target, 0, item)
}

function validateBeforeSave(): boolean {
  if (!form.title.trim()) {
    ElMessage.warning('请填写页面标题')
    return false
  }
  if (form.hrEmail.trim() && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(form.hrEmail.trim())) {
    ElMessage.warning('HR 招聘邮箱格式不正确')
    return false
  }
  for (let i = 0; i < form.milestones.length; i++) {
    const m = form.milestones[i]!
    if (!/^\d{4}$/.test(m.year.trim())) {
      ElMessage.warning(`发展历程第 ${i + 1} 条年份必须为 4 位数字，如 2026`)
      return false
    }
    if (!m.title.trim()) {
      ElMessage.warning(`发展历程第 ${i + 1} 条标题不能为空`)
      return false
    }
  }
  for (let i = 0; i < form.qualifications.length; i++) {
    if (!form.qualifications[i]!.name.trim()) {
      ElMessage.warning(`获得荣誉第 ${i + 1} 条名称不能为空`)
      return false
    }
  }
  return true
}

function splitLines(raw: string): string[] {
  return raw
    .split(/\r?\n/)
    .map((s) => s.trim())
    .filter(Boolean)
}

function buildPayload(): Record<string, any> {
  const parsedValues = form.valuesText
    .split(/[、,，\s]+/)
    .map((s) => s.trim())
    .filter(Boolean)
    .map((title) => ({ title, lines: [] }))

  return {
    ...(view.value?.draft ?? {}),
    title: form.title.trim(),
    heroTitle: form.heroTitle.trim() || form.title.trim(),
    tabLabels: [
      form.tabLabel1.trim() || '公司概况',
      form.tabLabel2.trim() || '新闻资讯',
      form.tabLabel3.trim() || '招贤纳士',
    ],
    welfareTitle: form.welfareTitle.trim(),
    welfareSubtitle: form.welfareSubtitle.trim(),
    recruitSloganTitle: form.recruitSloganTitle.trim(),
    recruitSloganSubtitle: form.recruitSloganSubtitle.trim(),
    coverMediaId: form.coverMediaId,
    introImage: form.introImage.trim(),
    intro: form.intro.trim(),
    vision: form.vision.trim(),
    mission: form.mission.trim(),
    values: parsedValues,
    bodyHtml: form.bodyHtml,
    seo: {
      title: form.seoTitle.trim(),
      description: form.seoDescription.trim(),
    },
    milestonesImage: form.milestonesImage.trim(),
    milestones: form.milestones.map((m, idx) => ({
      year: m.year.trim(),
      title: m.title.trim(),
      description: m.description.trim(),
      sortOrder: (idx + 1) * 10,
    })),
    qualifications: form.qualifications.map((q) => ({
      name: q.name.trim(),
      description: q.description.trim(),
      mediaId: q.mediaId,
      imageUrl: q.mediaId ? `/api/public/media/${q.mediaId}` : undefined,
    })),
    certificates: form.certificates
      .filter((c) => c.title.trim())
      .map((c) => ({
        category: c.category.trim(),
        title: c.title.trim(),
        code: c.code.trim(),
        mediaId: c.mediaId,
        imageUrl: c.mediaId ? `/api/public/media/${c.mediaId}` : undefined,
      })),
    offices: form.offices
      .filter((o) => o.city.trim())
      .map((o) => ({
        city: o.city.trim(),
        phone: o.phone.trim(),
        address: o.address.trim(),
        image: o.image.trim(),
        workplaceImage: o.workplaceImage.trim(),
        mapX: Math.max(0, Math.min(100, Math.round(o.mapX || 68))),
        mapY: Math.max(0, Math.min(100, Math.round(o.mapY || 60))),
        landmark: o.landmark.trim(),
        riverLabel: o.riverLabel.trim(),
        roads: o.roadsText
          .split(/[、,，\s]+/)
          .map((r) => r.trim())
          .filter(Boolean)
          .slice(0, 3),
      })),
    hrEmail: form.hrEmail.trim(),
    welfareItems: form.welfareItems
      .filter((w) => w.title.trim())
      .map((w) => ({
        key: w.key.trim() || 'salary',
        title: w.title.trim(),
        iconImage: w.iconImage.trim(),
      })),
    jobOpenings: form.jobOpenings
      .filter((j) => j.title.trim())
      .map((j, idx) => ({
        key: j.key.trim() || `job-${idx + 1}`,
        title: j.title.trim(),
        location: j.location.trim(),
        icon: j.icon.trim() || 'default',
        iconImage: j.iconImage.trim(),
        duties: splitLines(j.dutiesText),
        requirements: splitLines(j.requirementsText),
      })),
  }
}

const livePreviewData = computed(() => ({
  scope: 'ABOUT' as const,
  payload: buildPayload(),
}))

async function onSave(): Promise<boolean> {
  if (!validateBeforeSave()) return false
  const ok = await save(buildPayload())
  if (ok) await fill()
  return ok
}

async function onPublish() {
  if (!validateBeforeSave()) return
  const ok = await publish(buildPayload())
  if (ok) await fill()
}

async function initLoad() {
  await Promise.all([load(), loadLinkedNews()])
  await fill()
}

onMounted(() => {
  void initLoad()
})
</script>

<template>
  <ConfigPanel
    title="关于我们"
    :status="view?.status"
    :draft-version="view?.draftVersion"
    :published-version="view?.publishedVersion"
    :has-unpublished-changes="view?.hasUnpublishedChanges"
    :loading="loading"
    :saving="saving"
    :publishing="publishing"
    :load-error="loadError"
    :live-preview-path="liveAboutPreviewPath"
    :live-preview-data="livePreviewData"
    @save="onSave"
    @publish="onPublish"
    @retry="initLoad"
  >
    <template #tips>
      <p>对应官网关于我们页面三大浮动页签：公司概况、新闻资讯、招贤纳士。</p>
      <p>全国网点与地图同时为联系我们页面提供全国分支网络数据，修改发布后全站自动同步。</p>
    </template>

    <PageRelationBar
      :relations="[
        { label: '联系我们页分支网络', desc: '共享全国网点数据', path: '/pages/contact' },
        { label: '新闻中心稿件库', desc: '自动同步新闻页签', path: '/contents/news' },
        { label: '投递简历咨询弹窗', desc: '受咨询开关控制', path: '/pages/contact' },
      ]"
    />

    <el-tabs v-model="activeTab" @tab-change="onTabChange">
      <el-tab-pane label="1. 公司概况与页签名称" name="basic">
        <div class="tab-toolbar">
          <span class="muted">配置首屏标语、三大页签名称、公司简介及企业文化</span>
        </div>

        <el-form label-width="130px">
          <el-form-item label="页面标题" required>
            <el-input v-model="form.title" maxlength="60" show-word-limit style="max-width: 360px" />
          </el-form-item>
          <el-form-item label="三大页签名称">
            <div style="display: flex; gap: 10px; flex-wrap: wrap">
              <el-input v-model="form.tabLabel1" maxlength="16" placeholder="第1页签，默认公司概况" style="width: 170px" />
              <el-input v-model="form.tabLabel2" maxlength="16" placeholder="第2页签，默认新闻资讯" style="width: 170px" />
              <el-input v-model="form.tabLabel3" maxlength="16" placeholder="第3页签，默认招贤纳士" style="width: 170px" />
            </div>
          </el-form-item>
          <el-form-item label="首屏主标语">
            <el-input v-model="form.heroTitle" maxlength="100" show-word-limit style="max-width: 620px" placeholder="如：前沿科技与产业深度融合 为企业打造数字化供应链生态" />
          </el-form-item>
          <el-form-item label="公司简介图片或视频">
            <div class="pick-row">
              <video
                v-if="form.introImage && isVideoMediaUrl(form.introImage)"
                :src="adminMediaPreviewUrl(form.introImage)"
                muted
                autoplay
                loop
                playsinline
                class="thumb"
              />
              <img v-else-if="form.introImage" :src="adminMediaPreviewUrl(form.introImage)" alt="简介配图" class="thumb" />
              <span v-else class="muted">未选择简介配图或视频</span>
              <el-button size="small" @click="openPicker('introImage', 'ALL')">从素材中心选择图片/视频</el-button>
              <el-button v-if="form.introImage" size="small" link type="danger" @click="form.introImage = ''">清除</el-button>
            </div>
          </el-form-item>
          <el-form-item label="公司简介正文">
            <el-input
              v-model="form.intro"
              type="textarea"
              :rows="6"
              maxlength="2000"
              show-word-limit
              placeholder="支持空行分段，每段对应前台公司简介正文的一段"
            />
          </el-form-item>
          <el-divider content-position="left">愿景、使命与价值观</el-divider>
          <el-form-item label="公司的愿景">
            <el-input v-model="form.vision" maxlength="500" show-word-limit placeholder="成为领先的产业物联网与数字供应链服务提供商！" />
          </el-form-item>
          <el-form-item label="公司的使命">
            <el-input v-model="form.mission" maxlength="500" show-word-limit placeholder="科技赋能产业，数据驱动协同，让每一环运行透明高效！" />
          </el-form-item>
          <el-form-item label="公司的价值观">
            <el-input v-model="form.valuesText" maxlength="200" placeholder="多项请用顿号隔开，如：客户第一、团队合作、务实笃行" />
          </el-form-item>
          <el-divider content-position="left">SEO 设置</el-divider>
          <el-form-item label="SEO 标题">
            <el-input v-model="form.seoTitle" maxlength="80" show-word-limit />
          </el-form-item>
          <el-form-item label="SEO 描述">
            <el-input v-model="form.seoDescription" type="textarea" :rows="2" maxlength="200" show-word-limit />
          </el-form-item>
        </el-form>

        <el-collapse v-model="bodyCollapse" style="margin-top: 12px">
          <el-collapse-item title="高级：补充自定义图文正文 HTML" name="html">
            <RichMediaEditor v-model="form.bodyHtml" @pick-media="openRichMedia" />
          </el-collapse-item>
        </el-collapse>
      </el-tab-pane>

      <el-tab-pane label="2. 发展历程" name="milestones">
        <el-form label-width="110px">
          <el-form-item label="发展历程大图">
            <div class="pick-row">
              <img
                v-if="form.milestonesImage"
                :src="adminMediaPreviewUrl(form.milestonesImage)"
                alt="发展历程大图"
                class="thumb"
                style="width: 160px; height: 72px; object-fit: cover; border-radius: 0"
              />
              <span v-else class="muted">未选择图片（留空时回退展示下方节点时间轴）</span>
              <el-button size="small" @click="openPicker('milestonesImage', 'IMAGE')">从素材中心选择图片</el-button>
              <el-button v-if="form.milestonesImage" size="small" link type="danger" @click="form.milestonesImage = ''">清除</el-button>
            </div>
          </el-form-item>
        </el-form>
        <div class="tab-toolbar">
          <span class="muted">对应波浪上升时间轴节点，建议配置 5~7 个关键年份节点</span>
          <div class="row-actions">
            <el-button type="primary" size="small" :disabled="form.milestones.length >= 20" @click="addMilestone">+ 添加发展历程</el-button>
          </div>
        </div>
        <div v-for="(item, idx) in form.milestones" :key="idx" class="card-row">
          <div class="card-row__head">
            <strong>节点 #{{ idx + 1 }}</strong>
            <el-button link type="danger" @click="form.milestones.splice(idx, 1)">删除</el-button>
          </div>
          <el-form label-width="90px">
            <el-row :gutter="12">
              <el-col :span="8">
                <el-form-item label="年份" required>
                  <el-input v-model="item.year" maxlength="4" placeholder="如：2026" />
                </el-form-item>
              </el-col>
              <el-col :span="16">
                <el-form-item label="里程碑标题" required>
                  <el-input v-model="item.title" maxlength="40" show-word-limit />
                </el-form-item>
              </el-col>
            </el-row>
            <el-form-item label="说明">
              <el-input v-model="item.description" type="textarea" :rows="2" maxlength="200" show-word-limit />
            </el-form-item>
          </el-form>
        </div>
      </el-tab-pane>

      <el-tab-pane label="3. 荣誉与资质证书" name="qualifications">
        <div class="tab-toolbar">
          <strong>获得荣誉牌匾</strong>
          <div class="row-actions">
            <el-button type="primary" size="small" :disabled="form.qualifications.length >= 12" @click="addQualification">+ 添加荣誉牌匾</el-button>
          </div>
        </div>
        <div v-for="(q, idx) in form.qualifications" :key="`q-${idx}`" class="card-row">
          <div class="card-row__head">
            <strong>荣誉牌匾 #{{ idx + 1 }}</strong>
            <el-button link type="danger" @click="form.qualifications.splice(idx, 1)">删除</el-button>
          </div>
          <el-form label-width="100px">
            <el-form-item label="荣誉名称" required>
              <el-input v-model="q.name" maxlength="60" show-word-limit placeholder="如：国家高新技术企业" />
            </el-form-item>
            <el-form-item label="颁授机构/说明">
              <el-input v-model="q.description" maxlength="120" />
            </el-form-item>
            <el-form-item label="牌匾实景图">
              <div class="pick-row">
                <img v-if="q.mediaId" :src="`/api/admin/media/${q.mediaId}/file`" :alt="q.name" class="thumb" />
                <span v-else class="muted">留空时展示金色荣誉牌匾样式</span>
                <el-button size="small" @click="openPicker(`qual-${idx}`, 'IMAGE')">选择图片</el-button>
                <el-button v-if="q.mediaId" size="small" link type="danger" @click="q.mediaId = null">清除</el-button>
              </div>
            </el-form-item>
          </el-form>
        </div>

        <el-divider />
        <div class="tab-toolbar">
          <strong>扇形资质证书墙</strong>
          <div class="row-actions">
            <el-button type="primary" size="small" :disabled="form.certificates.length >= 12" @click="addCertificate">+ 添加证书</el-button>
          </div>
        </div>
        <div v-for="(cert, idx) in form.certificates" :key="`c-${idx}`" class="card-row">
          <div class="card-row__head">
            <strong>证书 #{{ idx + 1 }}</strong>
            <el-button link type="danger" @click="form.certificates.splice(idx, 1)">删除</el-button>
          </div>
          <el-form label-width="100px">
            <el-row :gutter="12">
              <el-col :span="10">
                <el-form-item label="证书分类">
                  <el-input v-model="cert.category" maxlength="30" placeholder="如：发明专利证书 / 软件著作权" />
                </el-form-item>
              </el-col>
              <el-col :span="14">
                <el-form-item label="证书编号">
                  <el-input v-model="cert.code" maxlength="60" placeholder="如：ZL 2022 1 0864219.X" />
                </el-form-item>
              </el-col>
            </el-row>
            <el-form-item label="证书名称" required>
              <el-input v-model="cert.title" maxlength="80" show-word-limit />
            </el-form-item>
            <el-form-item label="证书扫描件">
              <div class="pick-row">
                <img v-if="cert.mediaId" :src="`/api/admin/media/${cert.mediaId}/file`" :alt="cert.title" class="thumb" />
                <span v-else class="muted">未上传时展示统一矢量证书样式</span>
                <el-button size="small" @click="openPicker(`cert-${idx}`, 'IMAGE')">选择图片</el-button>
                <el-button v-if="cert.mediaId" size="small" link type="danger" @click="cert.mediaId = null">清除</el-button>
              </div>
            </el-form-item>
          </el-form>
        </div>
      </el-tab-pane>

      <el-tab-pane label="4. 全国网点与地图" name="offices">
        <el-alert
          type="info"
          :closable="false"
          style="margin-bottom: 12px"
          title="这里的城市与办公地址同时驱动关于我们公司概况网点地图、招贤纳士工作地点街景以及联系我们页面的全国服务网络。"
        />
        <div class="tab-toolbar">
          <span class="muted">地图 X / Y 为互动地图上的 0~100 百分比定位坐标</span>
          <div class="row-actions">
            <el-button size="small" link type="primary" @click="router.push('/pages/contact')">前往联系我们页 →</el-button>
            <el-button type="primary" size="small" @click="addOffice">+ 添加分支机构</el-button>
          </div>
        </div>
        <div v-for="(off, idx) in form.offices" :key="idx" class="card-row">
          <div class="card-row__head">
            <strong>分支机构 #{{ idx + 1 }}</strong>
            <el-button link type="danger" @click="form.offices.splice(idx, 1)">删除</el-button>
          </div>
          <el-form label-width="110px">
            <el-row :gutter="12">
              <el-col :span="10">
                <el-form-item label="城市/机构名" required>
                  <el-input v-model="off.city" maxlength="30" placeholder="如：珠海总部研发中心" />
                </el-form-item>
              </el-col>
              <el-col :span="14">
                <el-form-item label="联系电话">
                  <el-input v-model="off.phone" maxlength="32" />
                </el-form-item>
              </el-col>
            </el-row>
            <el-form-item label="办公地址">
              <el-input v-model="off.address" maxlength="150" />
            </el-form-item>
            <el-form-item label="实景图片或视频">
              <div class="pick-row">
                <video
                  v-if="off.image && isVideoMediaUrl(off.image)"
                  :src="adminMediaPreviewUrl(off.image)"
                  muted
                  autoplay
                  loop
                  playsinline
                  class="thumb"
                />
                <img v-else-if="off.image" :src="adminMediaPreviewUrl(off.image)" :alt="off.city" class="thumb" />
                <span v-else class="muted">未选择实景配图或视频</span>
                <el-button size="small" @click="openPicker(`office-${idx}`, 'ALL')">从素材中心选择图片/视频</el-button>
                <el-button v-if="off.image" size="small" link type="danger" @click="off.image = ''">清除</el-button>
              </div>
            </el-form-item>
            <el-form-item label="工作地点展示图片">
              <div class="pick-row">
                <img
                  v-if="off.workplaceImage"
                  :src="adminMediaPreviewUrl(off.workplaceImage)"
                  :alt="`${off.city}工作地点`"
                  class="thumb"
                />
                <span v-else class="muted">用于「招贤纳士」底部工作地点全幅展示，留空则回退上方实景图</span>
                <el-button size="small" @click="openPicker(`workplace-${idx}`, 'IMAGE')">从素材中心选择图片</el-button>
                <el-button v-if="off.workplaceImage" size="small" link type="danger" @click="off.workplaceImage = ''">清除</el-button>
              </div>
            </el-form-item>
            <el-row :gutter="12">
              <el-col :span="12">
                <el-form-item label="地图横向比例">
                  <el-input-number v-model="off.mapX" :min="0" :max="100" />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="地图纵向比例">
                  <el-input-number v-model="off.mapY" :min="0" :max="100" />
                </el-form-item>
              </el-col>
            </el-row>
            <el-row :gutter="12">
              <el-col :span="8">
                <el-form-item label="区域地标">
                  <el-input v-model="off.landmark" maxlength="60" placeholder="如：唐家湾科创海岸" />
                </el-form-item>
              </el-col>
              <el-col :span="8">
                <el-form-item label="水系/绿廊标签">
                  <el-input v-model="off.riverLabel" maxlength="40" placeholder="如：情侣北路海岸线" />
                </el-form-item>
              </el-col>
              <el-col :span="8">
                <el-form-item label="周边道路">
                  <el-input v-model="off.roadsText" maxlength="80" placeholder="顿号隔开，最多3条" />
                </el-form-item>
              </el-col>
            </el-row>
          </el-form>
        </div>
      </el-tab-pane>

      <el-tab-pane label="5. 新闻资讯联动" name="news">
        <div class="tab-toolbar">
          <span class="muted">
            官网关于我们第 2 个页签实时读取已发布新闻，与新闻中心及首页最新动态同源联动。
          </span>
          <div class="row-actions">
            <el-button size="small" @click="loadLinkedNews">刷新列表</el-button>
            <el-button size="small" type="primary" plain @click="router.push('/contents/news/create')">+ 发布新闻稿件</el-button>
            <el-button size="small" type="primary" @click="router.push('/contents/news')">进入新闻列表 →</el-button>
          </div>
        </div>

        <el-table v-loading="loadingNews" :data="linkedNews" border stripe>
          <el-table-column prop="id" label="ID" width="76" />
          <el-table-column prop="title" label="新闻标题" min-width="240" />
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 'PUBLISHED' ? 'success' : 'info'">
                {{ row.status === 'PUBLISHED' ? '已上线' : row.status === 'OFFLINE' ? '已下线' : '草稿' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="displayTime" label="展示日期" width="160" />
          <el-table-column label="操作" width="120" align="center">
            <template #default="{ row }">
              <el-button link type="primary" @click="router.push(`/contents/news/${row.id}/edit`)">编辑稿件</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="6. 招贤纳士与岗位" name="recruit">
        <div class="tab-toolbar">
          <span class="muted">对应官网招贤纳士页签中的薪酬福利、招聘标语、热招岗位及底部工作地点切换</span>
          <div class="row-actions">
            <el-button size="small" link type="primary" @click="activeTab = 'offices'">管理底部工作地点城市 →</el-button>
          </div>
        </div>

        <el-form label-width="130px" style="margin-bottom: 14px">
          <el-form-item label="HR 招聘邮箱">
            <el-input v-model="form.hrEmail" maxlength="120" style="max-width: 360px" placeholder="hr@xinlian-tech.com" />
          </el-form-item>
          <el-form-item label="福利区标题/副标题">
            <div style="display: flex; gap: 10px; flex-wrap: wrap; width: 100%">
              <el-input v-model="form.welfareTitle" maxlength="60" placeholder="薪酬与福利 极具竞争力" style="width: 260px" />
              <el-input v-model="form.welfareSubtitle" maxlength="160" placeholder="福利区副标题" style="flex: 1; min-width: 260px" />
            </div>
          </el-form-item>
          <el-form-item label="招聘插画标语">
            <div style="display: flex; gap: 10px; flex-wrap: wrap; width: 100%">
              <el-input v-model="form.recruitSloganTitle" maxlength="60" placeholder="无限可能 等你探索" style="width: 260px" />
              <el-input v-model="form.recruitSloganSubtitle" maxlength="160" placeholder="标语副标题" style="flex: 1; min-width: 260px" />
            </div>
          </el-form-item>
        </el-form>

        <div class="tab-toolbar">
          <strong>员工福利卡片</strong>
          <el-button size="small" :disabled="form.welfareItems.length >= 12" @click="addWelfare">+ 添加福利</el-button>
        </div>
        <p class="muted" style="margin: -4px 0 10px">
          支持点击图标从内置图标库选择，或点击「自定义图」上传自己的图标图片（上传图片后前台优先展示图片）
        </p>
        <div class="welfare-list">
          <div v-for="(w, wIdx) in form.welfareItems" :key="`w-${wIdx}`" class="welfare-row">
            <IconPickerSelect v-model="w.key" :options="WELFARE_ICON_PICKER_OPTIONS" compact />
            <img v-if="w.iconImage" :src="adminMediaPreviewUrl(w.iconImage)" alt="自定义图标" class="mini-icon-thumb" />
            <el-button size="small" @click="openPicker(`welfare-img-${wIdx}`, 'IMAGE')">
              {{ w.iconImage ? '换图' : '自定义图' }}
            </el-button>
            <el-button v-if="w.iconImage" size="small" link type="danger" @click="w.iconImage = ''">清图</el-button>
            <el-input v-model="w.title" maxlength="30" placeholder="福利标题，如：薪酬及五险一金" style="width: 220px" />
            <el-button link type="danger" @click="form.welfareItems.splice(wIdx, 1)">删除</el-button>
          </div>
        </div>

        <el-divider />
        <div class="tab-toolbar">
          <strong>热招职位列表</strong>
          <el-button type="primary" size="small" :disabled="form.jobOpenings.length >= 20" @click="addJobOpening">+ 添加招聘职位</el-button>
        </div>
        <div v-for="(job, jIdx) in form.jobOpenings" :key="job.key || `job-${jIdx}`" class="card-row">
          <div class="card-row__head">
            <strong>岗位 #{{ jIdx + 1 }}：{{ job.title || '未命名岗位' }}</strong>
            <div class="row-actions">
              <el-button size="small" :disabled="jIdx === 0" @click="moveJob(jIdx, -1)">上移</el-button>
              <el-button size="small" :disabled="jIdx === form.jobOpenings.length - 1" @click="moveJob(jIdx, 1)">下移</el-button>
              <el-button link type="danger" @click="form.jobOpenings.splice(jIdx, 1)">删除</el-button>
            </div>
          </div>
          <el-form label-width="100px">
            <el-row :gutter="12">
              <el-col :span="14">
                <el-form-item label="职位名称" required>
                  <el-input v-model="job.title" maxlength="60" show-word-limit placeholder="如：高级 Java 开发工程师" />
                </el-form-item>
              </el-col>
              <el-col :span="10">
                <el-form-item label="工作地点">
                  <el-input v-model="job.location" maxlength="60" placeholder="如：珠海 / 上海" />
                </el-form-item>
              </el-col>
            </el-row>
            <el-form-item label="职位图标/图片">
              <div class="pick-row">
                <IconPickerSelect v-model="job.icon" :options="JOB_ICON_PICKER_OPTIONS" compact />
                <img v-if="job.iconImage" :src="adminMediaPreviewUrl(job.iconImage)" alt="职位自定义图片" class="mini-icon-thumb" />
                <el-button size="small" @click="openPicker(`job-img-${jIdx}`, 'IMAGE')">
                  {{ job.iconImage ? '更换自定义图片' : '上传自定义图片' }}
                </el-button>
                <el-button v-if="job.iconImage" size="small" link type="danger" @click="job.iconImage = ''">清除图片</el-button>
              </div>
            </el-form-item>
            <el-form-item label="岗位职责">
              <el-input v-model="job.dutiesText" type="textarea" :rows="3" placeholder="每行一条职责" />
            </el-form-item>
            <el-form-item label="职位要求">
              <el-input v-model="job.requirementsText" type="textarea" :rows="3" placeholder="每行一条要求" />
            </el-form-item>
          </el-form>
        </div>

        <el-divider />
        <div class="tab-toolbar">
          <strong>底部工作地点展示图片</strong>
          <el-button size="small" link type="primary" @click="activeTab = 'offices'">管理城市列表 →</el-button>
        </div>
        <p class="muted" style="margin: -4px 0 10px">
          对应官网「招贤纳士」页面最底部按城市切换的工作地点实景大图，直接展示上传的原图。
        </p>
        <div v-if="form.offices.length > 0" class="workplace-img-list">
          <div v-for="(off, oIdx) in form.offices" :key="`wp-${oIdx}`" class="workplace-img-row">
            <span class="workplace-img-city">{{ off.city || `城市 #${oIdx + 1}` }}</span>
            <img
              v-if="off.workplaceImage || off.image"
              :src="adminMediaPreviewUrl(off.workplaceImage || off.image)"
              :alt="off.city || '工作地点'"
              class="workplace-thumb"
            />
            <span v-else class="muted">未设置图片</span>
            <el-button size="small" @click="openPicker(`workplace-${oIdx}`, 'IMAGE')">从素材中心选择图片</el-button>
            <el-button v-if="off.workplaceImage" size="small" link type="danger" @click="off.workplaceImage = ''">清除</el-button>
          </div>
        </div>
        <p v-else class="muted">暂无分支城市，请先在「4. 全国网点与地图」中添加城市。</p>
      </el-tab-pane>
    </el-tabs>

    <MediaPicker v-model="mediaPickerOpen" :kind="mediaPickerKind" @select="onMediaPicked" />
  </ConfigPanel>
</template>

<style scoped>
.tab-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}

.row-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.pick-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.thumb {
  width: 72px;
  height: 48px;
  object-fit: cover;
  border-radius: 6px;
  border: 1px solid var(--a-border);
}

.muted {
  font-size: 12px;
  color: var(--a-text-muted);
}

.body-tools {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 8px;
}

.split-body {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

@media (max-width: 960px) {
  .split-body {
    grid-template-columns: 1fr;
  }
}

.split-preview {
  border: 1px solid var(--a-border);
  border-radius: 6px;
  overflow: hidden;
  max-height: 280px;
  display: flex;
  flex-direction: column;
}

.split-preview__head {
  padding: 6px 12px;
  font-size: 12px;
  font-weight: 600;
  color: var(--a-brand);
  background: var(--a-brand-soft);
  border-bottom: 1px solid var(--a-border);
}

.split-preview__inner {
  padding: 12px;
  overflow-y: auto;
  flex: 1;
}

.card-row {
  border: 1px solid var(--a-border);
  border-radius: 10px;
  padding: 14px;
  margin-bottom: 12px;
  background: #fafbfe;
}

.card-row__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.welfare-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 12px;
}

.welfare-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.mini-icon-thumb {
  width: 32px;
  height: 32px;
  object-fit: contain;
  border-radius: 6px;
  border: 1px solid var(--a-border);
  background: #ffffff;
  padding: 2px;
}

.workplace-img-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.workplace-img-row {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  padding: 10px 12px;
  border: 1px solid var(--a-border);
  border-radius: 8px;
  background: #fafbfe;
}

.workplace-img-city {
  min-width: 110px;
  font-size: 13px;
  font-weight: 600;
  color: var(--a-text);
}

.workplace-thumb {
  width: 96px;
  height: 54px;
  object-fit: cover;
  border-radius: 6px;
  border: 1px solid var(--a-border);
  background: #ffffff;
}
</style>
