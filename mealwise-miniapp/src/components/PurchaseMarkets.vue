<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { createMarketPreview, getMarketChannels } from '@/api/purchase'
import type { IMarketChannel, IMarketPreview, IPurchaseItem } from '@/types/purchase'
import { notify, wechatClient } from '@/utils/request'
import PurchaseSheet from './PurchaseSheet.vue'

const props = defineProps<{ listId: number; items: IPurchaseItem[] }>()
const emit = defineEmits<{ close: [] }>()
const channels = ref<IMarketChannel[]>([])
const preview = ref<IMarketPreview>()
const loading = ref(false)
const unavailable = ref(false)
const sharing = ref(false)
const enabledChannels = computed(() => channels.value.filter(channel => channel.enabled))
const text = computed(() => props.items.map(item => {
  const note = item.note?.trim()
  return item.foodName + ' ' + item.quantity + ' ' + item.unit + (note ? '（' + note + '）' : '')
}).join('\n'))

async function loadChannels() {
  loading.value = true
  unavailable.value = false
  try { channels.value = await getMarketChannels() }
  catch { unavailable.value = true }
  finally { loading.value = false }
}

onMounted(loadChannels)

async function copy(value: string) {
  try { await uni.setClipboardData({ data: value }) }
  catch { notify('复制失败，可长按选中清单文字') }
}

function share(channel: IMarketChannel) {
  uni.showModal({
    title: `发送到${channel.name}`,
    content: `仅向合作服务发送 ${props.items.length} 项待购食材的名称、数量和单位，用于生成购物车预览。请在超市核对价格并自行结算。`,
    confirmText: '生成预览', confirmColor: '#116549',
    success: async ({ confirm }) => {
      if (!confirm || sharing.value) return
      sharing.value = true
      preview.value = undefined
      try { preview.value = await createMarketPreview(props.listId, channel.provider) }
      catch (reason) { notify(reason) }
      finally { sharing.value = false }
    },
  })
}

function openCart() {
  const result = preview.value
  if (!result) return
  if (wechatClient && result.appId && result.miniProgramPath) {
    uni.navigateToMiniProgram({ appId: result.appId, path: result.miniProgramPath,
      fail: () => notify('无法打开超市小程序，可复制预览链接'),
    })
  } else if (!wechatClient && typeof window !== 'undefined') window.location.assign(result.cartUrl)
  else copy(result.cartUrl)
}
</script>

<template>
  <PurchaseSheet title="去超市采购" :busy="sharing" @close="emit('close')">
    <view class="between">
      <text class="caption">待购 {{ items.length }} 项</text>
      <button class="link" @tap="copy(text)">复制待购清单</button>
    </view>
    <scroll-view class="summary" scroll-y><text selectable user-select>{{ text }}</text></scroll-view>
    <text v-if="loading" class="caption">正在查询可用超市…</text>
    <view v-if="unavailable" class="between">
      <text class="caption">暂时无法连接超市。</text>
      <button class="link" @tap="loadChannels">重试</button>
    </view>
    <button v-for="channel in enabledChannels" :key="channel.provider" class="between channel" :disabled="sharing" @tap="share(channel)">
      <text>{{ channel.name }}</text>
      <text class="link">生成预览</text>
    </button>
    <view v-if="preview" class="actions">
      <button class="btn small secondary" @tap="copy(preview.cartUrl)">复制预览链接</button>
      <button v-if="!wechatClient || preview.appId" class="btn small primary" @tap="openCart">打开购物车</button>
    </view>
    <text v-else class="caption tip">可将清单粘贴到买菜应用中，购买后返回勾选入库。</text>
  </PurchaseSheet>
</template>

<style scoped>
.summary { margin: 22rpx 0; max-height: 32vh; padding: 22rpx; white-space: pre-line; line-height: 1.9; background: #f2f5ef; border-radius: 20rpx; user-select: text; }
.channel { width: 100%; padding: 24rpx 0; border-bottom: 1px solid #e3e8de; }
.channel[disabled] { opacity: 1; color: #617165; }
.actions, .tip { margin-top: 26rpx; }
.tip { display: block; }
</style>
