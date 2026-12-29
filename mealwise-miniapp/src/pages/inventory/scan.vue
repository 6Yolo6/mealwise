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
const phase = ref('正在读取照片…')
const modelAvailable = deviceSupported()
const modelUpdateAvailable = computed(() => modelManifest.value && modelManifest.value.version !== installedModelVersion.value)
const modelError = ref('')
const modelHint = computed(() => modelDownloading.value ? '下载中 ' + modelProgress.value + '%'
  : modelInstalled.value ? '已下载，拍照后优先在本机识别'
  : modelManifest.value ? '约 ' + (modelManifest.value.bytes / 1000000).toFixed(1) + ' MB，下载后可重复使用' : modelError.value || '正在检查可用模型…')
async function checkModel() {
  modelError.value = ''
  try {
    await inspectDeviceModel()
  } catch {
    modelError.value = '暂时无法下载，可使用在线识别'
  }
}
onLoad(checkModel)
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
  phase.value = '正在读取照片…'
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
        phase.value = '正在手机上识别…'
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
    phase.value = '正在在线识别…'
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
  try {
    await downloadDeviceModel()
    if (active && modelInstalled.value) uni.showToast({ title: '手机模型已就绪', icon: 'success' })
  } catch (error) {
    if (active) notify(error)
  }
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
      <text class="title">{{ busy ? phase : '拍下要入库的食材' }}</text>
      <text class="caption">{{ busy ? '识别后可核对数量，也能补录遗漏的食材。' : '把食材放在画面中央，光线充足时更容易识别。' }}</text>
    </view>
    <template v-if="!busy">
      <view class="actions">
        <button class="btn secondary" :disabled="modelDownloading" @tap="choose('album')"><uni-icons type="image" color="#165b43" size="21" />从相册选</button>
        <button class="btn primary" :disabled="modelDownloading" @tap="choose('camera')"><uni-icons type="camera" color="#fff" size="23" />拍照识别</button>
      </view>
      <view class="caption limits">{{ modelInstalled ? '本机识别失败时会上传照片重试' : '选图后上传识别' }} · JPG、PNG、WebP，最大 10 MB</view>
      <view v-if="modelAvailable" class="card model-card">
        <view class="between">
          <view class="flex">
            <text class="model-title">手机识别</text>
            <text class="caption">{{ modelHint }}</text>
          </view>
          <button v-if="modelUpdateAvailable" class="btn secondary small" :disabled="modelDownloading" @tap="downloadModel">{{ modelDownloading ? '下载中' : modelInstalled ? '更新模型' : '下载模型' }}</button>
          <button v-else-if="modelError && !modelInstalled" class="btn secondary small" @tap="checkModel">重试</button>
          <uni-icons v-else-if="modelInstalled" type="checkbox-filled" color="#165b43" size="22" />
        </view>
        <progress v-if="modelDownloading" class="progress" :percent="modelProgress" active-color="#165b43" background-color="#e6eee9" :stroke-width="4" />
      </view>
      <button class="link manual" @tap="manual()">{{ photo ? '保留照片，手动填写' : '改为手动入库' }}</button>
    </template>
  </view>
</template>

<style scoped>
.frame { position: relative; overflow: hidden; height: min(516rpx, 34vh); background: #165b43; border-radius: 34rpx; display: flex; align-items: center; justify-content: center; }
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
.copy { text-align: center; margin: 36rpx 0 40rpx; }
.copy .title { margin-bottom: 14rpx; }
.limits { margin: 20rpx 12rpx 32rpx; text-align: center; }
.model-title { font-weight: 650; }
.model-card .caption { display: block; margin-top: 8rpx; }
.progress { display: block; margin-top: 18rpx; }
.manual { width: 100%; line-height: 90rpx; margin-top: 16rpx; }
</style>
