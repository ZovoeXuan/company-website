import { onBeforeUnmount, onMounted, type Ref } from 'vue'
import { onBeforeRouteLeave } from 'vue-router'
import { ElMessageBox } from 'element-plus'

/**
 * 表单未保存修改离开拦截守卫：
 * - 路由跳转时弹出确认框，防止误操作丢失编辑中的草稿；
 * - 刷新/关闭浏览器标签页时触发原生 beforeunload 提示。
 */
export function useUnsavedGuard(isDirty: Ref<boolean>, message = '当前页面有尚未保存的修改，离开将丢失这些更改，确认离开吗？') {
  function onBeforeUnload(event: BeforeUnloadEvent) {
    if (!isDirty.value) return
    event.preventDefault()
    event.returnValue = ''
  }

  onMounted(() => {
    window.addEventListener('beforeunload', onBeforeUnload)
  })

  onBeforeUnmount(() => {
    window.removeEventListener('beforeunload', onBeforeUnload)
  })

  onBeforeRouteLeave(async () => {
    if (!isDirty.value) return true
    try {
      await ElMessageBox.confirm(message, '未保存提示', {
        confirmButtonText: '放弃修改并离开',
        cancelButtonText: '继续编辑',
        type: 'warning',
      })
      return true
    } catch {
      return false
    }
  })
}
