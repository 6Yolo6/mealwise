<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import { deletePlan, generateWeek, listPlans, mealLabels, planLabels, plusDays, recipeCover, updatePlanStatus } from '@/api/kitchen'
import { getPreference } from '@/api/user'
import type { IMealPlan, IPlanRecord } from '@/types/kitchen'
import { today } from '@/utils/food'
import { notify } from '@/utils/request'
import FinishMeal from '../recipe/FinishMeal.vue'
import { openCooking } from '../recipe/kitchen'
import PlanEntry from './PlanEntry.vue'

const weekDays = ['一', '二', '三', '四', '五', '六', '日']
const selected = ref(today())
const currentDay = ref(today())
const startDate = computed(() => {
  const weekday = new Date(selected.value + 'T00:00:00Z').getUTCDay()
  return plusDays(selected.value, -((weekday + 6) % 7))
})
const endDate = computed(() => plusDays(startDate.value, 6))
const weekRange = computed(() => {
  const start = startDate.value.replace(/-/g, '.')
  const end = endDate.value.replace(/-/g, '.')
  return start + ' – ' + (start.slice(0, 4) === end.slice(0, 4) ? end.slice(5) : end)
})
const plans = ref<IMealPlan[]>([])
const loading = ref(true)
const generating = ref(false)
const error = ref('')
const generationError = ref('')
const expanded = ref(false)
const overview = ref(false)
const adding = ref(false)
const servings = ref('2')
const timeBudgetMin = ref('30')
const timeBudgetWeekend = ref('45')
const pending = ref<IMealPlan>()
const saving = ref(false)
const changing = ref(false)
const busy = computed(() => generating.value || changing.value || saving.value)
const days = computed(() => weekDays.map((label, index) => {
  const date = plusDays(startDate.value, index)
  const rows = plans.value.filter(row => row.planDate === date)
  return { date, label, rows, finished: rows.filter(row => row.status === 'done').length }
}))
const visibleDays = computed(() => overview.value ? days.value : days.value.filter(day => day.date === selected.value))
let version = 0

async function load() {
  const request = ++version
  loading.value = true
  error.value = ''
  try {
    const result = await listPlans(startDate.value, endDate.value)
    if (request === version) plans.value = result
  } catch (reason) {
    if (request === version) error.value = reason instanceof Error ? reason.message : '餐单暂时无法加载'
  } finally {
    if (request === version) {
      loading.value = false
      uni.stopPullDownRefresh()
    }
  }
}

function selectDate(date: string) {
  if (busy.value) return
  const previous = startDate.value
  selected.value = date
  overview.value = false
  if (previous !== startDate.value) {
    plans.value = []
    generationError.value = ''
    void load()
  }
}

function addFor(date: string) {
  selected.value = date
  adding.value = true
}

function added(plan: IPlanRecord) {
  selected.value = plan.planDate
  overview.value = false
  adding.value = false
  void load()
}

async function fillWeek() {
  if (busy.value || loading.value) return
  const people = Number(servings.value)
  const weekday = Number(timeBudgetMin.value)
  const weekend = Number(timeBudgetWeekend.value)
  if (!Number.isInteger(people) || people < 1 || people > 20) {
    generationError.value = '每餐人数请填 1 到 20 的整数。'
    return
  }
  if (![weekday, weekend].every(time => Number.isInteger(time) && time >= 1 && time <= 1440)) {
    generationError.value = '用时上限请填 1 到 1440 分钟的整数。'
    return
  }
  generating.value = true
  generationError.value = ''
  try {
    const before = plans.value.length
    plans.value = await generateWeek(startDate.value, { servings: people, timeBudgetMin: weekday, timeBudgetWeekend: weekend })
    const count = plans.value.length - before
    expanded.value = false
    uni.showToast({ title: count > 0 ? '已安排 ' + count + ' 道菜' : '本周餐次已排满', icon: 'none' })
  } catch (reason) {
    generationError.value = reason instanceof Error ? reason.message : '生成失败，请稍后重试。'
  } finally {
    generating.value = false
  }
}

