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
      <span class="brand-mark" aria-hidden="true">M</span>
      <h1>Mealwise 管理员登录</h1>
      <el-form label-position="top" size="large" @submit.prevent="login">
        <el-form-item label="登录凭证">
          <el-input v-model="credential" type="password" show-password autocomplete="off" placeholder="粘贴管理员登录凭证" :disabled="busy" @input="error = ''" />
        </el-form-item>
        <p v-if="error" role="alert" class="error">{{ error }}</p>
        <el-button native-type="submit" type="primary" :disabled="!credential.trim()" :loading="busy">登录</el-button>
      </el-form>
    </section>
  </main>
</template>

<style scoped>
.login { min-height: 100dvh; display: grid; grid-template-columns: minmax(0, 1fr); place-items: center; padding: 16px; }
.login-card { width: min(100%, 420px); border: 1px solid var(--line); border-radius: 18px; background: white; padding: clamp(22px, 6vw, 36px); }
.brand-mark { background: #153f33; color: #dcec9d; width: 42px; height: 42px; }
h1 { font-size: 23px; margin: 16px 0 26px; }
.el-button { width: 100%; margin-top: 6px; }
.error { color: var(--el-color-danger); margin-bottom: 10px; }
</style>
