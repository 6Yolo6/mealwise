<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import { createPlan, getPlan, getRecipe, mealLabels, recipeCover } from '@/api/kitchen'
import type { IPlanRecord, IRecipeDetail, MealSlot } from '@/types/kitchen'
import { today } from '@/utils/food'
import { notify } from '@/utils/request'
import PlanEntry from '../plan/PlanEntry.vue'
import { durationText, mealSlot, mealSlots, openCooking, recordStock, shortages, stepPhoto, useRecipePurchase } from './kitchen'

const recipe = ref<IRecipeDetail>()
const plan = ref<IPlanRecord>()
const selectedSlot = ref<MealSlot>()
const scheduling = ref(false)
const loading = ref(false)
const starting = ref(false)
const error = ref('')
const { buying, buy } = useRecipePurchase()
const busy = computed(() => loading.value || starting.value || !!buying.value)
const missing = computed(() => shortages(recipe.value?.ingredients || []))
const hasRequirements = computed(() => recipe.value?.ingredients.some(item => !item.isOptional))
const difficulty = computed(() => ['轻松', '简单', '适中', '稍有挑战', '进阶'][(recipe.value?.difficulty || 1) - 1])
let recipeId = 0
let planId = 0
let version = 0

async function load(portions?: number) {
  const request = ++version
  loading.value = true
  error.value = ''
  try {
    if (!recipeId) throw new Error('请从推荐或餐单中选择一道菜。')
    let active = plan.value
    let count = portions || recipe.value?.portionCount
    if (planId) {
      const saved = await getPlan(planId)
      if (saved.recipeId !== recipeId) throw new Error('餐单里的菜谱已变化，请重新选择。')
      count = saved.servings
      active = saved.status === 'planned' || saved.status === 'cooking' ? saved : undefined
    }
    const detail = await getRecipe(recipeId, count)
    if (request !== version) return
    plan.value = active
    planId = active?.id || 0
    recipe.value = detail
  } catch (reason) {
    if (request !== version) return
    if (portions && recipe.value) notify(reason)
    else error.value = reason instanceof Error ? reason.message : '菜谱暂时无法加载'
  } finally {
    if (request === version) {
      loading.value = false
      uni.stopPullDownRefresh()
    }
  }
}

function resize(offset: number) {
  const next = (recipe.value?.portionCount || 0) + offset
  if (busy.value || plan.value || next < 1 || next > 20) return
  void load(next)
}

function added(saved: IPlanRecord) {
  scheduling.value = false
  selectedSlot.value = saved.mealSlot
  plan.value = saved
  planId = saved.id
  if (recipe.value?.portionCount !== saved.servings) void load()
}

async function startCooking() {
  const dish = recipe.value
  if (!dish || busy.value || missing.value.length || !hasRequirements.value || !dish.steps.length) return
  starting.value = true
  try {
    const saved = plan.value || await createPlan({
      recipeId: dish.id, planDate: today(), mealSlot: selectedSlot.value || mealSlot(dish.mealType),
      servings: dish.portionCount, reuseExisting: true,
    })
    plan.value = saved
    planId = saved.id
    openCooking(saved.id)
  } catch (reason) {
    notify(reason)
  } finally {
    starting.value = false
  }
}

onLoad(query => {
  recipeId = Number(query?.id) || 0
  planId = Number(query?.planId) || 0
  selectedSlot.value = mealSlots.find(slot => slot === query?.slot)
})
onShow(() => load())
onPullDownRefresh(() => load())
</script>

