import { wechatClient } from '@/utils/request'

interface CanvasImage {
  width: number
  height: number
  src: string
  onload: (() => void) | null
  onerror: (() => void) | null
}

interface PhotoCanvas {
  width: number
  height: number
  createImage?: () => CanvasImage
  getContext(type: '2d'): CanvasRenderingContext2D
  toDataURL(type: string, quality: number): string
}

declare const wx: { createOffscreenCanvas(options: { type: '2d'; width: number; height: number }): PhotoCanvas }

export async function preparePhoto(path: string) {
  const canvas: PhotoCanvas = wechatClient
    ? wx.createOffscreenCanvas({ type: '2d', width: 224, height: 224 })
    : document.createElement('canvas') as unknown as PhotoCanvas
  canvas.width = 224
  canvas.height = 224
  const image = canvas.createImage ? canvas.createImage() : new Image()
  await new Promise<void>((resolve, reject) => {
    image.onload = () => resolve()
    image.onerror = () => reject(new Error('照片无法读取，请重新选择'))
    image.src = path
  })
  const context = canvas.getContext('2d')
  context.fillStyle = '#ffffff'
  context.fillRect(0, 0, 224, 224)
  const scale = Math.min(224 / image.width, 224 / image.height)
  const width = image.width * scale
  const height = image.height * scale
  context.drawImage(image as CanvasImageSource, (224 - width) / 2, (224 - height) / 2, width, height)
  let photo = canvas.toDataURL('image/jpeg', 0.6)
  if (photo.length > 32768) photo = canvas.toDataURL('image/jpeg', 0.3)
  if (photo.length > 32768) throw new Error('照片缩略图过大，可移除照片后继续入库')
  return { canvas, context, image, photo }
}
