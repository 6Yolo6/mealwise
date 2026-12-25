import { createRouter, createWebHistory } from 'vue-router'
import DashboardView from '@/views/DashboardView.vue'
import FoodDictView from '@/views/FoodDictView.vue'
import RecipeManageView from '@/views/RecipeManageView.vue'
import UserManageView from '@/views/UserManageView.vue'
import LoginView from '@/views/LoginView.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/dashboard' },
    { path: '/login', name: 'login', component: LoginView, meta: { title: '管理员登录' } },
    { path: '/dashboard', name: 'dashboard', component: DashboardView, meta: { title: '数据看板' } },
    { path: '/foods', name: 'foods', component: FoodDictView, meta: { title: '食材词典管理' } },
    { path: '/recipes', name: 'recipes', component: RecipeManageView, meta: { title: '菜谱管理' } },
    { path: '/users', name: 'users', component: UserManageView, meta: { title: '用户管理' } },
  ],
})

router.beforeEach(to => {
  if (!import.meta.env.DEV && to.name !== 'login' && !localStorage.getItem('mealwise_admin_token')) return '/login'
})

export default router
