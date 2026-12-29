<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { DataAnalysis, Food, Notebook, SwitchButton, User } from '@element-plus/icons-vue'
import { useSessionStore } from '@/stores/session'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const development = import.meta.env.DEV
const profileFailed = ref(false)
const navigation = [
  { path: '/dashboard', icon: DataAnalysis, name: '数据看板' },
  { path: '/foods', icon: Food, name: '食材词典管理' },
  { path: '/recipes', icon: Notebook, name: '菜谱管理' },
  { path: '/users', icon: User, name: '用户管理' },
]

async function loadProfile() {
  profileFailed.value = false
  try {
    await session.bootstrap()
  } catch {
    profileFailed.value = true
  }
}

watch(() => route.name, name => {
  if (name && name !== 'login') void loadProfile()
}, { immediate: true })

async function signOut() {
  const cancelled = await router.replace('/login')
  if (!cancelled) session.signOut()
}
</script>

<template>
  <router-view v-if="route.name === 'login'" />
  <div v-else-if="route.name" class="admin-shell">
    <aside class="sidebar">
      <router-link to="/dashboard" class="brand">
        <span class="brand-mark">M</span>
        <span>Mealwise</span>
      </router-link>
      <nav aria-label="管理导航">
        <router-link v-for="item in navigation" :key="item.path" :to="item.path" class="nav-item">
          <el-icon :size="18"><component :is="item.icon" /></el-icon>
          {{ item.name }}
        </router-link>
      </nav>
      <div class="account">
        <span v-if="development" class="environment">本地开发</span>
        <button v-if="profileFailed" class="account-action" @click="loadProfile">重新加载账号</button>
        <div v-else class="identity">
          <strong>{{ session.nickname }}</strong>
          <span v-if="session.userId !== null">ID {{ session.userId }}</span>
        </div>
        <button class="account-action" aria-label="退出登录" title="退出登录" @click="signOut">
          <el-icon :size="16"><SwitchButton /></el-icon><span>退出登录</span>
        </button>
      </div>
    </aside>
    <main class="main"><router-view /></main>
  </div>
</template>

<style scoped>
.admin-shell { min-height: 100vh; display: grid; grid-template-columns: 214px minmax(0, 1fr); }
.sidebar {
  display: flex;
  flex-direction: column;
  gap: 36px;
  position: sticky;
  top: 0;
  height: 100dvh;
  overflow-y: auto;
  padding: 28px 16px 18px;
  background: #153f33;
  color: white;
}
.brand { display: flex; align-items: center; gap: 11px; padding-inline: 10px; font-size: 21px; font-weight: 700; letter-spacing: -.5px; }
nav { display: grid; gap: 6px; }
.nav-item, .account-action {
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 44px;
  padding: 0 14px;
  border-radius: 8px;
  color: #d6e6df;
}
.nav-item:hover, .account-action:hover { background: #ffffff12; color: white; }
.nav-item.router-link-active { background: #e4f0e3; color: #114330; font-weight: 600; }
.account { display: grid; gap: 10px; margin-top: auto; padding: 18px 0 0; border-top: 1px solid #ffffff30; }
.environment, .identity { padding-inline: 14px; }
.environment { color: #b6cebe; font-size: 12px; }
.identity { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; min-width: 0; }
.identity strong { max-width: 100%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.identity span { font-size: 12px; color: #b6cebe; }
.account-action { font-size: 13px; background: none; border: none; cursor: pointer; }
.main { width: 100%; max-width: 1600px; margin-inline: auto; padding: 32px clamp(20px, 3vw, 52px) 48px; }
@media (max-width: 980px) {
  .admin-shell { display: block; }
  .sidebar {
    position: static;
    display: grid;
    grid-template-columns: auto minmax(0, 1fr);
    gap: 10px;
    height: auto;
    padding: 10px 14px 12px;
  }
  .brand { font-size: 18px; gap: 8px; padding-inline: 2px; }
  .brand-mark { width: 30px; height: 30px; font-size: 16px; }
  nav { grid-area: 2 / 1 / 3 / -1; grid-template-columns: repeat(4, auto); gap: 2px; }
  .nav-item { min-height: 38px; justify-content: center; padding: 0 4px; font-size: 13px; gap: 6px; }
  .account { display: flex; justify-content: flex-end; align-items: center; gap: 8px; margin: 0; padding: 0; border: 0; }
  .identity { padding: 0; font-size: 13px; }
  .account-action { flex-shrink: 0; padding: 0 8px; }
  .main { padding: 22px 16px 32px; }
}
@media (max-width: 580px) {
  .environment, .identity span, .account-action span, .nav-item .el-icon { display: none; }
  .sidebar { padding-inline: 8px; }
  .brand { padding-left: 8px; }
  .main { padding-inline: 12px; }
  .nav-item { font-size: clamp(12px, 3.4vw, 14px); }
}
</style>
