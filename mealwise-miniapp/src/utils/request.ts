import type { IResponse } from '@/types'
import type { ILoginResult } from '@/types/user'

declare const process: { env: { UNI_PLATFORM: string } }

export const wechatClient = process.env.UNI_PLATFORM === 'mp-weixin'
const DEFAULT_URL = wechatClient ? 'http://127.0.0.1:8081/api/v1' : '/api/v1'
const mpUrl = wechatClient ? import.meta.env.VITE_MP_API_BASE_URL : undefined
export const baseUrl = (mpUrl || import.meta.env.VITE_API_BASE_URL || DEFAULT_URL).replace(/\/$/, '')
const useDevelopmentLogin = import.meta.env.DEV && import.meta.env.VITE_WECHAT_LOGIN !== 'true'

export class ApiError extends Error {
  constructor(message: string, readonly code: string | number) {
    super(message)
  }
}

export function notify(error: unknown) {
  const title = error instanceof Error ? error.message : String(error)
  uni.showToast({ title, icon: 'none', duration: 2200 })
  return title
}

function readResponse<T>(status: number, raw: unknown): T {
  let result: IResponse<T>
  try {
    result = typeof raw === 'string' ? JSON.parse(raw) : raw as IResponse<T>
  } catch {
    throw new ApiError('服务暂时不可用，请稍后再试', status)
  }
  if (status === 401 || result?.code === 10002) {
    throw new ApiError('登录已失效，请重新登录', 10002)
  }
  if (status === 429) throw new ApiError('今日识别次数已用完，可手动入库', 429)
  if (status < 200 || status >= 300 || result?.code !== 0) {
    throw new ApiError(result?.msg || '请求失败，请稍后再试', result?.code ?? status)
  }
  return result.data
}

type Method = 'GET' | 'POST' | 'PUT' | 'DELETE'

function connectionError(error: unknown, path: string) {
  const message = (error as { errMsg?: string } | null)?.errMsg || String(error)
  if (import.meta.env.DEV) console.error('[Mealwise] 请求失败', { url: baseUrl + path, errMsg: message })
  if (/url not in domain list|domain list|不在.*合法域名/i.test(message)) {
    return new ApiError('请求域名未获许可，请检查真机调试设置', 'NETWORK')
  }
  if (/timeout|timed out/i.test(message)) return new ApiError('连接超时，请稍后重试', 'NETWORK')
  return new ApiError('连接失败，请检查网络后重试', 'NETWORK')
}

async function send<T>(path: string, method: Method, data?: object, token?: string) {
  try {
    const response = await uni.request({
      url: baseUrl + path, method, data, timeout: 10000,
      header: token ? { Authorization: `Bearer ${token}` } : {},
    })
    return readResponse<T>(response.statusCode, response.data)
  } catch (error) {
    if (error instanceof ApiError) throw error
    throw connectionError(error, path)
  }
}

let loggingIn: Promise<string> | undefined

async function login() {
  if (useDevelopmentLogin) return send<ILoginResult>('/auth/dev-login', 'POST')
  if (!wechatClient) throw new ApiError('请在微信小程序内登录', 10002)
  const result = await uni.login({ provider: 'weixin' }).catch(() => undefined)
  if (!result?.code) throw new ApiError('未能获取微信登录凭证，请重试', 10002)
  return send<ILoginResult>('/auth/wx-login', 'POST', { code: result.code })
}

export async function getToken(): Promise<string> {
  const stored = uni.getStorageSync('token')
  if (stored) return stored
  if (useDevelopmentLogin && import.meta.env.VITE_API_TOKEN) return import.meta.env.VITE_API_TOKEN
  loggingIn ??= login()
    .then(({ token }) => {
      uni.setStorageSync('token', token)
      return token
    })
    .finally(() => { loggingIn = undefined })
  return loggingIn
}

async function authorized<T>(operation: (token: string) => Promise<T>): Promise<T> {
  const token = await getToken()
  try {
    return await operation(token)
  } catch (error) {
    if (!(error instanceof ApiError) || error.code !== 10002) throw error
    if (uni.getStorageSync('token') === token) uni.removeStorageSync('token')
    const renewed = await getToken()
    if (renewed === token) throw error
    return operation(renewed)
  }
}

export async function request<T>(path: string, method: Method = 'GET', data?: object) {
  return authorized(token => send<T>(path, method, data, token))
}

export async function upload<T>(path: string, filePath: string) {
  return authorized(token => sendFile<T>(path, filePath, token))
}

async function sendFile<T>(path: string, filePath: string, token: string) {
  try {
    const response = await uni.uploadFile({
      url: baseUrl + path, name: 'file', filePath, timeout: 15000,
      header: { Authorization: `Bearer ${token}` },
    })
    return readResponse<T>(response.statusCode, response.data)
  } catch (error) {
    if (error instanceof ApiError) throw error
    const message = (error as { errMsg?: string }).errMsg || ''
    if (/timeout/i.test(message)) throw new ApiError('识别超时，请手动输入', 20001)
    throw connectionError(error, path)
  }
}
