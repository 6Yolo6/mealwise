<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import { createRecognitionConfirmation } from '@/api/recognition'
import ItemFields from '@/components/ItemFields.vue'
import FoodPicker from '@/components/FoodPicker.vue'
import { useInventoryStore } from '@/store/inventory'
import type { IFoodItem, IInventoryInput, IItemDraft } from '@/types'
import { makeDraft, selectCustomFood, selectFood, toInput } from '@/utils/food'
import { notify } from '@/utils/request'

const store = useInventoryStore()
const recognition = store.recognition
const rows = ref<{ selected: boolean; confidence?: number; draft: IItemDraft }[]>(recognition?.candidates.map(candidate => ({
  selected: true, confidence: candidate.confidence, draft: { ...makeDraft(candidate), photo: recognition?.photo },
})) || [])
const choosing = ref<number>()
const busy = ref(false)
const selected = computed(() => rows.value.filter(row => row.selected))
const all = computed(() => selected.value.length === rows.value.length)

function toggleAll() {
  const check = !all.value
  rows.value.forEach(row => { row.selected = check })
}

function scrollToRow(index: number) {
  nextTick(() => uni.pageScrollTo({ selector: '#result-' + index, offsetTop: -12, duration: 220 }))
}

function appendRow() {
  if (busy.value || rows.value.length >= 100) return
  rows.value.push({ selected: true, draft: { ...makeDraft(), photo: recognition?.photo } })
  scrollToRow(rows.value.length - 1)
}

function choose(food: IFoodItem) {
  if (choosing.value === undefined) return
  const row = rows.value[choosing.value]
  if (row.draft.foodId !== food.id) row.confidence = undefined
  selectFood(row.draft, food)
  row.selected = true
  choosing.value = undefined
}

function useCustom(name: string) {
  if (choosing.value === undefined) return
  const row = rows.value[choosing.value]
  row.confidence = undefined
  selectCustomFood(row.draft, name)
  row.selected = true
  choosing.value = undefined
}

async function submit() {
  if (!recognition || !selected.value.length || busy.value) return
  const confirmed: IInventoryInput[] = []
  for (const [index, row] of rows.value.entries()) {
    if (!row.selected) continue
    try {
      confirmed.push(toInput(row.draft))
    } catch (error) {
      scrollToRow(index)
      notify(error)
      return
    }
  }
  busy.value = true
  try {
    const { added } = await createRecognitionConfirmation(recognition.logId, confirmed)
    store.afterSave(added)
  } catch (error) {
    notify(error)
    busy.value = false
  }
}
</script>

<template>
  <view class="screen has-dock">
    <template v-if="rows.length">
      <view class="between intro">
        <text class="heading">核对 {{ rows.length }} 项食材</text>
        <button class="link" :disabled="busy" @tap="toggleAll">{{ all ? '取消全选' : '全选' }}</button>
      </view>
      <text class="caption">点名称可更换食材，只保存勾选的项目。</text>
      <view class="stack results">
        <view v-for="(row, index) in rows" :id="'result-' + index" :key="index" class="card" :class="{ skipped: !row.selected }">
          <button v-if="!row.selected" class="row skipped-row" :disabled="busy" @tap="row.selected = true">
            <view class="check" />
            <text class="flex ellipsis">{{ row.draft.foodName || '未命名食材' }}</text>
            <text class="caption">已跳过</text>
          </button>
          <ItemFields v-else :draft="row.draft" :confidence="row.confidence" @choose="choosing = index">
            <button class="row checked" :disabled="busy" :aria-label="'取消选择' + row.draft.foodName" @tap="row.selected = false">
              <view class="check active"><uni-icons type="checkmarkempty" color="#fff" size="16" /></view>
            </button>
          </ItemFields>
        </view>
      </view>
      <button v-if="rows.length < 100" class="btn secondary append" :disabled="busy" @tap="appendRow"><uni-icons type="plusempty" size="18" color="#165b43" />补录遗漏食材</button>
      <view class="dock">
        <view class="actions">
          <text>已选 {{ selected.length }} / {{ rows.length }} 项</text>
          <button class="btn primary" :disabled="!selected.length || busy" :loading="busy" @tap="submit">确认入库</button>
        </view>
      </view>
      <FoodPicker v-if="choosing !== undefined" allow-custom :initial-name="rows[choosing].draft.foodName" @close="choosing = undefined" @select="choose" @custom="useCustom" />
    </template>
    <view v-else class="empty">
      <image class="basket" src="/static/basket.png" />
      <view class="heading">没有待确认的食材</view>
      <text class="caption">选择一种方式继续录入。</text>
      <view class="actions">
        <navigator class="btn secondary" open-type="redirect" url="/pages/inventory/add">手动添加</navigator>
        <navigator class="btn primary" open-type="redirect" url="/pages/inventory/scan">重新拍照</navigator>
      </view>
    </view>
  </view>
</template>

<style scoped>
.intro .link { line-height: 76rpx; }
.results { margin-top: 24rpx; }
.skipped { padding-top: 14rpx; padding-bottom: 14rpx; background: #f2f3ef; color: #647269; }
.skipped-row { width: 100%; gap: 18rpx; text-align: left; }
.checked, .skipped-row { min-height: 76rpx; }
.checked { width: 64rpx; justify-content: center; }
.append { width: 100%; margin-top: 22rpx; }
.dock .actions { gap: 44rpx; }
</style>
