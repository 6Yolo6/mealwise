<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import {
  createHousehold, createHouseholdInvite, getHousehold, joinHousehold,
  leaveHousehold, removeHouseholdMember, type IHousehold, type IHouseholdInvite,
} from '@/api/family'
import { notify } from '@/utils/request'

const household = ref<IHousehold | null>(null)
const invite = ref<IHouseholdInvite | null>(null)
const loading = ref(true)
const error = ref('')
const busy = ref(false)
const houseName = ref('')
const joinCode = ref('')
const code = computed(() => joinCode.value.replace(/\s/g, '').toUpperCase())
const validCode = computed(() => /^[A-F0-9]{16}$/.test(code.value))

async function load() {
  loading.value = true
  error.value = ''
  try {
    const res = await getHousehold()
    const previousMembers = new Set(household.value?.members.map(member => member.userId))
    if (!res?.owner || res.name !== household.value?.name || res.members.some(member => !previousMembers.has(member.userId))) {
      invite.value = null
    }
    household.value = res?.name ? res : null
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '家庭信息加载失败'
  } finally {
    loading.value = false
  }
}

async function onCreate() {
  if (busy.value || loading.value) return
  const name = houseName.value.trim()
  if (!name) return notify('请先给家庭厨房起个名字')
  busy.value = true
  try {
    household.value = await createHousehold(name)
    houseName.value = ''
    uni.showToast({ title: '已创建家庭冰箱' })
  } catch (reason) {
    notify(reason)
  } finally {
    busy.value = false
  }
}

async function onJoin() {
  if (busy.value || loading.value) return
  if (!validCode.value) return notify('请输入 16 位有效邀请码')
  busy.value = true
  try {
    household.value = await joinHousehold(code.value)
    joinCode.value = ''
    uni.showToast({ title: '已加入共享冰箱' })
  } catch (reason) {
    notify(reason)
  } finally {
    busy.value = false
  }
}

async function onInvite() {
  if (busy.value || loading.value) return
  busy.value = true
  try {
    invite.value = await createHouseholdInvite()
    copyCode()
  } catch (reason) {
    notify(reason)
  } finally {
    busy.value = false
  }
}

function copyCode() {
  if (!invite.value) return
  uni.setClipboardData({
    data: invite.value.code,
    success: () => uni.showToast({ title: '已复制邀请码' }),
    fail: () => notify('复制失败，可长按邀请码手动复制'),
  })
}

function onRemove(memberId: number, nickname: string) {
  if (busy.value || loading.value) return
  uni.showModal({
    title: '移出成员',
    content: `确定将「${nickname}」移出共享冰箱吗？`,
    confirmText: '移出',
    confirmColor: '#b44130',
    success: async res => {
      if (!res.confirm) return
      busy.value = true
      try {
        await removeHouseholdMember(memberId)
        await load()
        uni.showToast({ title: '已移出成员' })
      } catch (reason) {
        notify(reason)
      } finally {
        busy.value = false
      }
    },
  })
}

function onLeave() {
  if (busy.value || loading.value) return
  const isOwner = Boolean(household.value?.owner)
  uni.showModal({
    title: isOwner ? '解散家庭冰箱' : '退出家庭冰箱',
    confirmText: isOwner ? '解散' : '退出',
    content: isOwner ? '解散后成员将恢复使用各自独立库存，原库存保留在主理人账号下。' : '退出后将恢复使用您个人的独立库存。',
    confirmColor: '#b44130',
    success: async res => {
      if (!res.confirm) return
      busy.value = true
      try {
        await leaveHousehold()
        household.value = null
        invite.value = null
        uni.showToast({ title: isOwner ? '已解散家庭' : '已退出家庭' })
      } catch (reason) {
        notify(reason)
      } finally {
        busy.value = false
      }
    },
  })
}

onShow(() => { if (!busy.value) void load() })
</script>

