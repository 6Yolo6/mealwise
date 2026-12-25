import { ref } from 'vue'
import { baseUrl, request, wechatClient } from '@/utils/request'
import type { preparePhoto } from '@/utils/photo'

interface ModelManifest {
  version: string
  bytes: number
  md5: string
  licenseNotice: string
  labels: { name: string; unit: string }[]
}

interface Tensor { data: ArrayBuffer; shape: number[]; type: string }
interface Session {
  onLoad(callback: () => void): void
  onError(callback: (error: unknown) => void): void
  run(inputs: Record<string, Tensor>): Promise<Record<string, Tensor>>
  destroy(): void
}
interface Files {
  accessSync(path: string): void
  renameSync(source: string, target: string): void
  unlinkSync(path: string): void
  writeFileSync(path: string, data: string, encoding: 'utf8'): void
  getFileInfo(options: { filePath: string; digestAlgorithm: 'md5'; success(result: { size: number; digest: string }): void; fail(error: unknown): void }): void
}
declare const wx: {
  env: { USER_DATA_PATH: string }
  getDeviceInfo(): { benchmarkLevel?: number; memorySize?: number; platform?: string }
  createInferenceSession?: (options: { model: string; precisionLevel: number; allowNPU: boolean; allowQuantize: boolean }) => Session
  getFileSystemManager(): Files
  downloadFile(options: { url: string; filePath: string; timeout: number; success(result: { statusCode: number }): void; fail(error: unknown): void }): { onProgressUpdate(callback: (result: { progress: number }) => void): void }
}

const CACHE_KEY = 'mealwise-device-model'
export const modelManifest = ref<ModelManifest>()
export const modelDownloading = ref(false)
export const modelProgress = ref(0)
export const modelInstalled = ref(false)
export const installedModelVersion = ref('')
let installed: ModelManifest | undefined
let session: Session | undefined
let loadingSession: Promise<Session> | undefined

function filePath(manifest: ModelManifest) {
  return wx.env.USER_DATA_PATH + '/mealwise-vision-' + manifest.version + '.onnx'
}

export function deviceSupported() {
  if (!wechatClient || typeof wx === 'undefined' || !wx.createInferenceSession) return false
  const device = wx.getDeviceInfo()
  return device.platform !== 'devtools' && (!device.memorySize || device.memorySize >= 2048)
}

export async function inspectDeviceModel() {
  if (!deviceSupported()) return
  const cached = uni.getStorageSync(CACHE_KEY) as ModelManifest | undefined
  if (cached && /^[a-f0-9]{16}$/.test(cached.version) && Array.isArray(cached.labels)) {
    try {
      wx.getFileSystemManager().accessSync(filePath(cached))
      installed = cached
      installedModelVersion.value = cached.version
      modelInstalled.value = true
    } catch {
      uni.removeStorageSync(CACHE_KEY)
    }
  }
  const manifest = await request<ModelManifest>('/media/device-model/manifest')
  modelManifest.value = manifest
  if (installed?.version === manifest.version && manifest.licenseNotice) {
    wx.getFileSystemManager().writeFileSync(filePath(installed) + '.LICENSE.txt', manifest.licenseNotice, 'utf8')
  }
}

async function verify(manifest: ModelManifest, path: string) {
  const info = await new Promise<{ size: number; digest: string }>((resolve, reject) => {
    wx.getFileSystemManager().getFileInfo({ filePath: path, digestAlgorithm: 'md5', success: resolve, fail: reject })
  })
  if (info.size !== manifest.bytes || info.digest.toLowerCase() !== manifest.md5) {
    throw new Error('模型文件不完整，请重新下载')
  }
}