function finished(recorded: boolean) {
  pending.value = undefined
  uni.showToast({ title: recorded ? '已扣减库存并记录剩菜' : '已完成，库存已扣减', icon: 'none' })
  void load()
}

async function change(row: IMealPlan, action: 'skip' | 'remove') {
  if (busy.value) return
  const skip = action === 'skip'
  const response = await uni.showModal({
    title: skip ? '跳过这道菜？' : '从餐单中移除？',
    content: row.planDate + ' ' + mealLabels[row.mealSlot] + ' · ' + row.recipeName + (skip ? '。跳过后保留记录，库存照旧。' : ''),
    confirmText: skip ? '跳过' : '移除', confirmColor: skip ? '#165b43' : '#b44130',
  })
  if (!response.confirm || busy.value) return
  changing.value = true
  try {
    if (skip) await updatePlanStatus(row.id, 'skipped')
    else await deletePlan(row.id)
    uni.removeStorageSync('mealwise:cooking:' + row.id)
    await load()
  } catch (reason) {
    notify(reason)
  } finally {
    changing.value = false
  }
}

function openRecipe(row: IMealPlan) {
  uni.navigateTo({ url: '/pages/recipe/detail?id=' + row.recipeId + '&planId=' + row.id + '&slot=' + row.mealSlot })
}

onLoad(query => {
  const date = query?.startDate
  if (typeof date === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(date) && Number.isFinite(Date.parse(date)) && plusDays(date, 0) === date) {
    selected.value = date
  }
  void getPreference().then(preference => {
    if (expanded.value) return
    timeBudgetMin.value = String(preference.timeBudgetMin || 30)
    timeBudgetWeekend.value = String(preference.timeBudgetWeekend || 45)
  }).catch(() => undefined)
})
onShow(() => {
  currentDay.value = today()
  if (!busy.value) void load()
})
onPullDownRefresh(() => {
  if (busy.value || adding.value || pending.value) uni.stopPullDownRefresh()
  else void load()
})
</script>

