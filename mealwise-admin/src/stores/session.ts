import { defineStore } from 'pinia'
import { ref } from 'vue'
import http, { unwrap } from '@/api/http'

export const useSessionStore = defineStore('session', () => {
  const ready = ref(false)
  const nickname = ref('管理员')
  const userId = ref<number | null>(null)
  let version = 0

  async function bootstrap() {
    if (ready.value) return
    const request = ++version
    const profile = await unwrap<{ userId: number; nickname: string }>(http.get('/user/profile'))
    if (request !== version) return
    userId.value = profile.userId
    nickname.value = profile.nickname || '管理员'
    ready.value = true
  }

  function signOut() {
    version++
    localStorage.removeItem('mealwise_admin_token')
    ready.value = false
    nickname.value = '管理员'
    userId.value = null
  }

  return { ready, nickname, userId, bootstrap, signOut }
})
