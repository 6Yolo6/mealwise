<script setup lang="ts">
import { computed, ref } from 'vue'
import { onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import { createLeftover, listLeftovers, plusDays, recipeCover, resolveLeftover, searchRecipes } from '@/api/kitchen'
import type { ILeftover, IRecipe, LeftoverStatus } from '@/types/kitchen'
import { today } from '@/utils/food'
import { notify } from '@/utils/request'

const states: { label: string; value: LeftoverStatus }[] = [
  { label: '待消灭', value: 'active' }, { label: '已吃完', value: 'consumed' }, { label: '已丢弃', value: 'discarded' },
]
const current = ref<LeftoverStatus>('active')
const rows = ref<ILeftover[]>([])
const loading = ref(false)
const error = ref('')
const busyId = ref(0)
const adding = ref(false)
const search = ref('')
const searching = ref(false)
const results = ref<IRecipe[]>([])
const selected = ref<IRecipe>()
const description = ref('')
const quantityDesc = ref('')
const storageType = ref<'fresh' | 'fridge' | 'freeze'>('fridge')
const expireDate = ref(plusDays(today(), 1))
const saving = ref(false)
const emptyText = computed(() => current.value === 'active' ? '还没有待消灭的剩菜' : current.value === 'consumed' ? '还没有吃完的记录' : '目前没有丢弃记录')

async function load() {
  loading.value = true
  error.value = ''
  try { rows.value = await listLeftovers(current.value) }
  catch (reason) { error.value = notify(reason) }
  finally { loading.value = false; uni.stopPullDownRefresh() }
}

async function chooseState(status: LeftoverStatus) {
  if (status === current.value) return
  current.value = status
  await load()
}

async function resolve(row: ILeftover, action: 'consume' | 'discard') {
  if (busyId.value) return
  busyId.value = row.id
  try {
    await resolveLeftover(row.id, action)
    uni.showToast({ title: action === 'consume' ? '记下啦，剩菜消灭成功' : '已记录丢弃' })
    await load()
  } catch (reason) { notify(reason) }
  finally { busyId.value = 0 }
}

async function findRecipes() {
  searching.value = true
  try { results.value = (await searchRecipes({ keyword: search.value.trim(), page: 1, size: 30 })).records }
  catch (reason) { notify(reason) }
  finally { searching.value = false }
}

function openAdd() {
  selected.value = undefined
  search.value = ''
  results.value = []
  description.value = ''
  quantityDesc.value = ''
  expireDate.value = plusDays(today(), 1)
  adding.value = true
  void findRecipes()
}

async function save() {
  if (!selected.value) { notify('请先选择一道菜谱'); return }
  if (!description.value.trim()) { notify('请填写剩菜描述'); return }
  saving.value = true
  try {
    await createLeftover({ recipeId: selected.value.id, description: description.value.trim(), quantityDesc: quantityDesc.value.trim(), storageType: storageType.value, expireDate: expireDate.value })
    adding.value = false
    current.value = 'active'
    await load()
    uni.showToast({ title: '已记录剩菜' })
  } catch (reason) { notify(reason) }
  finally { saving.value = false }
}

function openRecipe(id: number) { uni.navigateTo({ url: `/pages/recipe/detail?id=${id}` }) }

onShow(load)
onPullDownRefresh(load)
</script>

<template>
  <view class="screen">
    <view class="between top"><view><view class="title">剩菜记录</view><text class="caption">及时消灭每一份好味道</text></view><button class="btn primary small" @tap="openAdd">＋ 记录剩菜</button></view>
    <scroll-view scroll-x class="pills states"><view class="state-row"><button v-for="state in states" :key="state.value" class="pill" :class="{ active: state.value === current }" @tap="chooseState(state.value)">{{ state.label }}<text v-if="state.value === 'active' && rows.length && current === 'active'"> · {{ rows.length }}</text></button></view></scroll-view>
    <view v-if="error" class="card empty"><view class="heading">剩菜暂时无法加载</view><text class="caption">{{ error }}</text><button class="btn secondary small" @tap="load">重新加载</button></view>
    <view v-else-if="loading && !rows.length" class="empty caption">正在整理剩菜…</view>
    <view v-else-if="!rows.length" class="empty card">
      <view class="leftover-mark">🥡</view><view class="heading">{{ emptyText }}</view>
      <text class="caption">烹饪完成时记录剩菜，系统会优先推荐可以消耗它的菜谱。</text>
      <button v-if="current === 'active'" class="btn secondary small" @tap="openAdd">手动记录一份</button>
    </view>
    <view v-else class="stack">
      <view v-for="row in rows" :key="row.id" class="card leftover">
        <image class="cover" :src="recipeCover(row.recipeId, row.coverImg)" mode="aspectFill" @tap="openRecipe(row.recipeId)" />
        <view class="details">
          <view class="between"><text class="heading" @tap="openRecipe(row.recipeId)">{{ row.description }}</text><text class="badge" :class="{ warn: current === 'active', muted: current !== 'active' }">{{ current === 'active' ? '待消灭' : current === 'consumed' ? '已吃完' : '已丢弃' }}</text></view>
          <view class="caption meta">{{ row.recipeName }}<template v-if="row.quantityDesc"> · {{ row.quantityDesc }}</template></view>
          <view class="caption meta">{{ row.storageType === 'freeze' ? '冷冻' : row.storageType === 'fridge' ? '冷藏' : '常温' }} · {{ row.expireDate }} 前吃完</view>
          <view v-if="row.status === 'active'" class="actions actions-row">
            <button class="btn secondary small" :loading="busyId === row.id" :disabled="busyId !== 0" @tap="resolve(row, 'discard')">丢弃</button>
            <button class="btn primary small" :loading="busyId === row.id" :disabled="busyId !== 0" @tap="resolve(row, 'consume')">我吃完了</button>
          </view>
          <text v-else-if="row.consumedAt" class="caption meta">处理时间：{{ row.consumedAt.replace('T', ' ').slice(0, 16) }}</text>
        </view>
      </view>
    </view>
  </view>

  <view v-if="adding" class="overlay">
    <view class="backdrop" @tap="!saving && (adding = false)" />
    <view class="sheet" @tap.stop>
      <view class="between"><view class="heading">手动记录剩菜</view><button class="close" :disabled="saving" @tap="adding = false">×</button></view>
      <text class="caption helper">选一道菜作为来源，方便之后推荐消耗。</text>
      <view class="search"><uni-icons type="search" size="18" color="#637568" /><input v-model="search" confirm-type="search" placeholder="搜索菜谱" @confirm="findRecipes" /><button class="link" @tap="findRecipes">搜索</button></view>
      <scroll-view v-if="!selected" scroll-y class="recipe-list">
        <button v-for="recipe in results" :key="recipe.id" class="recipe-row between" @tap="selected = recipe"><view class="flex"><view class="food-name">{{ recipe.name }}</view><text class="caption">{{ recipe.cookingTime || '—' }} 分钟 · {{ recipe.servings || 1 }} 人份</text></view><uni-icons type="right" size="16" color="#829086" /></button>
        <view v-if="searching" class="empty caption">正在查找…</view>
        <view v-else-if="!results.length" class="empty caption">没有找到菜谱</view>
      </scroll-view>
      <view v-else class="selected card between"><view><view class="food-name">{{ selected.name }}</view><text class="caption">来源菜谱</text></view><button class="link" @tap="selected = undefined">更换</button></view>
      <view class="form-row"><text class="caption">剩菜描述</text><input v-model="description" maxlength="256" placeholder="例如：番茄炒蛋" /></view>
      <view class="form-row"><text class="caption">剩余份量</text><input v-model="quantityDesc" maxlength="64" placeholder="例如：半碗、一小盒" /></view>
      <view class="form-row"><text class="caption">保存方式</text><view class="row storage"><button v-for="item in [{ value: 'fridge', name: '冷藏' }, { value: 'freeze', name: '冷冻' }, { value: 'fresh', name: '常温' }]" :key="item.value" class="pill" :class="{ active: storageType === item.value }" @tap="storageType = item.value as 'fridge' | 'freeze' | 'fresh'">{{ item.name }}</button></view></view>
      <view class="form-row between"><text class="caption">建议吃完日期</text><picker mode="date" :value="expireDate" :start="today()" :end="plusDays(today(), 30)" @change="expireDate = $event.detail.value"><text class="date-picker">{{ expireDate }} ›</text></picker></view>
      <button class="btn primary submit" :loading="saving" :disabled="saving || !selected" @tap="save">保存剩菜记录</button>
    </view>
  </view>
</template>

<style scoped>
.top { align-items: end; margin: 14rpx 0 28rpx; }
.top .caption { display: block; margin-top: 8rpx; }
.states { margin-bottom: 22rpx; }
.state-row { display: inline-flex; }
.leftover-mark { margin-bottom: 18rpx; font-size: 74rpx; }
.empty .btn { margin-top: 14rpx; }
.leftover { display: flex; gap: 18rpx; padding: 18rpx; }
.cover { flex: 0 0 150rpx; width: 150rpx; height: 174rpx; border-radius: 18rpx; background: #edf1e8; }
.details { min-width: 0; flex: 1; }
.details .heading { max-width: 330rpx; font-size: 29rpx; }
.meta { display: block; margin-top: 8rpx; font-size: 23rpx; }
.actions-row { gap: 12rpx; margin-top: 14rpx; }
.actions-row .btn { flex: 1; }
.overlay { position: fixed; z-index: 10; inset: 0; display: flex; align-items: end; }
.backdrop { position: absolute; inset: 0; background: #15271f88; }
.sheet { position: relative; width: 100%; max-height: 90vh; overflow-y: auto; padding: 32rpx 30rpx calc(28rpx + env(safe-area-inset-bottom)); border-radius: 34rpx 34rpx 0 0; background: #f8f9f4; }
.close { width: 56rpx; height: 56rpx; font-size: 44rpx; color: #68796e; }
.helper { display: block; margin: 8rpx 0 14rpx; }
.search { display: flex; align-items: center; gap: 10rpx; padding: 0 16rpx; border-radius: 16rpx; background: white; }
.search input { flex: 1; height: 76rpx; }
.recipe-list { max-height: 300rpx; margin-top: 8rpx; }
.recipe-row { width: 100%; padding: 14rpx 8rpx; text-align: left; border-bottom: 1px solid #e8ece4; }
.food-name { font-weight: 600; }
.recipe-row .caption { display: block; margin-top: 4rpx; font-size: 22rpx; }
.selected { margin-top: 12rpx; padding: 16rpx; }
.form-row { margin-top: 14rpx; }
.form-row > .caption { display: block; margin-bottom: 6rpx; }
.form-row input { height: 70rpx; padding: 0 16rpx; border: 1px solid #e4e9df; border-radius: 15rpx; background: white; }
.storage { gap: 8rpx; }
.date-picker { display: block; min-width: 210rpx; padding: 16rpx; border-radius: 14rpx; background: white; text-align: right; }
.submit { margin-top: 22rpx; }
</style>
