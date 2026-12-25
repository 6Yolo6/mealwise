<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { authorizeReminder, getAppliances, getExpiryReminder, getPreference, getProfile, getUserStats, updateExpiryReminder } from '@/api/user'
import type { IExpiryReminder, IUserProfile, IUserStats } from '@/types/user'
import { notify, wechatClient } from '@/utils/request'

const profile = ref<IUserProfile>()
const stats = ref<IUserStats>()
const reminder = ref<IExpiryReminder>()
const dietSummary = ref('')
const applianceCount = ref(0)
const loading = ref(false)
const error = ref('')
const subscribing = ref(false)
const thisMonth = ref('')
const entries = computed(() => [
  { path: 'preference', icon: 'heart', title: '饮食偏好', detail: dietSummary.value },
  { path: 'appliances', icon: 'tune', title: '厨房设备', detail: applianceCount.value ? `已添加 ${applianceCount.value} 台` : '添加常用设备' },
  { path: 'family', icon: 'staff', title: '家庭共享', detail: '和家人共用冰箱' },
  { path: 'nutrition', icon: 'fire', title: '营养统计', detail: '近 7 天趋势' },
])
const reminderHint = computed(() => {
  if (!reminder.value?.configured) return '微信订阅消息尚未配置'
  if (reminder.value.enabled) return '已订阅 1 次，收到后可再次订阅'
  if (!profile.value?.wechatLinked || !wechatClient) return '请在微信小程序中登录后订阅'
  return '每天早上 8 点检查，有需要时提醒 1 次'
})
const canSubscribe = computed(() => Boolean(reminder.value?.configured && (reminder.value.enabled
  || (profile.value?.wechatLinked && wechatClient && typeof uni.requestSubscribeMessage === 'function'))))

async function load() {
  if (loading.value || subscribing.value) return
  loading.value = true
  error.value = ''
  try {
    const [user, monthly, preference, appliances, subscription] = await Promise.all([
      getProfile(), getUserStats(), getPreference(), getAppliances(), getExpiryReminder(),
    ])
    profile.value = user
    stats.value = monthly
    thisMonth.value = monthly.month
    reminder.value = subscription
    const diet = { normal: '均衡饮食', vegetarian: '蛋奶素', vegan: '纯素', halal: '清真' }[preference.dietType]
    dietSummary.value = `${diet} · ${['不辣', '微辣', '中辣', '重辣'][preference.spicyLevel]}`
    applianceCount.value = appliances.length
  } catch (reason) {
    error.value = notify(reason)
  } finally {
    loading.value = false
  }
}

async function changeMonth(event: { detail: { value: string } }) {
  if (loading.value || event.detail.value === stats.value?.month) return
  loading.value = true
  try {
    stats.value = await getUserStats(event.detail.value)
  } catch (reason) {
    notify(reason)
  } finally {
    loading.value = false
  }
}

