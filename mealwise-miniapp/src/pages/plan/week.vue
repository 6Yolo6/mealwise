<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import { deletePlan, generateWeek, listPlans, mealLabels, planLabels, plusDays, recipeCover, updatePlanStatus } from '@/api/kitchen'
import type { IMealPlan, MealSlot, PlanStatus } from '@/types/kitchen'
import { today } from '@/utils/food'
import { notify } from '@/utils/request'

const monday = (value: string) => plusDays(value, -(new Date(`${value}T00:00:00Z`).getUTCDay() + 6) % 7)
const startDate = ref(monday(today()))
const weekRange = computed(() => `${startDate.value.replace(/-/g, '.')} — ${plusDays(startDate.value, 6).replace(/-/g, '.')}`)
const plans = ref<IMealPlan[]>([])
const loading = ref(false)
const generating = ref(false)
const error = ref('')
const servings = ref('2')
const timeBudgetMin = ref('30')
const timeBudgetWeekend = ref('45')
const pending = ref<IMealPlan>()
const leftoverDesc = ref('')
const quantityDesc = ref('')
const storageType = ref<'fresh' | 'fridge' | 'freeze'>('fridge')
const expireDate = ref(plusDays(today(), 1))
const saving = ref(false)
const days = computed(() => Array.from({ length: 7 }, (_, index) => {
  const date = plusDays(startDate.value, index)
  return { date, rows: plans.value.filter(row => row.planDate === date) }
}))
const todayText = today()

async function load() {
  loading.value = true
  error.value = ''
  try {
    plans.value = await listPlans(startDate.value, plusDays(startDate.value, 6))
  } catch (reason) {
    error.value = notify(reason)
  } finally {
    loading.value = false
    uni.stopPullDownRefresh()
  }
}

async function changeWeek(offset: number) {
  startDate.value = plusDays(startDate.value, 7 * offset)
  await load()
}

async function fillWeek() {
  const people = Number(servings.value)
  const weekday = Number(timeBudgetMin.value)
  const weekend = Number(timeBudgetWeekend.value)
  if (!Number.isInteger(people) || people < 1 || people > 20 || !Number.isInteger(weekday) || weekday < 1 || weekday > 1440
    || !Number.isInteger(weekend) || weekend < 1 || weekend > 1440) {
    notify('请填写有效的人数和时间上限')
    return
  }
  generating.value = true
  try {
    plans.value = await generateWeek(startDate.value, { servings: people, timeBudgetMin: weekday, timeBudgetWeekend: weekend })
    uni.showToast({ title: '本周餐次已补齐' })
  } catch (reason) {
    notify(reason)
  } finally {
    generating.value = false
  }
}

function startCook(row: IMealPlan) {
  change(row, 'cooking')
}

function finishCook(row: IMealPlan) {
  pending.value = row
  leftoverDesc.value = ''
  quantityDesc.value = ''
  expireDate.value = plusDays(today(), 1)
}

async function saveDone() {
  const row = pending.value
  if (!row || saving.value) return
  saving.value = true
  try {
    await updatePlanStatus(row.id, 'done', leftoverDesc.value.trim() ? {
      description: leftoverDesc.value.trim(), quantityDesc: quantityDesc.value.trim(), storageType: storageType.value, expireDate: expireDate.value,
    } : undefined)
    pending.value = undefined
    uni.showToast({ title: leftoverDesc.value.trim() ? '已完成并记录剩菜' : '烹饪完成' })
    await load()
  } catch (reason) {
    notify(reason)
  } finally {
    saving.value = false
  }
}

async function change(row: IMealPlan, status: PlanStatus) {
  try {
    await updatePlanStatus(row.id, status)
    uni.showToast({ title: status === 'cooking' ? '开始烹饪' : '已跳过此餐' })
    await load()
  } catch (reason) {
    notify(reason)
  }
}

function remove(row: IMealPlan) {
  uni.showModal({ title: '删除备餐', content: `确定移除“${row.recipeName}”吗？`, success: async result => {
    if (!result.confirm) return
    try { await deletePlan(row.id); await load() } catch (reason) { notify(reason) }
  } })
}

