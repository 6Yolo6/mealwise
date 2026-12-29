<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { createAppliance, deleteAppliance, getAppliances } from '@/api/user'
import type { IUserAppliance } from '@/types/user'
import { notify } from '@/utils/request'

const common = ['灶台', '微波炉', '烤箱', '气炸锅', '电饭锅', '蒸锅', '料理机', '电压力锅']
const appliances = ref<IUserAppliance[]>([])
const available = computed(() => common.filter(name => !appliances.value.some(item => item.appliance === name)))
const loading = ref(true)
const busy = ref(false)
const adding = ref(false)
const error = ref('')
const appliance = ref('')
const brand = ref('')
const model = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    appliances.value = await getAppliances()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '设备加载失败'
  } finally {
    loading.value = false
  }
}

async function add() {
  const input = appliance.value.trim()
  const name = input === '空气炸锅' ? '气炸锅' : input === '电饭煲' ? '电饭锅' : input
  if (busy.value) return
  if (!name) return notify('请先选择或填写设备名称')
  if (appliances.value.some(item => item.appliance === name)) return notify('这台设备已添加过了')
  busy.value = true
  adding.value = true
  try {
    const added = await createAppliance({ appliance: name, brand: brand.value.trim(), model: model.value.trim() })
    appliances.value.unshift(added)
    appliance.value = ''
    brand.value = ''
    model.value = ''
    uni.showToast({ title: '设备已添加' })
    uni.pageScrollTo({ scrollTop: 0, duration: 200 })
  } catch (reason) {
    notify(reason)
  } finally {
    busy.value = false
    adding.value = false
  }
}

async function remove(item: IUserAppliance) {
  if (busy.value) return
  busy.value = true
  try {
    const result = await uni.showModal({
      title: `移除${item.appliance}？`, content: '推荐时将过滤掉需要这台设备的菜谱。', confirmText: '移除', confirmColor: '#b44130',
    })
    if (!result.confirm) return
    await deleteAppliance(item.id)
    appliances.value = appliances.value.filter(value => value.id !== item.id)
    uni.showToast({ title: '已移除设备' })
  } catch (reason) {
    notify(reason)
  } finally {
    busy.value = false
  }
}

onLoad(load)
</script>

<template>
  <view class="screen stack">
    <view v-if="loading" class="empty caption">正在清点设备…</view>
    <view v-else-if="error" class="card empty"><text class="caption">{{ error }}</text><button class="btn secondary" @tap="load">重新加载</button></view>
    <template v-else>
      <view class="card">
        <view class="between"><text class="heading">我的设备</text><text class="count">{{ appliances.length }} 台</text></view>
        <view v-if="appliances.length" class="caption intro">推荐会根据已添加的设备筛选菜谱。</view>
        <view v-for="item in appliances" :key="item.id" class="row device">
          <view class="symbol"><uni-icons type="checkmarkempty" color="#16573c" size="21" /></view>
          <view class="flex">
            <view class="name">{{ item.appliance }}</view>
            <view v-if="item.brand || item.model" class="caption details">{{ item.brand }} {{ item.model }}</view>
          </view>
          <button class="remove" :disabled="busy" :aria-label="'移除' + item.appliance" @tap="remove(item)"><uni-icons type="trash" color="#907469" size="20" /></button>
        </view>
        <view v-if="!appliances.length" class="row tip"><uni-icons type="info" color="#7c6236" size="17" />暂未添加，将优先推荐无需特殊设备的家常菜。</view>
      </view>
      <view class="card">
        <view class="heading">添加设备</view>
        <view v-if="available.length" class="choices">
          <button v-for="name in available" :key="name" class="choice" :class="{ selected: appliance === name }" :disabled="busy" @tap="appliance = name">{{ name }}</button>
        </view>
        <view class="field"><text>设备名称</text><input v-model="appliance" :disabled="busy" :maxlength="64" placeholder="选择常用设备或输入名称" confirm-type="done" @confirm="add" /></view>
        <view class="row attributes">
          <view class="field flex"><text>品牌</text><input v-model="brand" :disabled="busy" :maxlength="64" placeholder="选填" /></view>
          <view class="field flex"><text>型号</text><input v-model="model" :disabled="busy" :maxlength="64" placeholder="选填" confirm-type="done" @confirm="add" /></view>
        </view>
        <button class="btn primary" :loading="adding" :disabled="busy || !appliance.trim()" @tap="add"><uni-icons v-if="!adding" type="plusempty" color="#fff" size="18" />添加到厨房</button>
      </view>
    </template>
  </view>
</template>

<style scoped>
.count { color: #625217; font-size: 25rpx; font-weight: 650; background: #fff1a6; border-radius: 15rpx; padding: 6rpx 20rpx; }
.intro { margin: 8rpx 0 20rpx; }
.device { padding: 22rpx 0; gap: 18rpx; border-top: 1px solid #edf0e8; }
.device:last-child { padding-bottom: 0; }
.symbol { width: 64rpx; height: 64rpx; display: flex; align-items: center; justify-content: center; background: #e7f1dd; border-radius: 20rpx; }
.name { font-weight: 600; word-break: break-all; }
.details { margin-top: 4rpx; word-break: break-all; }
.remove { width: 72rpx; line-height: 72rpx; }
.tip { margin-top: 18rpx; gap: 14rpx; padding: 18rpx; color: #765d32; background: #fff9df; border-radius: 16rpx; font-size: 24rpx; }
.choices { display: flex; flex-wrap: wrap; gap: 14rpx; padding-top: 22rpx; }
.choice { min-width: calc((100% - 42rpx) / 4); font-size: 25rpx; border-radius: 20rpx; padding: 17rpx 14rpx; color: #41604c; background: #f0f3eb; }
.selected { background: #175740; color: white; font-weight: 600; }
.attributes { gap: 18rpx; }
.field { margin-top: 26rpx; }
.field text { display: block; font-size: 26rpx; margin-bottom: 12rpx; font-weight: 550; }
.field input { padding: 0 20rpx; height: 86rpx; background: #f9faf6; border: 1px solid #e6ebdf; border-radius: 18rpx; }
.btn { margin-top: 32rpx; }
</style>
