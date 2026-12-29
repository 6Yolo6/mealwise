<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { authorizeReminder, getAppliances, getExpiryReminder, getPreference, getProfile, getUserStats, updateExpiryReminder } from '@/api/user'
import { useInventoryStore } from '@/store/inventory'
import type { IExpiryReminder, IUserProfile, IUserStats } from '@/types/user'
import { today } from '@/utils/food'
import { notify, wechatClient } from '@/utils/request'

const store = useInventoryStore()
const profile = ref<IUserProfile>()
const stats = ref<IUserStats>()
const reminder = ref<IExpiryReminder>()
const dietSummary = ref('')
const applianceSummary = ref('')
const subscribing = ref(false)
const thisMonth = ref(today().slice(0, 7))
const selectedMonth = ref('')
const month = computed(() => selectedMonth.value || thisMonth.value)
const pending = reactive({ account: false, stats: false, preference: false, appliances: false, reminder: false })
const errors = reactive({ account: '', stats: '', preference: '', appliances: '', reminder: '' })
type Section = keyof typeof pending
const entries = computed(() => [
  { path: 'preference', icon: 'heart', title: '饮食偏好', detail: errors.preference ? '查看偏好' : dietSummary.value },
  { path: 'appliances', icon: 'tune', title: '厨房设备', detail: errors.appliances ? '查看设备' : applianceSummary.value },
  { path: 'family', icon: 'staff', title: '家庭共享', detail: '和家人共用冰箱' },
  { path: 'nutrition', icon: 'fire', title: '营养统计', detail: '近 7 天趋势' },
])
const reminderHint = computed(() => {
  if (errors.reminder) return errors.reminder
  if (!reminder.value) return '正在查询订阅状态…'
  if (!reminder.value.configured) return '微信订阅消息尚未配置'
  if (reminder.value.enabled) return '已订阅 1 次，收到后可再次订阅'
  if (!profile.value?.wechatLinked || !wechatClient) return '请在微信小程序中登录后订阅'
  return '每天早上 8 点检查，有需要时提醒 1 次'
})
const canSubscribe = computed(() => Boolean(reminder.value?.configured && reminder.value.templateId && (reminder.value.enabled
  || (profile.value?.wechatLinked && wechatClient && typeof uni.requestSubscribeMessage === 'function'))))

async function refresh(section: Section) {
  if (pending[section] || (section === 'reminder' && subscribing.value)) return
  pending[section] = true
  errors[section] = ''
  try {
    if (section === 'account') profile.value = await getProfile()
    if (section === 'stats') stats.value = await getUserStats(selectedMonth.value || undefined)
    if (section === 'reminder') reminder.value = await getExpiryReminder()
    if (section === 'appliances') {
      const devices = await getAppliances()
      applianceSummary.value = devices.length ? '已添加 ' + devices.length + ' 台' : '添加常用设备'
    }
    if (section === 'preference') {
      const preference = await getPreference()
      const diet = { normal: '均衡饮食', vegetarian: '蛋奶素', vegan: '纯素', halal: '清真' }[preference.dietType]
      dietSummary.value = diet + ' · ' + ['不辣', '微辣', '中辣', '重辣'][preference.spicyLevel]
    }
  } catch (reason) {
    errors[section] = reason instanceof Error ? reason.message : '暂时无法加载，请重试'
  } finally {
    pending[section] = false
  }
}

function changeMonth(event: { detail: { value: string } }) {
  if (pending.stats || event.detail.value === month.value) return
  selectedMonth.value = event.detail.value
  void refresh('stats')
}

async function toggleReminder() {
  const current = reminder.value
  if (!current?.templateId || !canSubscribe.value || subscribing.value || pending.reminder) return
  subscribing.value = true
  try {
    if (!current.enabled) await authorizeReminder(current.templateId)
    reminder.value = await updateExpiryReminder(!current.enabled, current.templateId)
    uni.showToast({ title: current.enabled ? '已取消提醒' : '已订阅一次提醒' })
  } catch (reason) {
    notify(reason)
  } finally {
    subscribing.value = false
  }
}

onShow(() => {
  thisMonth.value = today().slice(0, 7)
  for (const section of Object.keys(pending) as Section[]) void refresh(section)
})
</script>

