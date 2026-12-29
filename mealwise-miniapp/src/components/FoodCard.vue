<script setup lang="ts">
import type { IInventoryItem } from '@/types'
import { expiryText, foodIcon, storageLabels } from '@/utils/food'

defineProps<{ item: IInventoryItem; highlight?: boolean; selectable?: boolean; selected?: boolean }>()
</script>

<template>
  <view class="food row card" :class="{ highlight, used: item.status === 4, chosen: selectable && selected }">
    <view v-if="selectable" class="check pick-box" :class="{ active: selected }">
      <uni-icons v-if="selected" type="checkmarkempty" size="15" color="#fff" />
    </view>
    <view class="food-image"><image :class="{ photo: item.photo }" :src="item.photo || foodIcon(item.category)" mode="aspectFill" /></view>
    <view class="flex">
      <view class="ellipsis name">{{ item.foodName }}</view>
      <view class="caption ellipsis">{{ storageLabels[item.storageType] }} · {{ item.purchaseDate ? item.purchaseDate.slice(5).replace('-', '/') + ' 购入' : item.category }}</view>
    </view>
    <view class="amount">
      <view class="qty ellipsis">{{ Number(item.quantity) }} {{ item.unit }}</view>
      <text class="badge" :class="{ warn: item.status === 2, expired: item.status === 3, muted: !item.expireDate || item.status === 4 }">{{ expiryText(item) }}</text>
    </view>
    <uni-icons v-if="!selectable" type="right" size="16" color="#97a69b" />
  </view>
</template>

<style scoped>
.food { padding: 22rpx; overflow: hidden; }
.food-image { flex-shrink: 0; overflow: hidden; }
.food-image .photo { width: 100%; height: 100%; }
.food.used .name, .food.used .qty { color: #727e76; }
.food.highlight, .food.chosen { border-color: #65a78d; background: #eef8f2; }
.pick-box { margin-right: 18rpx; flex-shrink: 0; }
.name { font-weight: 650; font-size: 30rpx; margin-bottom: 6rpx; color: #182f26; }
.qty { font-weight: 700; font-size: 30rpx; margin-bottom: 6rpx; color: #182f26; font-variant-numeric: tabular-nums; }
.amount { max-width: 41%; text-align: right; margin: 0 10rpx 0 14rpx; }
.amount .badge { white-space: nowrap; }
</style>
