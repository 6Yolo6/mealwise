import http, { unwrap } from './http'

export interface PageResult<T> {
  records: T[]
  total: number
  current?: number
  page?: number
  size: number
}

export interface FoodItem {
  id: number
  name: string
  aliases: string[] | null
  category: string
  unitDefault: string
  unitOptions: string[] | null
  shelfDays: number | null
  fridgeDays: number | null
  freezeDays: number | null
  caloriesPer100g: number | null
  proteinPer100g: number | null
  fatPer100g: number | null
  carbPer100g: number | null
  imgUrl: string | null
}

export type FoodItemInput = Omit<FoodItem, 'id'>

export interface Recipe {
  id: number
  name: string
  description: string | null
  cuisineType: string | null
  mealType: string | null
  cookingTime: number | null
  difficulty: number | null
  servings: number | null
  tags: string[] | null
  applianceRequired: string[] | null
  coverImg: string | null
  calorieTotal: number | null
}

export interface RecipeDetail extends Recipe {
  ingredients: {
    id: number
    foodId: number
    foodName: string
    quantity: number
    unit: string
    isOptional: number
    substituteIds: number[] | null
    note: string | null
  }[]
  steps: {
    id: number
    stepNo: number
    description: string
    imgUrl: string | null
    durationSec: number | null
  }[]
}

export interface RecipeInput {
  name: string
  description: string | null
  cuisineType: string | null
  mealType: string | null
  cookingTime: number
  difficulty: number
  servings: number
  tags: string[]
  applianceRequired: string[]
  coverImg: string | null
  calorieTotal: number | null
  ingredients: {
    foodId: number
    quantity: number
    unit: string
    isOptional: boolean
    substituteIds: number[]
    note: string | null
  }[]
  steps: {
    stepNo: number
    description: string
    imgUrl: string | null
    durationSec: number | null
  }[]
}

export interface AdminUser {
  userId: number
  nickname: string
  avatarUrl: string | null
  wechatLinked: boolean
  openidMasked: string
  createdAt: string
  lastLoginAt: string | null
  dietType: string
  spicyLevel: number
  flavorTags: string[]
  timeBudgetMin: number
  applianceCount: number
  inventoryCount: number
  mealsCookedCount: number
}

export interface DashboardData {
  totalUsers: number
  activeUsers30d: number
  totalRecognitions: number
  totalRecipes: number
  totalFoodItems: number
  recommendViews: number
  recommendClicks: number
  recommendCtr: number
  wasteTrend: { month: string; addedLots: number; consumedLots: number; expiredLots: number; wasteRate: number }[]
  recognitionTrend: { date: string; count: number }[]
}

export const getDashboard = (months = 6) =>
  unwrap<DashboardData>(http.get('/admin/dashboard', { params: { months } }))

export const getAdminUsers = (params: { keyword?: string; page: number; size: number }) =>
  unwrap<PageResult<AdminUser>>(http.get('/admin/users', { params }))

export const getFoodItems = (params: { keyword?: string; category?: string; page: number; size: number }) =>
  unwrap<PageResult<FoodItem>>(http.get('/food-items', { params }))

export const createFoodItem = (input: FoodItemInput) =>
  unwrap<FoodItem>(http.post('/food-items', input))

export const updateFoodItem = (id: number, input: FoodItemInput) =>
  unwrap<FoodItem>(http.put(`/food-items/${id}`, input))

export const deleteFoodItem = (id: number) =>
  unwrap<Record<string, unknown>>(http.delete(`/food-items/${id}`))

export const getRecipes = (params: { keyword?: string; mealType?: string; page: number; size: number }) =>
  unwrap<PageResult<Recipe>>(http.get('/recipes', { params }))

export const getRecipeDetail = (id: number) =>
  unwrap<RecipeDetail>(http.get(`/recipes/${id}`))

export const createRecipe = (input: RecipeInput) =>
  unwrap<RecipeDetail>(http.post('/recipes', input))

export const updateRecipe = (id: number, input: RecipeInput) =>
  unwrap<RecipeDetail>(http.put(`/recipes/${id}`, input))

export const deleteRecipe = (id: number) =>
  unwrap<Record<string, unknown>>(http.delete(`/recipes/${id}`))

export async function uploadImage(file: File): Promise<{ objectName: string; url: string }> {
  const form = new FormData()
  form.append('file', file)
  return unwrap(http.post('/admin/upload', form, { headers: { 'Content-Type': 'multipart/form-data' } }))
}