<template>
  <view class="screen">
    <view class="row identity">
      <view class="avatar"><image :class="{ portrait: profile?.avatarUrl }" :src="profile?.avatarUrl || '/static/veg.png'" mode="aspectFill" /></view>
      <view class="flex">
        <view class="title ellipsis">{{ profile?.nickname || (pending.account ? '正在登录…' : '我的厨房') }}</view>
        <view v-if="errors.account" class="caption">{{ errors.account }}</view>
        <view v-else-if="profile" class="row account"><view class="dot" />{{ profile.wechatLinked ? '微信已登录' : '开发体验账号' }} · ID {{ profile.userId }}</view>
      </view>
      <button v-if="errors.account" class="btn small secondary" @tap="refresh('account')">重试</button>
    </view>
    <view class="snapshot">
      <button class="between stock" @tap="store.showList(5)">
        <text>当前可用库存</text>
        <view class="row stock-count"><text>{{ errors.stats ? '—' : stats?.availableLots ?? '—' }} 批</text><uni-icons type="right" color="#fffbd3" size="16" /></view>
      </button>
      <view class="between period-row">
        <text>厨房月报</text>
        <picker mode="date" fields="month" :value="month" :end="thisMonth" :disabled="pending.stats" @change="changeMonth">
          <view class="row period">{{ month.replace('-', ' 年 ') }} 月 <uni-icons type="down" color="#fffbd3" size="13" /></view>
        </picker>
      </view>
      <view v-if="errors.stats" class="between report-state">
        <text class="flex">{{ errors.stats }}</text><button class="retry" @tap="refresh('stats')">重新加载</button>
      </view>
      <view v-else-if="stats && stats.month === month" class="row numbers">
        <view class="flex metric"><text>{{ stats.mealsCooked }}</text>完成烹饪（餐）</view>
        <view class="flex metric"><text>{{ stats.expiredLots }}</text>过期食材（批）</view>
      </view>
      <view v-else class="report-state">正在加载月报…</view>
    </view>
    <view class="card reminder between">
      <view class="flex">
        <view class="row reminder-title"><uni-icons type="notification-filled" color="#936100" size="19" />临期和剩菜提醒</view>
        <view class="caption">{{ reminderHint }}</view>
      </view>
      <button v-if="errors.reminder" class="btn small secondary" @tap="refresh('reminder')">重试</button>
      <button v-else-if="canSubscribe" class="btn small" :class="reminder?.enabled ? 'secondary' : 'primary'" :loading="subscribing" :disabled="subscribing || pending.reminder" @tap="toggleReminder">{{ reminder?.enabled ? '取消提醒' : '订阅一次' }}</button>
      <text v-else-if="reminder" class="caption">{{ reminder.enabled ? '已订阅' : '未开启' }}</text>
    </view>
    <view class="card settings">
      <navigator v-for="entry in entries" :key="entry.path" class="row entry" :url="'/pages/profile/' + entry.path">
        <view class="symbol"><uni-icons :type="entry.icon" color="#1c6146" size="21" /></view>
        <text class="entry-title">{{ entry.title }}</text>
        <text class="caption ellipsis flex detail">{{ entry.detail }}</text>
        <uni-icons type="right" color="#829086" size="16" />
      </navigator>
    </view>
  </view>
</template>

<style scoped>
.identity { gap: 26rpx; margin: 10rpx 4rpx 28rpx; }
.avatar, .symbol { display: flex; align-items: center; justify-content: center; }
.avatar { width: 104rpx; height: 104rpx; border-radius: 50%; background: #fbec92; overflow: hidden; border: 5rpx solid #fff; box-shadow: 0 3rpx 10rpx #dfe3d4; }
.avatar image { width: 78rpx; height: 78rpx; }
.avatar .portrait { width: 100%; height: 100%; }
.account { gap: 10rpx; font-size: 24rpx; color: #657567; margin-top: 8rpx; }
.dot { width: 12rpx; height: 12rpx; border-radius: 50%; background: #5e9563; }
.snapshot { padding: 8rpx 30rpx 30rpx; background: #174f3b; border-radius: 34rpx; color: #fff; }
.period { gap: 10rpx; font-size: 24rpx; color: #fffbd3; padding: 14rpx 18rpx; border-radius: 30rpx; background: #ffffff17; }
.stock, .period-row { width: 100%; font-size: 30rpx; font-weight: 600; }
.stock { min-height: 96rpx; border-bottom: 1px solid #ffffff30; }
.stock-count { gap: 6rpx; font-size: 32rpx; color: #fffbd3; }
.period-row { margin: 14rpx 0; }
.report-state { padding-top: 16rpx; font-size: 25rpx; color: #dfebde; }
.retry { color: #fffbd3; padding: 14rpx 8rpx; }
.metric { text-align: center; font-size: 23rpx; color: #dfebde; }
.metric + .metric { border-left: 1px solid #ffffff33; }
.metric text { display: block; color: #fff; font-size: 44rpx; line-height: 1.2; font-weight: 650; margin-bottom: 12rpx; font-variant-numeric: tabular-nums; }

.reminder, .settings { margin-top: 24rpx; }
.reminder { background: #fff9db; border-color: #f4eabb; }
.reminder-title { font-size: 29rpx; font-weight: 650; gap: 10rpx; margin-bottom: 8rpx; }
.reminder .caption { font-size: 24rpx; color: #736944; }
.settings { padding: 0 26rpx; }
.entry { gap: 14rpx; padding: 20rpx 0; }
.entry + .entry { border-top: 1px solid #edf0e8; }
.symbol { width: 66rpx; height: 66rpx; margin-right: 4rpx; border-radius: 20rpx; background: #edf3e7; }
.entry-title { font-weight: 600; }
.detail { text-align: right; font-size: 24rpx; }
</style>
