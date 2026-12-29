<script setup lang="ts">
import { computed, ref } from 'vue'
import { onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import { getRecipe, mealLabels, recipeCover, trackRecommendation } from '@/api/kitchen'
import { getRecommendations } from '@/api/recommend'
import type { IRecipeSuggestion } from '@/types'
import type { IPlanRecord, IRecipe, MealSlot } from '@/types/kitchen'
import { notify } from '@/utils/request'
import PlanEntry from '../plan/PlanEntry.vue'
import { mealSlots, shortages, useRecipePurchase } from '../recipe/kitchen'
import { useRecipeSearch } from '../recipe/useRecipeSearch'
import { takeRecommendationPreset, type RecipeFilter } from './navigation'

const filters = [
  { value: 'all', label: '全部' }, { value: 'ready', label: '现在能做' },
  { value: 'expiring', label: '用临期食材' }, { value: 'quick', label: '20 分钟内' },
] as const
const slotNames = ['不限餐次', ...mealSlots.map(slot => mealLabels[slot])]
const slot = ref<MealSlot>()
const filter = ref<RecipeFilter>('all')
const recommendations = ref<IRecipeSuggestion[]>([])
const loading = ref(false)
const error = ref('')
const planning = ref<IRecipe>()
const preparing = ref(0)
const { buying, buy } = useRecipePurchase()
const { keyword, recipes, ingredients, loading: searching, error: searchError, hasMore, load: search, cancel } = useRecipeSearch(true)
let version = 0

const catalog = computed(() => filter.value === 'catalog')
const fallback = computed(() => filter.value === 'all' && !slot.value && !recommendations.value.length && !loading.value && !error.value)
const showingCatalog = computed(() => catalog.value || fallback.value)
const displayed = computed(() => {
  if (showingCatalog.value) {
    return recipes.value.map(recipe => {
      const rows = ingredients.value[recipe.id]?.filter(item => !item.isOptional)
      return {
        id: recipe.id, name: recipe.name, photo: recipeCover(recipe.id, recipe.coverImg),
        time: recipe.cookingTime, servings: recipe.servings || 1,
        missing: rows?.length ? shortages(rows) : undefined,
        covered: rows?.filter(item => item.missingQuantity === 0).map(item => item.foodName) || [],
        reasons: recipe.tags || [], suggestion: '',
      }
    })
  }
  return recommendations.value.filter(recipe => {
    if (filter.value === 'ready') return !recipe.missingItems.length
    if (filter.value === 'quick') return recipe.cookingTime != null && recipe.cookingTime <= 20
    if (filter.value === 'expiring') return recipe.matchReasonTags.some(tag => tag.startsWith('消耗临期'))
    return true
  }).map(recipe => ({
    id: recipe.recipeId, name: recipe.recipeName, photo: recipeCover(recipe.recipeId, recipe.coverImg),
    time: recipe.cookingTime, servings: undefined, missing: recipe.missingItems,
    covered: recipe.coveredFoodNames || [], suggestion: recipe.llmSuggestion,
    reasons: recipe.matchReasonTags.filter(tag => tag !== '食材齐全' && !tag.startsWith('库存覆盖')),
  }))
})

function missingText(items: IRecipeSuggestion['missingItems']) {
  return items.map(item => item.foodName + ' ' + item.quantity + item.unit).join('、')
}

const emptyTitle = computed(() => {
  if (filter.value === 'ready') return '这批推荐里还没有备齐食材的菜'
  if (filter.value === 'expiring') return '暂时没找到能用上临期食材的菜'
  if (filter.value === 'quick') return '暂时没有 20 分钟内的推荐'
  return '这个餐次还没有合适的菜'
})

function detail(id: number) {
  if (!showingCatalog.value) void trackRecommendation('recommend_click', id).catch(() => undefined)
  const selected = !showingCatalog.value && slot.value ? '&slot=' + slot.value : ''
  uni.navigateTo({ url: '/pages/recipe/detail?id=' + id + selected })
}

async function plan(id: number) {
  if (preparing.value) return
  preparing.value = id
  const request = version
  try {
    const choice = recipes.value.find(item => item.id === id) || await getRecipe(id)
    if (version === request) planning.value = choice
  } catch (reason) {
    notify(reason)
  } finally {
    preparing.value = 0
  }
}

function planned(plan: IPlanRecord) {
  planning.value = undefined
  weekDate.value = plan.planDate
}

const weekDate = ref('')
const weekUrl = computed(() => '/pages/plan/week' + (weekDate.value ? '?startDate=' + weekDate.value : ''))

async function load() {
  const request = ++version
  cancel()
  error.value = ''
  loading.value = !catalog.value
  try {
    if (catalog.value) {
      await search()
      return
    }
    const results = await getRecommendations(slot.value || 'random', 12)
    if (request !== version) return
    recommendations.value = results
    loading.value = false
    if (fallback.value) await search()
    else displayed.value.forEach(recipe => { void trackRecommendation('recommend_view', recipe.id).catch(() => undefined) })
  } catch (reason) {
    if (request === version) error.value = reason instanceof Error ? reason.message : '推荐暂时不可用'
  } finally {
    if (request === version) {
      loading.value = false
      uni.stopPullDownRefresh()
    }
  }
}

function changeMode(next: 'all' | 'catalog') {
  if (catalog.value === (next === 'catalog')) return
  filter.value = next
  keyword.value = ''
  void load()
}

function changeSlot(index: number) {
  slot.value = mealSlots[index - 1]
  void load()
}

function changeFilter(next: RecipeFilter) {
  if (filter.value === next) return
  filter.value = next
  if (fallback.value) void search()
}

function resetFilters() {
  if (!slot.value) changeFilter('all')
  else {
    filter.value = 'all'
    changeSlot(0)
  }
}

onShow(() => {
  const preset = takeRecommendationPreset()
  if (preset) {
    filter.value = preset.filter
    slot.value = preset.slot
    keyword.value = ''
    uni.pageScrollTo({ scrollTop: 0, duration: 0 })
  }
  void load()
})
onPullDownRefresh(load)
onReachBottom(() => {
  if (showingCatalog.value && !searchError.value) void search(true)
})
</script>

<template>
  <view class="screen">
    <view class="between nav">
      <view class="row modes">
        <button :class="{ selected: !catalog }" @tap="changeMode('all')">冰箱推荐</button>
        <button :class="{ selected: catalog }" @tap="changeMode('catalog')">全部菜谱</button>
      </view>
      <navigator class="row link week" :url="weekUrl"><uni-icons type="calendar" color="#165b43" size="18" />周餐单</navigator>
    </view>
    <template v-if="!catalog">
      <view class="between context">
        <picker :range="slotNames" :value="slot ? mealSlots.indexOf(slot) + 1 : 0" @change="changeSlot(Number($event.detail.value))">
          <view class="row slot">{{ slot ? mealLabels[slot] : '不限餐次' }}<uni-icons type="down" color="#466253" size="15" /></view>
        </picker>
        <button class="row link refresh" :disabled="loading" @tap="load"><uni-icons type="refreshempty" color="#165b43" size="18" />刷新</button>
      </view>
      <view class="row filters">
        <button v-for="option in filters" :key="option.value" class="pill" :class="{ active: option.value === filter }" @tap="changeFilter(option.value)">{{ option.label }}</button>
      </view>
    </template>
    <view v-if="loading" class="empty caption">正在核对冰箱里的食材…</view>
    <view v-else-if="error" class="empty card">
      <view class="heading">推荐暂时无法加载</view>
      <text class="caption">{{ error }}</text>
      <button class="btn secondary small" @tap="load">重新加载</button>
      <button class="link browse" @tap="changeMode('catalog')">浏览全部菜谱</button>
    </view>
    <view v-else-if="!showingCatalog && !displayed.length" class="empty card">
      <view class="heading">{{ emptyTitle }}</view>
      <text class="caption">换个筛选条件，或按菜谱准备缺少的食材。</text>
      <view class="actions">
        <button class="btn secondary small" @tap="resetFilters">清除筛选</button>
        <button class="btn primary small" @tap="changeMode('catalog')">看全部菜谱</button>
      </view>
    </view>
    <template v-else>
      <view v-if="fallback" class="between fallback">
        <view class="flex"><view class="fallback-title">暂时没有匹配的推荐</view><text class="caption">先从全部菜谱选一道，看看还缺什么。</text></view>
        <navigator class="link" url="/pages/inventory/add">添加食材</navigator>
      </view>
      <view v-if="showingCatalog" class="search catalog-search">
        <uni-icons type="search" size="19" color="#728579" />
        <input v-model="keyword" placeholder="搜索全部菜谱" :maxlength="128" confirm-type="search" @confirm="search()" />
        <button v-if="keyword" aria-label="清空搜索" class="clear" @tap="keyword = ''"><uni-icons type="clear" color="#728579" size="18" /></button>
      </view>
      <view v-if="showingCatalog && !displayed.length && !searching && !searchError" class="empty card">
        <view class="heading">{{ keyword ? '没找到这道菜' : '暂时没有可用的菜谱' }}</view>
        <text v-if="keyword" class="caption">试试菜名里的两个字，例如「番茄」。</text>
        <button v-if="keyword" class="btn secondary small" @tap="keyword = ''">查看全部</button>
      </view>
      <view class="stack">
        <view v-for="dish in displayed" :key="dish.id" class="card dish">
          <button class="dish-body row" @tap="detail(dish.id)">
            <image class="photo" :src="dish.photo" mode="aspectFill" lazy-load />
            <view class="flex">
              <view class="between name"><text class="heading flex">{{ dish.name }}</text><uni-icons type="right" size="15" color="#8b998e" /></view>
              <view class="row facts">
                <text v-if="dish.missing == null" class="caption">查看用料</text>
                <text v-else-if="dish.missing.length" class="status short">缺 {{ dish.missing.length }} 样</text>
                <text v-else class="status ready">可直接做</text>
                <view v-if="dish.time" class="row time"><uni-icons type="clock" size="14" color="#67786c" />{{ dish.time }} 分钟</view>
                <text v-if="dish.servings" class="caption">{{ dish.servings }} 人份</text>
              </view>
              <view v-if="dish.missing?.length" class="ingredients missing">{{ missingText(dish.missing) }}</view>
              <view v-else-if="dish.covered.length" class="ingredients">{{ dish.covered.join('、') }}</view>
              <view v-if="dish.reasons.length" class="tags">{{ dish.reasons.slice(0, 2).join(' · ') }}</view>
            </view>
          </button>
          <text v-if="dish.suggestion" class="caption suggestion">{{ dish.suggestion }}</text>
          <view class="between dish-actions">
            <button class="row link schedule" :loading="preparing === dish.id" :disabled="!!preparing || !!buying" @tap="plan(dish.id)"><uni-icons type="plusempty" size="16" color="#165b43" />加入餐单</button>
            <view class="row action-group">
              <button v-if="dish.missing?.length" class="link method" @tap="detail(dish.id)">看做法</button>
              <button v-if="dish.missing?.length" class="btn primary small" :loading="buying === dish.id" :disabled="!!buying || !!preparing" @tap="buy(dish.id, dish.servings)">采购缺料</button>
              <button v-else class="btn primary small" @tap="detail(dish.id)">{{ dish.missing ? '看做法' : '查看用料' }}</button>
            </view>
          </view>
        </view>
      </view>
      <template v-if="showingCatalog">
        <view v-if="searchError" class="empty card"><text class="caption">{{ searchError }}</text><button class="btn secondary small" @tap="search(!!displayed.length)">重试</button></view>
        <view v-else-if="searching" class="more caption">正在查找菜谱…</view>
        <button v-else-if="hasMore" class="link more" @tap="search(true)">加载更多菜谱</button>
      </template>
      <button v-else class="link more" @tap="changeMode('catalog')">浏览全部菜谱 <uni-icons type="right" size="15" color="#165b43" /></button>
    </template>
    <PlanEntry v-if="planning" :recipe="planning" :slot="showingCatalog ? undefined : slot" @saved="planned" @close="planning = undefined" />
  </view>
</template>

<style scoped>
.nav { margin: 6rpx 0 14rpx; }
.modes { gap: 32rpx; }
.modes button { position: relative; padding: 12rpx 0 16rpx; font-size: 32rpx; font-weight: 550; color: #79857c; }
.modes .selected { color: #143d2f; font-weight: 700; }
.modes .selected::before { content: ''; position: absolute; left: 10%; right: 10%; bottom: 4rpx; height: 6rpx; background: #165b43; border-radius: 8rpx; }
.week { gap: 8rpx; padding: 14rpx 18rpx; border-radius: 18rpx; background: #eaf2e9; }
.context { margin-top: 12rpx; }
.slot, .refresh { min-height: 70rpx; gap: 10rpx; }
.slot { font-weight: 600; }
.refresh { padding: 0 8rpx; font-size: 25rpx; }
.filters { gap: 10rpx; margin: 8rpx 0 28rpx; }
.filters .pill { flex-grow: 1; white-space: nowrap; font-size: 24rpx; margin: 0; padding: 15rpx 8rpx; }
.browse { margin: 24rpx auto 0; padding: 12rpx; }
.fallback { padding: 20rpx 22rpx; background: #fff1df; border-radius: 22rpx; }
.fallback-title { color: #814318; font-size: 27rpx; font-weight: 650; margin-bottom: 4rpx; }
.fallback .caption { color: #855b3c; font-size: 23rpx; }
.fallback .link { padding: 14rpx 0 14rpx 12rpx; }
.catalog-search { margin: 22rpx 0 24rpx; }
.clear { padding: 12rpx; }
.dish { padding: 22rpx; }
.dish-body { width: 100%; text-align: left; gap: 22rpx; }
.photo { flex-shrink: 0; width: 196rpx; height: 190rpx; border-radius: 20rpx; background: #e9efe6; }
.name { gap: 8rpx; }
.name .heading { font-size: 33rpx; line-height: 1.35; overflow-wrap: anywhere; }
.facts { gap: 10rpx 14rpx; flex-wrap: wrap; margin: 12rpx 0; }
.facts .caption, .time { color: #617568; font-size: 23rpx; }
.time { gap: 5rpx; }
.status { font-size: 23rpx; font-weight: 650; border-radius: 10rpx; padding: 4rpx 12rpx; }
.short { color: #a35210; background: #ffefda; }
.ready { color: #165b43; background: #e5f4e9; }
.ingredients { font-size: 25rpx; color: #455a4b; overflow-wrap: anywhere; }
.missing { color: #9b4f16; }
.tags { font-size: 23rpx; color: #63766b; margin-top: 6rpx; }
.suggestion { display: block; margin-top: 18rpx; }
.dish-actions { margin-top: 20rpx; padding-top: 16rpx; border-top: 1px solid #edf0e9; gap: 12rpx; }
.schedule, .method { display: flex; align-items: center; justify-content: center; gap: 6rpx; min-height: 76rpx; font-size: 26rpx; }
.action-group { gap: 24rpx; }
.action-group .btn { min-width: 180rpx; }
.more { width: 100%; padding: 36rpx 8rpx; text-align: center; }
</style>
