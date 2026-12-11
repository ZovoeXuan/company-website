<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { upload } from '@/api/http'
import {
  batchDeleteMedia,
  cleanupUnreferencedMedia,
  deleteMedia,
  listMedia,
  mediaReferences,
  type ContentReferenceView,
  type MediaItem,
} from '@/api/content'
import { useAuth } from '@/stores/auth'
import { formatApiError, formatSize, formatTime } from '@/utils/format'

const router = useRouter()

const MAX_IMAGE_BYTES = 5 * 1024 * 1024
const MAX_VIDEO_BYTES = 50 * 1024 * 1024

const { current } = useAuth()
const isAdmin = computed(() => current.value?.role === 'ADMIN')

const loading = ref(false)
const uploading = ref(false)
const cleaning = ref(false)
const batchDeleting = ref(false)
const dragOver = ref(false)
const items = ref<MediaItem[]>([])
const total = ref(0)
const selectedIds = ref<string[]>([])
const fileInput = ref<HTMLInputElement>()

const unreferencedOnPage = computed(() => items.value.filter((i) => !i.referenced))
const allPageUnrefSelected = computed(
  () =>
    unreferencedOnPage.value.length > 0 &&
    unreferencedOnPage.value.every((i) => selectedIds.value.includes(i.id)),
)

function isSelected(id: string) {
  return selectedIds.value.includes(id)
}

function toggleSelect(item: MediaItem) {
  if (item.referenced) return
  if (selectedIds.value.includes(item.id)) {
    selectedIds.value = selectedIds.value.filter((id) => id !== item.id)
  } else {
    selectedIds.value = [...selectedIds.value, item.id]
  }
}

function toggleSelectAllOnPage() {
  if (allPageUnrefSelected.value) {
    selectedIds.value = []
  } else {
    selectedIds.value = unreferencedOnPage.value.map((i) => i.id)
  }
}

const query = reactive({
  keyword: '',
  type: '' as '' | 'IMAGE' | 'VIDEO',
  referencedFilter: 'ALL' as 'ALL' | 'YES' | 'NO',
  page: 1,
  pageSize: 20,
})

const refDrawerOpen = ref(false)
const refLoading = ref(false)
const currentMedia = ref<MediaItem | null>(null)
const refList = ref<ContentReferenceView[]>([])

function goReference(path?: string) {
  if (!path) return
  refDrawerOpen.value = false
  void router.push(path)
}

const previewOpen = ref(false)
const previewItem = ref<MediaItem | null>(null)

async function load() {
  loading.value = true
  try {
    const res = await listMedia({
      keyword: query.keyword.trim() || undefined,
      type: query.type || undefined,
      referenced:
        query.referencedFilter === 'YES'
          ? true
          : query.referencedFilter === 'NO'
          ? false
          : undefined,
      page: query.page,
      pageSize: query.pageSize,
    })
    items.value = res.items
    total.value = res.total
    selectedIds.value = []
  } catch (error) {
    ElMessage.error(formatApiError(error, '素材库加载失败'))
  } finally {
    loading.value = false
  }
}

function validateFileBeforeUpload(file: File): string | null {
  const isVideo = file.type.startsWith('video/') || /\.(mp4|webm)$/i.test(file.name)
  const isImage = file.type.startsWith('image/') || /\.(png|jpe?g|webp)$/i.test(file.name)
  if (!isImage && !isVideo) {
    return `${file.name}：仅支持 JPG / PNG / WebP 图片或 MP4 / WebM 视频`
  }
  if (isImage && file.size > MAX_IMAGE_BYTES) {
    return `${file.name}：图片体积超过 5 MB 上限，当前 ${formatSize(file.size)}`
  }
  if (isVideo && file.size > MAX_VIDEO_BYTES) {
    return `${file.name}：视频体积超过 50 MB 上限，当前 ${formatSize(file.size)}`
  }
  return null
}

async function handleFiles(fileList: FileList | null | undefined) {
  if (!fileList || fileList.length === 0) return
  uploading.value = true
  let ok = 0
  for (const file of Array.from(fileList)) {
    const preErr = validateFileBeforeUpload(file)
    if (preErr) {
      ElMessage.warning(preErr)
      continue
    }
    try {
      const form = new FormData()
      form.append('file', file)
      await upload<MediaItem>('/api/admin/media', form)
      ok++
    } catch (error) {
      ElMessage.error(`${file.name}：${formatApiError(error, '上传失败')}`)
    }
  }
  uploading.value = false
  if (ok > 0) {
    ElMessage.success(`成功上传 ${ok} 个素材文件`)
    query.page = 1
    await load()
  }
}

