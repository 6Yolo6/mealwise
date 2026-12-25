<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onUnload } from '@dcloudio/uni-app'
import { createRecognition, saveDeviceRecognition } from '@/api/recognition'
import { useInventoryStore } from '@/store/inventory'
import { ApiError, notify, wechatClient } from '@/utils/request'
import { makeDraft } from '@/utils/food'
import { preparePhoto } from '@/utils/photo'
import { deviceSupported, downloadDeviceModel, inspectDeviceModel, installedModelVersion, modelDownloading, modelInstalled, modelManifest, modelProgress, recognizeOnDevice } from '@/utils/deviceVision'

const store = useInventoryStore()
const preview = ref('')
const busy = ref(false)
const photo = ref('')
const modelAvailable = deviceSupported()
const modelUpdateAvailable = computed(() => modelManifest.value && modelManifest.value.version !== installedModelVersion.value)
const modelError = ref('')
const modelHint = computed(() => modelDownloading.value ? '下载中 ' + modelProgress.value + '%'
  : modelInstalled.value ? '已下载，优先在手机识别'
  : modelManifest.value ? '首次下载约 ' + (modelManifest.value.bytes / 1000000).toFixed(1) + ' MB，可重复使用' : modelError.value)
onLoad(() => { inspectDeviceModel().catch(() => { modelError.value = '手机模型暂不可下载' }) })
let active = true
onUnload(() => { active = false })

function manual(title?: string) {
  store.scanDraft = { ...makeDraft(), photo: photo.value }
  uni.redirectTo({ url: '/pages/inventory/add?scan=1', success: () => { if (title) notify(title) } })
}

async function recognize(path: string, size: number, type?: string) {
  if (!active || busy.value) return
  if (size > 10 * 1024 * 1024) return notify('图片超过 10 MB，请换一张')
  if (type && !['image/jpeg', 'image/png', 'image/webp'].includes(type)) return notify('请选择 JPG、PNG 或 WebP 图片')
  preview.value = path
  busy.value = true
  let prepared: Awaited<ReturnType<typeof preparePhoto>> | undefined
  try {
    prepared = await preparePhoto(path)
    photo.value = prepared.photo
  } catch (error) {
    photo.value = ''
    if (active) notify(error)
  }
  if (!active) return
  try {
    if (prepared && modelInstalled.value) {
      try {
        const candidate = await recognizeOnDevice(prepared)
        if (!active) return
        if (candidate === null) return manual('请填写食材名称和数量')
        if (candidate) {
          const result = await saveDeviceRecognition(candidate)
          if (!active) return
          store.recognition = { ...result, photo: photo.value }
          uni.redirectTo({ url: '/pages/inventory/confirm' })
          return
        }
      } catch (error) {
        if (!active) return
        notify(error instanceof Error ? error.message + '，正在尝试在线识别' : '正在尝试在线识别')
      }
    }
    const result = await createRecognition(path)
    if (!active) return
    if (!result.candidates.length) return manual('没有识别到食材，请手动填写')
    store.recognition = { ...result, photo: photo.value }
    uni.redirectTo({ url: '/pages/inventory/confirm' })
  } catch (error) {
    if (!active) return
    if (error instanceof ApiError && [20001, 'AI_TIMEOUT', 504].includes(error.code)) {
      manual('识别超时，请手动输入')
    } else if (error instanceof ApiError && [10001, 10002, 413].includes(Number(error.code))) {
      busy.value = false
      notify(error)
    } else {
      manual(error instanceof ApiError && error.code === 429 ? error.message : 'AI 识别失败，请手动填写')
    }
  }
}