<template>
  <view class="screen has-dock">
    <view v-if="error" class="empty card">
      <view class="heading">菜谱暂时无法打开</view><text class="caption">{{ error }}</text>
      <button v-if="recipeId" class="btn secondary small" :loading="loading" @tap="load()">重新加载</button>
      <navigator v-else class="btn primary small" url="/pages/recommend/index" open-type="switchTab">去选菜</navigator>
    </view>
    <view v-else-if="!recipe" class="empty caption">正在准备菜谱…</view>
    <template v-else>
      <image class="cover" :src="recipeCover(recipe.id, recipe.coverImg)" mode="aspectFill" />
      <view class="intro">
        <view class="title">{{ recipe.name }}</view>
        <view class="row facts">
          <view v-if="recipe.cookingTime" class="row time"><uni-icons type="clock" color="#165b43" size="16" />{{ recipe.cookingTime }} 分钟</view>
          <text v-if="difficulty">{{ difficulty }}</text>
          <text v-if="recipe.cuisineType">{{ recipe.cuisineType }}</text>
          <text v-if="recipe.calorieTotal">原配方 {{ recipe.calorieTotal }} 千卡</text>
        </view>
        <text v-if="recipe.description" class="caption description">{{ recipe.description }}</text>
        <navigator v-if="plan" class="row link linked" :url="'/pages/plan/week?startDate=' + plan.planDate">
          <uni-icons type="calendar" size="17" color="#165b43" />
          {{ plan.planDate === today() ? '今天' : plan.planDate.slice(5).replace('-', '/') }}{{ mealLabels[plan.mealSlot] }} · {{ plan.servings }} 人份
          <uni-icons type="right" size="14" color="#165b43" />
        </navigator>
      </view>

      <view class="card section">
        <view class="between portion-heading">
          <text class="heading">准备食材</text>
          <view v-if="!plan" class="portion row">
            <button aria-label="减少一人份" :disabled="recipe.portionCount <= 1 || busy" @tap="resize(-1)">−</button>
            <text>{{ recipe.portionCount }} 人份</text>
            <button aria-label="增加一人份" :disabled="recipe.portionCount >= 20 || busy" @tap="resize(1)">+</button>
          </view>
          <text v-else class="caption">{{ recipe.portionCount }} 人份</text>
        </view>
        <view v-if="loading" class="status caption">正在核对库存…</view>
        <view v-else-if="!hasRequirements" class="status shortage">菜谱缺少必需用料，暂时无法扣减库存</view>
        <view v-else-if="missing.length" class="status shortage">还缺 {{ missing.length }} 样，家里有的可以直接补录。</view>
        <view v-else class="status ready row"><uni-icons type="checkbox-filled" color="#165b43" size="17" />食材已备齐，可以直接做</view>
        <view v-for="item in recipe.ingredients" :key="item.id" class="ingredient between">
          <view class="flex">
            <view><text class="food-name">{{ item.foodName }}</text><text v-if="item.isOptional" class="caption"> · 可选</text></view>
            <text v-if="item.note" class="ingredient-note caption">{{ item.note }}</text>
          </view>
          <view class="amount">
            <text>{{ item.quantity }} {{ item.unit }}</text>
            <text v-if="!item.isOptional && item.missingQuantity > 0" class="missing">缺 {{ item.missingQuantity }} {{ item.unit }}</text>
          </view>
          <button v-if="!item.isOptional && item.missingQuantity > 0" class="restock" :disabled="busy" @tap="recordStock({ foodId: item.foodId, foodName: item.foodName, quantity: item.missingQuantity, unit: item.unit })">补录</button>
        </view>
        <view v-if="recipe.applianceRequired?.length" class="tools caption">需要 {{ recipe.applianceRequired.join('、') }}</view>
      </view>

      <view class="card steps">
        <view class="between"><text class="heading">烹饪步骤</text><text v-if="recipe.steps.length" class="caption">共 {{ recipe.steps.length }} 步</text></view>
        <view v-if="!recipe.steps.length" class="caption description">这道菜还没有烹饪步骤。</view>
        <view v-for="step in recipe.steps" :key="step.id" class="step">
          <text class="step-number">{{ step.stepNo }}</text>
          <view class="flex">
            <text class="step-description">{{ step.description }}</text>
            <view v-if="step.durationSec" class="row caption duration"><uni-icons type="clock" color="#708274" size="15" />{{ durationText(step.durationSec) }}</view>
            <image v-if="stepPhoto(step.imgUrl)" class="step-image" :src="stepPhoto(step.imgUrl)" mode="aspectFill" lazy-load />
          </view>
        </view>
      </view>
    </template>
  </view>
  <view v-if="recipe && !error && !scheduling" class="dock">
    <view class="actions">
      <button class="btn secondary" :disabled="busy" @tap="scheduling = true">{{ plan ? '另排一餐' : '加入餐单' }}</button>
      <button v-if="missing.length" class="btn primary" :loading="!!buying" :disabled="busy" @tap="buy(recipe.id, recipe.portionCount)">采购缺料 · {{ missing.length }} 样</button>
      <button v-else class="btn primary" :disabled="busy || !recipe.steps.length || !hasRequirements" :loading="starting" @tap="startCooking">{{ plan?.status === 'cooking' ? '继续烹饪' : '开始烹饪' }}</button>
    </view>
  </view>
  <PlanEntry v-if="recipe && scheduling" :recipe="recipe" :servings="recipe.portionCount" :slot="plan?.mealSlot || selectedSlot" @close="scheduling = false" @saved="added" />
