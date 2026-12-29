import type { IPage } from '@/types'
import type {
  ILeftover, ILeftoverInput, IMealPlan, IPlanInput, IRecipe, IRecipeDetail, IRecipeIngredient,
  LeftoverStatus, MealSlot, PlanStatus,
} from '@/types/kitchen'
import { request } from '@/utils/request'

export const mealLabels: Record<MealSlot, string> = { breakfast: '早餐', lunch: '午餐', dinner: '晚餐', snack: '点心' }
export const planLabels: Record<PlanStatus, string> = { planned: '待烹饪', cooking: '烹饪中', done: '已完成', skipped: '已跳过' }

export function recipeCover(recipeId: number, coverImg?: string | null) {
  return coverImg || `/static/recipes/${recipeId >= 1 && recipeId <= 5 ? recipeId : 'cover'}.webp`
}

export function plusDays(date: string, offset: number) {
  return new Date(Date.parse(`${date}T00:00:00Z`) + offset * 86400000).toISOString().slice(0, 10)
}

export function searchRecipes(query: { keyword?: string; mealType?: string; tag?: string; page?: number; size?: number } = {}) {
  return request<IPage<IRecipe>>('/recipes', 'GET', query)
}

export function getRecipe(id: number, servings?: number) {
  return request<IRecipeDetail>(`/recipes/${id}`, 'GET', servings ? { servings } : {})
}

export function getRecipeIngredients(ids: number[]): Promise<Record<number, IRecipeIngredient[]>> {
  if (!ids.length) return Promise.resolve({})
  return request('/recipes/ingredients', 'GET', { ids: ids.join(',') })
}

export function listPlans(startDate: string, endDate: string) {
  return request<IMealPlan[]>('/meal-plans', 'GET', { startDate, endDate })
}

export function createPlan(input: IPlanInput) {
  return request<IMealPlan>('/meal-plans', 'POST', input)
}

export function getPlan(id: number) {
  return request<IMealPlan>(`/meal-plans/${id}`)
}

export function updatePlanStatus(id: number, status: PlanStatus, leftover?: Pick<ILeftoverInput, 'description' | 'quantityDesc' | 'storageType' | 'expireDate'>) {
  const payload = leftover ? {
    status, leftoverDesc: leftover.description, quantityDesc: leftover.quantityDesc,
    storageType: leftover.storageType, expireDate: leftover.expireDate,
  } : { status }
  return request<IMealPlan>(`/meal-plans/${id}/status`, 'PUT', payload)
}

export function deletePlan(id: number) {
  return request(`/meal-plans/${id}`, 'DELETE')
}

export function generateWeek(startDate: string, preferences: { servings: number; timeBudgetMin?: number; timeBudgetWeekend?: number }) {
  return request<IMealPlan[]>('/recommend/week-plan', 'POST', { startDate, preferences })
}

export function listLeftovers(status: LeftoverStatus = 'active') {
  return request<ILeftover[]>('/leftovers', 'GET', { status })
}

export function createLeftover(input: ILeftoverInput) {
  return request<ILeftover>('/leftovers', 'POST', input)
}

export function resolveLeftover(id: number, action: 'consume' | 'discard') {
  return request<ILeftover>(`/leftovers/${id}/${action}`, 'PUT')
}

export function trackRecommendation(type: 'recommend_view' | 'recommend_click', recipeId: number) {
  return request('/events', 'POST', { type, recipeId })
}
