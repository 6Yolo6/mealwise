<script setup lang="ts">
import { watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { DataAnalysis, Food, Notebook, User } from '@element-plus/icons-vue'
import { useSessionStore } from '@/stores/session'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const importMetaDev = import.meta.env.DEV

watch(() => route.name, name => {
  if (name && name !== 'login') void session.bootstrap().catch(() => {})
}, { immediate: true })

function signOut() {
  localStorage.removeItem('mealwise_admin_token')
  session.ready = false
  session.userId = null
  void router.push('/login')
}
</script>

<template>
  <router-view v-if="route.name === 'login'" />
  <div v-else class="admin-shell">
    <aside class="sidebar">
      <div class="brand">
        <div class="brand-mark">M</div>
        <div>
          <div class="brand-name">Mealwise</div>
          <div class="brand-sub">厨房运营管理端</div>
        </div>
      </div>
      <nav class="nav">
        <router-link to="/dashboard" class="nav-item" :class="{ active: route.path === '/dashboard' }">
          <el-icon><DataAnalysis /></el-icon><span>数据看板</span>
        </router-link>
        <router-link to="/foods" class="nav-item" :class="{ active: route.path === '/foods' }">
          <el-icon><Food /></el-icon><span>食材词典管理</span>
        </router-link>
        <router-link to="/recipes" class="nav-item" :class="{ active: route.path === '/recipes' }">
          <el-icon><Notebook /></el-icon><span>菜谱管理</span>
        </router-link>
        <router-link to="/users" class="nav-item" :class="{ active: route.path === '/users' }">
          <el-icon><User /></el-icon><span>用户管理</span>
        </router-link>
      </nav>
      <div class="sidebar-footer">
        <div class="admin-chip">
          <span class="dot" />
          <span>{{ session.nickname }} (ID {{ session.userId ?? 1 }})</span>
        </div>
        <el-button text @click="signOut">退出登录</el-button>
      </div>
    </aside>

    <main class="main">
      <header class="topbar">
        <div>
          <h1 class="page-title">{{ route.meta.title }}</h1>
          <div class="page-subtitle">家庭食材管理 · 约束菜谱引擎 · 营养与浪费治理</div>
        </div>
        <el-tag type="success" effect="light" round>{{ importMetaDev ? '本地开发' : '管理后台' }}</el-tag>
      </header>
      <section class="content">
        <router-view />
      </section>
    </main>
  </div>
</template>

<style scoped>
.admin-shell {
  display: flex;
  min-height: 100vh;
}
.sidebar {
  width: 236px;
  flex-shrink: 0;
  background: #143f30;
  color: #e6f2ea;
  display: flex;
  flex-direction: column;
  padding: 22px 16px;
}
.brand {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 4px 8px 24px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.1);
}
.brand-mark {
  width: 40px;
  height: 40px;
  border-radius: 12px;
  background: #e5f476;
  color: #143f30;
  font-size: 20px;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
}
.brand-name { font-size: 18px; font-weight: 700; letter-spacing: -0.3px; }
.brand-sub { font-size: 12px; color: #9fc2b1; }
.nav {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-top: 20px;
  flex: 1;
}
.nav-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 14px;
  border-radius: 12px;
  color: #cce3d6;
  text-decoration: none;
  font-size: 14px;
  font-weight: 500;
  transition: background 0.15s ease, color 0.15s ease;
}
.nav-item:hover { background: rgba(255, 255, 255, 0.08); color: #fff; }
.nav-item.active { background: #e5f476; color: #143f30; font-weight: 700; }
.sidebar-footer { padding-top: 16px; border-top: 1px solid rgba(255, 255, 255, 0.1); }
.admin-chip { display: flex; align-items: center; gap: 8px; font-size: 12px; color: #c0dacb; padding: 6px 8px; }
.dot { width: 8px; height: 8px; border-radius: 50%; background: #7de29c; }
.main { flex: 1; min-width: 0; display: flex; flex-direction: column; }
.topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 20px 28px 16px;
  background: #ffffff;
  border-bottom: 1px solid #e6ece3;
}
.page-title { margin: 0; font-size: 20px; font-weight: 700; color: #182f26; }
.page-subtitle { margin-top: 2px; font-size: 12px; color: #6c7f74; }
.content { padding: 24px 28px; flex: 1; }
</style>
