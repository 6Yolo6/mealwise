import type {
  IApplianceInput, IExpiryReminder, IPreferenceInput, IUserAppliance, IUserPreference, IUserProfile, IUserStats,
} from '@/types/user'
import { request } from '@/utils/request'

export function getProfile() {
  return request<IUserProfile>('/user/profile')
}

export function getUserStats(month?: string) {
  return request<IUserStats>('/user/stats', 'GET', month ? { month } : {})
}

export function getPreference() {
  return request<IUserPreference>('/user/preference')
}

export function updatePreference(input: IPreferenceInput) {
  return request<IUserPreference>('/user/preference', 'PUT', input)
}

export function getAppliances() {
  return request<IUserAppliance[]>('/user/appliances')
}

export function createAppliance(input: IApplianceInput) {
  return request<IUserAppliance>('/user/appliances', 'POST', input)
}

export function deleteAppliance(id: number) {
  return request(`/user/appliances/${id}`, 'DELETE')
}

export function getExpiryReminder() {
  return request<IExpiryReminder>('/user/expiry-reminder')
}

export function updateExpiryReminder(enabled: boolean, templateId?: string) {
  return request<IExpiryReminder>('/user/expiry-reminder', 'PUT', { enabled, templateId })
}

export function authorizeReminder(templateId: string) {
  return new Promise<void>((resolve, reject) => {
    uni.requestSubscribeMessage({
      tmplIds: [templateId],
      success(result) {
        if (Reflect.get(result, templateId) === 'accept') resolve()
        else reject(new Error('未获得授权，提醒未开启'))
      },
      fail() { reject(new Error('微信订阅失败，请检查小程序订阅设置')) },
    })
  })
}
