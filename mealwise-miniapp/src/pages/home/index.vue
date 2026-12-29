<script setup lang="ts">
import { computed, ref } from 'vue'
import { onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import { getInventoryOverview, type InventoryOverview } from '@/api/inventory'
import { listLeftovers, listPlans, mealLabels, recipeCover } from '@/api/kitchen'
import { getPurchaseLists, openPurchaseList } from '@/api/purchase'
import { getRecommendations } from '@/api/recommend'
import VoiceEntrySheet from '@/components/VoiceEntrySheet.vue'
import { useInventoryStore } from '@/store/inventory'
import type { IRecipeSuggestion } from '@/types'
import type { ILeftover, IMealPlan } from '@/types/kitchen'
import type { IPurchaseList } from '@/types/purchase'
import { expiryText, foodIcon, storageLabels, today } from '@/utils/food'
import { mealSlot, openCooking } from '../recipe/kitchen'
import { openRecommendations } from '../recommend/navigation'

const store = useInventoryStore()
const date = ref('')
const slot = ref(mealSlot())
const inventory = ref<InventoryOverview>()
const plan = ref<IMealPlan>()
const leftovers = ref<ILeftover[]>([])
const shopping = ref<IPurchaseList>()
const suggestions = ref<IRecipeSuggestion[]>([])
const index = ref(0)
const loading = ref(true)
const error = ref('')
const partial = ref('')
const voiceOpen = ref(false)
let version = 0

const choice = computed(() => suggestions.value[index.value])
const pending = computed(() => shopping.value?.items.filter(item => !item.isChecked) || [])
const dateText = computed(() => {
  const day = new Date(date.value + 'T00:00:00Z')
  return (day.getUTCMonth() + 1) + ' 月 ' + day.getUTCDate() + ' 日  ·  周' + '日一二三四五六'[day.getUTCDay()]
})
const feature = computed(() => {
  const meal = plan.value
  const recipe = choice.value
  if (meal) {
    const cooking = meal.status === 'cooking'
    return {
      label: '今日' + mealLabels[meal.mealSlot], name: meal.recipeName,
      image: recipeCover(meal.recipeId, meal.coverImg), time: meal.cookingTime,
      detail: meal.servings + ' 人份 · ' + (cooking ? '烹饪中' : '已加入餐单'),
      action: cooking ? '继续烹饪' : '查看用料',
    }
  }
  if (recipe) {
    const missing = recipe.missingItems.map(item => item.foodName + ' ' + item.quantity + item.unit)
    const priority = recipe.matchReasonTags.find(tag => tag.startsWith('消耗临期'))
    return {
      label: mealLabels[slot.value] + '推荐', name: recipe.recipeName,
      image: recipeCover(recipe.recipeId, recipe.coverImg), time: recipe.cookingTime,
      detail: missing.length ? '还差 ' + missing.join('、') : priority ? '优先用掉' + priority.slice(4) : '食材已备齐，可以直接做',
      action: missing.length ? '查看缺料' : '查看做法',
    }
  }
  const empty = inventory.value?.available === 0
  return {
    label: mealLabels[slot.value] + '灵感', name: empty ? '记下冰箱里的食材' : '这顿想吃什么？',
    image: '/static/recipes/cover.webp', time: null,
    detail: empty ? '添加食材后，就能按库存选菜' : '按菜谱看看家里还缺什么',
    action: empty ? '添加食材' : '浏览菜谱',
  }
})

async function load() {
  const attempt = ++version
  date.value = today()
  slot.value = mealSlot()
  loading.value = true
  error.value = ''
  partial.value = ''
  const results = await Promise.allSettled([
    getInventoryOverview(), listPlans(date.value, date.value), getRecommendations(slot.value, 5),
    listLeftovers('active'), getPurchaseLists(),
  ])
  if (attempt !== version) return
  loading.value = false
  uni.stopPullDownRefresh()
  const [overview, scheduled, recipes, dishes, purchases] = results
  if (overview.status === 'rejected' && results.every(result => result.status === 'rejected')) {
    error.value = overview.reason instanceof Error ? overview.reason.message : '请稍后重试'
    return
  }
  inventory.value = overview.status === 'fulfilled' ? overview.value : undefined
  const missing = ['库存', '餐单', '推荐', '剩菜', '采购'].filter((_, position) => results[position].status === 'rejected')
  if (missing.length) partial.value = missing.join('、') + '暂时无法加载'
  const plans = scheduled.status === 'fulfilled' ? scheduled.value : []
  plan.value = plans.find(row => row.status === 'cooking')
    || plans.find(row => row.status === 'planned' && row.mealSlot === slot.value)
    || plans.find(row => row.status === 'planned')
  suggestions.value = recipes.status === 'fulfilled' ? recipes.value : []
  index.value = 0
  leftovers.value = dishes.status === 'fulfilled' ? dishes.value : []
  const lists = purchases.status === 'fulfilled' ? purchases.value.filter(row => row.items.length) : []
  shopping.value = lists.find(row => row.items.every(item => item.isChecked)) || lists[0]
}

function openFeature() {
  const meal = plan.value
  if (meal?.status === 'cooking') return openCooking(meal.id)
  if (meal || choice.value) {
    const params = meal ? meal.recipeId + '&planId=' + meal.id + '&slot=' + meal.mealSlot
      : choice.value.recipeId + '&slot=' + slot.value
    uni.navigateTo({ url: '/pages/recipe/detail?id=' + params })
  } else if (inventory.value?.available === 0) uni.navigateTo({ url: '/pages/inventory/add' })
  else openRecommendations('catalog')
}

onShow(load)
onPullDownRefresh(load)
</script>

<template>
  <view class="screen kitchen">
    <view class="between welcome">
      <view>
        <text class="title">我的厨房</text>
        <text class="day">{{ dateText }}</text>
      </view>
      <navigator class="row week" url="/pages/plan/week"><uni-icons type="calendar" size="19" color="#165b43" />本周餐单</navigator>
    </view>
    <view v-if="error" class="between card load-error">
      <view class="flex"><view class="heading">暂时无法读取厨房数据</view><text class="caption">{{ error }}</text></view>
      <button class="btn secondary small" @tap="load">重新加载</button>
    </view>
    <button v-else-if="partial" class="between partial" @tap="load"><text>{{ partial }}</text><text class="link">重新加载</text></button>
    <view class="layout">
      <view class="today">
        <view v-if="!inventory && loading" class="hero skeleton">正在查看今天的餐单…</view>
        <view v-else-if="!error" class="hero">
          <image class="cover" :src="feature.image" mode="aspectFill" />
          <view class="shade-photo" />
          <button class="feature" @tap="openFeature">
            <view class="row meal-info">
              <text>{{ feature.label }}</text>
              <template v-if="feature.time"><view class="dot" /><uni-icons type="clock" color="#ffffff" size="15" />{{ feature.time }} 分钟</template>
            </view>
            <view class="dish-name ellipsis">{{ feature.name }}</view>
            <view class="dish-detail ellipsis">{{ feature.detail }}</view>
            <view class="row feature-link">{{ feature.action }}<uni-icons type="arrow-right" size="16" color="#143f30" /></view>
          </button>
          <button v-if="!plan && suggestions.length > 1" class="row shuffle" @tap="index = (index + 1) % suggestions.length">
            <uni-icons type="loop" size="16" color="#fff" />换一道
          </button>
        </view>
        <view class="shortcuts">
          <navigator class="shortcut" url="/pages/inventory/scan">
            <view class="shortcut-icon camera"><uni-icons type="camera-filled" size="25" color="#165b43" /></view>拍照入库
          </navigator>
          <button class="shortcut voice-cta" @tap="voiceOpen = true">
            <view class="shortcut-icon mic"><uni-icons type="mic-filled" size="24" color="#b6521c" /></view>语音录入
          </button>
          <navigator class="shortcut" url="/pages/inventory/add">
            <view class="shortcut-icon pen"><uni-icons type="compose" size="24" color="#18665e" /></view>手动入库
          </navigator>
          <navigator class="shortcut" url="/pages/leftover/list">
            <view class="shortcut-icon saved">
              <uni-icons type="flag-filled" size="22" color="#93621f" />
              <text v-if="!error && leftovers.length" class="counter">{{ leftovers.length }}</text>
            </view>剩菜追踪
          </navigator>
        </view>
        <navigator v-if="!error && leftovers.length" class="between next leftover" url="/pages/leftover/list">
          <uni-icons type="flag" size="21" color="#945215" />
          <view class="flex"><view class="next-title ellipsis">{{ leftovers[0].description }}</view><view class="caption ellipsis">{{ leftovers[0].expireDate < date ? '已过期，请处理' : '保存至 ' + leftovers[0].expireDate }} · 共 {{ leftovers.length }} 条剩菜</view></view>
          <uni-icons type="right" size="16" color="#945215" />
        </navigator>
      </view>
      <view v-if="inventory && !error" class="fridge card">
        <view class="between section">
          <text class="heading">冰箱里的食材</text>
          <button class="row link" @tap="store.showList()">全部库存<uni-icons type="right" size="15" color="#165b43" /></button>
        </view>
        <view class="stats row">
          <button class="metric flex" @tap="store.showList(5)"><view class="count">{{ inventory.available }}</view>可用食材</button>
          <button class="metric flex" @tap="store.showList(2)"><view class="count" :class="{ soon: inventory.expiring }">{{ inventory.expiring }}</view>两天内到期</button>
          <button class="metric flex" @tap="store.showList(3)"><view class="count" :class="{ expired: inventory.expired }">{{ inventory.expired }}</view>已过期</button>
        </view>
        <view v-if="inventory.items.length" class="between subhead">
          <text>{{ inventory.expiring ? '按到期日排序' : '可用食材' }}</text>
          <button v-if="inventory.expiring" class="row link" @tap="openRecommendations('expiring')">用临期食材做菜<uni-icons type="right" color="#165b43" size="14" /></button>
          <text v-else class="caption">按到期日排序</text>
        </view>
        <button v-for="item in inventory.items" :key="item.id" class="row food-row" @tap="store.edit(item)">
          <view class="food-thumb"><image :src="item.photo || foodIcon(item.category)" :class="{ photo: item.photo }" mode="aspectFill" /></view>
          <view class="flex"><view class="next-title ellipsis">{{ item.foodName }}</view><text class="caption">{{ item.quantity }} {{ item.unit }} · {{ storageLabels[item.storageType] }}</text></view>
          <text class="expire" :class="{ urgent: item.status === 2 }">{{ expiryText(item) }}</text>
          <uni-icons type="right" color="#8a9b90" size="15" />
        </button>
        <view v-if="!inventory.available" class="between start-stock">
          <text class="caption">{{ inventory.expired ? '还有过期食材待处理' : '入库后，在这里查看到期日' }}</text>
          <button v-if="inventory.expired" class="link" @tap="store.showList(3)">查看过期食材</button>
          <navigator v-else class="link" url="/pages/inventory/add">手动添加</navigator>
        </view>
      </view>
      <view class="extras">
        <button v-if="shopping && !error" class="card between next" @tap="openPurchaseList(shopping.id)">
          <view class="next-icon"><uni-icons type="cart" size="22" color="#165b43" /></view>
          <view class="flex"><view class="next-title ellipsis">{{ shopping.title }}</view><view class="caption ellipsis">{{ pending.length ? pending.map(item => item.foodName).join('、') : '全部买齐，确认后记入冰箱' }}</view></view>
          <text class="link">{{ pending.length ? '待买 ' + pending.length + ' 项' : '去入库' }}</text><uni-icons type="right" size="16" color="#165b43" />
        </button>
        <view class="between more">
          <button class="row link" @tap="openRecommendations('catalog')"><uni-icons type="list" size="18" color="#165b43" />全部菜谱</button>
          <navigator class="row link" url="/pages/profile/family"><uni-icons type="staff" size="18" color="#165b43" />家庭冰箱</navigator>
        </view>
      </view>
    </view>
    <VoiceEntrySheet v-if="voiceOpen" @close="voiceOpen = false" />
  </view>
</template>

<style scoped>
.welcome { margin: 12rpx 2rpx 30rpx; }
.partial, .load-error { width: 100%; margin-bottom: 22rpx; text-align: left; }
.partial { padding: 18rpx 24rpx; background: #fff1dc; border-radius: 20rpx; color: #854819; font-size: 25rpx; }
.partial .link, .load-error .btn { flex-shrink: 0; }
.day { display: block; margin-top: 6rpx; color: #62766a; font-size: 25rpx; }
.week { min-height: 76rpx; padding: 0 22rpx; border-radius: 22rpx; background: #fff; border: 1px solid #dfe7dc; color: #165b43; gap: 10rpx; font-weight: 600; font-size: 26rpx; }
.layout { display: grid; gap: 22rpx; grid-template-columns: minmax(0, 1fr); }
.hero { position: relative; overflow: hidden; border-radius: 34rpx; color: #fff; background: #173d30; }
.skeleton { display: flex; align-items: center; height: 364rpx; padding: 34rpx; background: #e6ede5; color: #4b6656; }
.cover, .shade-photo { position: absolute; inset: 0; width: 100%; height: 100%; }
.shade-photo { background: linear-gradient(90deg, rgba(11,33,24,.88), rgba(11,32,23,.68) 34%, rgba(11,31,20,.08) 82%); }
.feature { position: relative; width: 100%; text-align: left; color: #fff; white-space: normal; padding: 36rpx; }
.meal-info { gap: 8rpx; font-size: 25rpx; font-weight: 500; }
.dot { width: 6rpx; height: 6rpx; border-radius: 50%; background: #ffffffc9; margin: 0 8rpx; }
.dish-name { margin-top: 16rpx; font-size: 47rpx; font-weight: 700; line-height: 1.3; letter-spacing: -1rpx; }
.dish-detail { font-size: 26rpx; margin-top: 8rpx; max-width: 90%; text-shadow: 0 1px 5px #162b1d; }
.feature-link, .shuffle { gap: 10rpx; min-height: max(40px, 78rpx); padding: 0 24rpx; border-radius: 20rpx; font-weight: 600; }
.feature-link { display: inline-flex; margin-top: 36rpx; color: #143f30; font-size: 27rpx; background: #f1f9c4; }
.shuffle { position: absolute; bottom: 36rpx; right: 30rpx; font-size: 25rpx; color: #fff; background: rgba(19, 42, 32, .64); backdrop-filter: blur(10px); }
.shortcuts { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); margin: 30rpx 0 6rpx; }
.shortcut, .shortcut-icon, .food-thumb, .next-icon { display: flex; align-items: center; justify-content: center; }
.shortcut { flex-direction: column; gap: 12rpx; font-size: 26rpx; font-weight: 550; padding: 4rpx 0; }
.shortcut-icon { position: relative; width: 90rpx; height: 90rpx; border-radius: 31rpx; }
.camera { background: #daebdc; }
.mic { background: #fbe7d7; }
.pen { background: #dcecea; }
.saved { background: #f7eccd; }
.counter { position: absolute; right: -12rpx; top: -4rpx; background: #ab491c; color: #fff; padding: 2rpx 10rpx; font-size: 21rpx; border-radius: 30rpx; }
.fridge { padding: 22rpx 28rpx 10rpx; }
.section .link, .subhead .link { min-height: 60rpx; gap: 4rpx; }
.stats { margin-top: 16rpx; background: #f2f6ef; border-radius: 22rpx; padding: 20rpx 0; }
.metric { color: #4e6255; font-size: 24rpx; }
.metric + .metric { border-left: 1px solid #dce6da; }
.count { font-size: 44rpx; font-weight: 700; line-height: 1.18; margin-bottom: 6rpx; color: #165b43; font-variant-numeric: tabular-nums; }
.soon { color: #b25e13; }
.expired { color: #b7422c; }
.subhead, .start-stock { font-weight: 600; margin-top: 14rpx; min-height: 64rpx; }
.subhead .caption, .start-stock .caption { font-weight: 400; font-size: 23rpx; }
.start-stock { margin-bottom: 12rpx; }
.food-row, .next { gap: 16rpx; text-align: left; width: 100%; }
.food-row { padding: 19rpx 0; }
.food-row + .food-row { border-top: 1px solid #eef1eb; }
.food-thumb, .next-icon { width: 80rpx; height: 80rpx; background: #f4f6ed; border-radius: 20rpx; overflow: hidden; }
.food-thumb image { width: 60rpx; height: 60rpx; }
.food-thumb .photo { width: 100%; height: 100%; }
.expire { color: #5c7164; font-size: 24rpx; }
.urgent { color: #a9520d; background: #fff0d8; padding: 5rpx 14rpx; border-radius: 12rpx; font-weight: 600; }
.next { padding: 24rpx 26rpx; }
.next-title { font-size: 29rpx; font-weight: 600; margin-bottom: 4rpx; }
.next-icon { background: #e8f2e8; }
.leftover { margin-top: 22rpx; background: #fff1dc; border-radius: 26rpx; }
.more { margin: 6rpx 8rpx 0; }
.more .link { gap: 10rpx; min-height: 76rpx; }
@media (min-width: 900px) {
  .screen.kitchen { max-width: 1144px; padding: 34px 32px 48px; }
  .welcome { margin: 0 0 24px; }
  .welcome .title { font-size: 30px; }
  .day { font-size: 15px; }
  .layout { grid-template-columns: minmax(0, 1.25fr) minmax(0, 1fr); gap: 22px 28px; align-items: start; }
  .fridge { grid-area: 1 / 2 / 3 / 3; padding: 20px 24px 10px; }
  .feature { padding: 34px; }
  .dish-name { font-size: 36px; margin-top: 16px; }
  .dish-detail, .meal-info, .feature-link, .next-title { font-size: 16px; }
  .feature-link { margin-top: 42px; padding: 0 22px; min-height: 46px; }
  .shuffle { bottom: 34px; right: 30px; min-height: 46px; padding: 0 18px; font-size: 15px; }
  .shortcuts { margin-top: 24px; }
  .shortcut-icon { width: 54px; height: 54px; border-radius: 18px; }
  .shortcut { font-size: 15px; }
  .week, .link { font-size: 15px; }
  .section .heading { font-size: 20px; }
  .stats { padding: 18px 0; }
  .metric, .expire, .food-row .caption, .next .caption { font-size: 14px; }
  .count { font-size: 27px; }
  .food-row { padding: 14px 0; }
  .subhead { font-size: 16px; margin-top: 16px; }
  .food-thumb { width: 48px; height: 48px; }
  .extras { align-self: start; }
}
</style>
