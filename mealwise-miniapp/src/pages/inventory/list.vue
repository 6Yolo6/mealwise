<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue'
import { onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import FoodCard from '@/components/FoodCard.vue'
import VoiceEntrySheet from '@/components/VoiceEntrySheet.vue'
import { batchDeleteInventory, getInventory } from '@/api/inventory'
import { useInventoryStore } from '@/store/inventory'
import type { IInventoryItem } from '@/types'
import { categories } from '@/utils/food'
import { notify, wechatClient } from '@/utils/request'

const store = useInventoryStore()
const statuses = [
  { value: 0, label: '全部' }, { value: 5, label: '可用' }, { value: 1, label: '正常' },
  { value: 2, label: '临期' }, { value: 3, label: '已过期' }, { value: 4, label: '已用完' },
]
const categoryNames = ['', ...categories]
const category = ref('')
const status = ref(0)
const keyword = ref('')
const items = ref<IInventoryItem[]>([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const highlighted = ref<number[]>([])
const batchMode = ref(false)
const selectedIds = ref<number[]>([])
const deleting = ref(false)
const voiceOpen = ref(false)
const filtered = computed(() => Boolean(keyword.value.trim() || status.value || category.value))
const summary = computed(() => {
  if (!items.value.length && (loading.value || error.value)) return '食材库存'
  const amount = '共 ' + total.value + ' 条'
  if (status.value === 5) return amount + ' · 含临期'
  if (status.value === 2) return amount + ' · 2 天内到期'
  return amount + '库存'
})
const allLoadedSelected = computed(() => items.value.length > 0 && items.value.every(item => selectedIds.value.includes(item.id)))
const retryNext = ref(false)
let page = 0
let version = 0
let searchTimer: ReturnType<typeof setTimeout>
let highlightTimer: ReturnType<typeof setTimeout>

async function load(next = false) {
  if (next && (loading.value || items.value.length >= total.value)) return
  clearTimeout(searchTimer)
  const requestId = ++version
  loading.value = true
  error.value = ''
  try {
    const result = await getInventory({
      page: next ? page + 1 : 1, size: 30, keyword: keyword.value.trim(), category: category.value,
      ...(status.value ? { status: status.value } : {}),
    })
    if (requestId !== version) return
    items.value = next ? [...items.value, ...result.records] : result.records
    if (!next) selectedIds.value = selectedIds.value.filter(id => items.value.some(item => item.id === id))
    total.value = result.total
    page = result.current
    if (store.savedIds.length) {
      highlighted.value = store.savedIds
      store.savedIds = []
      clearTimeout(highlightTimer)
      highlightTimer = setTimeout(() => { highlighted.value = [] }, 4500)
      await nextTick()
      const saved = items.value.find(item => highlighted.value.includes(item.id))
      if (saved) uni.pageScrollTo({ selector: `#item-${saved.id}`, offsetTop: -18, duration: 300 })
      else uni.pageScrollTo({ scrollTop: 0, duration: 300 })
      uni.showToast({ title: '库存已更新', icon: 'success' })
    }
  } catch (reason) {
    if (requestId !== version) return
    retryNext.value = next
    error.value = reason instanceof Error ? reason.message : '请检查网络后重试'
  } finally {
    if (requestId === version) loading.value = false
    uni.stopPullDownRefresh()
  }
}

function filter(name: string, state: number) {
  if (deleting.value) return
  category.value = name
  status.value = state
  items.value = []
  selectedIds.value = []
  load()
}

function reset(state = 0) {
  keyword.value = ''
  filter('', state)
}

function addMatch() {
  uni.navigateTo({ url: '/pages/inventory/add?name=' + encodeURIComponent(keyword.value.trim()) })
}

function toggleBatch() {
  if (deleting.value) return
  batchMode.value = !batchMode.value
  selectedIds.value = []
}

function toggleLoaded() {
  if (deleting.value) return
  selectedIds.value = allLoadedSelected.value ? [] : items.value.map(item => item.id)
}

function onCardTap(item: IInventoryItem) {
  if (deleting.value) return
  if (!batchMode.value) return store.edit(item)
  if (selectedIds.value.includes(item.id)) {
    selectedIds.value = selectedIds.value.filter(id => id !== item.id)
  } else if (selectedIds.value.length >= 100) {
    notify('每次最多选 100 条')
  } else {
    selectedIds.value = [...selectedIds.value, item.id]
  }
}

async function confirmBatchDelete() {
  if (!selectedIds.value.length || deleting.value) return
  const ids = [...selectedIds.value]
  deleting.value = true
  try {
    const result = await uni.showModal({
      title: `删除选中的 ${ids.length} 条库存？`,
      content: '删除后无法恢复。', confirmText: '删除', confirmColor: '#b44130',
    })
    if (!result.confirm) return
    await batchDeleteInventory(ids)
    selectedIds.value = []
    batchMode.value = false
    items.value = items.value.filter(item => !ids.includes(item.id))
    total.value = Math.max(0, total.value - ids.length)
    uni.showToast({ title: '已删除', icon: 'success' })
    await load()
  } catch (reason) {
    notify(reason)
  } finally {
    deleting.value = false
  }
}

function onScanBarcode() {
  if (!wechatClient || typeof uni.scanCode !== 'function') {
    uni.showToast({ title: '扫码功能请在微信小程序端使用，也可手动搜索入库', icon: 'none', duration: 2400 })
    uni.navigateTo({ url: '/pages/inventory/add' })
    return
  }
  uni.scanCode({
    scanType: ['barCode', 'qrCode'],
    success: res => {
      const code = (res.result || '').trim()
      if (!code) return
      uni.navigateTo({ url: `/pages/inventory/add?note=${encodeURIComponent(`条码 ${code}`.slice(0, 256))}` })
    },
    fail: err => {
      if (!String(err?.errMsg || '').includes('cancel')) notify('未能识别条码，请手动输入')
    },
  })
}

watch(keyword, () => {
  clearTimeout(searchTimer)
  version++
  items.value = []
  selectedIds.value = []
  error.value = ''
  loading.value = true
  searchTimer = setTimeout(() => load(), 300)
}, { flush: 'sync' })

onShow(() => {
  if (store.requestedStatus !== undefined) {
    batchMode.value = false
    reset(store.requestedStatus)
    store.requestedStatus = undefined
  } else load()
})
onPullDownRefresh(() => load())
onReachBottom(() => { if (!error.value) load(true) })
onUnmounted(() => { clearTimeout(searchTimer); clearTimeout(highlightTimer); version++ })
</script>

<template>
  <view class="screen has-dock">
    <view class="row search-line">
      <view class="search flex">
        <uni-icons type="search" size="20" color="#728077" />
        <input v-model="keyword" :maxlength="64" :disabled="deleting" confirm-type="search" placeholder="搜索食材名称或别名" @confirm="load()" />
        <button v-if="keyword" class="icon-button" aria-label="清除搜索" :disabled="deleting" @tap="keyword = ''"><uni-icons type="clear" color="#89988b" size="18" /></button>
      </view>
      <button v-if="!batchMode" class="row scan-btn" aria-label="扫码入库" @tap="onScanBarcode"><uni-icons type="scan" color="#165b43" size="20" />扫码</button>
    </view>
    <view class="row status-tabs">
      <button v-for="option in statuses" :key="option.value" class="status-tab" :class="{ current: option.value === status }" @tap="filter(category, option.value)">{{ option.label }}</button>
    </view>
    <scroll-view scroll-x class="pills categories" :show-scrollbar="false">
      <button v-for="name in categoryNames" :key="name" class="pill" :class="{ active: category === name }" @tap="filter(name, status)">{{ name || '全部分类' }}</button>
    </scroll-view>
    <view class="between summary">
      <text class="caption">{{ summary }}</text>
      <view class="row summary-tools">
        <button v-if="batchMode && items.length && items.length <= 100" class="link tool-btn" :disabled="deleting" @tap="toggleLoaded">{{ allLoadedSelected ? '取消全选' : items.length < total ? '全选已加载' : '全选' }}</button>
        <button v-else-if="filtered && items.length && !batchMode" class="link tool-btn" @tap="reset()">清除筛选</button>
        <button v-if="items.length || batchMode" class="link tool-btn" :disabled="deleting" @tap="toggleBatch">{{ batchMode ? '完成' : '批量管理' }}</button>
      </view>
    </view>
    <view v-for="item in items" :id="`item-${item.id}`" :key="item.id" class="record" @tap="onCardTap(item)">
      <FoodCard :item="item" :highlight="highlighted.includes(item.id)" :selectable="batchMode" :selected="selectedIds.includes(item.id)" />
    </view>
    <view v-if="loading" class="more caption">正在读取库存…</view>
    <view v-else-if="error" class="empty card">
      <view class="heading">{{ retryNext ? '更多库存加载失败' : '暂时无法读取库存' }}</view>
      <text class="caption">{{ error }}</text>
      <button class="btn secondary small" @tap="load(retryNext)">重新加载</button>
    </view>
    <view v-else-if="!items.length" class="empty">
      <image class="basket" src="/static/basket.png" />
      <template v-if="filtered">
        <view class="heading">没有符合条件的食材</view>
        <text class="caption">{{ keyword.trim() && !batchMode ? '可以换个名称，或直接把它加入库存' : '试试其他分类或状态' }}</text>
        <button v-if="keyword.trim() && !batchMode" class="btn primary small add-match" @tap="addMatch">添加「<text class="ellipsis">{{ keyword.trim() }}</text>」</button>
        <button class="btn secondary small" @tap="reset()">清除筛选</button>
      </template>
      <template v-else>
        <view class="heading">库存还是空的</view>
        <text class="caption">拍张照片，记录今天买回来的食材吧。</text>
      </template>
    </view>
    <button v-else-if="items.length < total" class="link more" @tap="load(true)">加载更多</button>
    <view class="dock">
      <view v-if="batchMode" class="actions">
        <button class="btn secondary" :disabled="deleting" @tap="toggleBatch">取消</button>
        <button class="btn danger" :disabled="!selectedIds.length || deleting" :loading="deleting" @tap="confirmBatchDelete">删除已选 ({{ selectedIds.length }})</button>
      </view>
      <view v-else class="actions dock-triple">
        <navigator class="btn secondary" url="/pages/inventory/add"><uni-icons type="plusempty" size="19" color="#145a43" />手动</navigator>
        <button class="btn secondary" @tap="voiceOpen = true"><uni-icons type="mic-filled" size="19" color="#145a43" />语音</button>
        <navigator class="btn primary" url="/pages/inventory/scan"><uni-icons type="camera" size="21" color="#fff" />拍照入库</navigator>
      </view>
    </view>
    <VoiceEntrySheet v-if="voiceOpen" @close="voiceOpen = false" />
  </view>
</template>

<style scoped>
.search-line { gap: 22rpx; }
.search input { min-width: 0; }
.scan-btn, .icon-button { min-height: 80rpx; }
.icon-button { width: 60rpx; display: flex; align-items: center; justify-content: center; }
.scan-btn { gap: 8rpx; color: #165b43; font-weight: 600; }
.status-tabs { margin: 12rpx 0 22rpx; border-bottom: 1px solid #e7e8e1; }
.status-tab { flex: 1; position: relative; line-height: 84rpx; white-space: nowrap; color: #606e65; font-size: 27rpx; }
.status-tab.current { color: #165b43; font-weight: 700; }
.status-tab.current::before { content: ''; position: absolute; bottom: 0; left: 30%; width: 40%; height: 6rpx; background: #165b43; border-radius: 10rpx; }
.categories { width: 100%; }
.summary { min-height: 78rpx; margin: 0 4rpx; }
.summary-tools { gap: 28rpx; }
.tool-btn { font-size: 25rpx; line-height: 76rpx; }
.record { margin-bottom: 16rpx; }
.more { display: block; text-align: center; padding: 26rpx; }
.add-match { max-width: 100%; margin: 0 14rpx 14rpx 0; white-space: nowrap; gap: 0; }
.add-match .ellipsis { max-width: 260rpx; }
.dock-triple .btn { padding: 0 8rpx; white-space: nowrap; }
.dock-triple .btn:last-child { flex: 1.4; }
</style>
