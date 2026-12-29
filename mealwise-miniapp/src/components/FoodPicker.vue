<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import { getFoodItems } from '@/api/food'
import type { IFoodItem } from '@/types'
import { categories, foodIcon } from '@/utils/food'

const props = defineProps<{ allowCustom?: boolean; initialName?: string }>()
const emit = defineEmits<{ select: [food: IFoodItem]; custom: [name: string]; close: [] }>()
const keyword = ref(props.initialName || '')
const category = ref('')
const categoryNames = ['', ...categories]
const keyboardHeight = ref(0)
const foods = ref<IFoodItem[]>([])
const page = ref(0)
const total = ref(0)
const loading = ref(false)
const error = ref('')
let timer: ReturnType<typeof setTimeout>
let version = 0

function updateKeyboard(event: { detail?: number | { height?: number } }) {
  const height = typeof event.detail === 'object' ? event.detail?.height : undefined
  if (typeof height === 'number') keyboardHeight.value = Math.max(0, height)
}

function filter(name: string) {
  category.value = name
  foods.value = []
  load()
}

async function load(next = false) {
  if (next && (loading.value || foods.value.length >= total.value)) return
  clearTimeout(timer)
  const requestId = ++version
  loading.value = true
  error.value = ''
  try {
    const result = await getFoodItems({ keyword: keyword.value.trim(), category: category.value, page: next ? page.value + 1 : 1, size: 20 })
    if (requestId !== version) return
    foods.value = next ? [...foods.value, ...result.records] : result.records
    total.value = result.total
    page.value = result.current
  } catch (reason) {
    if (requestId === version) error.value = reason instanceof Error ? reason.message : '食材加载失败'
  } finally {
    if (requestId === version) loading.value = false
  }
}

watch(keyword, () => {
  version++
  clearTimeout(timer)
  category.value = ''
  foods.value = []
  loading.value = true
  timer = setTimeout(() => load(), 250)
}, { flush: 'sync' })
onMounted(() => load())
onUnmounted(() => { clearTimeout(timer); version++ })
</script>

<template>
  <view class="overlay" :style="{ bottom: keyboardHeight ? keyboardHeight + 'px' : 'var(--window-bottom, 0px)' }">
    <view class="backdrop" @tap="emit('close')" />
    <view class="sheet" @tap.stop>
      <view class="between">
        <text class="heading">选择食材</text>
        <button class="icon-button close" aria-label="关闭食材词典" @tap="emit('close')"><uni-icons type="closeempty" size="22" color="#52685b" /></button>
      </view>
      <view class="search">
        <uni-icons type="search" size="20" color="#708375" />
        <input v-model="keyword" :maxlength="64" :adjust-position="false" confirm-type="search" placeholder="搜索名称或别名，如番茄" @confirm="load()" @focus="updateKeyboard" @keyboardheightchange="updateKeyboard" />
        <button v-if="keyword" class="icon-button" aria-label="清除搜索" @tap="keyword = ''"><uni-icons type="clear" color="#89988b" size="18" /></button>
      </view>
      <scroll-view v-if="!keyword.trim() && !keyboardHeight" class="pills categories" scroll-x :show-scrollbar="false">
        <button v-for="name in categoryNames" :key="name" class="pill" :class="{ active: name === category }" @tap="filter(name)">{{ name || '全部' }}</button>
      </scroll-view>
      <button v-if="allowCustom && keyword.trim()" class="row link custom" @tap="emit('custom', keyword.trim())">
        <uni-icons type="plusempty" size="17" color="#165b43" />用「<text class="ellipsis">{{ keyword.trim() }}</text>」直接入库
      </button>
      <scroll-view scroll-y class="results" @scrolltolower="load(true)">
        <button v-for="food in foods" :key="food.id" class="row option" @tap="emit('select', food)">
          <view class="food-image"><image :src="foodIcon(food.category)" /></view>
          <view class="flex">
            <view>{{ food.name }}</view>
            <view v-if="food.aliases?.length" class="caption ellipsis">{{ food.aliases.join('、') }}</view>
          </view>
          <text class="caption">{{ food.category }}</text>
        </button>
        <view v-if="loading" class="state caption">正在查找食材…</view>
        <button v-else-if="error" class="state link" @tap="load(foods.length > 0)">{{ error }}，点此重试</button>
        <view v-else-if="!foods.length" class="state caption">{{ allowCustom && keyword.trim() ? '词典暂无匹配，可使用上方自定义名称' : '没有找到食材，换个名称或分类试试' }}</view>
        <button v-else-if="foods.length < total" class="state link" @tap="load(true)">加载更多</button>
      </scroll-view>
    </view>
  </view>
</template>

<style scoped>
.overlay { position: fixed; z-index: 1200; inset: 0; display: flex; align-items: flex-end; justify-content: center; }
.backdrop { position: absolute; inset: 0; background: rgba(18, 40, 30, .42); }
.sheet { position: relative; display: flex; flex-direction: column; background: #fff; width: 100%; height: 74vh; max-height: 100%; max-width: 620px; border-radius: 36rpx 36rpx 0 0; padding: 24rpx 32rpx env(safe-area-inset-bottom); }
.icon-button { width: 68rpx; height: 68rpx; display: flex; align-items: center; justify-content: center; }
.close { background: #f3f5f1; border-radius: 50%; }
.search { margin: 20rpx 0 12rpx; padding-right: 10rpx; background: #f7f8f4; }
.search input { min-width: 0; }
.categories { margin: 10rpx 0; flex-shrink: 0; }
.results { flex: 1; height: 0; min-height: 0; }
.custom { justify-content: center; background: #eef6f1; border-radius: 18rpx; min-height: 80rpx; padding: 0 20rpx; width: 100%; white-space: nowrap; }
.custom .ellipsis { min-width: 0; }
.option { width: 100%; text-align: left; padding: 20rpx 0; border-bottom: 1px solid #eff2ed; font-weight: 600; }
.option .caption { font-weight: 400; }
.state { text-align: center; padding: 44rpx 12rpx; width: 100%; }
</style>
