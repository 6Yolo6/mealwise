<script setup lang="ts">
import { computed, ref } from 'vue'
import { onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import { createLeftover, listLeftovers, plusDays, recipeCover, resolveLeftover } from '@/api/kitchen'
import type { ILeftover, IRecipe, LeftoverStatus } from '@/types/kitchen'
import { storageLabels, today } from '@/utils/food'
import { notify } from '@/utils/request'
import RecipePicker from '../recipe/RecipePicker.vue'
import LeftoverFields from './LeftoverFields.vue'
import { leftoverDraft } from './draft'

const states: { label: string; value: LeftoverStatus }[] = [
  { label: '待处理', value: 'active' }, { label: '已吃完', value: 'consumed' }, { label: '已丢弃', value: 'discarded' },
]
const current = ref<LeftoverStatus>('active')
const rows = ref<ILeftover[]>([])
const loading = ref(true)
const error = ref('')
const acting = ref<{ id: number; action: 'consume' | 'discard' }>()
const adding = ref(false)
const selected = ref<IRecipe>()
const draft = ref(leftoverDraft())
const saving = ref(false)
const currentDay = ref(today())
const emptyText = computed(() => {
  if (current.value === 'active') return '没有待处理的剩菜'
  return current.value === 'consumed' ? '还没有吃完的记录' : '还没有丢弃记录'
})
let version = 0

function deadline(date: string) {
  if (date < currentDay.value) return '已过预计食用日'
  if (date === currentDay.value) return '预计今天吃完'
  if (date === plusDays(currentDay.value, 1)) return '预计明天吃完'
  return '预计 ' + date.slice(5).replace('-', '/') + ' 吃完'
}

async function load(status = current.value) {
  const request = ++version
  current.value = status
  loading.value = true
  error.value = ''
  try {
    const result = await listLeftovers(status)
    if (request === version) rows.value = result
  } catch (reason) {
    if (request === version) error.value = reason instanceof Error ? reason.message : '剩菜暂时无法加载'
  } finally {
    if (request === version) {
      loading.value = false
      uni.stopPullDownRefresh()
    }
  }
}

async function resolve(row: ILeftover, action: 'consume' | 'discard') {
  if (acting.value) return
  if (action === 'discard') {
    const response = await uni.showModal({
      title: '确认丢弃这份剩菜？', content: row.description + (row.quantityDesc ? ' · ' + row.quantityDesc : ''),
      confirmText: '丢弃', confirmColor: '#b44130',
    })
    if (!response.confirm || acting.value) return
  }
  acting.value = { id: row.id, action }
  try {
    await resolveLeftover(row.id, action)
    rows.value = rows.value.filter(item => item.id !== row.id)
    uni.showToast({ title: action === 'consume' ? '已记为吃完' : '已记录丢弃' })
  } catch (reason) {
    notify(reason)
    await load()
  } finally {
    acting.value = undefined
  }
}

function openAdd() {
  selected.value = undefined
  draft.value = leftoverDraft()
  adding.value = true
}

function select(recipe: IRecipe) {
  if (!draft.value.description.trim() || draft.value.description === selected.value?.name) draft.value.description = recipe.name
  selected.value = recipe
  draft.value.recipeId = recipe.id
}

function changeDish() {
  if (draft.value.description === selected.value?.name) draft.value.description = ''
  selected.value = undefined
  draft.value.recipeId = 0
}

async function save() {
  if (saving.value || !selected.value) return
  if (!draft.value.description.trim()) {
    notify('请填写剩菜名称')
    return
  }
  saving.value = true
  try {
    await createLeftover({ ...draft.value, description: draft.value.description.trim(), quantityDesc: draft.value.quantityDesc?.trim() })
    adding.value = false
    uni.showToast({ title: '已记录剩菜' })
    await load('active')
  } catch (reason) {
    notify(reason)
  } finally {
    saving.value = false
  }
}

onShow(() => {
  currentDay.value = today()
  if (!acting.value && !saving.value) void load()
})
onPullDownRefresh(() => {
  if (acting.value || adding.value) uni.stopPullDownRefresh()
  else void load()
})
</script>

<template>
  <view class="screen">
    <view class="between top">
      <view class="title">剩菜记录</view>
      <button class="btn primary small" :disabled="!!acting" @tap="openAdd">＋ 记录剩菜</button>
    </view>
    <view class="row states">
      <button v-for="state in states" :key="state.value" class="pill" :class="{ active: state.value === current }" :disabled="!!acting" @tap="load(state.value)">
        {{ state.label }}<text v-if="state.value === current && rows.length && !loading && !error"> · {{ rows.length }}</text>
      </button>
    </view>
    <view v-if="error" class="card empty"><view class="heading">剩菜暂时无法加载</view><text class="caption">{{ error }}</text><button class="btn secondary small" @tap="load()">重新加载</button></view>
    <view v-else-if="loading" class="empty caption">正在整理剩菜…</view>
    <view v-else-if="!rows.length" class="empty card">
      <image class="basket" src="/static/basket.png" mode="aspectFit" />
      <view class="heading">{{ emptyText }}</view>
      <template v-if="current === 'active'">
        <text class="caption">做完饭有剩菜时，勾选「有剩菜，记一份」就能在这里查看。</text>
        <button class="btn secondary small" @tap="openAdd">手动记录一份</button>
      </template>
      <button v-else class="link return" @tap="load('active')">回到待处理</button>
    </view>
    <view v-else class="stack">
      <view v-for="row in rows" :key="row.id" class="card leftover">
        <navigator :url="'/pages/recipe/detail?id=' + row.recipeId" class="row dish">
          <image class="cover" :src="recipeCover(row.recipeId, row.coverImg)" mode="aspectFill" lazy-load />
          <view class="flex">
            <view class="heading">{{ row.description }}</view>
            <view class="meta">{{ storageLabels[row.storageType] }}<template v-if="row.quantityDesc"> · {{ row.quantityDesc }}</template></view>
            <view v-if="row.recipeName !== row.description" class="caption source">来源 · {{ row.recipeName }}</view>
            <view v-if="row.status === 'active' && row.expireDate" class="badge" :class="{ expired: row.expireDate < currentDay, warn: row.expireDate === currentDay }">{{ deadline(row.expireDate) }}</view>
            <view v-else-if="row.consumedAt" class="caption source">{{ row.consumedAt.replace('T', ' ').slice(0, 16) }} 吃完</view>
            <view v-else-if="row.createdAt" class="caption source">{{ row.createdAt.replace('T', ' ').slice(0, 16) }} 记录</view>
          </view>
          <uni-icons type="right" color="#829386" size="16" />
        </navigator>
        <view v-if="row.status === 'active'" class="between actions-row">
          <text class="caption flex">{{ row.createdAt ? row.createdAt.slice(5, 10).replace('-', '/') + ' 记录' : '' }}</text>
          <button class="discard" :loading="acting?.id === row.id && acting?.action === 'discard'" :disabled="!!acting" @tap="resolve(row, 'discard')">丢弃</button>
          <button class="btn small" :class="row.expireDate < currentDay ? 'secondary' : 'primary'" :loading="acting?.id === row.id && acting?.action === 'consume'" :disabled="!!acting" @tap="resolve(row, 'consume')">已吃完</button>
        </view>
      </view>
    </view>
  </view>
  <view v-if="adding" class="overlay">
    <view class="backdrop" @tap="!saving && (adding = false)" />
    <view class="sheet" @tap.stop>
      <view class="between sheet-head">
        <view class="heading">手动记录剩菜</view>
        <button class="close" aria-label="关闭" :disabled="saving" @tap="adding = false"><uni-icons type="closeempty" size="22" color="#496053" /></button>
      </view>
      <view v-if="selected" class="row selected">
        <image class="thumb" :src="recipeCover(selected.id, selected.coverImg)" mode="aspectFill" />
        <view class="flex"><view class="caption">来源菜谱</view><view class="food-name">{{ selected.name }}</view></view>
        <button class="link" :disabled="saving" @tap="changeDish">更换</button>
      </view>
      <template v-else>
        <text class="caption helper">先选来源菜谱，名称会自动填入。</text>
        <RecipePicker compact @select="select" />
      </template>
      <LeftoverFields :draft="draft" :disabled="saving" />
      <button class="btn primary submit" :loading="saving" :disabled="saving || !selected" @tap="save">保存剩菜记录</button>
    </view>
  </view>
</template>

<style scoped>
@import '../recipe/meal-sheet.css';
.top { margin: 10rpx 0 28rpx; }
.states { gap: 12rpx; margin-bottom: 24rpx; }
.states .pill { margin: 0; flex: 1; padding: 16rpx 4rpx; }
.empty .caption { max-width: 490rpx; margin: 14rpx auto 28rpx; }
.return { padding: 20rpx; margin: 16rpx auto 0; }
.leftover { padding: 24rpx; }
.dish { gap: 20rpx; }
.cover { flex-shrink: 0; width: 160rpx; height: 156rpx; border-radius: 18rpx; background: #edf1e8; }
.dish .heading, .meta, .food-name, .source { overflow-wrap: anywhere; }
.meta { margin-top: 4rpx; font-size: 26rpx; color: #475d4c; }
.source, .dish .badge { margin-top: 8rpx; }
.actions-row { margin-top: 20rpx; padding-top: 18rpx; border-top: 1px solid #edf0e9; }
.actions-row .btn { min-width: 172rpx; }
.discard { min-height: 68rpx; padding: 0 18rpx; color: #aa4531; font-size: 26rpx; }
.sheet-head { margin-bottom: 14rpx; }
.close { display: flex; align-items: center; justify-content: center; height: 66rpx; width: 66rpx; background: #f0f3ed; border-radius: 50%; }
.helper { display: block; margin: 0 0 14rpx; }
.selected { gap: 16rpx; padding: 16rpx; background: #f0f4ed; border-radius: 20rpx; }
.thumb { width: 104rpx; height: 92rpx; border-radius: 16rpx; }
.food-name { font-weight: 600; }
.submit { margin-top: 24rpx; }
</style>
