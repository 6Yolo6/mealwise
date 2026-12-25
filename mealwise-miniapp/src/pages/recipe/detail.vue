<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh } from '@dcloudio/uni-app'
import { createPlan, getRecipe, mealLabels, recipeCover, updatePlanStatus } from '@/api/kitchen'
import type { IRecipeDetail, MealSlot } from '@/types/kitchen'
import { today } from '@/utils/food'
import { notify } from '@/utils/request'

const recipe = ref<IRecipeDetail>()
const servings = ref(2)
const busy = ref(false)
const error = ref('')
const recipeId = ref(0)
const portions = computed(() => recipe.value?.portionCount || servings.value)
const difficulty = computed(() => ['轻松', '简单', '适中', '稍有挑战', '进阶'][Math.max(0, Math.min(4, (recipe.value?.difficulty || 1) - 1))])

async function load() {
  if (!recipeId.value) return
  busy.value = true
  error.value = ''
  try {
    recipe.value = await getRecipe(recipeId.value, servings.value)
  } catch (reason) {
    error.value = notify(reason)
  } finally {
    busy.value = false
    uni.stopPullDownRefresh()
  }
}

function resize(offset: number) {
  const next = servings.value + offset
  if (next < 1 || next > 20) return
  servings.value = next
  void load()
}

async function addPlan(slot: MealSlot) {
  if (!recipe.value) return
  try {
    await createPlan({ recipeId: recipeId.value, planDate: today(), mealSlot: slot, servings: portions.value })
    uni.showToast({ title: `已加入今日${mealLabels[slot]}` })
  } catch (reason) {
    notify(reason)
  }
}

function recipeSlot(): MealSlot {
  const slot = recipe.value?.mealType
  if (slot === '早餐' || slot === 'breakfast') return 'breakfast'
  if (slot === '午餐' || slot === 'lunch') return 'lunch'
  if (slot === '点心' || slot === 'snack') return 'snack'
  return 'dinner'
}

async function startCooking() {
  if (!recipe.value || busy.value) return
  busy.value = true
  try {
    const plan = await createPlan({ recipeId: recipeId.value, planDate: today(), mealSlot: recipeSlot(), servings: portions.value, reuseExisting: true })
    if (plan.status === 'planned') await updatePlanStatus(plan.id, 'cooking')
    uni.navigateTo({ url: `/pages/recipe/cooking?planId=${plan.id}&recipeId=${recipeId.value}` })
  } catch (reason) {
    notify(reason)
  } finally {
    busy.value = false
  }
}

function chooseSlot() {
  uni.showActionSheet({ itemList: ['早餐', '午餐', '晚餐'], success: result => {
    void addPlan((['breakfast', 'lunch', 'dinner'] as MealSlot[])[result.tapIndex])
  } })
}

onLoad(query => {
  recipeId.value = Number(query?.id) || 0
  void load()
})
onPullDownRefresh(load)
</script>

