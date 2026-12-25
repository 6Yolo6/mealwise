<script setup lang="ts">
import type { IInventoryItem } from '@/types'
import { expiryText, foodIcon, storageLabels } from '@/utils/food'

defineProps<{ item: IInventoryItem; highlight?: boolean; selectable?: boolean; selected?: boolean }>()
</script>

<template>
  <view class="food row card" :class="{ highlight, soon: item.status === 2, expired: item.status === 3, chosen: selectable && selected }">
    <view v-if="selectable" class="check pick-box" :class="{ active: selected }">
      <uni-icons v-if="selected" type="checkmarkempty" size="15" color="#fff" />
    </view>
    <view class="food-image"><image :src="item.photo || foodIcon(item.category)" mode="aspectFill" /></view>
    <view class="flex">
      <view class="ellipsis name">{{ item.foodName }}</view>
      <view class="caption ellipsis">{{ item.category }} · {{ storageLabels[item.storageType] }}</view>
    </view>
    <view class="amount">
      <view class="qty">{{ Number(item.quantity) }} {{ item.unit }}</view>
      <text class="badge" :class="{ warn: item.status === 2, expired: item.status === 3, muted: !item.expireDate || item.status === 4 }">{{ expiryText(item) }}</text>
    </view>
    <uni-icons v-if="!selectable" type="right" size="16" color="#97a69b" />
  </view>
</template>

<style scoped>
.food { position: relative; padding: 24rpx; border-radius: 26rpx; overflow: hidden; }
.food.soon { border-color: #f2d4a5; border-left: 8rpx solid #e08b26; }
.food.expired { border-color: #f4c7b9; border-left: 8rpx solid #c94a38; }
.food.highlight { border-color: #69a471; background: #eef9e3; box-shadow: 0 0 0 3rpx #cee6b9; }
.food.chosen { border-color: #145a43; background: #f1f8f3; }
.pick-box { margin-right: 18rpx; flex-shrink: 0; }
.name { font-weight: 650; font-size: 30rpx; margin-bottom: 6rpx; color: #182f26; }
.qty { font-weight: 700; font-size: 30rpx; margin-bottom: 6rpx; color: #182f26; font-variant-numeric: tabular-nums; }
.amount { text-align: right; margin: 0 12rpx 0 16rpx; }
</style>
