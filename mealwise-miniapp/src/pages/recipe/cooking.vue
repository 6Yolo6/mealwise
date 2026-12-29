<script setup lang="ts">
import { computed, ref } from 'vue'
import { onHide, onLoad, onShow, onUnload } from '@dcloudio/uni-app'
import { getPlan, getRecipe, recipeCover, updatePlanStatus } from '@/api/kitchen'
import type { IPlanRecord, IRecipeDetail } from '@/types/kitchen'
import { wechatClient } from '@/utils/request'
import FinishMeal from './FinishMeal.vue'
import { durationText, shortages, stepPhoto } from './kitchen'

const plan = ref<IPlanRecord>()
const recipe = ref<IRecipeDetail>()
const stepIndex = ref(0)
const loading = ref(true)
const error = ref('')
const sheetOpen = ref(false)
const saving = ref(false)
const completed = ref(false)
const recorded = ref(false)
const remaining = ref(0)
const deadline = ref(0)
const step = computed(() => recipe.value?.steps[stepIndex.value])
const progress = computed(() => recipe.value ? (stepIndex.value + 1) / recipe.value.steps.length * 100 : 0)
const timerText = computed(() => {
  const minutes = Math.floor(remaining.value / 60).toString().padStart(2, '0')
  const seconds = (remaining.value % 60).toString().padStart(2, '0')
  return minutes + ':' + seconds
})
const timerLabel = computed(() => {
  if (deadline.value) return '暂停'
  if (!remaining.value) return '再计一次'
  return remaining.value === step.value?.durationSec ? '开始计时' : '继续计时'
})
let planId = 0
let visible = false
let interval: ReturnType<typeof setInterval> | undefined
let version = 0

function stopInterval() {
  if (interval) clearInterval(interval)
  interval = undefined
}

function resetTimer() {
  stopInterval()
  deadline.value = 0
  remaining.value = step.value?.durationSec || 0
}

function tick() {
  if (!deadline.value) return
  remaining.value = Math.max(0, Math.ceil((deadline.value - Date.now()) / 1000))
  if (remaining.value) return
  stopInterval()
  deadline.value = 0
  if (wechatClient) uni.vibrateShort({ type: 'light' })
  uni.showToast({ title: '本步计时结束', icon: 'none' })
}

function resumeTimer() {
  stopInterval()
  tick()
  if (deadline.value && visible) interval = setInterval(tick, 500)
}

function toggleTimer() {
  if (deadline.value) {
    tick()
    deadline.value = 0
    stopInterval()
  } else {
    if (!remaining.value) resetTimer()
    if (!remaining.value) return
    deadline.value = Date.now() + remaining.value * 1000
    resumeTimer()
  }
}

async function goStep(offset: number) {
  const next = stepIndex.value + offset
  if (!recipe.value || next < 0 || next >= recipe.value.steps.length) return
  if (deadline.value) {
    const result = await uni.showModal({ title: '本步还在计时', content: '切换步骤会结束当前计时。', confirmText: '切换步骤', confirmColor: '#165b43' })
    if (!result.confirm) return
  }
  stepIndex.value = next
  resetTimer()
  uni.pageScrollTo({ scrollTop: 0, duration: 0 })
}

function finish(hasLeftover: boolean) {
  resetTimer()
  sheetOpen.value = false
  completed.value = true
  recorded.value = hasLeftover
  uni.removeStorageSync('mealwise:cooking:' + planId)
  if (wechatClient) uni.setKeepScreenOn({ keepScreenOn: false })
  uni.pageScrollTo({ scrollTop: 0, duration: 0 })
}

function back() {
  if (getCurrentPages().length > 1) uni.navigateBack()
  else uni.switchTab({ url: '/pages/recommend/index' })
}