<template>
  <view class="screen">
    <view v-if="loading" class="empty caption">正在加载家庭信息…</view>
    <view v-else-if="error" class="card empty">
      <view class="heading">暂时无法查看家庭信息</view>
      <text class="caption">{{ error }}</text>
      <button class="btn secondary" @tap="load">重新加载</button>
    </view>

    <template v-else-if="household">
      <view class="card house-card">
        <view class="between">
          <view class="flex house-name">
            <view class="heading">{{ household.name }}</view>
            <text class="caption">共 {{ household.members.length }} 位成员共享同一库存</text>
          </view>
          <text class="badge">{{ household.owner ? '厨房主理人' : '家庭成员' }}</text>
        </view>

        <view class="member-list">
          <view v-for="member in household.members" :key="member.userId" class="between member-row">
            <view class="row member-left flex">
              <view class="member-avatar">{{ member.nickname?.slice(0, 1) || '家' }}</view>
              <view class="flex">
                <view class="member-name">{{ member.nickname || '家庭成员' }} <text v-if="member.owner" class="badge owner-badge">主理人</text></view>
                <text class="caption">ID {{ member.userId }}</text>
              </view>
            </view>
            <button
              v-if="household.owner && !member.owner"
              class="btn danger small remove-btn"
              :disabled="busy"
              @tap="onRemove(member.userId, member.nickname)"
            >移出</button>
          </view>
        </view>
      </view>

      <view v-if="household.owner" class="card invite-card">
        <view class="heading">邀请家人加入</view>
        <text class="caption">邀请码 30 分钟内有效，仅可使用一次。重新生成后，旧码失效。</text>
        <view v-if="invite" class="code-box between">
          <text class="code-text" user-select>{{ invite.code }}</text>
          <button class="link" @tap="copyCode">复制</button>
        </view>
        <text v-if="invite" class="caption">有效至 {{ invite.expiresAt.replace('T', ' ').slice(5, 16) }}</text>
        <button class="btn primary invite-btn" :loading="busy" :disabled="busy" @tap="onInvite">
          <uni-icons type="personadd" color="#fff" size="20" />{{ invite ? '重新生成邀请码' : '生成一次性邀请码' }}
        </button>
      </view>

      <button class="btn danger leave-btn" :disabled="busy" @tap="onLeave">
        {{ household.owner ? '解散家庭冰箱' : '退出家庭冰箱' }}
      </button>
    </template>

    <template v-else>
      <view class="card action-card">
        <view class="heading">创建家庭冰箱</view>
        <text class="caption">创建后可将您的现有库存共享给受邀家人。</text>
        <view class="field"><input v-model="houseName" :disabled="busy" :maxlength="32" placeholder="输入家庭名称" confirm-type="done" @confirm="onCreate" /></view>
        <button class="btn primary" :disabled="busy || !houseName.trim()" @tap="onCreate">创建共享冰箱</button>
      </view>

      <view class="card action-card">
        <view class="heading">加入家人的冰箱</view>
        <text class="caption">加入后使用主理人的库存，退出后可恢复个人库存。</text>
        <view class="field"><input v-model="joinCode" :disabled="busy" :maxlength="48" placeholder="粘贴家人发送的 16 位邀请码" confirm-type="done" @confirm="onJoin" /></view>
        <view v-if="code && !validCode" class="caption code-tip">邀请码由 16 位数字或字母 A–F 组成</view>
        <button class="btn secondary" :disabled="busy || !validCode" @tap="onJoin">加入家庭冰箱</button>
      </view>
    </template>
  </view>
</template>

<style scoped>
.house-name, .member-name { word-break: break-all; }
.code-tip { margin: -8rpx 0 20rpx; color: #945719; }
.code-box .link { padding: 12rpx; }
.house-card, .invite-card, .action-card { margin-bottom: 22rpx; }
.member-list { margin-top: 22rpx; border-top: 1px solid #edf1ea; }
.member-row { padding: 20rpx 0; border-bottom: 1px solid #edf1ea; }
.member-row:last-child { border-bottom: 0; padding-bottom: 4rpx; }
.member-left { gap: 18rpx; }
.member-avatar {
  width: 72rpx; height: 72rpx; border-radius: 50%;
  background: #e6f2e8; color: #145a43; font-weight: 700; font-size: 30rpx;
  display: flex; align-items: center; justify-content: center;
}
.member-name { font-weight: 600; font-size: 28rpx; }
.owner-badge { margin-left: 10rpx; font-size: 20rpx; }
.remove-btn { min-height: 60rpx; padding: 0 22rpx; font-size: 24rpx; }
.code-box {
  margin: 22rpx 0 0;
  padding: 22rpx 24rpx;
  border-radius: 20rpx;
  background: #f4f7f1;
  border: 1px dashed #9fc0ad;
}
.code-text { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 30rpx; font-weight: 700; letter-spacing: 2rpx; color: #145a43; }
.invite-btn { margin-top: 22rpx; }
.leave-btn { margin-top: 8rpx; width: 100%; }
.field { margin: 20rpx 0 22rpx; padding: 0 22rpx; border-radius: 20rpx; background: #f5f7f2; border: 1px solid #e3e9df; }
.field input { height: 84rpx; }
</style>