async function onFileChange(event: Event) {
  const input = event.target as HTMLInputElement
  await handleFiles(input.files)
  input.value = ''
}

async function onDrop(event: DragEvent) {
  dragOver.value = false
  await handleFiles(event.dataTransfer?.files)
}

function openPreview(item: MediaItem) {
  previewItem.value = item
  previewOpen.value = true
}

async function openRefs(item: MediaItem) {
  currentMedia.value = item
  refDrawerOpen.value = true
  refLoading.value = true
  try {
    refList.value = await mediaReferences(item.id)
  } catch (error) {
    ElMessage.error(formatApiError(error, '引用查询失败'))
    refList.value = []
  } finally {
    refLoading.value = false
  }
}

async function handleDelete(item: MediaItem) {
  if (item.referenced) {
    ElMessage.warning('该素材当前正被草稿或已发布内容引用，请先解除引用后再删除')
    return
  }
  try {
    await ElMessageBox.confirm(`确认删除未引用素材「${item.originalName}」？`, '确认删除', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteMedia(item.id)
    ElMessage.success('已删除')
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '删除失败'))
  }
}

async function handleBatchDelete() {
  if (selectedIds.value.length === 0) return
  const count = selectedIds.value.length
  try {
    await ElMessageBox.confirm(
      `确认批量删除已选中的 ${count} 个未引用素材？删除后不可恢复。`,
      '批量删除素材',
      {
        type: 'warning',
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
      },
    )
  } catch {
    return
  }
  batchDeleting.value = true
  try {
    const res = await batchDeleteMedia(selectedIds.value)
    ElMessage.success(`已删除 ${res.deletedCount} 个未引用素材`)
    if (items.value.length <= res.deletedCount && query.page > 1) {
      query.page = 1
    }
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '批量删除失败'))
  } finally {
    batchDeleting.value = false
  }
}