</template>

<style scoped>
.cover { display: block; width: 100%; height: 370rpx; border-radius: 30rpx; background: #edf1e8; }
.intro { padding: 24rpx 4rpx 4rpx; overflow-wrap: anywhere; }
.facts { flex-wrap: wrap; gap: 12rpx 22rpx; margin-top: 14rpx; font-size: 25rpx; color: #536b5c; }
.time { gap: 8rpx; color: #165b43; font-weight: 600; }
.description { display: block; margin-top: 12rpx; line-height: 1.65; }
.linked { gap: 8rpx; padding: 18rpx 0 0; }
.section, .steps { margin-top: 24rpx; }
.portion-heading { min-height: 60rpx; }
.portion { gap: 12rpx; padding: 6rpx; background: #f0f4ed; border-radius: 18rpx; font-size: 25rpx; }
.portion button { width: 64rpx; height: 60rpx; border-radius: 14rpx; background: white; color: #165b43; font-size: 36rpx; line-height: 60rpx; }
.portion text { min-width: 94rpx; text-align: center; }
.status { margin: 20rpx 0 6rpx; padding: 16rpx 20rpx; border-radius: 16rpx; font-size: 25rpx; }
.shortage { color: #96490b; background: #fff1df; }
.ready { gap: 10rpx; color: #165b43; background: #edf6ed; }
.ingredient { gap: 20rpx; padding: 22rpx 0; border-bottom: 1px solid #edf0e9; }
.ingredient:last-child { border-bottom: 0; padding-bottom: 0; }
.food-name { font-weight: 600; overflow-wrap: anywhere; }
.ingredient-note { display: block; margin-top: 4rpx; overflow-wrap: anywhere; }
.amount { text-align: right; font-size: 27rpx; white-space: nowrap; }
.missing { display: block; font-size: 23rpx; margin-top: 4rpx; color: #a04f13; }
.restock { color: #165b43; background: #edf6ed; font-size: 25rpx; border-radius: 14rpx; padding: 14rpx 20rpx; }
.tools { margin-top: 18rpx; }
.step { display: flex; align-items: flex-start; gap: 20rpx; margin-top: 30rpx; }
.step-number { width: 48rpx; line-height: 48rpx; text-align: center; color: #165b43; border-radius: 50%; background: #e8f2e8; font-weight: 650; }
.step-description { display: block; line-height: 1.75; overflow-wrap: anywhere; }
.duration { gap: 6rpx; margin-top: 8rpx; }
.step-image { display: block; width: 100%; height: 310rpx; margin-top: 18rpx; border-radius: 18rpx; background: #edf1e8; }
.actions .primary { flex: 1.35; }
</style>
