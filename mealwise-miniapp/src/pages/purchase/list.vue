<script setup lang="ts">
import { computed, ref } from 'vue'
import { onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import {
  createFromRecommend, createPurchaseItem, createPurchaseList, deletePurchaseItem, deletePurchaseList,
  getPurchaseLists, importPurchase, updatePurchaseItem, updatePurchaseList,
} from '@/api/purchase'
import PurchaseItemEditor from '@/components/PurchaseItemEditor.vue'
import PurchaseRecipes from '@/components/PurchaseRecipes.vue'
import PurchaseMarkets from '@/components/PurchaseMarkets.vue'
import PurchaseSheet from '@/components/PurchaseSheet.vue'
import { useInventoryStore } from '@/store/inventory'
import type { IPurchaseInput, IPurchaseItem, IPurchaseList } from '@/types/purchase'
import { categories, foodIcon, today } from '@/utils/food'
import { notify } from '@/utils/request'

const inventory = useInventoryStore()
const history = ref(false)
const lists = ref<IPurchaseList[]>([])
const selected = ref<number>()
const loading = ref(false)
const busy = ref(false)
const error = ref('')
const sheet = ref<'item' | 'recipes' | 'create' | 'edit' | 'markets'>()
const title = ref('')
const targetDate = ref('')
const editing = ref<IPurchaseItem>()
const collapsed = ref<string[]>([])
let version = 0

const list = computed(() => lists.value.find(row => row.id === selected.value) || lists.value[0])
const items = computed(() => list.value?.items || [])
const pending = computed(() => items.value.filter(item => !item.isChecked))
const ready = computed(() => items.value.length > 0 && !pending.value.length)
const bought = computed(() => items.value.length - pending.value.length)
const progress = computed(() => items.value.length ? Math.round(bought.value / items.value.length * 100) : 0)
const unpriced = computed(() => items.value.filter(item => item.estPrice == null).length)
const total = computed(() => Number(list.value?.totalEstPrice || 0).toFixed(2))
const groups = computed(() => {
  const grouped = new Map<string, IPurchaseItem[]>()
  for (const item of items.value) {
    if (!grouped.has(item.category)) grouped.set(item.category, [])
    grouped.get(item.category)!.push(item)
  }
  const order = new Set([...categories, ...grouped.keys()])
  return [...order].filter(name => grouped.has(name)).map(name => {
    const rows = grouped.get(name)!
    return { name, rows, bought: rows.filter(item => item.isChecked).length }
  })
})

async function load(completed = history.value, preferred = selected.value) {
  const attempt = ++version
  history.value = completed
  loading.value = true
  error.value = ''
  try {
    const result = await getPurchaseLists(completed ? 'done' : 'active')
    if (attempt !== version) return
    lists.value = result
    selected.value = result.find(row => row.id === preferred)?.id || result[0]?.id
  } catch (reason) {
    if (attempt === version) error.value = notify(reason)
  } finally {
    if (attempt === version) loading.value = false
    uni.stopPullDownRefresh()
  }
}

function select(id: number) {
  selected.value = id
  collapsed.value = []
}

function toggleGroup(name: string) {
  collapsed.value = collapsed.value.includes(name)
    ? collapsed.value.filter(category => category !== name) : [...collapsed.value, name]
}

async function change(operation: () => Promise<void>) {
  if (busy.value) return
  busy.value = true
  try { await operation() }
  catch (reason) { notify(reason) }
  finally { busy.value = false }
}

function openList(edit = false) {
  title.value = edit ? list.value.title : ''
  targetDate.value = edit ? list.value.targetDate || '' : ''
  sheet.value = edit ? 'edit' : 'create'
}

function saveList() {
  change(async () => {
    const info = { title: title.value.trim() || '本周采购', targetDate: targetDate.value || null }
    const result = sheet.value === 'edit' ? await updatePurchaseList(list.value.id, info) : await createPurchaseList(info)
    sheet.value = undefined
    collapsed.value = []
    await load(false, result.id)
  })
}

function openItem(item?: IPurchaseItem) {
  editing.value = item
  sheet.value = 'item'
}

function saveItem(input: IPurchaseInput) {
  change(async () => {
    if (editing.value) {
      const { foodId, ...changes } = input
      await updatePurchaseItem(list.value.id, editing.value.id, changes)
    } else await createPurchaseItem(list.value.id, input)
    sheet.value = undefined
    await load()
  })
}

function remove(item?: IPurchaseItem) {
  const id = list.value.id
  uni.showModal({
    title: item ? '移除采购项' : '删除清单', confirmText: '确认移除', confirmColor: '#B44130',
    content: item ? `不再购买${item.foodName}？` : `确定删除「${list.value.title}」及其中所有采购项？`,
    success: ({ confirm }) => {
      if (confirm) change(async () => {
        if (item) await deletePurchaseItem(id, item.id)
        else await deletePurchaseList(id)
        sheet.value = undefined
        await load()
      })
    },
  })
}

function toggle(item: IPurchaseItem) {
  change(async () => {
    const result = await updatePurchaseItem(item.listId, item.id, { isChecked: !item.isChecked })
    Object.assign(item, result)
  })
}

function addMissing(recipeIds: number[]) {
  change(async () => {
    const created = await createFromRecommend(recipeIds)
    sheet.value = undefined
    collapsed.value = []
    await load(false, created.id)
    notify(`清单已生成，共 ${created.items.length} 项`)
  })
}

function moveToInventory() {
  if (!ready.value || busy.value) return
  const id = list.value.id
  uni.showModal({
    title: '确认入库', confirmText: '全部入库', confirmColor: '#116549',
    content: `将 ${items.value.length} 项食材加入当前厨房库存。入库后可在库存中调整保存方式和保质期。`,
    success: ({ confirm }) => {
      if (confirm) change(async () => {
        const saved = await importPurchase(id)
        if (saved.length) inventory.afterSave(saved)
        else { notify('本清单已入库'); await load(true, id) }
      })
    },
  })
}

onShow(() => {
  sheet.value = undefined
  collapsed.value = []
  selected.value = undefined
  load(false)
})
onPullDownRefresh(() => load())
</script>

<template>
  <view class="screen" :class="{ 'has-dock': list && !history }">
    <view class="between intro">
      <view class="row tabs">
        <button :class="{ active: !history }" :disabled="busy" @tap="load(false)">待采购</button>
        <button :class="{ active: history }" :disabled="busy" @tap="load(true)">已入库</button>
      </view>
      <button class="row link create" :disabled="busy" @tap="openList()"><uni-icons type="plusempty" size="17" color="#116549" />新建清单</button>
    </view>
    <view v-if="loading" class="empty caption">正在整理清单…</view>
    <view v-else-if="error" class="empty card">
      <text class="heading">采购清单暂时无法加载</text><text class="caption">{{ error }}</text>
      <button class="btn secondary small" @tap="load()">重试</button>
    </view>
    <view v-else-if="!list" class="empty card welcome">
      <image class="basket" src="/static/basket.png" mode="aspectFit" />
      <text class="heading">{{ history ? '还没有已入库的清单' : '下一顿，准备买什么？' }}</text>
      <text class="caption">{{ history ? '完成采购并入库后，清单会保存在这里。' : '选好想做的菜，自动算出冰箱里还缺什么。' }}</text>
      <button v-if="history" class="btn secondary small" @tap="load(false)">查看待采购</button>
      <template v-else>
        <button class="btn primary" @tap="sheet = 'recipes'">按菜谱补齐食材</button>
        <button class="link blank" @tap="openList()">从空白清单开始</button>
      </template>
    </view>
    <view v-else class="stack">
      <scroll-view v-if="lists.length > 1" class="pills choices" scroll-x>
        <button v-for="row in lists" :key="row.id" :class="{ active: row.id === list.id }" class="pill ellipsis" :disabled="busy" @tap="select(row.id)">{{ row.title }}</button>
      </scroll-view>
      <view class="summary card">
        <view class="between">
          <text class="heading ellipsis flex">{{ list.title }}</text>
          <button v-if="!history" class="edit-list" :disabled="busy" @tap="openList(true)">编辑清单</button>
          <text v-else class="badge">已入库</text>
        </view>
        <text v-if="list.targetDate" class="date">计划采购日 {{ list.targetDate }}</text>
        <view class="between balance">
          <view><text>预估总价</text><view class="price">¥{{ total }}</view></view>
          <view class="counts"><text class="number">{{ bought }}</text> / {{ items.length }} 项已购</view>
        </view>
        <view class="track"><view class="progress" :style="{ width: progress + '%' }" /></view>
        <text v-if="unpriced" class="date">{{ unpriced }} 项未估价，暂未计入总价</text>
      </view>
      <view v-if="!history" class="between tools">
        <button class="row link" @tap="sheet = 'recipes'"><uni-icons type="list" size="18" color="#116549" />按菜谱新建</button>
        <button v-if="pending.length" class="row link" @tap="sheet = 'markets'"><uni-icons type="cart" size="18" color="#116549" />去超市采购</button>
      </view>
      <view v-if="!items.length" class="empty card">
        <text class="heading">清单还是空的</text>
        <text class="caption">点下方「添加食材」记下要买的东西。</text>
      </view>
      <view v-for="group in groups" :key="group.name" class="card group">
        <button class="between group-head" @tap="toggleGroup(group.name)">
          <view class="row"><image class="icon" :src="foodIcon(group.name)" mode="aspectFit" />{{ group.name }}</view>
          <view class="row caption">{{ group.bought }}/{{ group.rows.length }}<uni-icons :type="collapsed.includes(group.name) ? 'bottom' : 'top'" size="15" color="#6e8477" /></view>
        </button>
        <view v-if="!collapsed.includes(group.name)">
          <view v-for="item in group.rows" :key="item.id" class="row entry">
            <button v-if="!history" class="tick" :disabled="busy" :aria-label="(item.isChecked ? '取消已购' : '标记已购') + item.foodName" @tap="toggle(item)">
              <view class="check" :class="{ active: item.isChecked }"><uni-icons v-if="item.isChecked" type="checkmarkempty" size="16" color="#ffffff" /></view>
            </button>
            <view class="between flex details" @tap="!history && !busy && openItem(item)">
              <view class="flex">
                <view class="name ellipsis" :class="{ crossed: !history && item.isChecked }">{{ item.foodName }}</view>
                <view v-if="item.note" class="caption ellipsis">{{ item.note }}</view>
              </view>
              <view class="amount">
                <text>{{ item.quantity }} {{ item.unit }}</text>
                <view v-if="item.actualPrice != null" class="caption">实付 ¥{{ item.actualPrice }}</view>
                <view v-else-if="item.estPrice != null" class="caption">约 ¥{{ item.estPrice }}</view>
              </view>
              <uni-icons v-if="!history" type="right" size="15" color="#a1aea3" />
            </view>
          </view>
        </view>
      </view>
      <view v-if="!history" class="dock">
        <view class="actions">
          <button class="btn secondary" :disabled="busy" @tap="openItem()">添加食材</button>
          <button v-if="ready" class="btn primary" :disabled="busy" @tap="moveToInventory">一键入库</button>
          <button v-else-if="pending.length" class="btn primary" :disabled="busy" @tap="sheet = 'markets'">去买菜 · {{ pending.length }} 项</button>
        </view>
      </view>
    </view>
    <PurchaseItemEditor v-if="sheet === 'item'" :item="editing" :busy="busy" @save="saveItem" @remove="remove(editing)" @close="sheet = undefined" />
    <PurchaseRecipes v-else-if="sheet === 'recipes'" :busy="busy" @create="addMissing" @close="sheet = undefined" />
    <PurchaseMarkets v-else-if="sheet === 'markets' && list" :list-id="list.id" :items="pending" @close="sheet = undefined" />
    <PurchaseSheet v-else-if="sheet === 'create' || sheet === 'edit'" :busy="busy" :title="sheet === 'create' ? '新建清单' : '编辑清单'" @close="sheet = undefined">
      <input v-model="title" class="title-input" placeholder="清单名，默认本周采购" :maxlength="128" />
      <view class="between choose-date">
        <text>计划采购日</text>
        <picker mode="date" :value="targetDate || today()" @change="targetDate = String($event.detail.value)">
          <view class="row link">{{ targetDate || '选择日期（选填）' }}<uni-icons type="right" size="15" color="#587c69" /></view>
        </picker>
      </view>
      <button v-if="targetDate" class="caption reset" @tap="targetDate = ''">清除日期</button>
      <view class="actions">
        <button v-if="sheet === 'edit'" class="btn danger" :disabled="busy" @tap="remove()">删除</button>
        <button class="btn primary" :loading="busy" :disabled="busy" @tap="saveList">{{ sheet === 'edit' ? '保存修改' : '创建清单' }}</button>
      </view>
    </PurchaseSheet>
  </view>
</template>

<style scoped>
.intro { margin: 20rpx 0 28rpx; }
.tabs { display: flex; padding: 8rpx; gap: 6rpx; border-radius: 22rpx; background: #eaf0e8; }
.tabs button { min-width: 126rpx; min-height: 64rpx; padding: 0 20rpx; color: #65756b; border-radius: 16rpx; font-size: 27rpx; font-weight: 550; }
.tabs button.active { color: #174d39; background: #fff; box-shadow: 0 3rpx 12rpx rgba(31, 62, 43, .08); font-weight: 650; }
.create { gap: 6rpx; white-space: nowrap; }
.welcome { padding-top: 48rpx; }
.welcome .heading { display: block; margin-bottom: 6rpx; }
.welcome .caption { display: block; max-width: 470rpx; margin: 10rpx auto 32rpx; }
.welcome > .btn { width: 100%; }
.blank { display: block; margin: 24rpx auto 0; }
.choices { margin: 0 0 16rpx; }
.choices .pill { max-width: 280rpx; overflow: hidden; text-overflow: ellipsis; vertical-align: middle; }
.summary { padding: 30rpx; }
.edit-list { flex-shrink: 0; padding: 10rpx 18rpx; border-radius: 16rpx; color: #176348; background: #eef4e9; font-size: 24rpx; }
.date { display: block; margin-top: 10rpx; color: #768378; font-size: 24rpx; }
.balance { margin-top: 24rpx; align-items: flex-end; color: #6f7c71; font-size: 25rpx; }
.price { margin-top: 4rpx; color: #1b4936; font-size: 44rpx; font-weight: 700; letter-spacing: -.5rpx; }
.counts { padding-bottom: 7rpx; font-size: 24rpx; }
.number { color: #26744f; font-size: 30rpx; font-weight: 700; }
.track { height: 10rpx; margin-top: 20rpx; overflow: hidden; border-radius: 10rpx; background: #edf0e9; }
.progress { height: 100%; border-radius: inherit; background: #91bd56; transition: width .2s ease; }
.tools { margin: 6rpx 4rpx 14rpx; }
.tools .link { gap: 7rpx; padding: 12rpx 6rpx; }
.group { padding: 12rpx 24rpx 4rpx; }
.group-head { width: 100%; min-height: 74rpx; text-align: left; font-weight: 600; }
.group-head > .row { gap: 12rpx; }
.group-head .icon { width: 38rpx; height: 38rpx; }
.group-head .caption { gap: 8rpx; }
.entry { min-height: 104rpx; border-top: 1px solid #edf0e9; }
.tick { display: flex; width: 62rpx; min-height: 90rpx; flex-shrink: 0; align-items: center; justify-content: flex-start; }
.entry .check { width: 40rpx; height: 40rpx; }
.details { min-height: 102rpx; gap: 10rpx; }
.entry .name { max-width: 280rpx; color: #283f32; font-size: 28rpx; font-weight: 550; }
.entry .name.crossed { color: #9ba59b; text-decoration: line-through; }
.entry .amount { min-width: 110rpx; color: #31483a; text-align: right; font-size: 26rpx; }
.entry .amount .caption { font-size: 22rpx; }
.empty-actions { gap: 12rpx; }
.empty-actions .btn { min-width: 0; padding: 0 16rpx; }
.error .caption { display: block; margin: 12rpx 0 24rpx; }
.title-input { display: block; width: 100%; height: 96rpx; margin: 10rpx 0 18rpx; padding: 0 22rpx; border: 1px solid #e5eadf; border-radius: 18rpx; text-align: left; }
.choose-date { min-height: 86rpx; border-bottom: 1px solid #edf0e9; }
.choose-date .link { gap: 8rpx; }
.reset { display: block; margin-top: 12rpx; text-align: right; }
.actions { margin-top: 26rpx; }
.dock { padding-top: 16rpx; }
</style>
