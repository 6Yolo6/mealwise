<script setup lang="ts">
import { ref } from 'vue'
import type { IFoodItem } from '@/types'
import type { IPurchaseInput, IPurchaseItem } from '@/types/purchase'
import { notify } from '@/utils/request'
import FoodPicker from './FoodPicker.vue'
import PurchaseSheet from './PurchaseSheet.vue'

const props = defineProps<{ item?: IPurchaseItem; busy: boolean }>()
const emit = defineEmits<{ close: []; save: [input: IPurchaseInput]; remove: [] }>()
const picking = ref(!props.item)
const foodId = ref(props.item?.foodId)
const name = ref(props.item?.foodName || '')
const quantity = ref(String(props.item?.quantity ?? 1))
const unit = ref(props.item?.unit || '')
const units = ref(props.item?.unitOptions || [])
const estimate = ref(String(props.item?.estPrice ?? ''))
const actual = ref(String(props.item?.actualPrice ?? ''))
const note = ref(props.item?.note || '')

function choose(food: IFoodItem) {
  foodId.value = food.id
  name.value = food.name
  unit.value = food.unitDefault
  units.value = [...new Set([food.unitDefault, ...(food.unitOptions || [])])]
  picking.value = false
}

function save() {
  if (!foodId.value || !units.value.includes(unit.value)) return notify('请先选择食材和单位')
  if (!/^\d{1,8}(\.\d{1,2})?$/.test(quantity.value) || Number(quantity.value) <= 0) {
    return notify('数量须大于 0，最多两位小数')
  }
  if ([estimate.value, actual.value].some(amount => amount && !/^\d{1,6}(\.\d{1,2})?$/.test(amount))) {
    return notify('请填写有效金额，最多两位小数')
  }
  emit('save', {
    foodId: foodId.value, quantity: Number(quantity.value), unit: unit.value,
    estPrice: estimate.value ? Number(estimate.value) : null,
    actualPrice: actual.value ? Number(actual.value) : null, note: note.value.trim(),
  })
}
</script>

<template>
  <FoodPicker v-if="picking" @select="choose" @close="foodId ? picking = false : emit('close')" />
  <PurchaseSheet v-else :title="item ? '编辑采购项' : '添加食材'" :busy="busy" @close="emit('close')">
    <view class="between field">
      <text class="heading flex ellipsis">{{ name }}</text>
      <button v-if="!item" class="link" @tap="picking = true">换食材</button>
    </view>
    <view class="between field">
      <text>采购数量</text>
      <view class="row measurement">
        <input v-model="quantity" type="digit" aria-label="采购数量" placeholder="必填" :maxlength="11" />
        <picker :range="units" :value="units.indexOf(unit)" @change="unit = units[Number($event.detail.value)]">
          <view class="between unit">{{ unit }}<uni-icons type="down" size="14" color="#547062" /></view>
        </picker>
      </view>
    </view>
    <view class="between field">
      <text>预估小计</text>
      <input v-model="estimate" type="digit" placeholder="选填，合计多少元" :maxlength="9" />
    </view>
    <view class="between field">
      <text>实付小计</text>
      <input v-model="actual" type="digit" placeholder="选填，随入库记录" :maxlength="9" />
    </view>
    <view class="between field">
      <text>备注</text>
      <input v-model="note" class="flex" placeholder="如品种、品牌或规格" :maxlength="256" />
    </view>
    <view class="actions">
      <button v-if="item" :disabled="busy" class="btn danger" @tap="emit('remove')">移除</button>
      <button :disabled="busy" :loading="busy" class="btn primary" @tap="save">{{ item ? '保存修改' : '加入清单' }}</button>
    </view>
  </PurchaseSheet>
</template>

<style scoped>
.field { padding: 14rpx 0; border-bottom: 1px solid #ebeee9; }
.field input { text-align: right; width: 310rpx; }
.field .measurement input { width: 170rpx; }
.measurement { gap: 16rpx; }
.unit { padding: 12rpx 18rpx; background: #eef3e9; border-radius: 16rpx; }
.actions { margin-top: 34rpx; }
.actions .danger { flex: .5; }
</style>