async function toggleReminder() {
  const current = reminder.value
  if (!current?.templateId || !canSubscribe.value || subscribing.value || loading.value) return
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

onShow(load)
</script>

<template>
  <view class="screen">
    <view v-if="error" class="card empty">
      <view class="heading">暂时无法打开厨房</view>
      <text class="caption">{{ error }}</text>
      <button class="btn primary" @tap="load">{{ wechatClient ? '微信一键登录' : '重新加载' }}</button>
    </view>
    <view v-else-if="!profile" class="empty caption">正在打开厨房…</view>
    <template v-else>
      <view class="row identity">
        <view class="avatar"><image :class="{ portrait: profile.avatarUrl }" :src="profile.avatarUrl || '/static/veg.png'" mode="aspectFill" /></view>
        <view class="flex">
          <view class="title ellipsis">{{ profile.nickname }}</view>
          <view class="row account"><view class="dot" />{{ profile.wechatLinked ? '微信已登录' : '开发体验账号' }} · ID {{ profile.userId }}</view>
        </view>
      </view>
      <view v-if="stats" class="snapshot">
        <view class="between">
          <text class="heading">厨房小记</text>
          <picker mode="date" fields="month" :value="stats.month" :end="thisMonth" @change="changeMonth">
            <view class="row period">{{ stats.month.replace('-', ' 年 ') }} 月 <uni-icons type="down" color="#fffbd3" size="13" /></view>
          </picker>
        </view>
        <view class="row numbers">
          <navigator class="flex metric" open-type="switchTab" url="/pages/inventory/list"><text>{{ stats.availableLots }}</text>当前库存 / 批</navigator>
          <navigator class="flex metric" url="/pages/profile/nutrition"><text>{{ stats.mealsCooked }}</text>月烹饪 / 次</navigator>
          <view class="flex metric"><text>{{ stats.expiredLots }}</text>月过期 / 批</view>
        </view>
      </view>
      <view class="card reminder between">
        <view class="flex">
          <view class="row reminder-title"><uni-icons type="notification-filled" color="#936100" size="19" />临期和剩菜提醒</view>
          <view class="caption">{{ reminderHint }}</view>
        </view>
        <button v-if="canSubscribe" class="btn small" :class="reminder?.enabled ? 'secondary' : 'primary'" :loading="subscribing" :disabled="subscribing || loading" @tap="toggleReminder">{{ reminder?.enabled ? '取消提醒' : '订阅一次' }}</button>
        <text v-else class="caption">未开启</text>
      </view>
      <view class="card settings">
        <navigator v-for="entry in entries" :key="entry.path" class="row entry" :url="'/pages/profile/' + entry.path">
          <view class="symbol"><uni-icons :type="entry.icon" color="#1c6146" size="21" /></view>
          <text class="entry-title">{{ entry.title }}</text>
          <text class="caption ellipsis flex detail">{{ entry.detail }}</text>
          <uni-icons type="right" color="#829086" size="16" />
        </navigator>
      </view>
    </template>
  </view>
</template>

<style scoped>
.identity { gap: 26rpx; margin: 14rpx 4rpx 38rpx; }
.avatar, .symbol { display: flex; align-items: center; justify-content: center; }
.avatar { width: 120rpx; height: 120rpx; border-radius: 50%; background: #fbec92; overflow: hidden; border: 5rpx solid #fff; box-shadow: 0 3rpx 10rpx #dfe3d4; }
.avatar image { width: 78rpx; height: 78rpx; }
.avatar .portrait { width: 100%; height: 100%; }
.account { gap: 10rpx; font-size: 24rpx; color: #657567; margin-top: 8rpx; }
.dot { width: 12rpx; height: 12rpx; border-radius: 50%; background: #5e9563; }
.snapshot { padding: 30rpx 32rpx 36rpx; background: #174f3b; border-radius: 34rpx; color: #fff; }
.period { gap: 10rpx; font-size: 24rpx; color: #fffbd3; padding: 8rpx 18rpx; border-radius: 30rpx; background: #ffffff17; }
.numbers { padding-top: 30rpx; }
.metric { text-align: center; font-size: 23rpx; color: #dfebde; }
.metric + .metric { border-left: 1px solid #ffffff33; }
.metric text { display: block; color: #fff; font-size: 48rpx; line-height: 1.2; font-weight: 650; margin-bottom: 12rpx; font-variant-numeric: tabular-nums; }
.metric:first-child text { color: #fcec7f; }
.reminder, .settings { margin-top: 24rpx; }
.reminder { background: #fff9db; border-color: #f4eabb; }
.reminder-title { font-size: 29rpx; font-weight: 650; gap: 10rpx; margin-bottom: 8rpx; }
.reminder .caption { font-size: 24rpx; color: #736944; }
.settings { padding: 0 26rpx; }
.entry { gap: 14rpx; padding: 24rpx 0; }
.entry + .entry { border-top: 1px solid #edf0e8; }
.symbol { width: 66rpx; height: 66rpx; margin-right: 4rpx; border-radius: 20rpx; background: #edf3e7; }
.entry-title { font-weight: 600; }
.detail { text-align: right; font-size: 24rpx; }
</style>
