<script setup lang="ts">
import { onMounted } from 'vue'
import { recipeCover } from '@/api/kitchen'
import type { IRecipe } from '@/types/kitchen'
import { useRecipeSearch } from './useRecipeSearch'

defineProps<{ compact?: boolean }>()
const emit = defineEmits<{ select: [recipe: IRecipe] }>()
const { keyword, recipes, loading, error, hasMore, load } = useRecipeSearch()
onMounted(() => load())
</script>

<template>
  <view>
    <view class="search">
      <uni-icons type="search" size="19" color="#67796d" />
      <input v-model="keyword" placeholder="搜索菜名" :maxlength="128" confirm-type="search" @confirm="load()" />
      <button v-if="keyword" aria-label="清空搜索" class="clear" @tap="keyword = ''"><uni-icons type="clear" size="18" color="#79867c" /></button>
    </view>
    <scroll-view scroll-y class="results" :class="{ compact }" @scrolltolower="!error && load(true)">
      <button v-for="recipe in recipes" :key="recipe.id" class="recipe-row row" @tap="emit('select', recipe)">
        <image class="thumb" :src="recipeCover(recipe.id, recipe.coverImg)" mode="aspectFill" lazy-load />
        <view class="flex">
          <view class="recipe-name">{{ recipe.name }}</view>
          <text class="caption">{{ recipe.servings || 1 }} 人份<template v-if="recipe.cookingTime"> · {{ recipe.cookingTime }} 分钟</template></text>
        </view>
        <uni-icons type="right" size="16" color="#829086" />
      </button>
      <view v-if="loading" class="message caption">正在查找菜谱…</view>
      <view v-else-if="error" class="message caption">{{ error }}<button class="link" @tap="load(!!recipes.length)">重试</button></view>
      <view v-else-if="!recipes.length" class="message caption">{{ keyword ? '没找到这道菜，换个菜名试试' : '暂时没有可选的菜谱' }}</view>
      <button v-else-if="hasMore" class="message link" @tap="load(true)">查看更多菜谱</button>
    </scroll-view>
  </view>
</template>

<style scoped>
.clear { padding: 12rpx; }
.results { height: 50vh; margin-top: 14rpx; }
.results.compact { height: 246rpx; }
.recipe-row { width: 100%; padding: 16rpx 0; gap: 20rpx; text-align: left; border-bottom: 1px solid #ebeee8; }
.thumb { width: 104rpx; height: 92rpx; border-radius: 16rpx; background: #edf1e8; }
.recipe-name { font-weight: 600; overflow-wrap: anywhere; }
.message { width: 100%; padding: 36rpx 8rpx; text-align: center; }
.message .link { padding: 18rpx; }
</style>
