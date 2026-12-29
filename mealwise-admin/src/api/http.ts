import axios from 'axios'

export interface ApiEnvelope<T> {
  code: number
  msg: string
  data: T
}

const http = axios.create({
  baseURL: '/api/v1',
  timeout: 15000,
})

let loginPromise: Promise<string> | null = null

export async function ensureAdminToken(): Promise<string> {
  const cached = localStorage.getItem('mealwise_admin_token')
  if (cached) return cached
  if (!import.meta.env.DEV) {
    window.location.replace('/login')
    throw new Error('请使用管理员登录凭证登录')
  }
  loginPromise ??= axios
    .post<ApiEnvelope<{ token: string }>>('/api/v1/auth/dev-login', null, { timeout: 15000 })
    .then(res => {
      if (res.data.code !== 0 || !res.data.data?.token) {
        throw new Error(res.data.msg || '管理员登录失败')
      }
      localStorage.setItem('mealwise_admin_token', res.data.data.token)
      return res.data.data.token
    })
    .finally(() => { loginPromise = null })
  return loginPromise
}

http.interceptors.request.use(async config => {
  const token = await ensureAdminToken()
  config.headers = config.headers || {}
  config.headers.Authorization = `Bearer ${token}`
  return config
})

http.interceptors.response.use(
  response => {
    const payload = response.data as ApiEnvelope<unknown>
    if (payload && typeof payload.code === 'number' && payload.code !== 0) {
      return Promise.reject(new Error(payload.msg || '请求失败，请重试'))
    }
    return response
  },
  async error => {
    const original = error.config
    if (error.response?.status === 401 && original && !original._retried) {
      original._retried = true
      localStorage.removeItem('mealwise_admin_token')
      const token = await ensureAdminToken()
      original.headers.Authorization = `Bearer ${token}`
      return http(original)
    }
    return Promise.reject(error)
  }
)

export function requestError(reason: unknown): string {
  if (axios.isAxiosError(reason)) {
    if (reason.response?.data?.msg) return reason.response.data.msg
    if (reason.response?.status === 403) return '当前账号没有管理员权限'
    if (reason.code === 'ECONNABORTED') return '连接超时，请稍后重试'
    return '无法连接服务，请检查网络和后端服务后重试'
  }
  return reason instanceof Error ? reason.message : '请求失败，请重试'
}

export async function unwrap<T>(promise: Promise<{ data: ApiEnvelope<T> }>): Promise<T> {
  const res = await promise
  return res.data.data
}

export default http
