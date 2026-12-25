<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { getFoodItem } from '@/api/food'
import type { IItemDraft } from '@/types'
import { storageLabels, today } from '@/utils/food'
import { notify } from '@/utils/request'

const props = defineProps<{ draft: IItemDraft; manual?: boolean; confidence?: number }>()
const emit = defineEmits<{ choose: [] }>()
const units = computed(() => {
  const { food, unit } = props.draft
  const options = food?.unitOptions?.length ? food.unitOptions : ['克', '个', '斤', '毫升', '升', '片', '块', '根', '把', '袋', '瓶', '盒', '颗', '头', '只']
  return [...new Set([unit, food?.unitDefault || '', ...options].filter(Boolean))]
})
const estimated = computed(() => {
  const { food, storageType, purchaseDate } = props.draft
  if (!food) return '请选择日期（可选）'
  const days = { fresh: food.shelfDays, fridge: food.fridgeDays, freeze: food.freezeDays }[storageType]
  if (days == null) return '请选择日期（可选）'
  const date = new Date(Date.parse(purchaseDate) + days * 86400000)
  return `预计 ${date.toISOString().slice(0, 10)}`
})

onMounted(async () => {
  const { draft } = props
  const id = draft.foodId
  if (!id || draft.food) return
  try {
    const food = await getFoodItem(id)
    if (draft.foodId !== id) return
    draft.food = food
    draft.foodName = food.name
    draft.unit ||= food.unitDefault
  } catch (error) {
    notify(error)
  }
})
</script>

<template>
  <view>
    <view class="row name-row">
      <slot />
      <input v-if="!draft.foodId" v-model="draft.foodName" class="flex custom-name" :maxlength="64" placeholder="直接输入食材名称" />
      <button v-else class="row flex choose" @tap="emit('choose')">
        <text class="heading ellipsis">{{ draft.foodName || '选择食材' }}</text>
        <uni-icons type="compose" size="19" color="#116549" />
      </button>
      <button v-if="!draft.foodId" class="link choose" @tap="emit('choose')">从词典选</button>
      <text v-else-if="confidence != null" class="caption">置信度 {{ Math.round(confidence * 100) }}%</text>
      <text v-else-if="draft.food" class="badge">{{ draft.food.category }}</text>
    </view>
    <view v-if="draft.photo" class="between field">
      <image class="thumbnail" :src="draft.photo" mode="aspectFill" />
      <button class="link" @tap="draft.photo = ''">移除照片</button>
    </view>
    <view class="between field">
      <text>数量</text>
      <view class="row measurements">
        <input v-model="draft.quantity" class="quantity" type="digit" placeholder="请输入数量" :maxlength="11" />
        <picker :range="units" :value="units.indexOf(draft.unit)" @change="draft.unit = units[Number($event.detail.value)]">
          <view class="between unit">{{ draft.unit || '单位' }} <uni-icons type="down" size="14" color="#768978" /></view>
        </picker>
      </view>
    </view>
    <view class="between field">
      <text>存放方式</text>
      <view class="row storage">
        <button v-for="(label, value) in storageLabels" :key="value" :class="{ selected: draft.storageType === value }" @tap="draft.storageType = value">{{ label }}</button>
      </view>
    </view>
    <view v-if="manual" class="between field">
      <text>购买日期</text>
      <picker mode="date" :value="draft.purchaseDate" :end="today()" @change="draft.purchaseDate = $event.detail.value">
        <view class="row date">{{ draft.purchaseDate }} <uni-icons type="calendar" color="#668879" size="20" /></view>
      </picker>
    </view>
    <view class="between field">
      <text>到期日期</text>
      <view class="row">
        <picker mode="date" :value="draft.expireDate || today()" @change="draft.expireDate = $event.detail.value">
          <view class="row date" :class="{ caption: !draft.expireDate }">{{ draft.expireDate || estimated }} <uni-icons type="calendar" color="#668879" size="20" /></view>
        </picker>
        <button v-if="draft.expireDate" class="clear" aria-label="清除到期日" @tap="draft.expireDate = ''"><uni-icons type="clear" size="18" color="#8a988d" /></button>
      </view>
    </view>
    <template v-if="manual">
      <view class="between field">
        <text>购买价格</text>
        <input v-model="draft.purchasePrice" class="price" type="digit" :maxlength="9" placeholder="选填，单位为元" />
      </view>
      <view class="field">
        <text>备注</text>
        <textarea v-model="draft.note" :maxlength="256" placeholder="选填，如存放位置、开封日期" />
      </view>
    </template>
  </view>
</template>

<style scoped>
.name-row { gap: 14rpx; margin-bottom: 22rpx; }
.custom-name { min-width: 0; height: 76rpx; padding: 0 16rpx; border-radius: 16rpx; background: #f5f7f3; }
.thumbnail { width: 116rpx; height: 116rpx; border-radius: 18rpx; }
.choose { gap: 12rpx; min-height: 60rpx; text-align: left; }
.field { border-top: 1px solid #eff1ec; padding: 20rpx 0; }
.field:last-child { padding-bottom: 0; }
.measurements { gap: 14rpx; }
.quantity, .unit, textarea { border: 1px solid #e3e9e0; border-radius: 16rpx; background: #f8f9f5; padding: 0 18rpx; }
.quantity { width: 208rpx; text-align: right; }
.unit { width: 144rpx; height: 68rpx; gap: 6rpx; }
.storage { padding: 6rpx; background: #f1f3ee; border-radius: 19rpx; }
.storage button { border-radius: 14rpx; padding: 10rpx 24rpx; font-size: 26rpx; }
.storage .selected { color: white; background: #116549; font-weight: 600; }
.date { gap: 16rpx; min-height: 58rpx; }
.price { text-align: right; }
.clear { padding-left: 18rpx; }
textarea { width: 100%; height: 136rpx; padding: 18rpx; margin-top: 16rpx; font-size: 28rpx; }
</style>