function openRecipe(id: number) { uni.navigateTo({ url: `/pages/recipe/detail?id=${id}` }) }
function openLeftovers() { uni.navigateTo({ url: '/pages/leftover/list' }) }

onLoad(query => {
  if (typeof query?.startDate === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(query.startDate)) startDate.value = monday(query.startDate)
})
onShow(load)
onPullDownRefresh(load)
</script>

<template>
  <view class="screen has-dock">
    <view class="between head"><view><view class="title">一周备餐</view><text class="caption">安排一日三餐，烹饪完成时自动扣减库存</text></view><button class="link" @tap="openLeftovers">我的剩菜 ›</button></view>
    <view class="weekbar card between">
      <button class="week-nav" @tap="changeWeek(-1)"><uni-icons type="left" size="18" color="#145a43" /></button>
      <view class="flex week-range">{{ weekRange }}</view>
      <button class="week-nav" @tap="changeWeek(1)"><uni-icons type="right" size="18" color="#145a43" /></button>
    </view>
    <view class="card generator">
      <view class="between"><view><view class="heading">智能补齐空餐次</view><text class="caption">保留已安排的餐次，优先使用临期食材</text></view><uni-icons type="sparkles" size="22" color="#bd9131" /></view>
      <view class="row inputs">
        <label><text class="caption">每餐人数</text><input v-model="servings" type="number" /></label>
        <label><text class="caption">工作日分钟</text><input v-model="timeBudgetMin" type="number" /></label>
        <label><text class="caption">周末分钟</text><input v-model="timeBudgetWeekend" type="number" /></label>
      </view>
      <button class="btn primary small" :loading="generating" :disabled="generating" @tap="fillWeek">为本周生成安排</button>
    </view>

    <view v-if="error" class="card empty"><view class="heading">计划暂时无法加载</view><text class="caption">{{ error }}</text><button class="btn secondary small" @tap="load">重新加载</button></view>
    <view v-else-if="loading && !plans.length" class="empty caption">正在读取本周安排…</view>
    <view v-else class="days">
      <view v-for="(day, index) in days" :key="day.date" class="day-block">
        <view class="day-heading between"><view class="row"><text class="day-title">{{ day.date === todayText ? '今天' : '周' + '一二三四五六日'[(index + 1) % 7] }}</text><text class="caption">{{ day.date.slice(5).replace('-', '/') }}</text></view><text class="caption">{{ day.rows.length }} 餐</text></view>
        <view v-if="!day.rows.length" class="empty-day caption">还没有安排</view>
        <view v-for="row in day.rows" :key="row.id" class="meal card">
          <image class="meal-cover" :src="recipeCover(row.recipeId, row.coverImg)" mode="aspectFill" @tap="openRecipe(row.recipeId)" />
          <view class="meal-body flex">
            <view class="between"><text class="badge muted">{{ mealLabels[row.mealSlot as MealSlot] || row.mealSlot }}</text><text class="badge" :class="{ warn: row.status === 'cooking', muted: row.status === 'skipped' || row.status === 'done' }">{{ planLabels[row.status] }}</text></view>
            <view class="meal-name" @tap="openRecipe(row.recipeId)">{{ row.recipeName }}</view>
            <text class="caption">{{ row.servings }} 人份<template v-if="row.cookingTime"> · {{ row.cookingTime }} 分钟</template></text>
            <view class="row meal-actions">
              <button v-if="row.status === 'planned'" class="btn secondary small" @tap="startCook(row)">开始烹饪</button>
              <button v-if="row.status === 'cooking'" class="btn primary small" @tap="finishCook(row)">完成烹饪</button>
              <button v-if="row.status === 'planned' || row.status === 'cooking'" class="text-action" @tap="change(row, 'skipped')">跳过</button>
              <button v-if="row.status === 'planned' || row.status === 'skipped'" class="text-action danger-text" @tap="remove(row)">移除</button>
            </view>
          </view>
        </view>
      </view>
    </view>
  </view>

  <view v-if="pending" class="overlay">
    <view class="backdrop" @tap="!saving && (pending = undefined)" />
    <view class="sheet" @tap.stop>
      <view class="between"><view class="heading">完成烹饪</view><button class="close" :disabled="saving" @tap="pending = undefined">×</button></view>
      <text class="caption helper">保存后会按临期先出的顺序扣减共享库存。可选填写剩菜记录。</text>
      <view class="form-row"><text class="caption">剩菜描述</text><input v-model="leftoverDesc" maxlength="256" placeholder="例如：番茄炒蛋" /></view>
      <view v-if="leftoverDesc.trim()" class="form-row"><text class="caption">剩余份量</text><input v-model="quantityDesc" maxlength="64" placeholder="例如：半碗" /></view>
      <view v-if="leftoverDesc.trim()" class="form-row"><text class="caption">保存方式</text><view class="storage row"><button v-for="(label, value) in { fridge: '冷藏', freeze: '冷冻', fresh: '常温' }" :key="value" class="pill" :class="{ active: storageType === value }" @tap="storageType = value as 'fridge' | 'freeze' | 'fresh'">{{ label }}</button></view></view>
      <view v-if="leftoverDesc.trim()" class="form-row between"><text class="caption">预计吃完</text><picker mode="date" :value="expireDate" :start="today()" :end="plusDays(today(), 30)" @change="expireDate = $event.detail.value"><text class="date-picker">{{ expireDate }} ›</text></picker></view>
      <button class="btn primary submit" :loading="saving" :disabled="saving" @tap="saveDone">完成并扣减库存</button>
    </view>
  </view>