function choose(source: 'camera' | 'album') {
  if (busy.value || modelDownloading.value) return
  const fail = (error: { errMsg: string }) => {
    if (!error.errMsg.includes('cancel')) notify('无法读取图片，请检查相机或相册权限')
  }
  if (wechatClient && typeof uni.chooseMedia === 'function') {
    uni.chooseMedia({
      count: 1, mediaType: ['image'], sourceType: [source], sizeType: ['compressed'], fail,
      success: ({ tempFiles }) => {
        const file = tempFiles[0]
        if (file) recognize(file.tempFilePath, file.size)
      },
    })
  } else {
    uni.chooseImage({
      count: 1, sourceType: [source], sizeType: ['original'], fail,
      success: ({ tempFilePaths, tempFiles }) => {
        const path = Array.isArray(tempFilePaths) ? tempFilePaths[0] : tempFilePaths
        const file = Array.isArray(tempFiles) ? tempFiles[0] : tempFiles
        if (path && file) recognize(path, file.size, 'type' in file ? file.type : undefined)
      },
    })
  }
}

async function downloadModel() {
  try { await downloadDeviceModel() } catch (error) { notify(error) }
}
</script>

<template>
  <view class="screen">
    <view class="frame">
      <image v-if="preview" class="photo" :src="preview" mode="aspectFill" />
      <image v-else class="basket" src="/static/basket.png" />
      <view v-if="busy" class="overlay"><view class="line" /></view>
      <view class="corner tl" /><view class="corner tr" /><view class="corner bl" /><view class="corner br" />
    </view>
    <view class="copy">
      <text class="title">{{ busy ? '正在识别食材…' : '给食材拍张合照' }}</text>
      <text class="caption">{{ busy ? '识别后可逐项核对名称和数量' : '让食材在光线充足的地方平铺，尽量不要互相遮挡。' }}</text>
    </view>
    <template v-if="!busy">
      <view v-if="modelAvailable" class="card model-card">
        <view class="between">
          <text>手机识别</text>
          <button v-if="modelUpdateAvailable" class="link" :disabled="modelDownloading" @tap="downloadModel">{{ modelDownloading ? '下载中' : modelInstalled ? '更新模型' : '下载模型' }}</button>
        </view>
        <text class="caption">{{ modelHint }}</text>
      </view>
      <view class="actions">
        <button class="btn secondary" @tap="choose('album')"><uni-icons type="image" color="#14573f" size="21" />从相册选</button>
        <button class="btn primary" @tap="choose('camera')"><uni-icons type="camera" color="#fff" size="23" />拍照识别</button>
      </view>
      <view class="caption limits">选图后将上传识别，支持 JPG、PNG 和 WebP，最大 10 MB。</view>
      <button class="link" @tap="manual()">改为手动入库</button>
    </template>
  </view>
</template>

<style scoped>
.frame { position: relative; overflow: hidden; height: min(570rpx, 38vh); background: #174d39; border-radius: 40rpx; display: flex; align-items: center; justify-content: center; }
.frame .basket { width: 350rpx; height: 260rpx; margin: 0; }
.photo, .overlay { position: absolute; inset: 0; width: 100%; height: 100%; }
.overlay { background: rgba(13, 63, 44, .28); }
.line { background: #b6ef84; height: 4rpx; box-shadow: 0 0 30rpx #b6ef84; animation: slide 1.8s infinite alternate ease-in-out; position: absolute; width: 100%; }
@keyframes slide { from { top: 8%; } to { top: 92%; } }
.corner { position: absolute; width: 68rpx; height: 68rpx; border: 0 solid #e1efbf; }
.tl { top: 40rpx; left: 40rpx; border-width: 5rpx 0 0 5rpx; border-top-left-radius: 18rpx; }
.tr { top: 40rpx; right: 40rpx; border-width: 5rpx 5rpx 0 0; border-top-right-radius: 18rpx; }
.bl { bottom: 40rpx; left: 40rpx; border-width: 0 0 5rpx 5rpx; border-bottom-left-radius: 18rpx; }
.br { bottom: 40rpx; right: 40rpx; border-width: 0 5rpx 5rpx 0; border-bottom-right-radius: 18rpx; }
.copy { text-align: center; margin: 56rpx 20rpx; }
.copy .title { margin-bottom: 20rpx; }
.limits { font-size: 22rpx; margin: 26rpx 0 44rpx; text-align: center; }
.model-card { margin-bottom: 24rpx; }
.model-card .caption { display: block; margin-top: 12rpx; }
</style>
