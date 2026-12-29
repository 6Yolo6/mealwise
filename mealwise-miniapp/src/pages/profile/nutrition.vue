<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { exportWeeklyReportPdf, getWeeklyNutrition, type IWeeklyNutrition } from '@/api/nutrition'
import { notify } from '@/utils/request'

const report = ref<IWeeklyNutrition>()
const loading = ref(true)
const error = ref('')
const exporting = ref(false)
const activeIndex = ref(6)

const maxCalories = computed(() => {
  const values = report.value?.daily.map(day => Number(day.calories) || 0) || [0]
  return Math.max(400, ...values)
})

const activeDay = computed(() => report.value?.daily[activeIndex.value])

function barHeight(calories: number) {
  const ratio = Math.min(1, Math.max(0, (Number(calories) || 0) / maxCalories.value))
  return `${Math.round(ratio * 100)}%`
}

function shortDay(dateStr: string) {
  return dateStr.slice(5)
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const selectedDate = activeDay.value?.date
    report.value = await getWeeklyNutrition()
    const previous = report.value.daily.findIndex(day => day.date === selectedDate)
    if (previous >= 0) {
      activeIndex.value = previous
      return
    }
    const lastWithMeals = [...report.value.daily].reverse().findIndex(d => d.mealsCount > 0)
    activeIndex.value = lastWithMeals >= 0 ? report.value.daily.length - 1 - lastWithMeals : report.value.daily.length - 1
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '暂时无法获取营养统计'
  } finally {
    loading.value = false
  }
}

async function onExportPdf() {
  if (exporting.value || loading.value || !report.value) return
  exporting.value = true
  try {
    await exportWeeklyReportPdf(report.value?.startDate)
    uni.showToast({ title: '周报 PDF 已生成', icon: 'success' })
  } catch (reason) {
    notify(reason)
  } finally {
    exporting.value = false
  }
}

onShow(load)
</script>

<template>
  <view class="screen">
    <view v-if="loading && !report" class="empty caption">正在统计近 7 天营养数据…</view>
    <view v-if="error" class="card empty load-error">
      <view class="heading">{{ report ? '刷新失败，正在显示上次统计' : '暂时无法查看营养统计' }}</view>
      <text class="caption">{{ error }}</text>
      <button class="btn secondary" @tap="load">重新加载</button>
    </view>
    <template v-if="report">
      <view v-if="!report.totalMeals" class="card empty no-meals">
        <view class="heading">近 7 天还没有完成的餐次</view>
        <text class="caption">完成烹饪后，这里会汇总餐次和营养估算。</text>
        <navigator class="btn primary" open-type="switchTab" url="/pages/recommend/index">去选菜谱</navigator>
      </view>
      <template v-else>
      <view class="hero-card">
        <view class="between">
          <view>
            <text class="hero-label">近 7 天日均热量估算</text>
            <view class="hero-kcal">{{ report.avgDailyCalories }} <text class="hero-unit">kcal / 天</text></view>
          </view>
          <view class="hero-badge">{{ report.totalMeals }} 餐已完成</view>
        </view>
        <view class="hero-period">{{ report.startDate }} 至 {{ report.endDate }} · 累计 {{ report.totalCalories }} kcal</view>
      </view>

      <view class="card chart-card">
        <view class="between chart-head">
          <view>
            <view class="heading">7 天热量趋势</view>
            <text class="caption">点击日期柱查看当日明细</text>
          </view>
          <text v-if="activeDay" class="badge">{{ shortDay(activeDay.date) }} · {{ activeDay.calories }} kcal</text>
        </view>

        <view class="bars">
          <button
            v-for="(day, index) in report.daily"
            :key="day.date"
            class="bar-col"
            :class="{ selected: activeIndex === index }"
            @tap="activeIndex = index"
          >
            <text class="bar-val">{{ Math.round(day.calories) || '' }}</text>
            <view class="bar-track">
              <view class="bar-fill" :class="{ zero: day.calories <= 0 }" :style="{ height: barHeight(day.calories) }" />
            </view>
            <text class="bar-date">{{ shortDay(day.date) }}</text>
          </button>
        </view>

        <view v-if="activeDay" class="day-detail between">
          <view class="detail-item"><text class="caption">烹饪餐数</text><text class="detail-val">{{ activeDay.mealsCount }} 餐</text></view>
          <view class="detail-item"><text class="caption">蛋白质</text><text class="detail-val">{{ activeDay.protein }}g</text></view>
          <view class="detail-item"><text class="caption">脂肪</text><text class="detail-val">{{ activeDay.fat }}g</text></view>
          <view class="detail-item"><text class="caption">碳水</text><text class="detail-val">{{ activeDay.carb }}g</text></view>
        </view>
      </view>

      <view v-if="report.totalProtein || report.totalFat || report.totalCarb" class="card macro-card">
        <view class="heading">三大营养素供能占比</view>
        <text class="caption">按已完成的备餐记录与标准食材营养表汇总</text>

        <view class="macro-stack">
          <view class="seg protein" :style="{ width: `${report.macroRatio.proteinPct}%` }" />
          <view class="seg fat" :style="{ width: `${report.macroRatio.fatPct}%` }" />
          <view class="seg carb" :style="{ width: `${report.macroRatio.carbPct}%` }" />
        </view>

        <view class="macro-grid">
          <view class="macro-box">
            <view class="row"><view class="dot protein" /><text class="caption">蛋白质</text></view>
            <view class="macro-num">{{ report.totalProtein }}g</view>
            <text class="caption">{{ report.macroRatio.proteinPct }}%</text>
          </view>
          <view class="macro-box">
            <view class="row"><view class="dot fat" /><text class="caption">脂肪</text></view>
            <view class="macro-num">{{ report.totalFat }}g</view>
            <text class="caption">{{ report.macroRatio.fatPct }}%</text>
          </view>
          <view class="macro-box">
            <view class="row"><view class="dot carb" /><text class="caption">碳水</text></view>
            <view class="macro-num">{{ report.totalCarb }}g</view>
            <text class="caption">{{ report.macroRatio.carbPct }}%</text>
          </view>
        </view>
      </view>

      <view v-else class="card macro-card caption">已完成的餐次缺少营养素数据，暂时无法计算供能占比。</view>
      </template>
      <view class="card export-card between">
        <view class="flex">
          <view class="heading">饮食与冰箱周报 PDF</view>
          <text class="caption">包含 7 天餐单、热量营养明细与浪费率统计</text>
        </view>
        <button class="btn primary small export-btn" :loading="exporting" :disabled="exporting || loading" @tap="onExportPdf">
          <uni-icons type="download" color="#fff" size="18" />导出 PDF
        </button>
      </view>
    </template>
  </view>