<template>
  <view class="screen">
    <view class="between head">
      <view class="title">一周餐单</view>
      <navigator class="link row" url="/pages/leftover/list">我的剩菜<uni-icons type="right" size="15" color="#165b43" /></navigator>
    </view>
    <view class="card calendar">
      <view class="between weekbar">
        <button aria-label="上一周" class="week-nav" :disabled="busy" @tap="selectDate(plusDays(selected, -7))"><uni-icons type="left" size="18" color="#165b43" /></button>
        <picker mode="date" :value="selected" :disabled="busy" @change="selectDate($event.detail.value)">
          <view class="row week-range">{{ weekRange }} <uni-icons type="down" size="14" color="#627467" /></view>
        </picker>
        <button aria-label="下一周" class="week-nav" :disabled="busy" @tap="selectDate(plusDays(selected, 7))"><uni-icons type="right" size="18" color="#165b43" /></button>
      </view>
      <view class="row dates">
        <button v-for="day in days" :key="day.date" class="date" :class="{ active: !overview && day.date === selected, today: day.date === currentDay }" :disabled="busy" @tap="selectDate(day.date)">
          <text class="weekday">{{ day.date === currentDay ? '今' : day.label }}</text>
          <text class="date-num">{{ Number(day.date.slice(-2)) }}</text>
          <view class="dot" :class="{ filled: !!day.rows.length }" />
        </button>
      </view>
      <view class="between calendar-footer">
        <button class="link" :disabled="busy" @tap="overview = !overview">{{ overview ? '只看当天' : '查看整周' }}</button>
        <button v-if="selected !== currentDay" class="link" :disabled="busy" @tap="selectDate(currentDay)">回到今天</button>
        <text v-else-if="!loading && !error" class="caption">本周 {{ plans.length }} 道菜</text>
      </view>
    </view>
    <view v-if="error" class="card empty"><view class="heading">餐单暂时无法加载</view><text class="caption">{{ error }}</text><button class="btn secondary small" @tap="load">重新加载</button></view>
    <view v-else-if="loading" class="empty caption">正在读取本周安排…</view>
    <template v-else>
      <view class="generator">
        <button class="between generate-head" :disabled="busy" @tap="expanded = !expanded">
          <view class="row"><uni-icons type="calendar" color="#9a4d10" size="18" />补齐本周空餐次</view>
          <uni-icons :type="expanded ? 'up' : 'down'" size="16" color="#965722" />
        </button>
        <view v-if="expanded" class="generator-form">
          <text class="caption">为这周的早、午、晚餐选菜，保留已有安排。</text>
          <view class="row inputs">
            <label><text>每餐人数</text><input v-model="servings" type="number" :maxlength="2" :disabled="busy" /></label>
            <label><text>工作日 / 分钟</text><input v-model="timeBudgetMin" type="number" :maxlength="4" :disabled="busy" /></label>
            <label><text>周末 / 分钟</text><input v-model="timeBudgetWeekend" type="number" :maxlength="4" :disabled="busy" /></label>
          </view>
          <view v-if="generationError" class="generation-error">{{ generationError }}</view>
          <button class="btn primary small" :loading="generating" :disabled="busy" @tap="fillWeek">生成本周餐单</button>
        </view>
      </view>
      <view v-for="day in visibleDays" :key="day.date" class="day-block">
        <view class="day-heading between">
          <view class="row">
            <text class="heading">{{ day.date === currentDay ? '今天' : '周' + day.label }}</text>
            <text class="caption">{{ day.date.slice(5).replace('-', '/') }}<template v-if="day.finished"> · 已完成 {{ day.finished }} 道</template></text>
          </view>
          <button class="row link add" :disabled="busy" @tap="addFor(day.date)"><uni-icons type="plusempty" color="#165b43" size="16" />选菜</button>
        </view>
        <view v-if="!day.rows.length" class="card blank" :class="{ compact: overview }">
          <text class="caption">这天还没有安排</text>
          <button v-if="!overview" class="btn secondary small" @tap="addFor(day.date)">选一道菜</button>
        </view>
        <view v-for="row in day.rows" :key="row.id" class="meal card">
          <button class="row meal-body" @tap="openRecipe(row)">
            <image class="meal-cover" :src="recipeCover(row.recipeId, row.coverImg)" mode="aspectFill" lazy-load />
            <view class="flex">
              <view class="row badges">
                <text class="slot">{{ mealLabels[row.mealSlot] }}</text>
                <text v-if="row.status !== 'planned'" class="badge" :class="{ warn: row.status === 'cooking', muted: row.status === 'skipped' }">{{ planLabels[row.status] }}</text>
              </view>
              <view class="meal-name">{{ row.recipeName }}</view>
              <view class="caption">{{ row.servings }} 人份<template v-if="row.cookingTime"> · {{ row.cookingTime }} 分钟</template></view>
            </view>
            <uni-icons type="right" color="#829386" size="17" />
          </button>
          <view v-if="row.status !== 'done'" class="between meal-actions">
            <view class="row options">
              <button v-if="row.status !== 'skipped'" class="text-action" :disabled="busy" @tap="change(row, 'skip')">跳过</button>
              <button v-if="row.status !== 'cooking'" class="text-action remove" :disabled="busy" @tap="change(row, 'remove')">移除</button>
            </view>
            <view v-if="row.status !== 'skipped'" class="row options">
              <button v-if="row.status === 'cooking'" class="btn secondary small" :disabled="busy" @tap="openCooking(row.id)">继续烹饪</button>
              <button v-if="row.status === 'cooking'" class="btn primary small" :disabled="busy" @tap="pending = row">完成烹饪</button>
              <button v-else class="btn primary small" :disabled="busy" @tap="openCooking(row.id)">开始烹饪</button>
            </view>
          </view>
        </view>
      </view>
    </template>
  </view>
  <PlanEntry v-if="adding" :date="selected" @close="adding = false" @saved="added" />
  <view v-if="pending" class="overlay">
    <view class="backdrop" @tap="!saving && (pending = undefined)" />
    <view class="sheet" @tap.stop>
      <FinishMeal :plan="pending" @busy="saving = $event" @close="pending = undefined" @done="finished" />
    </view>
  </view>
