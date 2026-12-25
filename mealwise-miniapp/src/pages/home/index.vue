<script setup lang="ts">
import { ref } from 'vue'
import { onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import { getExpiringInventory, getInventory } from '@/api/inventory'
import { listLeftovers, recipeCover } from '@/api/kitchen'
import { getRecommendations } from '@/api/recommend'
import FoodCard from '@/components/FoodCard.vue'
import VoiceEntrySheet from '@/components/VoiceEntrySheet.vue'
import { useInventoryStore } from '@/store/inventory'
import type { IInventoryItem, IRecipeSuggestion } from '@/types'
import type { ILeftover } from '@/types/kitchen'
import { today } from '@/utils/food'
import { notify } from '@/utils/request'

const store = useInventoryStore()
const date = ref('')
const expiring = ref<IInventoryItem[]>([])
const leftovers = ref<ILeftover[]>([])
const suggestions = ref<IRecipeSuggestion[]>([])
const recent = ref<IInventoryItem[]>([])
const total = ref(0)
const state = ref<'loading' | 'ready' | 'error'>('loading')
const voiceOpen = ref(false)

function currentSlot(): 'breakfast' | 'lunch' | 'dinner' {
  const hour = new Date().getHours()
  if (hour < 10) return 'breakfast'
  if (hour < 15) return 'lunch'
  return 'dinner'
}

async function load() {
  const day = new Date(today())
  date.value = `${day.getUTCMonth() + 1}月${day.getUTCDate()}日 · 周${'日一二三四五六'[day.getUTCDay()]}`
  state.value = 'loading'
  try {
    const [inventory, alerts, activeLeftovers, recList] = await Promise.all([
      getInventory({ page: 1, size: 4 }),
      getExpiringInventory(),
      listLeftovers('active').catch(() => [] as ILeftover[]),
      getRecommendations(currentSlot(), 2).catch(() => [] as IRecipeSuggestion[]),
    ])
    total.value = inventory.total
    recent.value = inventory.records
    expiring.value = alerts
    leftovers.value = activeLeftovers
    suggestions.value = recList
    state.value = 'ready'
  } catch (error) {
    state.value = 'error'
    notify(error)
  } finally {
    uni.stopPullDownRefresh()
  }
}

function openRecipe(recipeId: number) {
  uni.navigateTo({ url: `/pages/recipe/detail?id=${recipeId}` })
}

onShow(load)
onPullDownRefresh(load)
</script>

<template>
  <view class="screen">
    <view class="between welcome">
      <view>
        <text class="brand-kicker">MEALWISE KITCHEN</text>
        <text class="title">我的厨房</text>
      </view>
      <text class="date-pill">{{ date }}</text>
    </view>

    <view class="hero">
      <image class="hero-bg" src="/static/recipes/cover.webp" mode="aspectFill" />
      <view class="hero-scrim" />
      <view class="hero-copy">
        <view class="hero-top between">
          <view class="hero-pill">{{ total ? `冰箱在库 ${total} 批` : '欢迎开启智能厨房' }}</view>
          <view v-if="expiring.length" class="hero-pill accent">{{ expiring.length }} 项临期</view>
        </view>
        <view class="headline">{{ total ? '今晚吃点什么？' : '买菜回来啦？' }}</view>
        <text class="sub">{{ total ? '优先消耗临期食材，20 分钟搞定热乎家常菜' : '拍张合照或说一句话，自动记入新鲜食材库' }}</text>
        <view class="row hero-btns">
          <navigator class="btn snap" url="/pages/inventory/scan"><uni-icons type="camera" size="20" color="#145a43" />拍照入库</navigator>
          <button class="btn voice-cta" @tap="voiceOpen = true"><uni-icons type="mic-filled" size="19" color="#fff" />语音记一笔</button>
        </view>
      </view>
    </view>

    <view class="quick-grid">
      <navigator class="card quick-tile" url="/pages/inventory/add">
        <view class="bubble mint"><uni-icons type="compose" size="21" color="#145a43" /></view>
        <text class="quick-label">手动入库</text>
      </navigator>
      <navigator class="card quick-tile" url="/pages/plan/week">
        <view class="bubble amber"><uni-icons type="calendar" size="21" color="#b66018" /></view>
        <text class="quick-label">本周餐单</text>
      </navigator>
      <navigator class="card quick-tile" url="/pages/leftover/list">
        <view class="bubble rose"><uni-icons type="flag" size="21" color="#b84836" /></view>
        <text class="quick-label">剩菜追踪</text>
      </navigator>
      <navigator class="card quick-tile" url="/pages/profile/family">
        <view class="bubble sky"><uni-icons type="staff" size="21" color="#216879" /></view>
        <text class="quick-label">家庭冰箱</text>
      </navigator>
    </view>

    <view v-if="state === 'ready' && (expiring.length || leftovers.length)" class="alerts">
      <button v-if="expiring.length" class="between notice" @tap="store.showList(2)">
        <view class="notice-icon warn"><uni-icons type="notification-filled" size="19" color="#a8560b" /></view>
        <view class="flex ellipsis">
          <view class="notice-title">{{ expiring.length }} 批食材将在 2 天内临期</view>
          <text class="notice-sub ellipsis">{{ expiring.slice(0, 3).map(i => i.foodName).join('、') }} 建议优先下锅</text>
        </view>
        <uni-icons type="right" size="16" color="#a8560b" />
      </button>

      <navigator v-if="leftovers.length" class="between notice leftover-notice" url="/pages/leftover/list">
        <view class="notice-icon green"><uni-icons type="star-filled" size="19" color="#145a43" /></view>
        <view class="flex ellipsis">
          <view class="notice-title">还有 {{ leftovers.length }} 份剩菜待享用</view>
          <text class="notice-sub ellipsis">{{ leftovers[0].description }} · 点击标记消耗</text>
        </view>
        <uni-icons type="right" size="16" color="#145a43" />
      </navigator>
    </view>

    <template v-if="state === 'ready' && suggestions.length">
      <view class="between section">
        <text class="heading">今日推荐</text>
        <navigator class="row link" url="/pages/recommend/index" open-type="switchTab">更多菜谱 <uni-icons type="right" size="16" color="#145a43" /></navigator>
      </view>
      <view class="rec-grid">
        <view v-for="recipe in suggestions" :key="recipe.recipeId" class="card rec-card" @tap="openRecipe(recipe.recipeId)">
          <view class="rec-cover">
            <image :src="recipeCover(recipe.recipeId, recipe.coverImg)" mode="aspectFill" />
            <text class="rec-rate">{{ Math.round(recipe.coverageRate * 100) }}% 匹配</text>
          </view>
          <view class="rec-body">
            <view class="rec-name ellipsis">{{ recipe.recipeName }}</view>
            <text class="caption ellipsis">{{ recipe.cookingTime || 15 }} 分钟 · {{ recipe.missingItems.length ? `缺 ${recipe.missingItems.length} 样` : '食材齐备' }}</text>
          </view>
        </view>
      </view>
    </template>

    <view class="between section">
      <text class="heading">最近入库</text>
      <button class="row link" @tap="store.showList()">查看全部 <uni-icons type="right" size="16" color="#145a43" /></button>
    </view>
    <view v-if="state === 'loading'" class="empty caption">正在读取厨房库存…</view>
    <view v-else-if="state === 'error'" class="empty card">
      <view class="heading">库存暂时无法加载</view>
      <text class="caption">检查网络连接或登录状态后再试。</text>
      <button class="btn secondary small" @tap="load">重新加载</button>
    </view>
    <view v-else-if="!recent.length" class="card empty">
      <view class="row trio"><image src="/static/veg.png" /><image src="/static/egg.png" /><image src="/static/fruit.png" /></view>
      <view class="heading">从第一种食材开始</view>
      <text class="caption">记录食材后，就能在这里查看到期提醒。</text>
      <navigator class="btn secondary small" url="/pages/inventory/add">添加食材</navigator>
    </view>
    <view v-for="item in recent" v-else :key="item.id" class="entry" @tap="store.edit(item)">
      <FoodCard :item="item" />
    </view>

    <VoiceEntrySheet v-if="voiceOpen" @close="voiceOpen = false" />
  </view>
</template>

<style scoped>
.welcome { margin: 10rpx 0 28rpx; align-items: flex-end; }
.brand-kicker { display: block; font-size: 20rpx; font-weight: 700; letter-spacing: 3rpx; color: #5f7f6d; margin-bottom: 4rpx; }
.date-pill { padding: 8rpx 18rpx; border-radius: 999px; background: #ebf1e8; color: #365747; font-size: 23rpx; font-weight: 600; }
.hero {
  overflow: hidden;
  position: relative;
  border-radius: 36rpx;
  padding: 34rpx 32rpx;
  color: #fff;
  box-shadow: 0 18rpx 40rpx rgba(16, 66, 49, 0.22);
}
.hero-bg { position: absolute; inset: 0; width: 100%; height: 100%; }
.hero-scrim {
  position: absolute;
  inset: 0;
  background: linear-gradient(120deg, rgba(14, 58, 43, 0.94) 0%, rgba(20, 90, 67, 0.84) 58%, rgba(20, 90, 67, 0.42) 100%);
}
.hero-copy { position: relative; z-index: 1; }
.hero-top { margin-bottom: 20rpx; }
.hero-pill { padding: 6rpx 16rpx; border-radius: 999px; background: rgba(255, 255, 255, 0.16); font-size: 22rpx; font-weight: 600; color: #eef7f0; }
.hero-pill.accent { background: rgba(229, 244, 118, 0.24); color: #e5f476; }
.headline { font-size: 42rpx; font-weight: 700; letter-spacing: -1rpx; }
.sub { display: block; margin: 10rpx 0 30rpx; color: #d8ecdf; font-size: 24rpx; max-width: 86%; }
.hero-btns { gap: 16rpx; }
.snap { min-height: 78rpx; padding: 0 28rpx; border-radius: 20rpx; background: #e5f476; color: #145a43; font-size: 27rpx; }
.voice-cta { min-height: 78rpx; padding: 0 24rpx; border-radius: 20rpx; background: rgba(255, 255, 255, 0.18); border: 1px solid rgba(255, 255, 255, 0.28); color: #fff; font-size: 26rpx; }
.quick-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16rpx; margin: 24rpx 0 26rpx; }
.quick-tile { display: flex; flex-direction: column; align-items: center; gap: 12rpx; padding: 22rpx 10rpx; border-radius: 24rpx; }
.bubble { display: flex; align-items: center; justify-content: center; width: 72rpx; height: 72rpx; border-radius: 22rpx; }
.bubble.mint { background: #e4f3e8; }
.bubble.amber { background: #fff0da; }
.bubble.rose { background: #ffece7; }
.bubble.sky { background: #e4f2f6; }
.quick-label { font-size: 24rpx; font-weight: 600; color: #1f3b2f; }
.alerts { display: flex; flex-direction: column; gap: 14rpx; margin-bottom: 10rpx; }
.notice { background: #fff5df; border: 1px solid #f5dfb2; color: #8b481a; padding: 20rpx 22rpx; border-radius: 24rpx; text-align: left; width: 100%; }
.leftover-notice { background: #edf7ef; border-color: #d0e7d6; color: #145a43; }
.notice-icon { width: 62rpx; height: 62rpx; border-radius: 18rpx; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.notice-icon.warn { background: #fde5b4; }
.notice-icon.green { background: #d6eedc; }
.notice-title { font-size: 27rpx; font-weight: 650; }
.notice-sub { display: block; font-size: 22rpx; opacity: .82; margin-top: 2rpx; }
.section { margin: 34rpx 0 20rpx; }
.rec-grid { display: grid; grid-template-columns: repeat(2, 1fr); gap: 18rpx; }
.rec-card { padding: 0; overflow: hidden; border-radius: 26rpx; }
.rec-cover { position: relative; height: 210rpx; background: #eaf0e6; }
.rec-cover image { width: 100%; height: 100%; }
.rec-rate { position: absolute; left: 14rpx; bottom: 14rpx; padding: 5rpx 14rpx; border-radius: 999px; background: rgba(20, 90, 67, 0.88); color: #e5f476; font-size: 21rpx; font-weight: 650; }
.rec-body { padding: 18rpx 20rpx 22rpx; }
.rec-name { font-size: 28rpx; font-weight: 650; margin-bottom: 4rpx; }
.trio { justify-content: center; gap: 8rpx; margin-bottom: 22rpx; }
.trio image { width: 72rpx; height: 72rpx; }
.entry { margin-bottom: 18rpx; }
.empty { padding: 44rpx 20rpx; }
</style>
