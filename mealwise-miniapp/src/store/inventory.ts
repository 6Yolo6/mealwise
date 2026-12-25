import { defineStore } from 'pinia'
import { ref } from 'vue'
import type { IInventoryItem, IItemDraft, IRecognition, ISavedInventory } from '@/types'

export const useInventoryStore = defineStore('inventory', () => {
  const editing = ref<IInventoryItem>()
  const scanDraft = ref<IItemDraft>()
  const recognition = ref<IRecognition>()
  const savedIds = ref<number[]>([])
  const requestedStatus = ref<number>()

  function showList(status = 0) {
    requestedStatus.value = status
    uni.switchTab({ url: '/pages/inventory/list' })
  }

  function afterSave(items: ISavedInventory[]) {
    savedIds.value = items.map(item => item.id)
    recognition.value = undefined
    editing.value = undefined
    showList()
  }

  function edit(item: IInventoryItem) {
    editing.value = item
    uni.navigateTo({ url: `/pages/inventory/add?id=${item.id}` })
  }

  return { editing, scanDraft, recognition, savedIds, requestedStatus, showList, afterSave, edit }
})
