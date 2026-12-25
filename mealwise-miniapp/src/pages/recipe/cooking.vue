<script setup lang="ts">
import { computed, onUnmounted, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { getPlan, getRecipe, plusDays, recipeCover, updatePlanStatus } from '@/api/kitchen'
import type { IMealPlan, IRecipeDetail } from '@/types/kitchen'
import { today } from '@/utils/food'
import { notify } from '@/utils/request'

const plan = ref<IMealPlan>()
const recipe = ref<IRecipeDetail>()
const stepIndex = ref(0)
const seconds = ref(0)
const timerRunning = ref(false)
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const sheetOpen = ref(false)
const leftoverDesc = ref('')
const quantityDesc = ref('')
const storageType = ref<'fresh' | 'fridge' | 'freeze'>('fridge')
const expireDate = ref(plusDays(today(), 1))
let interval: ReturnType<typeof setInterval> | undefined
const currentStep = computed(() => recipe.value?.steps[stepIndex.value])
const progress = computed(() => recipe.value?.steps.length ? Math.round((stepIndex.value + 1) / recipe.value.steps.length * 100) : 0)
const timerText = computed(() => `${Math.floor(seconds.value / 60).toString().padStart(2, '0')}:${(seconds.value % 60).toString().padStart(2, '0')}`)

function stopTimer() {
  if (interval) clearInterval(interval)
  interval = undefined
  timerRunning.value = false
}

function resetTimer() {
  stopTimer()
  seconds.value = currentStep.value?.durationSec || 0
}

function toggleTimer() {
  if (timerRunning.value) {
    stopTimer()
    return
  }
  if (seconds.value <= 0) resetTimer()
  if (seconds.value <= 0) return
  timerRunning.value = true
  interval = setInterval(() => {
    seconds.value = Math.max(0, seconds.value - 1)
    if (seconds.value === 0) {
      stopTimer()
      uni.vibrateShort({ type: 'light' })
      uni.showToast({ title: '计时结束', icon: 'none' })
    }
  }, 1000)
}

function goStep(offset: number) {
  const next = stepIndex.value + offset
  if (!recipe.value || next < 0 || next >= recipe.value.steps.length) return
  stepIndex.value = next
  resetTimer()
}

async function finish() {
  const current = plan.value
  if (!current || saving.value) return
  saving.value = true
  try {
    await updatePlanStatus(current.id, 'done', leftoverDesc.value.trim() ? {
      description: leftoverDesc.value.trim(), quantityDesc: quantityDesc.value.trim(),
      storageType: storageType.value, expireDate: expireDate.value,
    } : undefined)
    stopTimer()
    uni.showToast({ title: leftoverDesc.value.trim() ? '已扣减库存并记录剩菜' : '烹饪完成，库存已扣减', duration: 1600 })
    setTimeout(() => uni.navigateBack(), 1200)
  } catch (reason) {
    notify(reason)
  } finally {
    saving.value = false
  }
}

function finishPrompt() {
  leftoverDesc.value = ''
  quantityDesc.value = ''
  sheetOpen.value = true
}

function back() {
  uni.navigateBack()
}

async function load(planId: number, recipeId: number) {
  loading.value = true
  error.value = ''
  try {
    const saved = await getPlan(planId)
    if (saved.status === 'done' || saved.status === 'skipped') throw new Error('这道菜已经结束，无法继续烹饪')
    if (saved.status === 'planned') await updatePlanStatus(saved.id, 'cooking')
    plan.value = saved
    recipe.value = await getRecipe(recipeId, saved.servings)
    resetTimer()
  } catch (reason) {
    error.value = notify(reason)
  } finally {
    loading.value = false
  }
}

onLoad(query => {
  const planId = Number(query?.planId)
  const recipeId = Number(query?.recipeId)
  if (planId > 0 && recipeId > 0) void load(planId, recipeId)
  else { loading.value = false; error.value = '缺少备餐信息，请返回菜谱重新开始。' }
})
onUnmounted(stopTimer)
</script>

<template>
  <view class="screen has-dock">
    <view v-if="loading" class="empty caption">正在准备烹饪步骤…</view>
    <view v-else-if="error" class="empty card"><view class="heading">无法继续烹饪</view><text class="caption">{{ error }}</text><button class="btn secondary small" @tap="back">返回</button></view>
    <template v-else-if="recipe && currentStep">
      <view class="topline between"><view><text class="title">{{ recipe.name }}</text><text class="caption">{{ plan?.servings }} 人份 · 共 {{ recipe.steps.length }} 步</text></view><text class="badge warn">烹饪中</text></view>
      <image class="cover" :src="recipeCover(recipe.id, recipe.coverImg)" mode="aspectFill" />
      <view class="progress-track"><view class="progress-fill" :style="{ width: progress + '%' }" /></view>
      <view class="step-card card">
        <view class="between"><view class="row"><text class="step-count">{{ stepIndex + 1 }}</text><text class="caption">第 {{ stepIndex + 1 }} / {{ recipe.steps.length }} 步</text></view><text class="badge muted">{{ progress }}%</text></view>
        <image v-if="currentStep.imgUrl" class="step-image" :src="currentStep.imgUrl" mode="aspectFill" />
        <text class="step-copy">{{ currentStep.description }}</text>
      </view>
      <view class="timer card">
        <view><text class="caption">本步计时</text><view class="clock">{{ timerText }}</view><text class="caption">{{ currentStep.durationSec ? `建议 ${Math.ceil(currentStep.durationSec / 60)} 分钟` : '无需计时' }}</text></view>
        <view class="timer-actions"><button class="btn secondary small" :disabled="!currentStep.durationSec" @tap="toggleTimer">{{ timerRunning ? '暂停' : seconds ? '继续' : '开始计时' }}</button><button class="text-action" :disabled="!currentStep.durationSec" @tap="resetTimer">重置</button></view>
      </view>
      <view class="ingredients card">
        <view class="heading">本菜用料</view>
        <view v-for="item in recipe.ingredients.filter(ingredient => !ingredient.isOptional)" :key="item.id" class="between ingredient"><text>{{ item.foodName }}</text><text class="caption">{{ item.quantity }} {{ item.unit }}</text></view>
      </view>
    </template>
  </view>
  <view v-if="recipe && !loading && !error" class="dock">
    <view class="actions"><button class="btn secondary" :disabled="stepIndex === 0 || saving" @tap="goStep(-1)">上一步</button><button v-if="stepIndex < recipe.steps.length - 1" class="btn primary" @tap="goStep(1)">下一步</button><button v-else class="btn primary" :loading="saving" @tap="finishPrompt">完成烹饪</button></view>
  </view>
  <view v-if="sheetOpen" class="overlay">
    <view class="backdrop" @tap="!saving && (sheetOpen = false)" />
    <view class="sheet" @tap.stop>
      <view class="between"><view class="heading">有剩菜需要记录吗？</view><button class="close" :disabled="saving" @tap="sheetOpen = false">×</button></view>
      <text class="caption helper">确认后会自动按临期先出的顺序扣减食材库存。</text>
      <view class="form-row"><text class="caption">剩菜描述（选填）</text><input v-model="leftoverDesc" maxlength="256" placeholder="例如：番茄炒蛋" /></view>
      <template v-if="leftoverDesc.trim()">
        <view class="form-row"><text class="caption">剩余份量</text><input v-model="quantityDesc" maxlength="64" placeholder="例如：半碗" /></view>
        <view class="form-row"><text class="caption">保存方式</text><view class="row storage"><button v-for="item in [{ value: 'fridge', name: '冷藏' }, { value: 'freeze', name: '冷冻' }, { value: 'fresh', name: '常温' }]" :key="item.value" class="pill" :class="{ active: storageType === item.value }" @tap="storageType = item.value as 'fridge' | 'freeze' | 'fresh'">{{ item.name }}</button></view></view>
        <view class="form-row between"><text class="caption">预计吃完</text><picker mode="date" :value="expireDate" :start="today()" :end="plusDays(today(), 30)" @change="expireDate = $event.detail.value"><text class="date-picker">{{ expireDate }} ›</text></picker></view>
      </template>
      <view class="actions submit-actions"><button class="btn secondary" :disabled="saving" @tap="leftoverDesc = ''; finish()">不记录剩菜</button><button class="btn primary" :loading="saving" :disabled="saving" @tap="finish">完成并扣减</button></view>
    </view>
  </view>
</template>

<style scoped>
.topline { align-items: start; margin: 12rpx 4rpx 22rpx; }
.topline .title { font-size: 37rpx; }
.topline .caption { display: block; margin-top: 6rpx; }
.cover { width: 100%; height: 290rpx; border-radius: 26rpx; background: #edf1e8; }
.progress-track { height: 12rpx; margin: 20rpx 4rpx; overflow: hidden; border-radius: 10rpx; background: #e5eae1; }
.progress-fill { height: 100%; border-radius: inherit; background: #145a43; transition: width .2s; }
.step-card { padding: 28rpx; }
.step-count { display: inline-flex; align-items: center; justify-content: center; width: 54rpx; height: 54rpx; margin-right: 12rpx; color: white; border-radius: 50%; background: #145a43; font-size: 32rpx; font-weight: 700; }
.step-image { display: block; width: 100%; height: 340rpx; margin-top: 24rpx; border-radius: 20rpx; background: #edf1e8; }
.step-copy { display: block; margin-top: 24rpx; font-size: 33rpx; line-height: 1.7; font-weight: 550; }
.timer { display: flex; align-items: center; justify-content: space-between; margin-top: 18rpx; background: #f0f5e9; }
.clock { margin: 4rpx 0; font-size: 50rpx; line-height: 1.1; font-weight: 700; font-variant-numeric: tabular-nums; color: #145a43; }
.timer-actions { text-align: right; }
.timer-actions .btn { min-width: 160rpx; }
.text-action { margin-top: 8rpx; padding: 8rpx 20rpx; color: #526458; font-size: 24rpx; }
.ingredients { margin-top: 18rpx; }
.ingredient { padding: 18rpx 0; border-bottom: 1px solid #edf0e9; }
.ingredient:last-child { border: 0; }
.overlay { position: fixed; z-index: 10; inset: 0; display: flex; align-items: end; }
.backdrop { position: absolute; inset: 0; background: #15271f88; }
.sheet { position: relative; width: 100%; max-height: 82vh; overflow-y: auto; padding: 36rpx 34rpx calc(32rpx + env(safe-area-inset-bottom)); border-radius: 34rpx 34rpx 0 0; background: #f8f9f4; }
.close { width: 56rpx; height: 56rpx; font-size: 44rpx; color: #68796e; }
.helper { display: block; margin: 10rpx 0 22rpx; }
.form-row { margin-top: 18rpx; }
.form-row > .caption { display: block; margin-bottom: 8rpx; }
.form-row input { height: 76rpx; padding: 0 18rpx; border: 1px solid #e4e9df; border-radius: 16rpx; background: white; }
.storage { gap: 8rpx; flex-wrap: wrap; }
.date-picker { display: block; min-width: 220rpx; padding: 18rpx; border-radius: 14rpx; background: white; text-align: right; }
.submit-actions { margin-top: 28rpx; }
</style>
