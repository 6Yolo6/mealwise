<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { createInventory, createInventoryBatch, deleteInventory, updateInventory } from '@/api/inventory'
import FoodPicker from '@/components/FoodPicker.vue'
import ItemFields from '@/components/ItemFields.vue'
import { useInventoryStore } from '@/store/inventory'
import type { IFoodItem, IInventoryInput } from '@/types'
import { makeDraft, selectCustomFood, selectFood, toInput } from '@/utils/food'
import { ApiError, notify } from '@/utils/request'

const store = useInventoryStore()
const editingId = ref<number>()
const rows = ref([{ key: 1, draft: makeDraft() }])
const hasEstimate = computed(() => rows.value.some(row => row.draft.foodId && !row.draft.expireDate))
const choosing = ref<number>()
const busy = ref<'save' | 'delete' | 'finish' | ''>('')
const uncertain = ref(false)
let lastKey = 1
let fromRecipe = false

function queryText(value: string) {
  try { return decodeURIComponent(value) } catch { return value }
}

onLoad(options => {
  const first = rows.value[0]
  if (options?.scan && store.scanDraft) {
    first.draft = store.scanDraft
    store.scanDraft = undefined
  }
  if (options?.name) first.draft.foodName = queryText(options.name).slice(0, 64)
  if (options?.note) first.draft.note = queryText(options.note).slice(0, 256)
  if (options?.foodId && Number.isSafeInteger(Number(options.foodId)) && Number(options.foodId) > 0) {
    fromRecipe = true
    first.draft.foodId = Number(options.foodId)
    first.draft.unit = queryText(options.unit || '').slice(0, 16)
    if (Number(options.quantity) > 0) first.draft.quantity = String(options.quantity)
    uni.setNavigationBarTitle({ title: '补录库存' })
  }
  if (!options?.id) return
  if (!store.editing || store.editing.id !== Number(options.id)) {
    store.showList()
    return
  }
  editingId.value = store.editing.id
  first.draft = makeDraft(store.editing)
  uni.setNavigationBarTitle({ title: '编辑库存' })
})

function choose(food: IFoodItem) {
  if (choosing.value === undefined) return
  selectFood(rows.value[choosing.value].draft, food)
  choosing.value = undefined
}

function useCustom(name: string) {
  if (choosing.value === undefined) return
  selectCustomFood(rows.value[choosing.value].draft, name)
  choosing.value = undefined
}

function scrollToRow(key: number) {
  nextTick(() => uni.pageScrollTo({ selector: '#draft-' + key, offsetTop: -12, duration: 220 }))
}

function rowInput(index: number) {
  const row = rows.value[index]
  try {
    return toInput(row.draft, Boolean(editingId.value))
  } catch (error) {
    scrollToRow(row.key)
    notify(error)
  }
}

function appendRow() {
  if (busy.value || rows.value.length >= 100 || !rowInput(rows.value.length - 1)) return
  const draft = makeDraft()
  draft.purchaseDate = rows.value[rows.value.length - 1].draft.purchaseDate
  rows.value.push({ key: ++lastKey, draft })
  scrollToRow(lastKey)
}

async function submit() {
  if (busy.value) return
  const inputs: IInventoryInput[] = []
  for (let index = 0; index < rows.value.length; index++) {
    const input = rowInput(index)
    if (!input) return
    inputs.push(input)
  }
  busy.value = 'save'
  try {
    if (editingId.value) {
      store.afterSave([await updateInventory(editingId.value, inputs[0])])
      return
    }
    const saved = inputs.length > 1 ? await createInventoryBatch(inputs) : [await createInventory(inputs[0])]
    if (fromRecipe && getCurrentPages().length > 1) {
      uni.navigateBack({
        success: () => uni.showToast({ title: '已补录库存', icon: 'success' }),
        fail: () => store.afterSave(saved),
      })
    } else store.afterSave(saved)
  } catch (error) {
    if (!editingId.value && error instanceof ApiError && error.code === 'NETWORK') uncertain.value = true
    notify(error)
    busy.value = ''
  }
}

async function finishOrDelete(action: 'delete' | 'finish') {
  const id = editingId.value
  if (!id || busy.value) return
  busy.value = action
  const name = store.editing?.foodName
  try {
    const result = await uni.showModal(action === 'finish'
      ? { title: '标为已用完？', content: '「' + name + '」的剩余数量将改为 0，保留这条记录。', confirmText: '已用完', confirmColor: '#165b43' }
      : { title: '删除这条库存？', content: '删除「' + name + '」后无法恢复。', confirmText: '删除', confirmColor: '#b44130' })
    if (!result.confirm) {
      busy.value = ''
      return
    }
    if (action === 'finish') {
      store.afterSave([await updateInventory(id, { quantity: 0 })])
    } else {
      await deleteInventory(id)
      uni.showToast({ title: '已删除', icon: 'success' })
      store.afterSave([])
    }
  } catch (error) {
    notify(error)
    busy.value = ''
  }
}
</script>

<template>
  <view class="screen has-dock">
    <view v-for="(row, index) in rows" :id="'draft-' + row.key" :key="row.key" class="card editor">
      <view v-if="rows.length > 1" class="between batch-heading">
        <text class="caption">第 {{ index + 1 }} 种食材</text>
        <button class="remove-row" :disabled="!!busy" @tap="rows.splice(index, 1)">移除</button>
      </view>
      <ItemFields :draft="row.draft" manual :editing="!!editingId" @choose="choosing = index" />
    </view>
    <view v-if="hasEstimate" class="caption help">预计到期日按购买日期和存放方式计算，请以包装标注为准。</view>
    <button v-if="editingId" class="delete" :disabled="!!busy" @tap="finishOrDelete('delete')">删除这条库存</button>
    <view class="dock">
      <view v-if="uncertain" class="caption uncertain">上次保存结果未知，请先核对库存，避免重复入库。</view>
      <view class="actions">
        <button v-if="editingId && store.editing?.status !== 4" class="btn secondary" :disabled="!!busy" :loading="busy === 'finish'" @tap="finishOrDelete('finish')">标为用完</button>
        <button v-else-if="!editingId && rows.length < 100" class="btn secondary" :disabled="!!busy" @tap="appendRow"><uni-icons type="plusempty" size="17" color="#165b43" />再记一种</button>
        <button class="btn primary" :disabled="!!busy" :loading="busy === 'save'" @tap="submit">{{ editingId ? '保存修改' : rows.length > 1 ? '确认入库 ' + rows.length + ' 项' : '确认入库' }}</button>
      </view>
    </view>
    <FoodPicker v-if="choosing !== undefined" allow-custom :initial-name="rows[choosing].draft.foodName" @close="choosing = undefined" @select="choose" @custom="useCustom" />
  </view>
</template>

<style scoped>
.editor + .editor { margin-top: 22rpx; }
.batch-heading { margin: -12rpx 0 10rpx; }
.delete, .remove-row { color: #ae4435; font-size: 26rpx; line-height: 76rpx; }
.delete { margin: 18rpx auto; padding: 0 30rpx; }
.help { padding: 22rpx 12rpx 0; line-height: 1.6; }
.uncertain { margin: 0 auto 16rpx; text-align: center; color: #994a19; }
.actions .secondary { flex: 0 0 252rpx; }
</style>
