<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import { getFoodItem, getFoodItems } from '@/api/food'
import type { IFoodItem, IItemDraft } from '@/types'
import { selectFood, storageLabels, today } from '@/utils/food'
import { notify } from '@/utils/request'

const props = defineProps<{ draft: IItemDraft; manual?: boolean; confidence?: number; editing?: boolean }>()
const emit = defineEmits<{ choose: [] }>()
const more = ref(Boolean(props.draft.purchasePrice || props.draft.note || props.draft.purchaseDate !== today()))
const suggestions = ref<IFoodItem[]>([])
const canDecrease = computed(() => {
  const quantity = Number(props.draft.quantity)
  return props.editing ? quantity >= 1 : quantity > 1
})
let suggestionTimer: ReturnType<typeof setTimeout>
let searchId = 0
const units = computed(() => {
  const { food, unit } = props.draft
  const options = food?.unitOptions?.length ? food.unitOptions : ['个', '克', '斤', '千克', '份', '盒', '袋', '包', '瓶', '罐', '毫升', '升', '片', '块', '根', '把', '颗', '棵', '头', '只', '条']
  return [...new Set([unit, food?.unitDefault || '', ...options].filter(Boolean))]
})
const estimated = computed(() => {
  const { food, storageType, purchaseDate } = props.draft
  if (!food) return ''
  const days = { fresh: food.shelfDays, fridge: food.fridgeDays, freeze: food.freezeDays }[storageType]
  if (days == null) return ''
  const date = new Date(Date.parse(purchaseDate) + days * 86400000)
  return date.toISOString().slice(0, 10)
})

function adjust(step: number) {
  const value = Number(props.draft.quantity)
  const next = Math.round((value + step) * 100) / 100
  if (Number.isFinite(next) && next >= (props.editing ? 0 : 0.01) && next < 100000000) {
    props.draft.quantity = String(next)
  }
}

function clearSuggestions() {
  searchId++
  clearTimeout(suggestionTimer)
  suggestions.value = []
}

function suggest(event: Event) {
  clearSuggestions()
  const keyword = (event as CustomEvent<{ value: string }>).detail.value.trim()
  if (!keyword) return
  const current = searchId
  suggestionTimer = setTimeout(async () => {
    try {
      const result = await getFoodItems({ keyword, page: 1, size: 3 })
      if (current === searchId && !props.draft.foodId) suggestions.value = result.records
    } catch {
      if (current === searchId) suggestions.value = []
    }
  }, 240)
}

onUnmounted(clearSuggestions)
watch(() => props.draft.foodId, async id => {
  clearSuggestions()
  const { draft } = props
  if (!id || draft.food) return
  try {
    const food = await getFoodItem(id)
    if (draft.foodId !== id) return
    draft.food = food
    draft.foodName = food.name
    draft.unit ||= food.unitDefault
  } catch (error) {
    if (draft.foodId === id) notify(error)
  }
}, { immediate: true })
</script>