async function handleCleanupUnreferenced() {
  cleaning.value = true
  let unrefTotal = 0
  try {
    const res = await listMedia({ referenced: false, page: 1, pageSize: 1 })
    unrefTotal = res.total
  } catch (error) {
    cleaning.value = false
    ElMessage.error(formatApiError(error, '统计未引用素材失败'))
    return
  }
  if (unrefTotal === 0) {
    cleaning.value = false
    ElMessage.info('当前没有未引用的多余素材')
    return
  }
  try {
    await ElMessageBox.confirm(
      `当前共有 ${unrefTotal} 个未引用素材。清理后所有「使用中」（含草稿与线上引用）的图片和视频均会自动保留不受影响，确认一键清理？`,
      '一键清理未引用素材',
      {
        type: 'warning',
        confirmButtonText: '确认清理',
        cancelButtonText: '取消',
      },
    )
  } catch {
    cleaning.value = false
    return
  }
  try {
    const res = await cleanupUnreferencedMedia()
    ElMessage.success(`已清理 ${res.deletedCount} 个未引用素材`)
    query.page = 1
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '清理失败'))
  } finally {
    cleaning.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <el-card shadow="never">
    <template #header>
      <div class="head">
        <div>
          <span class="head__title">素材资源库</span>
          <span class="head__sub">受控存储图片与视频，支持原图预览、引用追踪与防误删保护</span>
        </div>
        <div class="actions">
          <input
            ref="fileInput"
            type="file"
            multiple
            accept="image/png,image/jpeg,image/webp,video/mp4,video/webm"
            hidden
            @change="onFileChange"
          />
          <el-button
            v-if="isAdmin"
            type="danger"
            plain
            :loading="cleaning"
            @click="handleCleanupUnreferenced"
          >
            一键清理未引用素材
          </el-button>
          <el-button @click="load">刷新</el-button>
          <el-button type="primary" :loading="uploading" @click="fileInput?.click()">
            + 上传图片 / 视频
          </el-button>
        </div>
      </div>
    </template>

    <div
      class="drop-banner"
      :class="{ 'is-dragover': dragOver }"
      @dragover.prevent="dragOver = true"
      @dragleave.prevent="dragOver = false"
      @drop.prevent="onDrop"
    >
      <span>将 JPG / PNG / WebP 图片不超过 5MB 或 MP4 / WebM 视频不超过 50MB 直接拖拽到此处即可批量上传</span>
    </div>

    <div class="filters">
      <el-input
        v-model="query.keyword"
        placeholder="搜索原始文件名..."
        clearable
        style="width: 220px"
        @keyup.enter="query.page = 1; load()"
      />
      <el-select v-model="query.type" style="width: 130px" @change="query.page = 1; load()">
        <el-option label="全部类型" value="" />
        <el-option label="图片素材" value="IMAGE" />
        <el-option label="视频素材" value="VIDEO" />
      </el-select>
      <el-select v-model="query.referencedFilter" style="width: 150px" @change="query.page = 1; load()">
        <el-option label="全部引用状态" value="ALL" />
        <el-option label="已被引用" value="YES" />
        <el-option label="未被引用" value="NO" />
      </el-select>
      <el-button type="primary" plain @click="query.page = 1; load()">查询</el-button>
      <template v-if="isAdmin">
        <div class="filters__spacer"></div>
        <el-button
          plain
          :disabled="unreferencedOnPage.length === 0"
          @click="toggleSelectAllOnPage"
        >
          {{ allPageUnrefSelected ? '取消全选' : '全选本页未引用' }}
        </el-button>
        <el-button
          v-if="selectedIds.length > 0"
          type="danger"
          :loading="batchDeleting"
          @click="handleBatchDelete"
        >
          批量删除已选 ({{ selectedIds.length }})
        </el-button>
      </template>
    </div>

    <div v-loading="loading" class="media-grid">
      <div
        v-for="item in items"
        :key="item.id"
        class="media-card"
        :class="{ 'is-selected': isSelected(item.id) }"
      >
        <div class="media-card__thumb" title="点击查看大图/播放视频" @click="openPreview(item)">
          <video
            v-if="item.mediaType === 'VIDEO'"
            :src="`/api/admin/media/${item.id}/file`"
            muted
            playsinline
            preload="metadata"
          ></video>
          <img v-else :src="`/api/admin/media/${item.id}/file`" :alt="item.originalName" loading="lazy" />
          <label
            v-if="isAdmin && !item.referenced"
            class="media-card__check"
            title="选择用于批量删除"
            @click.stop
          >
            <input
              type="checkbox"
              :checked="isSelected(item.id)"
              @change="toggleSelect(item)"
            />
          </label>
          <el-tag
            size="small"
            :type="item.referenced ? 'success' : 'info'"
            class="media-card__ref-tag"
          >
            {{ item.referenced ? '使用中' : '未引用' }}
          </el-tag>
        </div>

        <div class="media-card__body">
          <p class="media-card__name" :title="item.originalName">{{ item.originalName }}</p>
          <p class="media-card__meta">
            {{ item.mediaType === 'VIDEO' ? '视频' : `${item.width}×${item.height}` }} · {{ formatSize(item.byteSize) }}
          </p>
          <p class="media-card__time">{{ formatTime(item.createdAt) }}</p>
          <div class="media-card__actions">
            <el-button link size="small" @click="openPreview(item)">预览</el-button>
            <el-button link size="small" type="primary" @click="openRefs(item)">引用详情</el-button>
            <el-button
              v-if="isAdmin"
              link
              size="small"
              type="danger"
              :disabled="item.referenced"
              @click="handleDelete(item)"
            >
              删除
            </el-button>
          </div>
        </div>
      </div>
      <el-empty v-if="!loading && items.length === 0" description="暂无符合条件的素材" />
    </div>

    <el-pagination
      class="pager"
      layout="total, prev, pager, next"
      :total="total"
      :page-size="query.pageSize"
      :current-page="query.page"
      @current-change="(p: number) => { query.page = p; load() }"
    />

    <!-- 大图/视频预览弹窗 -->
    <el-dialog
      v-model="previewOpen"
      :title="previewItem ? previewItem.originalName : '素材预览'"
      width="760px"
    >
      <div v-if="previewItem" class="preview-box">
        <video
          v-if="previewItem.mediaType === 'VIDEO'"
          :src="`/api/admin/media/${previewItem.id}/file`"
          controls
          playsinline
          class="preview-media"
        ></video>
        <img
          v-else
          :src="`/api/admin/media/${previewItem.id}/file`"
          :alt="previewItem.originalName"
          class="preview-media"
        />
        <p class="preview-meta">
          类型：{{ previewItem.mimeType }} · 体积：{{ formatSize(previewItem.byteSize) }}
          <template v-if="previewItem.width && previewItem.height">
            · 分辨率：{{ previewItem.width }}×{{ previewItem.height }}
          </template>
          · 上传时间：{{ formatTime(previewItem.createdAt) }}
        </p>
      </div>
    </el-dialog>

    <el-drawer
      v-model="refDrawerOpen"
      :title="`素材引用追踪：${currentMedia?.originalName || ''}`"
      size="620px"
    >
      <div v-loading="refLoading">
        <p class="drawer-tip">
          只要素材存在草稿或线上发布引用，系统将自动锁定删除操作，避免官网出现图片或视频失效。
        </p>
        <el-table v-if="refList.length" :data="refList" border stripe size="small">
          <el-table-column label="引用来源" min-width="180">
            <template #default="{ row }">
              <strong>{{ row.sourceTitle || row.sourceId }}</strong>
            </template>
          </el-table-column>
          <el-table-column label="生效状态" width="95" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="row.stage === 'PUBLISHED' ? 'success' : 'warning'">
                {{ row.stage === 'PUBLISHED' ? '线上生效' : '草稿引用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="fieldPath" label="字段位置" min-width="140" />
          <el-table-column label="操作" width="95" align="center">
            <template #default="{ row }">
              <el-button
                v-if="row.adminPath"
                link
                type="primary"
                size="small"
                @click="goReference(row.adminPath)"
              >
                前往修改 →
              </el-button>
              <span v-else class="sub-muted">-</span>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-else description="当前没有任何配置或内容引用该素材，管理员可安全删除" />
      </div>
    </el-drawer>
  </el-card>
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

.actions {
  display: flex;
  gap: 8px;
}

.drop-banner {
  margin-bottom: 14px;
  padding: 12px 16px;
  border-radius: 10px;
  border: 1px dashed #93c5fd;
  background: var(--a-brand-soft);
  color: #1d4ed8;
  font-size: 13px;
  text-align: center;
  transition: all 0.2s ease;
}

.drop-banner.is-dragover {
  background: #dbeafe;
  border-color: var(--a-brand);
  transform: scale(1.005);
}

.filters {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}

.filters__spacer {
  flex: 1;
}

.media-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(210px, 1fr));
  gap: 16px;
  min-height: 200px;
}

.media-card {
  border: 1px solid var(--a-border);
  border-radius: 10px;
  overflow: hidden;
  background: #ffffff;
  display: flex;
  flex-direction: column;
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
}

.media-card.is-selected {
  border-color: var(--el-color-primary);
  box-shadow: 0 0 0 2px rgba(37, 99, 235, 0.16);
}

.media-card__thumb {
  position: relative;
  aspect-ratio: 16 / 10;
  background: #0f172a;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  cursor: zoom-in;
}

.media-card__thumb img,
.media-card__thumb video {
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.media-card__check {
  position: absolute;
  left: 8px;
  top: 8px;
  padding: 2px;
  background: transparent;
  border: none;
  box-shadow: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.media-card__check input {
  appearance: none;
  -webkit-appearance: none;
  width: 16px;
  height: 16px;
  margin: 0;
  cursor: pointer;
  background: transparent;
  border: 1.5px solid rgba(255, 255, 255, 0.9);
  border-radius: 4px;
  box-shadow: 0 0 0 1px rgba(15, 23, 42, 0.35);
  position: relative;
  transition: background-color 0.15s ease, border-color 0.15s ease;
}

.media-card__check input:checked {
  background: #2563eb;
  border-color: #2563eb;
  box-shadow: 0 0 0 1px rgba(37, 99, 235, 0.4);
}

.media-card__check input:checked::after {
  content: '';
  position: absolute;
  left: 4px;
  top: 1px;
  width: 5px;
  height: 9px;
  border: solid #ffffff;
  border-width: 0 2px 2px 0;
  transform: rotate(45deg);
}

.media-card__ref-tag {
  position: absolute;
  right: 8px;
  top: 8px;
}

.media-card__body {
  padding: 10px 12px;
}

.media-card__name {
  margin: 0;
  font-size: 13px;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.media-card__meta {
  margin: 4px 0 2px;
  font-size: 11.5px;
  color: var(--a-text-muted);
}

.media-card__time {
  margin: 0 0 8px;
  font-size: 11px;
  color: #94a3b8;
}

.media-card__actions {
  display: flex;
  justify-content: space-between;
  padding-top: 8px;
  border-top: 1px solid var(--a-border);
}

.preview-box {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}

.preview-media {
  max-width: 100%;
  max-height: 62vh;
  border-radius: 8px;
  background: #0f172a;
}

.preview-meta {
  font-size: 12.5px;
  color: var(--a-text-muted);
}

.drawer-tip {
  font-size: 12.5px;
  color: var(--a-text-muted);
  line-height: 1.6;
  margin: 0 0 14px;
}

.pager {
  margin-top: 16px;
  justify-content: flex-end;
}
</style>
