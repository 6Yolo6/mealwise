<script setup lang="ts">
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { createInventory, deleteInventory, updateInventory } from '@/api/inventory'
import FoodPicker from '@/components/FoodPicker.vue'
import ItemFields from '@/components/ItemFields.vue'
import { useInventoryStore } from '@/store/inventory'
import type { IFoodItem } from '@/types'
import { makeDraft, selectFood, toInput } from '@/utils/food'
import { notify } from '@/utils/request'

const store = useInventoryStore()
const editingId = ref<number>()
const draft = ref(makeDraft())
const choosing = ref(false)
const busy = ref(false)

onLoad(options => {
  if (options?.scan && store.scanDraft) {
    draft.value = store.scanDraft
    store.scanDraft = undefined
  }
  if (!options?.id) return
  if (!store.editing || store.editing.id !== Number(options.id)) {
    store.showList()
    return
  }
  editingId.value = store.editing.id
  draft.value = makeDraft(store.editing)
  uni.setNavigationBarTitle({ title: '编辑库存' })
})

function choose(food: IFoodItem) {
  selectFood(draft.value, food)
  choosing.value = false
}

function useCustom(name: string) {
  draft.value.foodId = null
  draft.value.food = undefined
  draft.value.foodName = name
  choosing.value = false
}

async function submit() {
  if (busy.value) return
  busy.value = true
  try {
    const input = toInput(draft.value)
    const saved = editingId.value ? await updateInventory(editingId.value, input) : await createInventory(input)
    store.afterSave([saved])
  } catch (error) {
    notify(error)
    busy.value = false
  }
}

async function remove() {
  const id = editingId.value
  if (!id || busy.value) return
  const result = await uni.showModal({ title: '删除这条库存？', content: `将移除「${store.editing?.foodName}」这笔记录，删除后无法恢复。`, confirmText: '删除', confirmColor: '#b44130' })
  if (!result.confirm || busy.value) return
  busy.value = true
  try {
    await deleteInventory(id)
    store.afterSave([])
  } catch (error) {
    notify(error)
    busy.value = false
  }
}
</script>

<template>
  <view class="screen has-dock">
    <view class="card">
      <ItemFields :draft="draft" manual @choose="choosing = true" />
    </view>
    <view class="caption help">未填写到期日时，将按购买日期和食材保质期估算。包装上有标注时，请以标注日期为准。</view>
    <view class="dock">
      <view class="actions">
        <button v-if="editingId" class="btn danger" :disabled="busy" @tap="remove">删除</button>
        <button class="btn primary" :disabled="busy" :loading="busy" @tap="submit">{{ editingId ? '保存修改' : '确认入库' }}</button>
      </view>
    </view>
    <FoodPicker v-if="choosing" allow-custom @close="choosing = false" @select="choose" @custom="useCustom" />
  </view>
</template>

<style scoped>
.help { padding: 24rpx 12rpx; line-height: 1.8; }
.actions .danger { flex: 0 0 180rpx; }
</style>
