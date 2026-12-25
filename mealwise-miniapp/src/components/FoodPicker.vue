<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import { getFoodItems } from '@/api/food'
import type { IFoodItem } from '@/types'
import { foodIcon } from '@/utils/food'
import { notify } from '@/utils/request'

defineProps<{ allowCustom?: boolean }>()
const emit = defineEmits<{ select: [food: IFoodItem]; custom: [name: string]; close: [] }>()
const keyword = ref('')
const foods = ref<IFoodItem[]>([])
const page = ref(0)
const total = ref(0)
const loading = ref(false)
const error = ref('')
let timer: ReturnType<typeof setTimeout>
let version = 0

async function load(next = false) {
  if (next && (loading.value || foods.value.length >= total.value)) return
  clearTimeout(timer)
  const requestId = ++version
  loading.value = true
  error.value = ''
  try {
    const result = await getFoodItems({ keyword: keyword.value.trim(), page: next ? page.value + 1 : 1, size: 20 })
    if (requestId !== version) return
    foods.value = next ? [...foods.value, ...result.records] : result.records
    total.value = result.total
    page.value = result.current
  } catch (reason) {
    if (requestId === version) error.value = notify(reason)
  } finally {
    if (requestId === version) loading.value = false
  }
}

watch(keyword, () => {
  version++
  clearTimeout(timer)
  foods.value = []
  loading.value = true
  timer = setTimeout(() => load(), 250)
})
onMounted(() => load())
onUnmounted(() => { clearTimeout(timer); version++ })
</script>

<template>
  <view class="overlay">
    <view class="backdrop" @tap="emit('close')" />
    <view class="sheet" @tap.stop>
      <view class="between">
        <text class="heading">选择食材</text>
        <button aria-label="关闭食材词典" @tap="emit('close')"><uni-icons type="closeempty" size="24" /></button>
      </view>
      <view class="search">
        <uni-icons type="search" size="20" color="#708375" />
        <input v-model="keyword" :maxlength="64" confirm-type="search" placeholder="搜索名称或别名，如番茄" @confirm="load()" />
        <button v-if="keyword" aria-label="清除搜索" @tap="keyword = ''"><uni-icons type="clear" color="#89988b" size="18" /></button>
      </view>
      <button v-if="allowCustom && keyword.trim()" class="link custom" @tap="emit('custom', keyword.trim())">用「{{ keyword.trim() }}」直接入库</button>
      <scroll-view scroll-y class="results" @scrolltolower="load(true)">
        <button v-for="food in foods" :key="food.id" class="row option" @tap="emit('select', food)">
          <view class="food-image"><image :src="foodIcon(food.category)" /></view>
          <view class="flex">
            <view>{{ food.name }}</view>
            <view v-if="food.aliases?.length" class="caption ellipsis">{{ food.aliases.join('、') }}</view>
          </view>
          <text class="caption">{{ food.category }}</text>
        </button>
        <view v-if="loading" class="empty caption">正在查找食材…</view>
        <button v-else-if="error" class="empty link" @tap="load()">加载失败，点击重试</button>
        <view v-else-if="!foods.length" class="empty caption">{{ allowCustom ? '词典暂无匹配，可直接使用输入的名称' : '没找到这种食材，试试别的名称' }}</view>
      </scroll-view>
    </view>
  </view>
</template>

<style scoped>
.overlay { position: fixed; z-index: 20; inset: 0; display: flex; align-items: flex-end; justify-content: center; }
.backdrop { position: absolute; inset: 0; background: rgba(18, 40, 30, .42); }
.sheet { position: relative; background: #fff; width: 100%; max-width: 620px; border-radius: 40rpx 40rpx 0 0; padding: 34rpx 34rpx env(safe-area-inset-bottom); }
.search { margin: 28rpx 0 12rpx; background: #f5f7f3; }
.results { height: 50vh; }
.custom { padding: 18rpx 0; overflow-wrap: anywhere; }
.option { width: 100%; text-align: left; padding: 22rpx 0; border-bottom: 1px solid #eff2ed; font-weight: 600; }
.option .caption { font-weight: 400; }
</style>
