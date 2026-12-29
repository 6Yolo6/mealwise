import { createRouter, createWebHistory } from 'vue-router'

const router = createRouter({
  history: createWebHistory(),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    { path: '/', redirect: '/dashboard' },
    { path: '/login', name: 'login', component: () => import('@/views/LoginView.vue'), meta: { title: '管理员登录' } },
    { path: '/dashboard', name: 'dashboard', component: () => import('@/views/DashboardView.vue'), meta: { title: '数据看板' } },
    { path: '/foods', name: 'foods', component: () => import('@/views/FoodDictView.vue'), meta: { title: '食材词典管理' } },
    { path: '/recipes', name: 'recipes', component: () => import('@/views/RecipeManageView.vue'), meta: { title: '菜谱管理' } },
    { path: '/users', name: 'users', component: () => import('@/views/UserManageView.vue'), meta: { title: '用户管理' } },
  ],
})

router.beforeEach(to => {
  if (!import.meta.env.DEV && to.name !== 'login' && !localStorage.getItem('mealwise_admin_token')) return '/login'
})

router.afterEach(to => {
  document.title = String(to.meta.title || '管理端') + ' · Mealwise'
})

export default router
