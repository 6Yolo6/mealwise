<script setup lang="ts">
import { nextTick, onUnmounted, ref, watch } from 'vue'
import { onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import FoodCard from '@/components/FoodCard.vue'
import VoiceEntrySheet from '@/components/VoiceEntrySheet.vue'
import { batchDeleteInventory, getInventory } from '@/api/inventory'
import { useInventoryStore } from '@/store/inventory'
import type { IInventoryItem } from '@/types'
import { categories } from '@/utils/food'
import { notify, wechatClient } from '@/utils/request'

const store = useInventoryStore()
const statusNames = ['全部状态', '正常', '临期', '已过期', '已用完']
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
let page = 0
let version = 0
let searchTimer: ReturnType<typeof setTimeout>
let highlightTimer: ReturnType<typeof setTimeout>

async function load(next = false) {
  clearTimeout(searchTimer)
  if (next && (loading.value || items.value.length >= total.value)) return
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
    if (requestId === version) error.value = notify(reason)
  } finally {
    if (requestId === version) loading.value = false
    uni.stopPullDownRefresh()
  }
}

function filter(name: string, state: number) {
  category.value = name
  status.value = state
  items.value = []
  load()
}

function reset(state = 0) {
  keyword.value = ''
  filter('', state)
}

function toggleBatch() {
  batchMode.value = !batchMode.value
  selectedIds.value = []
}

function onCardTap(item: IInventoryItem) {
  if (!batchMode.value) return store.edit(item)
  if (selectedIds.value.includes(item.id)) {
    selectedIds.value = selectedIds.value.filter(id => id !== item.id)
  } else {
    selectedIds.value = [...selectedIds.value, item.id]
  }
}

function confirmBatchDelete() {
  if (!selectedIds.value.length || deleting.value) return
  uni.showModal({
    title: '批量删除库存',
    content: `确定删除选中的 ${selectedIds.value.length} 条库存记录吗？`,
    confirmColor: '#b44130',
    success: async res => {
      if (!res.confirm) return
      deleting.value = true
      try {
        await batchDeleteInventory(selectedIds.value)
        selectedIds.value = []
        batchMode.value = false
        uni.showToast({ title: '已批量删除', icon: 'success' })
        await load()
      } catch (reason) {
        notify(reason)
      } finally {
        deleting.value = false
      }
    },
  })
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
      uni.navigateTo({ url: `/pages/inventory/add?note=${encodeURIComponent(`条码 ${code}`)}` })
    },
    fail: err => {
      if (!String(err?.errMsg || '').includes('cancel')) notify('未能识别条码，请手动输入')
    },
  })
}

watch(keyword, () => {
  clearTimeout(searchTimer)
  version++
  loading.value = true
  searchTimer = setTimeout(() => load(), 300)
}, { flush: 'sync' })

onShow(() => {
  if (store.requestedStatus !== undefined) {
    reset(store.requestedStatus)
    store.requestedStatus = undefined
  } else load()
})
onPullDownRefresh(() => load())
onReachBottom(() => load(true))
onUnmounted(() => { clearTimeout(searchTimer); clearTimeout(highlightTimer); version++ })
</script>

<template>
  <view class="screen has-dock">
    <view class="search">
      <uni-icons type="search" size="21" color="#768978" />
      <input v-model="keyword" confirm-type="search" placeholder="搜索食材名称或别名" @confirm="load()" />
      <button v-if="keyword" aria-label="清除搜索" @tap="keyword = ''"><uni-icons type="clear" color="#89988b" size="18" /></button>
      <button class="scan-btn" aria-label="扫码入库" @tap="onScanBarcode"><uni-icons type="scan" color="#145a43" size="21" /></button>
    </view>
    <scroll-view scroll-x class="pills categories" :show-scrollbar="false">
      <button v-for="name in ['', ...categories]" :key="name" class="pill" :class="{ active: category === name }" @tap="filter(name, status)">{{ name || '全部' }}</button>
    </scroll-view>
    <view class="between summary">
      <text class="caption">{{ !items.length && (loading || error) ? '食材库存' : `共 ${total} 条库存` }}</text>
      <view class="row summary-tools">
        <button v-if="items.length" class="link tool-btn" @tap="toggleBatch">{{ batchMode ? '完成' : '批量管理' }}</button>
        <picker :range="statusNames" :value="status" @change="filter(category, Number($event.detail.value))">
          <view class="row link">{{ statusNames[status] }} <uni-icons type="down" size="16" color="#145a43" /></view>
        </picker>
      </view>
    </view>
    <view v-for="item in items" :id="`item-${item.id}`" :key="item.id" class="record" @tap="onCardTap(item)">
      <FoodCard :item="item" :highlight="highlighted.includes(item.id)" :selectable="batchMode" :selected="selectedIds.includes(item.id)" />
    </view>
    <view v-if="loading" class="empty caption">正在读取库存…</view>
    <view v-else-if="error" class="empty">
      <view class="heading">暂时无法读取库存</view>
      <text class="caption">{{ error }}</text>
      <button class="btn secondary small" @tap="load()">重新加载</button>
    </view>
    <view v-else-if="!items.length" class="empty">
      <image class="basket" src="/static/basket.png" />
      <template v-if="keyword || status || category">
        <view class="heading">没有符合条件的食材</view>
        <text class="caption">换个关键词或分类试试</text>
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
        <button class="btn secondary" @tap="toggleBatch">取消</button>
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
.categories { margin: 24rpx 0; width: 100%; }
.summary { margin: 20rpx 4rpx; }
.summary-tools { gap: 24rpx; }
.tool-btn { font-size: 25rpx; }
.scan-btn { padding: 8rpx 4rpx; display: flex; align-items: center; }
.link { gap: 8rpx; }
.record { margin-bottom: 18rpx; }
.more { margin: 28rpx auto; }
.dock-triple .btn:last-child { flex: 1.4; }
</style>
