<script setup lang="ts">
import { plusDays } from '@/api/kitchen'
import type { StorageType } from '@/types'
import type { ILeftoverInput } from '@/types/kitchen'
import { storageLabels, today } from '@/utils/food'

const props = defineProps<{ draft: ILeftoverInput; disabled: boolean }>()
let pickedDate = false

function selectStorage(storage: StorageType) {
  props.draft.storageType = storage
  if (!pickedDate) props.draft.expireDate = storage === 'fresh' ? today() : plusDays(today(), 1)
}

function changeDate(value: string) {
  pickedDate = true
  props.draft.expireDate = value
}
</script>

<template>
  <view>
    <view class="form-row between">
      <text>剩菜名称</text>
      <input v-model="draft.description" :disabled="disabled" :maxlength="256" placeholder="例如番茄炒蛋" :cursor-spacing="32" />
    </view>
    <view class="form-row between">
      <text>剩余份量</text>
      <input v-model="draft.quantityDesc" :disabled="disabled" :maxlength="64" placeholder="选填，例如半碗" :cursor-spacing="32" />
    </view>
    <view class="form-row between">
      <text>保存方式</text>
      <view class="storage row">
        <button v-for="(label, value) in storageLabels" :key="value" :class="{ selected: draft.storageType === value }" :disabled="disabled" @tap="selectStorage(value)">{{ label }}</button>
      </view>
    </view>
    <view class="form-row between">
      <text>预计吃完</text>
      <picker mode="date" :value="draft.expireDate" :start="today()" :end="plusDays(today(), 30)" :disabled="disabled" @change="changeDate($event.detail.value)">
        <view class="row date link">{{ draft.expireDate }}<uni-icons type="calendar" size="18" color="#165b43" /></view>
      </picker>
    </view>
  </view>
</template>

<style scoped>
.form-row { min-height: 98rpx; padding: 12rpx 0; border-bottom: 1px solid #edf0e9; font-size: 27rpx; }
.form-row input { flex: 1; min-width: 0; height: 74rpx; background: #f5f6f2; border-radius: 14rpx; padding: 0 16rpx; text-align: right; }
.storage { padding: 6rpx; border-radius: 18rpx; background: #f0f3ed; }
.storage button { padding: 12rpx 22rpx; font-size: 25rpx; border-radius: 14rpx; }
.storage .selected { color: white; background: #165b43; }
.date { gap: 12rpx; min-height: 66rpx; }
</style>
