import { computed, ref, type Ref } from 'vue'
import { onBeforeRouteLeave } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus/es/components/index'
import { requestError } from '@/api/http'

export function useEditor<Draft extends object>(label: string, emptyDraft: () => Draft) {
  const list = ref<{ reload: (createdName?: string) => Promise<void> }>()
  const visible = ref(false)
  const editingId = ref<number | null>(null)
  const form = ref(emptyDraft()) as Ref<Draft>
  const error = ref('')
  const saving = ref(false)
  const uploading = ref(false)
  const busy = computed(() => saving.value || uploading.value)
  const deleting = ref<number | null>(null)
  let initial = ''

  function open(id: number | null = null, draft = emptyDraft()) {
    editingId.value = id
    form.value = draft
    initial = JSON.stringify(draft)
    error.value = ''
    visible.value = true
  }

  async function mayLeave() {
    if (busy.value || deleting.value !== null) return false
    if (!visible.value || JSON.stringify(form.value) === initial) return true
    try {
      await ElMessageBox.confirm('关闭后将丢弃本次修改。', '放弃编辑？', {
        confirmButtonText: '放弃修改', cancelButtonText: '继续编辑', type: 'warning',
      })
      return true
    } catch {
      return false
    }
  }

  async function close() {
    if (await mayLeave()) visible.value = false
  }

  async function save(write: () => Promise<{ name: string }>) {
    if (busy.value) return
    error.value = ''
    saving.value = true
    try {
      const result = await write()
      visible.value = false
      ElMessage.success(label + '「' + result.name + '」已' + (editingId.value ? '更新' : '新增'))
      await list.value?.reload(editingId.value ? undefined : result.name)
    } catch (reason) {
      error.value = requestError(reason)
    } finally {
      saving.value = false
    }
  }

  async function remove(item: { id: number; name: string }, erase: (id: number) => Promise<unknown>) {
    if (deleting.value !== null) return
    try {
      await ElMessageBox.confirm('确定删除' + label + '「' + item.name + '」吗？', '确认删除', {
        confirmButtonText: '删除', cancelButtonText: '取消', confirmButtonClass: 'el-button--danger', type: 'warning',
      })
    } catch {
      return
    }
    deleting.value = item.id
    try {
      await erase(item.id)
      ElMessage.success('已删除' + label + '「' + item.name + '」')
      await list.value?.reload()
    } catch (reason) {
      ElMessage.error(requestError(reason))
    } finally {
      deleting.value = null
    }
  }

  onBeforeRouteLeave(mayLeave)
  return { list, visible, editingId, form, error, saving, uploading, busy, deleting, open, close, save, remove }
}