async function load() {
  loading.value = true
  error.value = ''
  const attempt = ++version
  try {
    if (!planId) throw new Error('缺少餐单信息，请从菜谱重新开始。')
    const saved = await getPlan(planId)
    if (saved.status === 'done' || saved.status === 'skipped') throw new Error('这道菜已完成或跳过，请返回餐单查看。')
    const dish = await getRecipe(saved.recipeId, saved.servings)
    if (!dish.steps.length) throw new Error('这道菜还没有烹饪步骤。')
    if (!dish.ingredients.some(item => !item.isOptional)) throw new Error('菜谱缺少必需用料，暂时无法扣减库存。')
    if (attempt !== version || !visible) return
    if (saved.status === 'planned' && shortages(dish.ingredients).length) {
      await uni.redirectTo({ url: '/pages/recipe/detail?id=' + saved.recipeId + '&planId=' + saved.id })
      return
    }
    const active = saved.status === 'planned' ? await updatePlanStatus(saved.id, 'cooking') : saved
    if (attempt !== version || !visible) return
    plan.value = active
    recipe.value = dish
    const previous = uni.getStorageSync('mealwise:cooking:' + planId)
    if (previous && dish.steps[previous.index]?.id === previous.stepId) {
      stepIndex.value = previous.index
      remaining.value = previous.remaining
      deadline.value = previous.deadline
    } else resetTimer()
    resumeTimer()
  } catch (reason) {
    if (attempt === version) error.value = reason instanceof Error ? reason.message : '烹饪步骤暂时无法加载'
  } finally {
    if (attempt === version) loading.value = false
  }
}

function hide() {
  visible = false
  ++version
  stopInterval()
  if (wechatClient) uni.setKeepScreenOn({ keepScreenOn: false })
  if (step.value && !completed.value) {
    uni.setStorageSync('mealwise:cooking:' + planId, {
      index: stepIndex.value, stepId: step.value.id, remaining: remaining.value, deadline: deadline.value,
    })
  }
}

onLoad(query => { planId = Number(query?.planId) || 0 })
onShow(() => {
  visible = true
  if (completed.value) return
  if (wechatClient) uni.setKeepScreenOn({ keepScreenOn: true })
  if (!recipe.value) void load()
  else resumeTimer()
})
onHide(hide)
onUnload(hide)
</script>

<template>
  <view class="screen has-dock">
    <view v-if="loading" class="empty caption">正在准备烹饪步骤…</view>
    <view v-else-if="error" class="empty card">
      <view class="heading">无法继续烹饪</view><text class="caption">{{ error }}</text>
      <view class="actions"><button class="btn secondary small" @tap="back">返回</button><button v-if="planId" class="btn primary small" @tap="load">重试</button></view>
    </view>
    <view v-else-if="completed && recipe" class="card complete">
      <image class="finished-photo" :src="recipeCover(recipe.id, recipe.coverImg)" mode="aspectFill" />
      <view class="heading">{{ recipe.name }}做好了</view>
      <text class="caption">已扣减 {{ plan?.servings }} 人份的用料{{ recorded ? '，并记录剩菜' : '' }}。</text>
      <view class="actions">
        <navigator v-if="recorded" class="btn secondary" url="/pages/leftover/list">查看剩菜</navigator>
        <button class="btn primary" @tap="back">完成</button>
      </view>
    </view>
    <template v-else-if="recipe && plan && step">
      <view class="row topline">
        <image class="thumb" :src="recipeCover(recipe.id, recipe.coverImg)" mode="aspectFill" />
        <view class="flex">
          <view class="heading">{{ recipe.name }}</view>
          <view class="caption">{{ plan.servings }} 人份<template v-if="recipe.cookingTime"> · 全程约 {{ recipe.cookingTime }} 分钟</template></view>
        </view>
        <button v-if="stepIndex < recipe.steps.length - 1" class="link shortcut" @tap="sheetOpen = true">已做好</button>
      </view>
      <view class="card step-card">
        <view class="between">
          <text class="step-count">第 {{ stepIndex + 1 }} 步 <text class="caption">/ 共 {{ recipe.steps.length }} 步</text></text>
          <text v-if="step.durationSec" class="caption">约 {{ durationText(step.durationSec) }}</text>
        </view>
        <view class="progress-track"><view class="progress-fill" :style="{ width: progress + '%' }" /></view>
        <text class="step-copy">{{ step.description }}</text>
        <image v-if="stepPhoto(step.imgUrl)" class="step-image" :src="stepPhoto(step.imgUrl)" mode="aspectFill" />
        <view v-if="step.durationSec" class="timer between" :class="{ elapsed: !remaining }">
          <view><view class="caption">{{ remaining ? '本步计时' : '时间到了' }}</view><view class="clock">{{ timerText }}</view></view>
          <view class="row timer-actions">
            <button class="reset link" @tap="resetTimer">重置</button>
            <button class="btn primary small" @tap="toggleTimer">{{ timerLabel }}</button>
          </view>
        </view>
      </view>
      <view class="ingredients card">
        <view class="heading">本菜用料</view>
        <view v-for="item in recipe.ingredients" :key="item.id" class="between ingredient">
          <text class="flex">{{ item.foodName }}<text v-if="item.isOptional" class="caption"> · 可选</text></text>
          <text>{{ item.quantity }} {{ item.unit }}</text>
        </view>
      </view>
    </template>
  </view>
  <view v-if="recipe && !completed && !loading && !error && !sheetOpen" class="dock">
    <view class="actions">
      <button v-if="stepIndex" class="btn secondary" @tap="goStep(-1)">上一步</button>
      <button v-if="stepIndex < recipe.steps.length - 1" class="btn primary" @tap="goStep(1)">下一步</button>
      <button v-else class="btn primary" @tap="sheetOpen = true">完成烹饪</button>
    </view>
  </view>
  <view v-if="sheetOpen && plan" class="overlay">
    <view class="backdrop" @tap="!saving && (sheetOpen = false)" />
    <view class="sheet" @tap.stop>
      <FinishMeal :plan="plan" @busy="saving = $event" @close="sheetOpen = false" @done="finish" />
    </view>
  </view>