export async function downloadDeviceModel() {
  const manifest = modelManifest.value
  if (!manifest || modelDownloading.value || !deviceSupported()) return
  modelDownloading.value = true
  modelProgress.value = 0
  const target = filePath(manifest)
  const temporary = target + '.download'
  const files = wx.getFileSystemManager()
  try {
    if (!manifest.licenseNotice) throw new Error('模型许可信息加载失败，请稍后重试')
    await new Promise<void>((resolve, reject) => {
      const task = wx.downloadFile({
        url: baseUrl + '/media/device-model/food-vision.onnx?v=' + manifest.version,
        filePath: temporary, timeout: 120000,
        success: response => response.statusCode === 200 ? resolve() : reject(new Error('模型下载失败，请稍后重试')),
        fail: () => reject(new Error('模型下载中断，可稍后重试')),
      })
      task.onProgressUpdate(response => { modelProgress.value = response.progress })
    })
    await verify(manifest, temporary)
    files.writeFileSync(target + '.LICENSE.txt', manifest.licenseNotice, 'utf8')
    session?.destroy()
    session = undefined
    try { files.unlinkSync(target) } catch {}
    files.renameSync(temporary, target)
    const previous = installed
    installed = manifest
    installedModelVersion.value = manifest.version
    uni.setStorageSync(CACHE_KEY, manifest)
    modelInstalled.value = true
    if (previous && previous.version !== manifest.version) {
      try { files.unlinkSync(filePath(previous)) } catch {}
      try { files.unlinkSync(filePath(previous) + '.LICENSE.txt') } catch {}
    }
  } finally {
    modelDownloading.value = false
    try { files.unlinkSync(temporary) } catch {}
  }
}

function loadSession(manifest: ModelManifest) {
  if (session) return Promise.resolve(session)
  loadingSession ??= (async () => {
    await verify(manifest, filePath(manifest))
    return new Promise<Session>((resolve, reject) => {
      const device = wx.getDeviceInfo()
      const current = wx.createInferenceSession!({
        model: filePath(manifest), allowNPU: true, allowQuantize: true,
        precisionLevel: (device.benchmarkLevel || 0) >= 30 ? 2 : 0,
      })
      const timer = setTimeout(() => { current.destroy(); reject(new Error('手机模型加载超时')) }, 15000)
      current.onLoad(() => { clearTimeout(timer); session = current; resolve(current) })
      current.onError(() => { clearTimeout(timer); current.destroy(); reject(new Error('当前微信环境无法加载该模型')) })
    })
  })().finally(() => { loadingSession = undefined })
  return loadingSession
}

export async function recognizeOnDevice(prepared: Awaited<ReturnType<typeof preparePhoto>>) {
  const manifest = installed
  if (!manifest || !modelInstalled.value || !deviceSupported()) return undefined
  const current = await loadSession(manifest)
  const { context, image } = prepared
  const side = Math.min(image.width, image.height)
  context.drawImage(image as CanvasImageSource, (image.width - side) / 2, (image.height - side) / 2, side, side, 0, 0, 224, 224)
  const rgba = context.getImageData(0, 0, 224, 224).data
  const pixels = new Float32Array(3 * 224 * 224)
  const mean = [0.48145466, 0.4578275, 0.40821073]
  const std = [0.26862954, 0.26130258, 0.27577711]
  for (let channel = 0; channel < 3; channel++) {
    for (let index = 0; index < 224 * 224; index++) {
      pixels[channel * 224 * 224 + index] = (rgba[index * 4 + channel] / 255 - mean[channel]) / std[channel]
    }
  }
  let timer: ReturnType<typeof setTimeout> | undefined
  try {
    const result = await Promise.race([
      current.run({ pixel_values: { data: pixels.buffer, shape: [1, 3, 224, 224], type: 'float32' } }),
      new Promise<never>((_, reject) => { timer = setTimeout(() => reject(new Error('手机识别超时')), 12000) }),
    ])
    const logits = new Float32Array(result.logits.data)
    if (logits.length !== manifest.labels.length || !logits.every(Number.isFinite)) throw new Error('模型输出无效')
    const maximum = Math.max(...logits)
    const weights = Array.from(logits, value => Math.exp(value - maximum))
    const best = weights.indexOf(1)
    const confidence = 1 / weights.reduce((total, value) => total + value, 0)
    return confidence >= 0.5 ? { ...manifest.labels[best], confidence } : null
  } catch (error) {
    current.destroy()
    session = undefined
    throw error
  } finally {
    clearTimeout(timer)
  }
}
