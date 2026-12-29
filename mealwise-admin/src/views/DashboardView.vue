<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, shallowRef } from 'vue'
import { ArrowRight, Loading, Refresh, Warning } from '@element-plus/icons-vue'
import { init, use, type ECharts } from 'echarts/core'
import { BarChart, LineChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { getDashboard, type DashboardData } from '@/api/admin'
import { requestError } from '@/api/http'

use([BarChart, LineChart, GridComponent, LegendComponent, TooltipComponent, CanvasRenderer])

const loading = ref(true)
const error = ref('')
const data = shallowRef<DashboardData>()
const months = ref(6)
const updatedAt = ref('')
const inventoryBox = ref<HTMLDivElement>()
const recognitionBox = ref<HTMLDivElement>()
let inventoryChart: ECharts | undefined
let recognitionChart: ECharts | undefined
const resize = new ResizeObserver(() => {
  inventoryChart?.resize()
  recognitionChart?.resize()
})

const inventory = computed(() => {
  const period = data.value?.wasteTrend || []
  const added = period.reduce((sum, point) => sum + point.addedLots, 0)
  const consumed = period.reduce((sum, point) => sum + point.consumedLots, 0)
  const expired = period.reduce((sum, point) => sum + point.expiredLots, 0)
  return { added, consumed, expired, hasData: added + consumed + expired > 0 }
})
const weekTotal = computed(() => data.value?.recognitionTrend.reduce((sum, point) => sum + point.count, 0) ?? 0)

function drawCharts() {
  if (!data.value || !inventoryBox.value || !recognitionBox.value) return
  const { wasteTrend, recognitionTrend } = data.value
  const axis = { type: 'category', axisTick: { show: false }, axisLine: { lineStyle: { color: '#d8e1d8' } }, axisLabel: { color: '#607168' } }
  const counts = { type: 'value', minInterval: 1, splitLine: { lineStyle: { color: '#e9eee9' } } }
  const tooltip = { trigger: 'axis', confine: true, renderMode: 'richText' }
  if (!inventoryChart) {
    inventoryChart = init(inventoryBox.value)
    resize.observe(inventoryBox.value)
  }
  if (!recognitionChart) {
    recognitionChart = init(recognitionBox.value)
    resize.observe(recognitionBox.value)
  }
  inventoryChart.setOption({
    tooltip,
    legend: { bottom: 0, itemWidth: 13, itemHeight: 9, itemGap: 12, textStyle: { color: '#52665b' } },
    grid: { containLabel: true, top: 14, left: 4, right: 4, bottom: 42 },
    xAxis: {
      ...axis,
      data: wasteTrend.map(point => point.month),
      axisLabel: { ...axis.axisLabel, showMaxLabel: true, formatter: (month: string) => Number(month.slice(5)) + '月' },
    },
    yAxis: [counts, { type: 'value', min: 0, max: 100, axisLabel: { formatter: '{value}%' }, splitLine: { show: false } }],
    series: [
      { name: '入库', type: 'bar', barMaxWidth: 24, itemStyle: { color: '#96c3a8', borderRadius: [3, 3, 0, 0] }, data: wasteTrend.map(point => point.addedLots) },
      { name: '消耗', type: 'bar', barMaxWidth: 24, itemStyle: { color: '#185d44', borderRadius: [3, 3, 0, 0] }, data: wasteTrend.map(point => point.consumedLots) },
      { name: '过期', type: 'bar', barMaxWidth: 24, itemStyle: { color: '#edc38d', borderRadius: [3, 3, 0, 0] }, data: wasteTrend.map(point => point.expiredLots) },
      {
        name: '浪费率', type: 'line', yAxisIndex: 1, itemStyle: { color: '#bc5d26' }, symbolSize: 7,
        tooltip: { valueFormatter: (value: number | null) => value == null ? '—' : value + '%' },
        data: wasteTrend.map(point => point.consumedLots + point.expiredLots ? Number(point.wasteRate) : null),
      },
    ],
  })
  recognitionChart.setOption({
    tooltip,
    grid: { containLabel: true, top: 14, left: 4, right: 8, bottom: 14 },
    xAxis: { ...axis, axisLabel: { ...axis.axisLabel, showMaxLabel: true }, data: recognitionTrend.map(point => point.date.slice(5).replace('-', '/')) },
    yAxis: counts,
    series: [{
      name: '识别次数', type: 'line', symbolSize: 7, itemStyle: { color: '#185d44' },
      areaStyle: { color: 'rgba(82, 157, 115, .18)' }, data: recognitionTrend.map(point => point.count),
    }],
  })
}

async function load(period = months.value) {
  loading.value = true
  error.value = ''
  try {
    data.value = await getDashboard(period)
    months.value = period
    updatedAt.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
    await nextTick()
    drawCharts()
  } catch (reason) {
    error.value = requestError(reason)
  } finally {
    loading.value = false
  }
}

onMounted(() => load())
onUnmounted(() => {
  resize.disconnect()
  inventoryChart?.dispose()
  recognitionChart?.dispose()
})
</script>

<template>
  <header class="page-header">
    <h1>数据看板</h1>
    <div class="refresh">
      <span v-if="updatedAt" class="muted">更新于 {{ updatedAt }}</span>
      <el-button :icon="Refresh" :loading="loading" @click="load()">刷新数据</el-button>
    </div>
  </header>
  <div v-if="!data" class="panel request-state" role="status">
    <el-icon v-if="loading" class="is-loading"><Loading /></el-icon>
    <el-icon v-else><Warning /></el-icon>
    {{ loading ? '正在加载看板…' : error }}
    <el-button v-if="error" @click="load()">重新加载</el-button>
  </div>
  <div v-else :aria-busy="loading">
    <el-alert v-if="error" type="warning" :closable="false" show-icon :title="'刷新失败，当前显示上次结果。' + error" />
    <section class="panel summary" aria-label="运营概览">
      <router-link to="/users">
        <span>近 30 天活跃用户 <el-icon><ArrowRight /></el-icon></span>
        <strong>{{ data.activeUsers30d.toLocaleString() }}</strong>
        <span class="muted">累计注册 {{ data.totalUsers.toLocaleString() }} 人</span>
      </router-link>
      <router-link to="/foods">
        <span>食材词典 <el-icon><ArrowRight /></el-icon></span>
        <strong>{{ data.totalFoodItems.toLocaleString() }}</strong>
        <span class="muted">管理食材与别名</span>
      </router-link>
      <router-link to="/recipes">
        <span>菜谱总数 <el-icon><ArrowRight /></el-icon></span>
        <strong>{{ data.totalRecipes.toLocaleString() }}</strong>
        <span class="muted">管理菜谱与用料</span>
      </router-link>
      <div>
        <span>推荐点击率</span>
        <strong>{{ data.recommendViews ? data.recommendCtr + '%' : '—' }}</strong>
        <span class="muted">曝光 {{ data.recommendViews.toLocaleString() }} · 点击 {{ data.recommendClicks.toLocaleString() }}</span>
      </div>
    </section>

    <div class="charts">
      <section class="panel trend">
        <div class="trend-header">
          <h2>库存流转与浪费率</h2>
          <el-select :model-value="months" aria-label="库存统计周期" :disabled="loading" @change="load">
            <el-option v-for="period in [3, 6, 12]" :key="period" :label="'近 ' + period + ' 个月'" :value="period" />
          </el-select>
        </div>
        <p class="muted">入库 {{ inventory.added }} 批 · 消耗 {{ inventory.consumed }} 批 · 过期 {{ inventory.expired }} 批</p>
        <div class="chart-area">
          <div ref="inventoryBox" class="plot" :class="{ empty: !inventory.hasData }" />
          <p v-if="!inventory.hasData" class="no-data">所选时段暂无库存变动</p>
        </div>
        <p class="note muted">浪费率 = 过期批次 ÷（消耗批次 + 过期批次）</p>
      </section>
      <section class="panel trend">
        <div class="trend-header"><h2>近 7 天识别次数</h2></div>
        <p class="muted">近 7 天 {{ weekTotal.toLocaleString() }} 次 · 累计 {{ data.totalRecognitions.toLocaleString() }} 次</p>
        <div class="chart-area">
          <div ref="recognitionBox" class="plot" :class="{ empty: !weekTotal }" />
          <p v-if="!weekTotal" class="no-data">近 7 天暂无识别记录</p>
        </div>
        <p class="note muted">统计服务端记录的拍照识别和语音解析次数</p>
      </section>
    </div>
  </div>
</template>

<style scoped>
.refresh, .trend-header, .summary > * > span:first-child { display: flex; align-items: center; gap: 12px; }
.el-alert { margin-bottom: 16px; }
.summary { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); margin-bottom: 20px; overflow: hidden; }
.summary > * { display: grid; gap: 5px; padding: 22px clamp(16px, 2vw, 30px); overflow-wrap: anywhere; }
.summary > * + * { border-left: 1px solid var(--line); }
.summary a:hover { background: var(--wash); }
.summary > * > span:first-child { justify-content: space-between; font-weight: 500; }
.summary .el-icon { color: var(--muted); }
.summary strong { font-size: clamp(28px, 2.4vw, 36px); line-height: 1.35; color: var(--green); }
.charts { display: grid; grid-template-columns: 1.45fr 1fr; gap: 20px; }
.trend { padding: 20px 24px; }
.trend-header { min-height: 36px; margin-bottom: 8px; justify-content: space-between; flex-wrap: wrap; }
.trend-header .el-select { width: 118px; }
.chart-area { position: relative; margin: 20px 0; }
.plot { height: 288px; width: 100%; }
.empty { visibility: hidden; }
.no-data { position: absolute; inset: 0; display: grid; place-items: center; color: var(--muted); }
.note { border-top: 1px solid var(--line); padding-top: 14px; }
@media (max-width: 1120px) {
  .charts { grid-template-columns: 1fr; }
}
@media (max-width: 800px), (min-width: 981px) and (max-width: 1080px) {
  .summary { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .summary > *:nth-child(odd) { border-left: 0; }
  .summary > *:nth-child(n+3) { border-top: 1px solid var(--line); }
  .summary > * { padding: 16px; }
}
@media (max-width: 580px) {
  .summary > * { padding: 13px; font-size: 13px; }
  .summary > * > span:first-child { gap: 3px; }
  .muted { font-size: 12px; }
  .charts { gap: 14px; }
  .trend { padding: 16px 14px; }
  .trend-header { gap: 6px; }
  .trend-header h2 { font-size: 16px; }
  .plot { height: 232px; }
}
@media (max-width: 375px) {
  .refresh span { display: none; }
}
</style>
