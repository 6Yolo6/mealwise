import { defineStore } from 'pinia'
import { ref } from 'vue'
import http, { ensureAdminToken, unwrap } from '@/api/http'

export const useSessionStore = defineStore('session', () => {
  const ready = ref(false)
  const nickname = ref('管理员')
  const userId = ref<number | null>(null)

  async function bootstrap() {
    if (ready.value) return
    await ensureAdminToken()
    const profile = await unwrap<{ userId: number; nickname: string }>(http.get('/user/profile'))
    userId.value = profile.userId
    nickname.value = profile.nickname
    ready.value = true
  }

  return { ready, nickname, userId, bootstrap }
})
