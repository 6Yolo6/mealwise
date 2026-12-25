<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { searchRecipes } from '@/api/kitchen'
import { getRecommendations } from '@/api/recommend'
import type { IRecipeSuggestion } from '@/types'
import { notify } from '@/utils/request'
import PurchaseSheet from './PurchaseSheet.vue'

defineProps<{ busy: boolean }>()
const emit = defineEmits<{ close: []; create: [recipeIds: number[]] }>()
const picked = ref<number[]>([])
const keyword = ref('')
const suggestions = ref<IRecipeSuggestion[]>([])
const results = ref<{ id: number; name: string; servings?: number | null }[]>([])
const loading = ref(false)
const error = ref('')
const total = ref(0)
let page = 0
let version = 0
let timer: ReturnType<typeof setTimeout>

const options = computed(() => {
  const recommended = keyword.value.trim() ? [] : suggestions.value.map(recipe => ({
    id: recipe.recipeId, name: recipe.recipeName, recommended: true,
    description: recipe.missingItems.length
      ? '缺 ' + recipe.missingItems.map(item => `${item.foodName} ${item.quantity}${item.unit}`).join('、')
      : '单独做这道菜，食材已备齐',
  }))
  const shown = new Set(recommended.map(recipe => recipe.id))
  const others = results.value.filter(recipe => !shown.has(recipe.id)).map(recipe => ({
    id: recipe.id, name: recipe.name, recommended: false, description: `${recipe.servings || 1} 人份`,
  }))
  return [...recommended, ...others]
})

async function load(next = false) {
  clearTimeout(timer)
  if (next && (loading.value || results.value.length >= total.value)) return
  const attempt = ++version
  loading.value = true
  error.value = ''
  try {
    const response = await searchRecipes({ keyword: keyword.value.trim(), page: next ? page + 1 : 1, size: 20 })
    if (attempt !== version) return
    results.value = next ? [...results.value, ...response.records] : response.records
    page = response.current
    total.value = response.total
  } catch (reason) {
    if (attempt === version) error.value = notify(reason)
  } finally {
    if (attempt === version) loading.value = false
  }
}

function toggle(id: number) {
  const index = picked.value.indexOf(id)
  if (index !== -1) picked.value.splice(index, 1)
  else if (picked.value.length < 20) picked.value.push(id)
  else notify('一次最多选择 20 道菜')
}

watch(keyword, () => {
  clearTimeout(timer)
  ++version
  timer = setTimeout(() => load(), 300)
})

onMounted(async () => {
  loading.value = true
  const [recommendation, catalog] = await Promise.allSettled([
    getRecommendations('dinner'), searchRecipes({ page: 1, size: 20 }),
  ])
  if (recommendation.status === 'fulfilled') suggestions.value = recommendation.value
  if (catalog.status === 'fulfilled') {
    results.value = catalog.value.records
    page = catalog.value.current
    total.value = catalog.value.total
  } else error.value = notify(catalog.reason)
  loading.value = false
})

onUnmounted(() => clearTimeout(timer))
</script>

<template>
  <PurchaseSheet title="按菜谱补齐食材" :busy="busy" @close="emit('close')">
    <view class="search">
      <uni-icons type="search" size="19" color="#637568" />
      <input v-model="keyword" placeholder="搜索菜谱" confirm-type="search" />
    </view>
    <text class="caption tip">选择几道准备做的菜，系统会合并用量并扣除可用库存。</text>
    <view v-if="error" class="empty card"><text class="caption">{{ error }}</text></view>
    <view v-else-if="!options.length && !loading" class="empty card">
      <image class="basket" src="/static/basket.png" />
      <text class="heading">暂时找不到菜谱</text>
      <text class="caption">可以先到菜谱页浏览，或换个关键词。</text>
    </view>
    <scroll-view v-else scroll-y class="results" @scrolltolower="load(true)">
      <button v-for="recipe in options" :key="recipe.id" class="recipe" :class="{ selected: picked.includes(recipe.id) }" @tap="toggle(recipe.id)">
        <view class="row check" :class="{ active: picked.includes(recipe.id) }">
          <uni-icons v-if="picked.includes(recipe.id)" type="checkmarkempty" size="15" color="#fff" />
        </view>
        <view class="details flex">
          <view class="between"><text class="heading">{{ recipe.name }}</text><text v-if="recipe.recommended" class="badge">冰箱推荐</text></view>
          <text class="caption description">{{ recipe.description }}</text>
        </view>
      </button>
      <view v-if="loading" class="empty caption">正在加载菜谱…</view>
    </scroll-view>
    <button :disabled="busy || !picked.length" :loading="busy" class="btn primary submit" @tap="emit('create', [...picked])">
      补齐 {{ picked.length }} 道菜的缺料
    </button>
  </PurchaseSheet>
</template>

<style scoped>
.search { margin: 14rpx 0; padding: 0 20rpx; gap: 14rpx; background: #f1f4ed; border-radius: 18rpx; }
.search input { flex: 1; height: 78rpx; }
.tip { display: block; margin-bottom: 14rpx; line-height: 1.5; }
.results { max-height: min(56vh, 760rpx); }
.recipe { display: flex; align-items: center; gap: 18rpx; width: 100%; padding: 20rpx 16rpx; text-align: left; border-bottom: 1px solid #edf0e9; border-radius: 16rpx; }
.recipe.selected { background: #eff6eb; }
.recipe .check { flex-shrink: 0; }
.recipe .details { min-width: 0; }
.description { display: block; margin-top: 8rpx; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.submit { margin-top: 18rpx; }
.empty .basket { width: 160rpx; height: 120rpx; }
.empty .caption { display: block; margin-top: 8rpx; }
</style>
