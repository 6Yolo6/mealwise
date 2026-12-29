<script setup lang="ts">
import { computed, ref } from 'vue'
import { onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import {
  createFromRecommend, createPurchaseItem, createPurchaseList, deletePurchaseItem, deletePurchaseList,
  getPurchaseLists, importPurchase, takeRequestedList, updatePurchaseItem, updatePurchaseList,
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
const pendingOnly = ref(false)
let version = 0

const list = computed(() => lists.value.find(row => row.id === selected.value) || lists.value[0])
const items = computed(() => list.value?.items || [])
const pending = computed(() => items.value.filter(item => !item.isChecked))
const ready = computed(() => items.value.length > 0 && !pending.value.length)
const bought = computed(() => items.value.length - pending.value.length)
const progress = computed(() => items.value.length ? Math.round(bought.value / items.value.length * 100) : 0)
const estimateCount = computed(() => items.value.filter(item => item.estPrice != null).length)
const paid = computed(() => items.value.filter(item => item.actualPrice != null))
const paidTotal = computed(() => {
  const cents = paid.value.reduce((sum, item) => sum + Math.round(Number(item.actualPrice) * 100), 0)
  return (cents / 100).toFixed(2)
})
const showPending = computed(() => !history.value && pendingOnly.value && pending.value.length > 0)
const groups = computed(() => {
  const grouped = new Map<string, IPurchaseItem[]>()
  for (const item of items.value) {
    if (!grouped.has(item.category)) grouped.set(item.category, [])
    grouped.get(item.category)!.push(item)
  }
  const order = new Set([...categories, ...grouped.keys()])
  return [...order].filter(name => grouped.has(name)).map(name => {
    const all = grouped.get(name)!
    const rows = showPending.value ? all.filter(item => !item.isChecked) : all
    return { name, rows, total: all.length, bought: all.filter(item => item.isChecked).length }
  }).filter(group => group.rows.length)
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
    const id = result.find(row => row.id === preferred)?.id ?? result[0]?.id
    if (id !== selected.value) select(id)
    if (!pending.value.length) pendingOnly.value = false
  } catch (reason) {
    if (attempt === version) error.value = notify(reason)
  } finally {
    if (attempt === version) loading.value = false
    uni.stopPullDownRefresh()
  }
}

function select(id?: number) {
  selected.value = id
  collapsed.value = []
  pendingOnly.value = false
}

function filterPending() {
  pendingOnly.value = !pendingOnly.value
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
    if (ready.value) {
      pendingOnly.value = false
      collapsed.value = []
    }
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
  const requested = takeRequestedList()
  if (requested !== undefined) {
    sheet.value = undefined
    select(requested)
    uni.pageScrollTo({ scrollTop: 0, duration: 0 })
    void load(false, requested)
  } else if (!busy.value && !sheet.value) void load()
})
onPullDownRefresh(() => {
  if (busy.value || sheet.value) uni.stopPullDownRefresh()
  else void load()
})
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
      <scroll-view v-if="lists.length > 1" class="pills choices" scroll-x :scroll-into-view="'list-' + list.id" :show-scrollbar="false">
        <button v-for="row in lists" :id="'list-' + row.id" :key="row.id" :class="{ active: row.id === list.id }" class="pill ellipsis" :disabled="busy" @tap="select(row.id)">{{ row.title }}</button>
      </scroll-view>
      <view class="summary card">
        <view class="between">
          <text class="heading list-name flex">{{ list.title }}</text>
          <button v-if="!history" class="edit-list" :disabled="busy" @tap="openList(true)">编辑清单</button>
          <text v-else class="badge">已入库</text>
        </view>
        <text v-if="list.targetDate" class="date">计划采购日 {{ list.targetDate }}</text>
        <template v-if="items.length">
          <view class="between balance">
            <view class="row status"><uni-icons v-if="ready" type="checkbox-filled" size="21" color="#165b43" />{{ ready ? '已全部买齐' : '还要买 ' + pending.length + ' 项' }}</view>
            <text class="caption">已购 {{ bought }} / {{ items.length }} 项</text>
          </view>
          <view class="track"><view class="progress" :style="{ width: progress + '%' }" /></view>
          <view v-if="paid.length || estimateCount" class="row amounts">
            <text v-if="paid.length">{{ paid.length === items.length ? '实付总计' : paid.length + ' 项实付' }} ¥{{ paidTotal }}</text>
            <text v-if="estimateCount">{{ estimateCount === items.length ? '预估总价' : estimateCount + ' 项预估' }} ¥{{ Number(list.totalEstPrice || 0).toFixed(2) }}</text>
          </view>
        </template>
      </view>
      <view v-if="!history" class="between tools">
        <button class="row link" :disabled="busy" @tap="sheet = 'recipes'"><uni-icons type="list" size="18" color="#116549" />按菜谱新建</button>
        <button v-if="pending.length && (bought || showPending)" class="row link" :disabled="busy" @tap="filterPending">
          <uni-icons :type="showPending ? 'checkbox-filled' : 'circle'" size="17" color="#165b43" />只看待买
        </button>
      </view>
      <view v-if="!items.length" class="empty card">
        <text class="heading">清单还是空的</text>
        <text class="caption">点下方「添加食材」记下要买的东西。</text>
      </view>
      <view v-for="group in groups" :key="group.name" class="card group">
        <button class="between group-head" @tap="toggleGroup(group.name)">
          <view class="row"><image class="icon" :src="foodIcon(group.name)" mode="aspectFit" />{{ group.name }}</view>
          <view class="row caption">{{ group.bought }}/{{ group.total }}<uni-icons :type="collapsed.includes(group.name) ? 'bottom' : 'top'" size="15" color="#6e8477" /></view>
        </button>
        <view v-if="!collapsed.includes(group.name)">
          <view v-for="item in group.rows" :key="item.id" class="row entry">
            <button v-if="!history" class="tick" role="checkbox" :aria-checked="!!item.isChecked" :disabled="busy" :aria-label="(item.isChecked ? '取消已购' : '标记已购') + item.foodName" @tap="toggle(item)">
              <view class="check" :class="{ active: item.isChecked }"><uni-icons v-if="item.isChecked" type="checkmarkempty" size="16" color="#ffffff" /></view>
            </button>
            <view class="between flex details" @tap="!history && !busy && openItem(item)">
              <view class="flex">
                <view class="name" :class="{ crossed: !history && item.isChecked }">{{ item.foodName }}</view>
                <view v-if="item.note" class="caption note">{{ item.note }}</view>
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
          <button v-else-if="pending.length" class="btn primary" :disabled="busy" @tap="sheet = 'markets'"><uni-icons type="cart" color="#fff" size="19" />去买菜 · {{ pending.length }} 项</button>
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
.tabs button { min-width: 126rpx; min-height: max(36px, 68rpx); padding: 0 20rpx; color: #516659; border-radius: 16rpx; font-size: 27rpx; font-weight: 550; }
.tabs button.active { color: #174d39; background: #fff; box-shadow: 0 3rpx 12rpx rgba(31, 62, 43, .08); font-weight: 650; }
.create { gap: 6rpx; white-space: nowrap; min-height: 80rpx; }
.welcome { padding-top: 48rpx; }
.welcome .heading { display: block; margin-bottom: 6rpx; }
.welcome .caption { display: block; max-width: 470rpx; margin: 10rpx auto 32rpx; }
.welcome > .btn { width: 100%; }
.blank { display: block; margin: 24rpx auto 0; }
.choices { margin: 0 0 16rpx; }
.choices .pill { max-width: 280rpx; overflow: hidden; text-overflow: ellipsis; vertical-align: middle; }
.summary { padding: 24rpx 28rpx 28rpx; }
.list-name, .note, .name { overflow-wrap: anywhere; }
.list-name { font-size: 35rpx; }
.edit-list { flex-shrink: 0; min-height: 68rpx; padding: 0 18rpx; border-radius: 16rpx; color: #176348; background: #eef4e9; font-size: 25rpx; }
.date { display: block; margin-top: 8rpx; color: #627369; font-size: 25rpx; }
.balance { margin-top: 24rpx; }
.status { font-size: 29rpx; color: #165b43; font-weight: 600; gap: 8rpx; }
.amounts { margin-top: 18rpx; gap: 6rpx 24rpx; flex-wrap: wrap; color: #465f50; font-size: 25rpx; }
.track { height: 12rpx; margin-top: 16rpx; overflow: hidden; border-radius: 10rpx; background: #e9eee5; }
.progress { height: 100%; border-radius: inherit; background: #35855d; transition: width .2s ease; }
.tools { margin: 4rpx; }
.tools .link { gap: 8rpx; min-height: 82rpx; padding: 0 6rpx; }
.group { padding: 12rpx 24rpx 4rpx; }
.group-head { width: 100%; min-height: 74rpx; text-align: left; font-weight: 600; }
.group-head > .row { gap: 12rpx; }
.group-head .icon { width: 38rpx; height: 38rpx; }
.group-head .caption { gap: 8rpx; }
.entry { min-height: 104rpx; border-top: 1px solid #edf0e9; }
.tick { display: flex; width: max(44px, 86rpx); margin-left: -20rpx; min-height: max(44px, 98rpx); flex-shrink: 0; align-items: center; justify-content: center; }
.entry .check { width: max(21px, 44rpx); height: max(21px, 44rpx); }
.details { min-height: max(44px, 102rpx); gap: 12rpx; padding: 16rpx 0; }
.entry .name { color: #243e30; font-size: 30rpx; font-weight: 550; }
.entry .name.crossed { color: #718175; text-decoration: line-through; }
.entry .amount { min-width: 110rpx; max-width: 46%; overflow-wrap: anywhere; color: #31483a; text-align: right; font-size: 27rpx; }
.entry .amount .caption { font-size: 22rpx; }
.empty-actions { gap: 12rpx; }
.empty-actions .btn { min-width: 0; padding: 0 16rpx; }
.error .caption { display: block; margin: 12rpx 0 24rpx; }
.title-input { display: block; width: 100%; height: 96rpx; margin: 10rpx 0 18rpx; padding: 0 22rpx; border: 1px solid #e5eadf; border-radius: 18rpx; text-align: left; }
.choose-date { min-height: 86rpx; border-bottom: 1px solid #edf0e9; }
.choose-date .link { gap: 8rpx; }
.reset { display: block; margin-top: 12rpx; text-align: right; }
.choose-date ~ .actions { margin-top: 26rpx; }
.dock .secondary { flex: 0 0 38%; }
</style>