</template>

<style scoped>
.load-error, .no-meals { margin-bottom: 22rpx; }
.load-error { padding-block: 32rpx; }
.hero-card {
  padding: 36rpx 32rpx;
  border-radius: 34rpx;
  background: linear-gradient(135deg, #145a43 0%, #1d7356 100%);
  color: #fff;
  margin-bottom: 22rpx;
}
.hero-label { font-size: 24rpx; color: #d6eadc; }
.hero-kcal { font-size: 54rpx; font-weight: 700; line-height: 1.2; margin-top: 8rpx; font-variant-numeric: tabular-nums; }
.hero-unit { font-size: 24rpx; font-weight: 500; color: #d6eadc; }
.hero-badge { padding: 10rpx 20rpx; border-radius: 999px; background: rgba(229, 244, 118, 0.2); color: #e5f476; font-size: 24rpx; font-weight: 600; }
.hero-period { margin-top: 20rpx; padding-top: 18rpx; border-top: 1px solid rgba(255, 255, 255, 0.16); font-size: 23rpx; color: #d6eadc; }
.chart-card, .macro-card, .export-card { margin-bottom: 22rpx; }
.bars { display: flex; align-items: flex-end; justify-content: space-between; gap: 10rpx; height: 290rpx; margin: 28rpx 0 22rpx; padding: 10rpx 4rpx 0; }
.bar-col { flex: 1; min-width: 0; height: 100%; display: flex; flex-direction: column; align-items: center; justify-content: flex-end; gap: 10rpx; }
.bar-val { font-size: 20rpx; color: #66786d; min-height: 28rpx; font-variant-numeric: tabular-nums; }
.bar-track { width: 34rpx; flex: 1; background: #eff3ec; border-radius: 999px; display: flex; align-items: flex-end; overflow: hidden; }
.bar-fill { width: 100%; border-radius: 999px; background: linear-gradient(180deg, #43a378 0%, #145a43 100%); transition: height .25s ease; }
.bar-fill.zero { background: #d6dfd8; }
.bar-col.selected .bar-fill { background: linear-gradient(180deg, #d8ee69 0%, #145a43 100%); }
.bar-col.selected .bar-date { color: #145a43; font-weight: 700; }
.bar-date { font-size: 21rpx; color: #6d7f74; }
.day-detail { padding: 18rpx 20rpx; border-radius: 20rpx; background: #f6f8f3; }
.detail-item { text-align: center; flex: 1; }
.detail-val { display: block; font-size: 27rpx; font-weight: 700; color: #182f26; margin-top: 4rpx; font-variant-numeric: tabular-nums; }
.macro-stack { display: flex; height: 22rpx; border-radius: 999px; overflow: hidden; background: #edf1ea; margin: 24rpx 0; gap: 4rpx; }
.seg { height: 100%; min-width: 0; }
.protein { background: #145a43; }
.fat { background: #e89b3c; }
.carb { background: #6cb882; }
.macro-grid { display: flex; gap: 16rpx; }
.macro-box { flex: 1; padding: 18rpx 16rpx; border-radius: 20rpx; background: #f7f9f4; }
.macro-box .row { gap: 8rpx; }
.dot { width: 14rpx; height: 14rpx; border-radius: 50%; }
.macro-num { font-size: 32rpx; font-weight: 700; margin: 8rpx 0 2rpx; font-variant-numeric: tabular-nums; }
.export-btn { padding: 0 26rpx; flex-shrink: 0; }
</style>
