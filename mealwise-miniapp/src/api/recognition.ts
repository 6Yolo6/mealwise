import type { IInventoryInput, IRecognition, ISavedInventory } from '@/types'
import { request, upload } from '@/utils/request'

export function createRecognition(filePath: string) {
  return upload<IRecognition>('/ai/recognize', filePath)
}

export function saveDeviceRecognition(candidate: { name: string; unit: string; confidence: number }) {
  return request<IRecognition>('/ai/device-recognition', 'POST', candidate)
}

export function createRecognitionConfirmation(logId: number, confirmed: IInventoryInput[]) {
  return request<{ added: ISavedInventory[] }>(`/ai/recognize/${logId}/confirm`, 'POST', { confirmed })
}

export function parseVoiceInventory(text: string) {
  return request<IRecognition>('/ai/voice-parse', 'POST', { text })
}
