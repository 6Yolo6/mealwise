<script setup lang="ts">
import { ref } from 'vue'
import { onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import { getRecommendations } from '@/api/recommend'
import { createFromRecommend } from '@/api/purchase'
import { createPlan, mealLabels, recipeCover, trackRecommendation } from '@/api/kitchen'
import type { IRecipeSuggestion } from '@/types'
import { today } from '@/utils/food'
import { notify } from '@/utils/request'

const slots = { breakfast: '早餐', lunch: '午餐', dinner: '晚餐' }
const current = ref('dinner')
const recipes = ref<IRecipeSuggestion[]>([])
const loading = ref(false)
const error = ref('')
let version = 0

function detail(recipeId: number) {
  void trackRecommendation('recommend_click', recipeId).catch(() => undefined)
  uni.navigateTo({ url: `/pages/recipe/detail?id=${recipeId}&from=recommend` })
}

async function plan(recipeId: number) {
  try {
    await createPlan({ recipeId, planDate: today(), mealSlot: current.value as 'breakfast' | 'lunch' | 'dinner', servings: 2 })
    uni.showToast({ title: '已加入今日备餐' })
  } catch (reason) {
    notify(reason)
  }
}

async function purchase(recipeId: number) {
  try {
    await createFromRecommend([recipeId])
    uni.showToast({ title: '已生成采购清单' })
    setTimeout(() => uni.switchTab({ url: '/pages/purchase/list' }), 350)
  } catch (reason) {
    notify(reason)
  }
}

async function load(slot = current.value) {
  const requestId = ++version
  current.value = slot
  loading.value = true
  error.value = ''
  try {
    const suggestions = await getRecommendations(slot)
    if (requestId === version) {
      recipes.value = suggestions
      suggestions.forEach(recipe => { void trackRecommendation('recommend_view', recipe.recipeId).catch(() => undefined) })
    }
  } catch (reason) {
    if (requestId === version) error.value = notify(reason)
  } finally {
    if (requestId === version) loading.value = false
    uni.stopPullDownRefresh()
  }
}

onShow(() => load())
onPullDownRefresh(() => load())
</script>

<template>
  <view class="screen">
    <view class="between controls">
      <view class="pills">
        <button v-for="(label, slot) in slots" :key="slot" class="pill" :class="{ active: current === slot }" @tap="load(slot)">{{ label }}</button>
      </view>
      <view class="row control-right">
        <navigator class="row week-btn" url="/pages/plan/week"><uni-icons type="calendar" color="#145a43" size="16" />周计划</navigator>
        <button class="row link" @tap="load()"><uni-icons type="refreshempty" color="#145a43" size="18" />刷新</button>
      </view>
    </view>
    <view v-if="loading" class="empty caption">正在匹配冰箱里的食材…</view>
    <view v-else-if="error" class="empty card">
      <view class="heading">推荐暂时无法加载</view>
      <text class="caption">{{ error }}</text>
      <button class="btn secondary small" @tap="load()">重试</button>
    </view>
    <view v-else-if="recipes.length" class="stack">
      <view v-for="recipe in recipes" :key="recipe.recipeId" class="card dish-card">
        <view class="dish-cover" @tap="detail(recipe.recipeId)">
          <image :src="recipeCover(recipe.recipeId, recipe.coverImg)" mode="aspectFill" />
          <text class="badge cover-badge">食材齐全度 {{ Math.round(recipe.coverageRate * 100) }}%</text>
        </view>
        <view class="between name-row" @tap="detail(recipe.recipeId)"><text class="heading">{{ recipe.recipeName }}</text><uni-icons type="right" size="17" color="#8f9c93" /></view>
        <view class="row tags">
          <text v-if="recipe.cookingTime" class="caption">{{ recipe.cookingTime }} 分钟</text>
          <text v-for="tag in recipe.matchReasonTags" :key="tag" class="badge muted">{{ tag }}</text>
        </view>
        <text v-if="recipe.llmSuggestion" class="copy caption">{{ recipe.llmSuggestion }}</text>
        <view v-if="recipe.missingItems.length" class="row tags">
          <text class="caption">还缺</text>
          <text v-for="item in recipe.missingItems" :key="item.foodId" class="badge warn">{{ item.foodName }} {{ item.quantity }} {{ item.unit }}</text>
        </view>
        <view v-else class="link">食材已备齐</view>
        <view class="actions action-row">
          <button class="btn secondary small" @tap="detail(recipe.recipeId)">查看菜谱</button>
          <button class="btn secondary small" @tap="plan(recipe.recipeId)">加入备餐</button>
          <button v-if="recipe.missingItems.length" class="btn primary small" @tap="purchase(recipe.recipeId)">补齐食材</button>
        </view>
      </view>
    </view>
    <view v-else class="empty">
      <image class="basket" src="/static/basket.png" />
      <view class="heading">暂时没有匹配的菜谱</view>
      <text class="caption">试试其他餐次，或补充厨房里的食材。</text>
      <navigator class="btn primary small" url="/pages/inventory/add">添加食材</navigator>
    </view>
  </view>
</template>

<style scoped>
.controls { margin: 12rpx 0 28rpx; }
.control-right { gap: 18rpx; }
.week-btn { padding: 8rpx 16rpx; border-radius: 999px; background: #e8f2ea; color: #145a43; font-size: 23rpx; font-weight: 600; gap: 6rpx; }
.row { gap: 10rpx; }
.tags { flex-wrap: wrap; margin: 18rpx 0; }
.dish-card { overflow: hidden; padding: 20rpx; }
.dish-cover { position: relative; height: 320rpx; border-radius: 22rpx; overflow: hidden; background: #edf1e8; }
.dish-cover image { width: 100%; height: 100%; }
.cover-badge { position: absolute; right: 16rpx; bottom: 16rpx; background: rgba(20, 90, 67, 0.9); color: #e5f476; padding: 7rpx 16rpx; border-radius: 999px; }
.name-row { margin-top: 20rpx; }
.copy { display: block; margin: 14rpx 0; }
.action-row { margin-top: 20rpx; gap: 12rpx; }
.action-row .btn { flex: 1; padding: 0 12rpx; font-size: 24rpx; }
</style>
