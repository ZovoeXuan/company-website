<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createCategory,
  deleteCategory,
  listCategories,
  offlineCategory,
  publishCategory,
  saveCategory,
  type CategoryView,
} from '@/api/content'
import { notifyPublicSitePublished } from '@/composables/useConfig'
import { useAuth } from '@/stores/auth'
import { formatApiError } from '@/utils/format'

const { current } = useAuth()
const isAdmin = computed(() => current.value?.role === 'ADMIN')

const types = [
  { value: 'CASE', label: '客户案例分类' },
  { value: 'NEWS', label: '新闻分类' },
]

const TYPE_ROUTE_MAP: Record<string, string> = {
  CASE: '/contents/cases',
  NEWS: '/contents/news',
}

const route = useRoute()
const router = useRouter()

function goContentList() {
  const path = TYPE_ROUTE_MAP[query.type] || '/contents/cases'
  void router.push(path)
}
const loading = ref(false)
const rows = ref<CategoryView[]>([])
const total = ref(0)

const initialType =
  typeof route.query.type === 'string' && types.some((item) => item.value === route.query.type)
    ? route.query.type
    : 'CASE'

const query = reactive({ type: initialType, keyword: '', page: 1, pageSize: 20 })

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const saving = ref(false)
const form = reactive({ id: '', lockVersion: 0, name: '', sortOrder: 100 })

async function load() {
  loading.value = true
  try {
    const data = await listCategories({
      categoryType: query.type,
      keyword: query.keyword.trim() || undefined,
      page: query.page,
      pageSize: query.pageSize,
    })
    rows.value = data.items
    total.value = data.total
  } catch (error) {
    ElMessage.error(formatApiError(error, '分类加载失败'))
  } finally {
    loading.value = false
  }
}

watch(
  () => route.query.type,
  (t) => {
    if (t && typeof t === 'string' && types.some((item) => item.value === t) && t !== query.type) {
      query.type = t
      query.page = 1
      void load()
    }
  },
)

function openCreate() {
  dialogMode.value = 'create'
  Object.assign(form, { id: '', lockVersion: 0, name: '', sortOrder: 100 })
  dialogVisible.value = true
}

function openEdit(row: CategoryView) {
  dialogMode.value = 'edit'
  Object.assign(form, { id: row.id, lockVersion: row.lockVersion, name: row.name, sortOrder: row.sortOrder })
  dialogVisible.value = true
}

async function submit() {
  if (!form.name.trim()) {
    ElMessage.warning('请输入分类名称')
    return
  }
  saving.value = true
  try {
    if (dialogMode.value === 'create') {
      await createCategory(query.type, form.name.trim(), form.sortOrder)
      ElMessage.success('已创建分类草稿')
    } else {
      await saveCategory(form.id, form.name.trim(), form.sortOrder, form.lockVersion)
      ElMessage.success('分类草稿已保存')
    }
    dialogVisible.value = false
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '保存失败'))
  } finally {
    saving.value = false
  }
}

async function publish(row: CategoryView) {
  try {
    await ElMessageBox.confirm(`发布分类「${row.name}」后，前台筛选会立即出现该分类。`, '确认发布', {
      confirmButtonText: '发布',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await publishCategory(row.id, row.lockVersion, row.draftVersion)
    notifyPublicSitePublished('CONTENT')
    ElMessage.success('已发布')
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '发布失败'))
  }
}

async function offline(row: CategoryView) {
  try {
    await ElMessageBox.confirm('该分类下仍有已发布内容时无法下线。确认下线？', '确认下线', {
      confirmButtonText: '下线',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  try {
    await offlineCategory(row.id, row.lockVersion, row.draftVersion)
    notifyPublicSitePublished('CONTENT')
    ElMessage.success('已下线')
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '下线失败'))
  }
}

async function remove(row: CategoryView) {
  try {
    await ElMessageBox.confirm('删除后不可恢复；仍被内容引用时会被拒绝。确认删除？', '确认删除', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  try {
    await deleteCategory(row.id, row.lockVersion)
    ElMessage.success('已删除')
    await load()
  } catch (error) {
    ElMessage.error(formatApiError(error, '删除失败'))
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="page">
    <el-card shadow="never">
      <template #header>
        <div class="head">
          <span>内容分类</span>
          <div class="actions">
            <el-select v-model="query.type" style="width: 150px" @change="query.page = 1; load()">
              <el-option v-for="item in types" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
            <el-input
              v-model="query.keyword"
              placeholder="按分类名称搜索"
              clearable
              style="width: 180px"
              @keyup.enter="query.page = 1; load()"
            />
            <el-button @click="query.page = 1; load()">查询</el-button>
            <el-button plain @click="goContentList">管理对应内容列表 →</el-button>
            <el-button type="primary" @click="openCreate">新建分类</el-button>
          </div>
        </div>
      </template>

      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="内容分类用于驱动官网「客户案例」和「新闻中心」页面顶部的分类筛选标签；发布后即可在对应内容编辑页勾选并在前台筛选栏展示。"
        class="tip"
      />

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="name" label="草稿名称" min-width="180">
          <template #default="{ row }">
            <div class="name-cell">
              <span>{{ row.name }}</span>
              <el-tag v-if="row.hasUnpublishedChanges" size="small" type="warning">有未发布修改</el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'PUBLISHED' ? 'success' : row.status === 'OFFLINE' ? 'warning' : 'info'">
              {{ row.status === 'PUBLISHED' ? '已发布' : row.status === 'OFFLINE' ? '已下线' : '草稿' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="线上名称" width="160">
          <template #default="{ row }">{{ row.publishedName || '-' }}</template>
        </el-table-column>
        <el-table-column label="排序" width="140" align="center">
          <template #default="{ row }">
            {{ row.sortOrder }}
            <span v-if="row.publishedSortOrder != null && row.publishedSortOrder !== row.sortOrder" class="sub-sort">
              线上 {{ row.publishedSortOrder }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="240" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <template v-if="isAdmin">
              <el-button
                v-if="row.hasUnpublishedChanges || row.status !== 'PUBLISHED'"
                link
                type="success"
                @click="publish(row)"
              >
                {{ row.status === 'OFFLINE' ? '重新发布' : '发布' }}
              </el-button>
              <el-button v-if="row.status === 'PUBLISHED'" link type="warning" @click="offline(row)">下线</el-button>
              <el-button v-if="row.status !== 'PUBLISHED'" link type="danger" @click="remove(row)">删除</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        class="pager"
        layout="total, prev, pager, next"
        :total="total"
        :page-size="query.pageSize"
        :current-page="query.page"
        @current-change="(p: number) => { query.page = p; load() }"
      />
    </el-card>

    <el-dialog v-model="dialogVisible" :title="dialogMode === 'create' ? '新建分类' : '编辑分类'" width="420px">
      <el-form label-width="80px">
        <el-form-item label="名称" required>
          <el-input v-model="form.name" maxlength="30" show-word-limit />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sortOrder" :min="0" :max="9999" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存草稿</el-button>
      </template>
    </el-dialog>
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

.actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.tip {
  margin-bottom: 14px;
}

.name-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}

.sub-sort {
  font-size: 11.5px;
  color: var(--a-text-muted);
}

.pager {
  margin-top: 14px;
  justify-content: flex-end;
}
</style>
