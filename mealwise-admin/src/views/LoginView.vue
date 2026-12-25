<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import axios from 'axios'
import { useSessionStore } from '@/stores/session'

const router = useRouter()
const session = useSessionStore()
const credential = ref('')
const busy = ref(false)
const error = ref('')

async function login() {
  if (busy.value || !credential.value.trim()) return
  busy.value = true
  error.value = ''
  const token = credential.value.trim().replace(/^Bearer\s+/i, '')
  try {
    const response = await axios.get('/api/v1/admin/dashboard', {
      headers: { Authorization: 'Bearer ' + token }, timeout: 15000,
    })
    if (response.data.code !== 0) throw new Error(response.data.msg || '登录失败')
    localStorage.setItem('mealwise_admin_token', token)
    session.ready = false
    credential.value = ''
    await router.replace('/dashboard')
  } catch (reason) {
    if (axios.isAxiosError(reason)) {
      error.value = reason.response?.status === 403 ? '该账号没有管理员权限'
        : reason.response?.status === 401 ? '登录凭证无效或已过期'
        : '连接失败，请检查后端服务后重试'
    } else {
      error.value = reason instanceof Error ? reason.message : '登录失败'
    }
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <main class="login">
    <section class="login-card">
      <h1>Mealwise 管理员登录</h1>
      <p>使用后端签发的管理员登录凭证。</p>
      <el-form @submit.prevent="login">
        <el-form-item label="登录凭证">
          <el-input v-model="credential" type="password" show-password autocomplete="off" placeholder="粘贴管理员登录凭证" :disabled="busy" />
        </el-form-item>
        <p v-if="error" role="alert" class="error">{{ error }}</p>
        <el-button native-type="submit" type="primary" :disabled="!credential.trim()" :loading="busy">登录</el-button>
      </el-form>
    </section>
  </main>
</template>

<style scoped>
.login { min-height: 100vh; display: grid; place-items: center; padding: 24px; }
.login-card { width: min(100%, 460px); border-radius: 24px; background: white; padding: 36px; box-shadow: 0 12px 36px #143f3012; }
h1 { font-size: 24px; margin: 0 0 16px; }
p { color: #6c7f74; line-height: 1.6; }
.error { color: #b44130; }
</style>