</template>

<style scoped>
@import './meal-sheet.css';
.topline { margin: 8rpx 0 28rpx; gap: 20rpx; }
.topline .heading { margin-bottom: 4rpx; overflow-wrap: anywhere; }
.thumb { width: 108rpx; height: 100rpx; border-radius: 20rpx; background: #edf1e8; }
.shortcut { min-height: 78rpx; padding: 0 12rpx; }
.step-card { padding: 32rpx 28rpx; }
.step-count { font-size: 32rpx; color: #165b43; font-weight: 700; }
.step-count .caption { font-weight: 500; }
.progress-track { height: 10rpx; margin: 18rpx 0 28rpx; overflow: hidden; border-radius: 10rpx; background: #e6eee5; }
.progress-fill { height: 100%; border-radius: inherit; background: #165b43; transition: width .2s; }
.step-copy { display: block; font-size: 37rpx; line-height: 1.7; font-weight: 550; overflow-wrap: anywhere; }
.step-image { display: block; width: 100%; height: 300rpx; margin-top: 22rpx; border-radius: 20rpx; background: #edf1e8; }
.timer { padding: 22rpx; margin-top: 30rpx; gap: 12rpx; border-radius: 22rpx; background: #edf5ec; flex-wrap: wrap; }
.timer.elapsed { background: #fff1df; }
.clock { margin-top: 4rpx; font-size: 54rpx; line-height: 1.12; font-weight: 700; font-variant-numeric: tabular-nums; color: #165b43; }
.timer-actions { gap: 20rpx; }
.timer-actions .btn { min-width: 166rpx; }
.reset { padding: 16rpx 4rpx; }
.ingredients { margin-top: 22rpx; }
.ingredient { padding: 22rpx 0; border-bottom: 1px solid #edf0e9; }
.ingredient:last-child { border: 0; padding-bottom: 0; }
.complete { text-align: center; }
.complete .heading { margin: 28rpx 0 12rpx; overflow-wrap: anywhere; }
.complete .actions { margin-top: 36rpx; }
.finished-photo { width: 100%; height: 340rpx; border-radius: 20rpx; }
</style>