</template>

<style scoped>
@import '../recipe/meal-sheet.css';
.head { margin: 10rpx 0 24rpx; }
.head .link { gap: 6rpx; min-height: 68rpx; }
.calendar { padding: 14rpx 20rpx 4rpx; }
.weekbar { margin-bottom: 12rpx; }
.week-range { justify-content: center; min-height: 72rpx; font-weight: 600; gap: 10rpx; font-variant-numeric: tabular-nums; font-size: 27rpx; }
.week-nav { width: 68rpx; height: 68rpx; }
.dates { gap: 8rpx; }
.date { flex: 1; display: flex; flex-direction: column; align-items: center; padding: 12rpx 0 10rpx; border-radius: 20rpx; }
.weekday { font-size: 23rpx; color: #748176; }
.date-num { font-size: 32rpx; margin: 4rpx 0; font-weight: 650; }
.dot { height: 9rpx; width: 9rpx; border-radius: 50%; }
.dot.filled { background: #e18a39; }
.date.today .weekday { color: #165b43; font-weight: 700; }
.date.active { color: white; background: #165b43; }
.date.active .weekday { color: #fff; }
.date.active .dot.filled { background: #fbc57d; }
.calendar-footer { margin-top: 16rpx; border-top: 1px solid #edf0e9; padding: 0 6rpx; }
.calendar-footer .link { display: flex; align-items: center; min-height: 76rpx; }
.generator { margin: 20rpx 0; padding: 0 26rpx; background: #fff1df; border-radius: 22rpx; }
.generate-head { width: 100%; min-height: 88rpx; color: #854511; font-size: 27rpx; font-weight: 600; }
.generate-head .row { gap: 12rpx; }
.generator-form { padding: 0 0 24rpx; }
.inputs { gap: 14rpx; margin: 24rpx 0; }
.inputs label { flex: 1; min-width: 0; font-size: 23rpx; color: #5e5340; }
.inputs input { height: 72rpx; margin-top: 8rpx; padding: 0 14rpx; border-radius: 14rpx; background: white; }
.generation-error { font-size: 25rpx; margin: 0 0 20rpx; color: #a74427; }
.day-block { margin: 20rpx 0 26rpx; }
.day-heading { margin: 0 4rpx 8rpx; }
.day-heading .row { gap: 12rpx; }
.add { min-height: 78rpx; padding: 0 10rpx; }
.blank { text-align: center; padding: 56rpx 20rpx; }
.blank.compact { padding: 22rpx; }
.blank .btn { display: flex; width: fit-content; margin: 24rpx auto 0; padding: 0 42rpx; }
.meal { padding: 22rpx; margin-bottom: 18rpx; }
.meal-body { width: 100%; gap: 22rpx; text-align: left; }
.meal-cover { width: 166rpx; height: 150rpx; border-radius: 18rpx; background: #edf1e8; }
.badges { gap: 16rpx; }
.slot { font-size: 24rpx; color: #165b43; font-weight: 600; }
.meal-name { margin: 6rpx 0; font-size: 32rpx; font-weight: 650; overflow-wrap: anywhere; }
.meal-actions { margin-top: 20rpx; border-top: 1px solid #edf0e9; padding-top: 16rpx; }
.options { gap: 16rpx; }
.text-action { font-size: 25rpx; color: #526458; padding: 14rpx 12rpx; }
.remove { color: #ad4431; }
</style>