<template>
  <view class="screen has-dock">
    <view v-if="error && !recipe" class="empty card">
      <view class="heading">菜谱暂时无法打开</view><text class="caption">{{ error }}</text>
      <button class="btn secondary small" @tap="load">重新加载</button>
    </view>
    <view v-else-if="!recipe" class="empty caption">正在准备菜谱…</view>
    <template v-else>
      <image class="cover" :src="recipeCover(recipe.id, recipe.coverImg)" mode="aspectFill" />
      <view class="intro">
        <view class="title">{{ recipe.name }}</view>
        <text v-if="recipe.description" class="caption description">{{ recipe.description }}</text>
        <view class="row facts">
          <text class="badge">{{ recipe.cookingTime || '—' }} 分钟</text>
          <text class="badge muted">{{ difficulty }}</text>
          <text v-if="recipe.cuisineType" class="badge muted">{{ recipe.cuisineType }}</text>
          <text v-if="recipe.calorieTotal" class="badge muted">{{ recipe.calorieTotal }} 千卡</text>
        </view>
      </view>

      <view class="card section">
        <view class="between portion-heading">
          <view><view class="heading">准备食材</view><text class="caption">用量按库存可用批次汇总</text></view>
          <view class="portion row"><button :disabled="servings <= 1 || busy" @tap="resize(-1)">−</button><text>{{ portions }} 人份</text><button :disabled="servings >= 20 || busy" @tap="resize(1)">+</button></view>
        </view>
        <view v-for="item in recipe.ingredients" :key="item.id" class="ingredient between">
          <view class="flex"><text class="food-name">{{ item.foodName }}</text><text v-if="item.isOptional" class="caption"> 可选</text><text v-if="item.note" class="ingredient-note caption">{{ item.note }}</text></view>
          <view class="amount"><text>{{ item.quantity }} {{ item.unit }}</text><text v-if="item.missingQuantity > 0" class="missing">缺 {{ item.missingQuantity }} {{ item.unit }}</text><text v-else class="ready">已备齐</text></view>
        </view>
      </view>

      <view class="section steps">
        <view class="heading step-title">烹饪步骤</view>
        <view v-for="step in recipe.steps" :key="step.id" class="step card">
          <view class="row"><text class="step-number">{{ step.stepNo }}</text><text v-if="step.durationSec" class="badge muted">约 {{ Math.ceil(step.durationSec / 60) }} 分钟</text></view>
          <image v-if="step.imgUrl" class="step-image" :src="step.imgUrl" mode="aspectFill" />
          <text class="step-description">{{ step.description }}</text>
        </view>
      </view>

      <view v-if="recipe.applianceRequired?.length" class="card section">
        <view class="heading">需要的设备</view><view class="row facts"><text v-for="appliance in recipe.applianceRequired" :key="appliance" class="badge muted">{{ appliance }}</text></view>
      </view>
    </template>
  </view>
  <view v-if="recipe" class="dock"><view class="actions"><button class="btn secondary small" :disabled="busy" @tap="chooseSlot">加入备餐</button><button class="btn primary" :disabled="busy" @tap="startCooking">开始烹饪</button></view></view>
</template>

<style scoped>
.cover { display: block; width: 100%; height: 440rpx; border-radius: 32rpx; background: #edf1e8; }
.intro { padding: 28rpx 6rpx 12rpx; }
.description { display: block; margin-top: 12rpx; line-height: 1.6; }
.facts { flex-wrap: wrap; gap: 12rpx; margin-top: 20rpx; }
.section { margin-top: 22rpx; }
.portion-heading { align-items: center; }
.portion { gap: 14rpx; padding: 8rpx; background: #f3f5ee; border-radius: 18rpx; font-size: 24rpx; }
.portion button { width: 48rpx; height: 48rpx; border-radius: 14rpx; background: white; color: #145a43; font-size: 34rpx; line-height: 1; }
.portion button[disabled] { opacity: .4; }
.ingredient { gap: 16rpx; padding: 22rpx 0; border-bottom: 1px solid #edf0e9; }
.ingredient:last-child { border-bottom: 0; }
.food-name { font-weight: 600; }
.ingredient-note { display: block; margin-top: 4rpx; }
.amount { text-align: right; font-size: 27rpx; white-space: nowrap; }
.missing, .ready { display: block; font-size: 23rpx; margin-top: 4rpx; }
.missing { color: #ae590f; }
.ready { color: #287650; }
.step-title { margin: 0 0 18rpx 4rpx; }
.step { margin-bottom: 16rpx; padding: 24rpx; }
.step-number { display: inline-flex; align-items: center; justify-content: center; width: 48rpx; height: 48rpx; margin-right: 12rpx; border-radius: 50%; color: white; background: #145a43; font-weight: 650; }
.step-image { display: block; width: 100%; height: 320rpx; margin: 18rpx 0 12rpx; border-radius: 18rpx; background: #edf1e8; }
.step-description { display: block; margin-top: 14rpx; line-height: 1.7; }
</style>