</template>

<style scoped>
.head { margin: 14rpx 0 26rpx; align-items: end; }
.head .caption { display: block; margin-top: 8rpx; }
.weekbar { padding: 18rpx 22rpx; }
.week-range { text-align: center; font-weight: 600; }
.week-nav { width: 60rpx; height: 60rpx; }
.generator { margin-top: 18rpx; border-color: #e7ebd3; background: #fcfced; }
.inputs { gap: 12rpx; margin: 16rpx 0; }
.inputs label { flex: 1; min-width: 0; }
.inputs .caption { font-size: 22rpx; }
.inputs input { height: 64rpx; margin-top: 6rpx; padding: 0 12rpx; border-radius: 14rpx; background: white; }
.days { margin-top: 26rpx; }
.day-block { margin-bottom: 30rpx; }
.day-heading { padding: 0 8rpx 12rpx; }
.day-title { font-size: 31rpx; font-weight: 650; margin-right: 14rpx; }
.empty-day { padding: 22rpx; text-align: center; border: 1px dashed #dce3d9; border-radius: 20rpx; }
.meal { display: flex; gap: 18rpx; padding: 16rpx; margin-bottom: 14rpx; }
.meal-cover { flex: 0 0 166rpx; width: 166rpx; height: 184rpx; border-radius: 18rpx; background: #edf1e8; }
.meal-body { min-width: 0; }
.meal-name { margin: 8rpx 0 4rpx; font-size: 29rpx; font-weight: 650; }
.meal-actions { gap: 12rpx; margin-top: 12rpx; flex-wrap: wrap; }
.meal-actions .btn { padding: 0 18rpx; }
.text-action { font-size: 24rpx; color: #526458; padding: 12rpx; }
.danger-text { color: #b44130; }
.overlay { position: fixed; z-index: 10; inset: 0; display: flex; align-items: end; }
.backdrop { position: absolute; inset: 0; background: #15271f88; }
.sheet { position: relative; width: 100%; max-height: 82vh; overflow-y: auto; padding: 36rpx 34rpx calc(32rpx + env(safe-area-inset-bottom)); border-radius: 34rpx 34rpx 0 0; background: #f8f9f4; }
.close { width: 56rpx; height: 56rpx; font-size: 44rpx; color: #68796e; }
.helper { display: block; margin: 10rpx 0 22rpx; }
.form-row { margin-top: 18rpx; }
.form-row > .caption { display: block; margin-bottom: 8rpx; }
.form-row input { height: 76rpx; padding: 0 18rpx; border: 1px solid #e4e9df; border-radius: 16rpx; background: white; }
.storage { flex-wrap: wrap; gap: 6rpx; }
.date-picker { display: block; min-width: 220rpx; padding: 18rpx; border-radius: 14rpx; background: white; text-align: right; }
.submit { margin-top: 28rpx; }
</style>
