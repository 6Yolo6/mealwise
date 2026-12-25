<script setup lang="ts">
import { nextTick, onMounted, onUnmounted, ref } from 'vue'
import * as echarts from 'echarts'
import { getDashboard, type DashboardData } from '@/api/admin'

const loading = ref(false)
const data = ref<DashboardData | null>(null)
const wasteChartRef = ref<HTMLDivElement | null>(null)
const recChartRef = ref<HTMLDivElement | null>(null)
let wasteChart: echarts.ECharts | null = null
let recChart: echarts.ECharts | null = null

function renderCharts() {
  if (!data.value) return
  if (wasteChartRef.value) {
    wasteChart ??= echarts.init(wasteChartRef.value)
    wasteChart.setOption({
      tooltip: { trigger: 'axis' },
      legend: { bottom: 0, textStyle: { color: '#55685d' } },
      grid: { top: 24, left: 48, right: 48, bottom: 40 },
      xAxis: { type: 'category', data: data.value.wasteTrend.map(item => item.month) },
      yAxis: [
        { type: 'value', name: '批次数', minInterval: 1 },
        { type: 'value', name: '浪费率%', max: 100 },
      ],
      series: [
        { name: '入库批次', type: 'bar', barMaxWidth: 24, itemStyle: { color: '#8ac99c', borderRadius: [4, 4, 0, 0] }, data: data.value.wasteTrend.map(i => i.addedLots) },
        { name: '消耗批次', type: 'bar', barMaxWidth: 24, itemStyle: { color: '#145a43', borderRadius: [4, 4, 0, 0] }, data: data.value.wasteTrend.map(i => i.consumedLots) },
        { name: '浪费率(%)', type: 'line', yAxisIndex: 1, smooth: true, itemStyle: { color: '#d97706' }, data: data.value.wasteTrend.map(i => Number(i.wasteRate)) },
      ],
    })
  }
  if (recChartRef.value) {
    recChart ??= echarts.init(recChartRef.value)
    recChart.setOption({
      tooltip: { trigger: 'axis' },
      grid: { top: 24, left: 40, right: 24, bottom: 32 },
      xAxis: { type: 'category', data: data.value.recognitionTrend.map(item => item.date.slice(5)) },
      yAxis: { type: 'value', minInterval: 1 },
      series: [
        {
          name: '识别调用次数',
          type: 'line',
          smooth: true,
          symbolSize: 8,
          itemStyle: { color: '#145a43' },
          areaStyle: { color: 'rgba(20, 90, 67, 0.14)' },
          data: data.value.recognitionTrend.map(item => item.count),
        },
      ],
    })
  }
}

function handleResize() {
  wasteChart?.resize()
  recChart?.resize()
}

async function load() {
  loading.value = true
  try {
    data.value = await getDashboard(6)
    await nextTick()
    renderCharts()
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void load()
  window.addEventListener('resize', handleResize)
})

onUnmounted(() => {
  window.removeEventListener('resize', handleResize)
  wasteChart?.dispose()
  recChart?.dispose()
})
</script>

<template>
  <div v-loading="loading">
    <div class="kpi-grid">
      <div class="page-card kpi-card accent">
        <div class="kpi-label">近 30 天活跃用户</div>
        <div class="kpi-value num">{{ data?.activeUsers30d ?? 0 }}</div>
        <div class="kpi-sub">累计注册用户 {{ data?.totalUsers ?? 0 }} 人</div>
      </div>
      <div class="page-card kpi-card">
        <div class="kpi-label">AI 识别 / 语音解析</div>
        <div class="kpi-value num">{{ data?.totalRecognitions ?? 0 }}</div>
        <div class="kpi-sub">累计入库识别调用次数</div>
      </div>
      <div class="page-card kpi-card">
        <div class="kpi-label">推荐点击率 (CTR)</div>
        <div class="kpi-value num">{{ data?.recommendCtr ?? 0 }}%</div>
        <div class="kpi-sub">曝光 {{ data?.recommendViews ?? 0 }} · 点击 {{ data?.recommendClicks ?? 0 }}</div>
      </div>
      <div class="page-card kpi-card">
        <div class="kpi-label">内容资产规模</div>
        <div class="kpi-value num">{{ data?.totalRecipes ?? 0 }} / {{ data?.totalFoodItems ?? 0 }}</div>
        <div class="kpi-sub">官方菜谱数 / 食材词典数</div>
      </div>
    </div>

    <div class="charts-grid">
      <div class="page-card chart-panel">
        <div class="panel-head">
          <div>
            <div class="panel-title">近 6 个月库存流转与浪费率趋势</div>
            <div class="panel-sub">按库存流水统计每月入库、消耗及过期浪费占比</div>
          </div>
          <el-button size="small" @click="load">刷新数据</el-button>
        </div>
        <div ref="wasteChartRef" class="chart-box" />
      </div>
      <div class="page-card chart-panel">
        <div class="panel-head">
          <div>
            <div class="panel-title">近 7 天 AI 识别活跃度</div>
            <div class="panel-sub">包含拍照识别与语音快速入库解析</div>
          </div>
        </div>
        <div ref="recChartRef" class="chart-box" />
      </div>
    </div>
  </div>
</template>

<style scoped>
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 20px;
}
.kpi-card.accent {
  background: linear-gradient(135deg, #145a43 0%, #1f7457 100%);
  color: #ffffff;
  border-color: #145a43;
}
.kpi-label { font-size: 13px; opacity: 0.78; }
.kpi-value { font-size: 32px; font-weight: 700; margin: 10px 0 6px; letter-spacing: -0.5px; }
.kpi-sub { font-size: 12px; opacity: 0.75; }
.charts-grid {
  display: grid;
  grid-template-columns: 1.35fr 1fr;
  gap: 16px;
}
.panel-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 12px;
}
.panel-title { font-size: 16px; font-weight: 700; color: #182f26; }
.panel-sub { font-size: 12px; color: #6c7f74; margin-top: 2px; }
.chart-box { width: 100%; height: 320px; }
@media (max-width: 1100px) {
  .kpi-grid { grid-template-columns: repeat(2, 1fr); }
  .charts-grid { grid-template-columns: 1fr; }
}
</style>
