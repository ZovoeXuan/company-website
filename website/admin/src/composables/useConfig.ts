import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getConfig, publishConfig, saveConfigDraft, type ConfigKey, type ConfigView } from '@/api/site'
import { formatApiError } from '@/utils/format'

export function notifyPublicSitePublished(key: string) {
  try {
    const now = String(Date.now())
    localStorage.setItem('admin_data_updated', now)
    localStorage.setItem('site_last_published', now)
    if (typeof BroadcastChannel !== 'undefined') {
      const bc = new BroadcastChannel('company_website_realtime_sync')
      bc.postMessage({ type: 'PUBLISHED', key, time: Date.now() })
      bc.close()
    }
    window.dispatchEvent(new CustomEvent('admin_config_changed', { detail: { key, published: true } }))
  } catch {
    // 忽略隐私模式或不支持 BroadcastChannel 的环境异常
  }
}

/**
 * 配置页的通用状态：加载 / 保存草稿 / 发布。
 * 草稿保存采用整份覆盖，锁版本不匹配时提示刷新。
 */
export function useConfig<T extends Record<string, unknown>>(key: ConfigKey) {
  const view = ref<ConfigView<T> | null>(null)
  const loading = ref(false)
  const saving = ref(false)
  const publishing = ref(false)
  const loadError = ref('')

  function report(error: unknown) {
    ElMessage.error(formatApiError(error))
  }

  async function load() {
    loading.value = true
    loadError.value = ''
    try {
      view.value = await getConfig<T>(key)
      return view.value
    } catch (error) {
      loadError.value = formatApiError(error, '配置加载失败')
      return null
    } finally {
      loading.value = false
    }
  }

  async function save(draft: T, silentSuccess = false): Promise<boolean> {
    if (!view.value) return false
    saving.value = true
    try {
      view.value = await saveConfigDraft<T>(key, draft, view.value.lockVersion)
      try {
        localStorage.setItem('admin_data_updated', String(Date.now()))
        window.dispatchEvent(new CustomEvent('admin_config_changed', { detail: { key } }))
      } catch {
        // ignore
      }
      if (!silentSuccess) {
        ElMessage.success('草稿已保存，发布后前台生效')
      }
      return true
    } catch (error) {
      report(error)
      return false
    } finally {
      saving.value = false
    }
  }

  /**
   * 统一发布流程：先由管理员明确确认，再按需保存未提交草稿后发布上线。
   */
  async function publish(draftToSaveFirst?: T): Promise<boolean> {
    if (!view.value) return false
    try {
      await ElMessageBox.confirm('发布后前台立即生效，确认发布？', '确认发布', {
        confirmButtonText: '确认发布',
        cancelButtonText: '取消',
        type: 'warning',
      })
    } catch {
      return false
    }

    if (draftToSaveFirst) {
      const saved = await save(draftToSaveFirst, true)
      if (!saved) return false
    }

    publishing.value = true
    try {
      await publishConfig(key, view.value.lockVersion, view.value.draftVersion)
      notifyPublicSitePublished(key)
      ElMessage.success('已发布上线')
      await load()
      return true
    } catch (error) {
      report(error)
      return false
    } finally {
      publishing.value = false
    }
  }

  return { view, loading, saving, publishing, loadError, load, save, publish }
}
