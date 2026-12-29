<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { getRecommendations } from '@/api/recommend'
import { recipeCover } from '@/api/kitchen'
import { mealSlot, shortages } from '@/pages/recipe/kitchen'
import { useRecipeSearch } from '@/pages/recipe/useRecipeSearch'
import type { IRecipeSuggestion } from '@/types'
import { notify } from '@/utils/request'
import PurchaseSheet from './PurchaseSheet.vue'

defineProps<{ busy: boolean }>()
const emit = defineEmits<{ close: []; create: [recipeIds: number[]] }>()
const picked = ref<{ id: number; name: string }[]>([])
const selected = computed(() => picked.value.map(recipe => recipe.id))
const suggestions = ref<IRecipeSuggestion[]>([])
const { keyword, recipes, ingredients, loading, error, hasMore, load } = useRecipeSearch(true)

function describe(items: IRecipeSuggestion['missingItems']) {
  if (!items.length) return '单独做这道菜，食材已备齐'
  return '缺 ' + items.map(item => item.foodName + ' ' + item.quantity + item.unit).join('、')
}

const options = computed(() => {
  const recommended = keyword.value.trim() ? [] : suggestions.value.map(recipe => ({
    id: recipe.recipeId, name: recipe.recipeName, recommended: true,
    photo: recipeCover(recipe.recipeId, recipe.coverImg), description: describe(recipe.missingItems),
  }))
  const shown = new Set(recommended.map(recipe => recipe.id))
  const others = recipes.value.filter(recipe => !shown.has(recipe.id)).map(recipe => {
    const required = ingredients.value[recipe.id]?.filter(item => !item.isOptional)
    return {
      id: recipe.id, name: recipe.name, recommended: false, photo: recipeCover(recipe.id, recipe.coverImg),
      description: required?.length ? describe(shortages(required)) : (recipe.servings || 1) + ' 人份',
    }
  })
  return [...recommended, ...others]
})

function toggle(id: number, name: string) {
  const index = selected.value.indexOf(id)
  if (index !== -1) picked.value.splice(index, 1)
  else if (picked.value.length < 20) picked.value.push({ id, name })
  else notify('一次最多选择 20 道菜')
}

onMounted(() => {
  void load()
  void getRecommendations(mealSlot()).then(rows => { suggestions.value = rows }).catch(() => undefined)
})
</script>

<template>
  <PurchaseSheet title="按菜谱补齐食材" :busy="busy" @close="emit('close')">
    <view class="search">
      <uni-icons type="search" size="19" color="#637568" />
      <input v-model="keyword" :maxlength="128" placeholder="搜索菜谱" confirm-type="search" @confirm="load()" />
      <button v-if="keyword" class="clear" aria-label="清空搜索" @tap="keyword = ''"><uni-icons type="clear" size="18" color="#637568" /></button>
    </view>
    <text class="caption tip">每道菜按原配方计算，合并用量后减去可用库存。</text>
    <scroll-view v-if="picked.length" class="selections pills" scroll-x :show-scrollbar="false">
      <button v-for="dish in picked" :key="dish.id" class="pill" :disabled="busy" @tap="toggle(dish.id, dish.name)">{{ dish.name }} ×</button>
    </scroll-view>
    <scroll-view scroll-y class="results" @scrolltolower="!error && load(true)">
      <button v-for="recipe in options" :key="recipe.id" class="recipe" :disabled="busy" :class="{ selected: selected.includes(recipe.id) }" @tap="toggle(recipe.id, recipe.name)">
        <image class="thumb" :src="recipe.photo" mode="aspectFill" />
        <view class="flex">
          <view class="row name"><text class="ellipsis">{{ recipe.name }}</text><text v-if="recipe.recommended" class="badge">冰箱推荐</text></view>
          <text class="caption description">{{ recipe.description }}</text>
        </view>
        <view class="check" :class="{ active: selected.includes(recipe.id) }">
          <uni-icons v-if="selected.includes(recipe.id)" type="checkmarkempty" size="15" color="#fff" />
        </view>
      </button>
      <view v-if="loading" class="empty caption">正在核对食材…</view>
      <view v-else-if="error" class="empty"><text class="caption">{{ error }}</text><button class="link" @tap="load(!!recipes.length)">重试</button></view>
      <view v-else-if="!options.length" class="empty caption">{{ keyword ? '没找到这道菜，换个关键词试试' : '暂无可选菜谱' }}</view>
      <button v-else-if="hasMore" class="more link" @tap="load(true)">加载更多</button>
    </scroll-view>
    <button :disabled="busy || !picked.length" :loading="busy" class="btn primary submit" @tap="emit('create', selected)">
      {{ picked.length ? '生成采购清单 · ' + picked.length + ' 道菜' : '请选择菜谱' }}
    </button>
  </PurchaseSheet>
</template>

<style scoped>
.search { margin: 14rpx 0; padding: 0 20rpx; background: #f1f4ed; border-radius: 18rpx; }
.search input { height: 78rpx; }
.clear { padding: 12rpx; }
.tip { display: block; margin-bottom: 14rpx; }
.selections { margin-bottom: 12rpx; }
.selections .pill { max-width: 310rpx; overflow: hidden; text-overflow: ellipsis; background: #e5f0e8; color: #165b43; }
.results { height: min(40vh, 640rpx); }
.recipe { display: flex; align-items: center; gap: 18rpx; width: 100%; padding: 18rpx 14rpx; text-align: left; border-bottom: 1px solid #edf0e9; border-radius: 16rpx; }
.recipe.selected { background: #eff6eb; }
.thumb { width: 94rpx; height: 94rpx; border-radius: 16rpx; }
.name { gap: 14rpx; font-weight: 600; }
.name .badge { flex-shrink: 0; }
.description { display: block; margin-top: 6rpx; overflow-wrap: anywhere; }
.more { width: 100%; padding: 20rpx; }
.submit { margin-top: 18rpx; width: 100%; }
</style>
