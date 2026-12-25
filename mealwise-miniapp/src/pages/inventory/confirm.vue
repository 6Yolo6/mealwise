<script setup lang="ts">
import { computed, ref } from 'vue'
import { createRecognitionConfirmation } from '@/api/recognition'
import ItemFields from '@/components/ItemFields.vue'
import FoodPicker from '@/components/FoodPicker.vue'
import { useInventoryStore } from '@/store/inventory'
import type { IFoodItem } from '@/types'
import { makeDraft, selectFood, toInput } from '@/utils/food'
import { notify } from '@/utils/request'

const store = useInventoryStore()
const recognition = store.recognition
const rows = ref(recognition?.candidates.map(candidate => ({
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

function choose(food: IFoodItem) {
  if (choosing.value === undefined) return
  const row = rows.value[choosing.value]
  selectFood(row.draft, food)
  row.selected = true
  choosing.value = undefined
}

function useCustom(name: string) {
  if (choosing.value === undefined) return
  const row = rows.value[choosing.value]
  row.draft.foodId = null
  row.draft.food = undefined
  row.draft.foodName = name
  row.selected = true
  choosing.value = undefined
}

async function submit() {
  if (!recognition || !selected.value.length || busy.value) return
  busy.value = true
  try {
    const confirmed = selected.value.map(row => toInput(row.draft))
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
        <text class="heading">识别到 {{ rows.length }} 项食材</text>
        <button class="link" @tap="toggleAll">{{ all ? '取消全选' : '全选' }}</button>
      </view>
      <text class="caption">核对数量和单位，点名称可以更换食材。</text>
      <view class="stack results">
        <view v-for="(row, index) in rows" :key="index" class="card" :class="{ skipped: !row.selected }">
          <ItemFields :draft="row.draft" :confidence="row.confidence" @choose="choosing = index">
            <button class="check" :class="{ active: row.selected }" :aria-label="`选择${row.draft.foodName}`" @tap="row.selected = !row.selected">
              <uni-icons v-if="row.selected" type="checkmarkempty" color="#fff" size="16" />
            </button>
          </ItemFields>
        </view>
      </view>
      <view class="dock">
        <view class="actions">
          <text>已选 {{ selected.length }} / {{ rows.length }} 项</text>
          <button class="btn primary" :disabled="!selected.length || busy" :loading="busy" @tap="submit">确认入库</button>
        </view>
      </view>
      <FoodPicker v-if="choosing !== undefined" allow-custom @close="choosing = undefined" @select="choose" @custom="useCustom" />
    </template>
    <view v-else class="empty">
      <image class="basket" src="/static/basket.png" />
      <view class="heading">没有待确认的食材</view>
      <text class="caption">可以重新拍照，或从库存页手动添加。</text>
      <navigator class="btn primary" open-type="redirect" url="/pages/inventory/scan">重新拍照</navigator>
    </view>
  </view>
</template>

<style scoped>
.intro { margin: 12rpx 0; }
.results { margin-top: 28rpx; }
.skipped { background: #f3f4f0; color: #79867c; }
.actions { gap: 48rpx; }
</style>