<template>
  <view>
    <view class="row name-row">
      <slot />
      <input v-if="!draft.foodId" v-model="draft.foodName" class="flex custom-name" :maxlength="64" aria-label="食材名称" placeholder="输入食材名称" @input="suggest" />
      <button v-else class="row flex choose" @tap="emit('choose')">
        <text class="heading ellipsis">{{ draft.foodName || '选择食材' }}</text>
        <uni-icons type="compose" size="19" color="#165b43" />
      </button>
      <button v-if="!draft.foodId" class="link choose" @tap="emit('choose')">从词典选</button>
      <text v-else-if="confidence != null" class="badge" :class="{ warn: confidence < 0.8 }">{{ confidence < 0.8 ? '请核对' : '匹配' }} {{ Math.round(confidence * 100) }}%</text>
      <text v-else-if="draft.food" class="badge">{{ draft.food.category }}</text>
    </view>
    <view v-if="!draft.foodId && suggestions.length" class="row suggestions">
      <text class="caption">词典</text>
      <button v-for="food in suggestions" :key="food.id" class="suggestion ellipsis" @tap="selectFood(draft, food)">{{ food.name }}</button>
    </view>
    <view v-if="draft.photo" class="between field">
      <image class="thumbnail" :src="draft.photo" mode="aspectFill" />
      <button class="link" @tap="draft.photo = ''">移除照片</button>
    </view>
    <view class="between field">
      <text>{{ editing ? '剩余' : '数量' }}</text>
      <view class="row measurements">
        <view class="row stepper">
          <button aria-label="减少数量" :disabled="!canDecrease" @tap="adjust(-1)"><uni-icons type="minus" size="18" color="#165b43" /></button>
          <input v-model="draft.quantity" class="quantity" aria-label="数量" type="digit" placeholder="必填" :maxlength="11" @focus="clearSuggestions" />
          <button aria-label="增加数量" @tap="adjust(1)"><uni-icons type="plusempty" size="19" color="#165b43" /></button>
        </view>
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
    <view class="between field">
      <text>到期日</text>
      <view class="row">
        <picker mode="date" :value="draft.expireDate || estimated || today()" @change="draft.expireDate = $event.detail.value">
          <view class="row date" :class="{ caption: !draft.expireDate }">{{ draft.expireDate || (estimated ? '预计 ' + estimated : '选填日期') }} <uni-icons type="calendar" color="#668879" size="19" /></view>
        </picker>
        <button v-if="draft.expireDate" class="clear" aria-label="清除到期日" @tap="draft.expireDate = ''"><uni-icons type="clear" size="18" color="#8a988d" /></button>
      </view>
    </view>
    <button v-if="manual" class="between extra-toggle field" @tap="more = !more">
      <text>{{ more ? '收起购买信息' : '购买日期、价格和备注' }}</text>
      <uni-icons :type="more ? 'up' : 'down'" size="16" color="#66786d" />
    </button>
    <template v-if="manual && more">
      <view class="between field">
        <text>购买日期</text>
        <picker mode="date" :value="draft.purchaseDate" :end="today()" @change="draft.purchaseDate = $event.detail.value">
          <view class="row date">{{ draft.purchaseDate }} <uni-icons type="calendar" color="#668879" size="19" /></view>
        </picker>
      </view>
      <view class="between field">
        <text>购买价格</text>
        <input v-model="draft.purchasePrice" class="price" type="digit" :maxlength="9" placeholder="选填，单位为元" />
      </view>
      <view class="field">
        <text>备注</text>
        <textarea v-model="draft.note" :maxlength="256" :cursor-spacing="72" placeholder="选填，如存放位置、开封日期" />
      </view>
    </template>
  </view>
</template>

<style scoped>
.name-row { gap: 16rpx; margin-bottom: 18rpx; }
.custom-name { min-width: 0; height: 84rpx; padding: 0 20rpx; border-radius: 18rpx; background: #f7f7f3; font-size: 30rpx; }
.suggestions { gap: 12rpx; margin: 0 0 18rpx; }
.suggestions .caption { flex-shrink: 0; }
.suggestion { max-width: 27%; padding: 12rpx 16rpx; border-radius: 14rpx; color: #165b43; background: #eaf4ef; font-size: 25rpx; }
.thumbnail { width: 116rpx; height: 116rpx; border-radius: 18rpx; }
.choose { gap: 12rpx; min-height: 76rpx; text-align: left; white-space: nowrap; }
.field { border-top: 1px solid #edeee9; padding: 16rpx 0; }
.field:last-child { padding-bottom: 0; }
.measurements { gap: 12rpx; }
.stepper, .unit, textarea { border: 1px solid #e5e8e2; border-radius: 18rpx; background: #f8f9f6; }
.stepper button { height: 78rpx; width: 76rpx; display: flex; align-items: center; justify-content: center; }
.quantity { width: 148rpx; height: 78rpx; font-size: 31rpx; font-weight: 600; text-align: center; }
.unit { min-width: 136rpx; height: 82rpx; padding: 0 16rpx; gap: 6rpx; }
.storage { padding: 6rpx; background: #f2f3ee; border-radius: 19rpx; }
.storage button { border-radius: 14rpx; padding: 14rpx 28rpx; font-size: 27rpx; }
.storage .selected { color: white; background: #165b43; font-weight: 600; }
.date { gap: 16rpx; min-height: 68rpx; }
.extra-toggle { width: 100%; color: #627266; font-size: 26rpx; min-height: 76rpx; text-align: left; }
.price { text-align: right; }
.clear { padding-left: 20rpx; line-height: 68rpx; }
textarea { width: 100%; height: 136rpx; padding: 18rpx; margin-top: 16rpx; font-size: 28rpx; }
</style>
