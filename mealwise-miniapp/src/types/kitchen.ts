import type { StorageType } from '@/types'

export type MealSlot = 'breakfast' | 'lunch' | 'dinner' | 'snack'
export type PlanStatus = 'planned' | 'cooking' | 'done' | 'skipped'
export type LeftoverStatus = 'active' | 'consumed' | 'discarded'

export interface IRecipe {
  id: number
  name: string
  description: string | null
  mealType: string | null
  cuisineType: string | null
  servings: number | null
  difficulty: number | null
  coverImg: string | null
  tags: string[] | null
  cookingTime: number | null
  calorieTotal: number | null
  applianceRequired: string[] | null
}

export interface ISuggestion {
  recipeId: number
  recipeName: string
  coverImg?: string | null
  cookingTime: number
  coverageRate: number
  score: number
  missingItems: { foodName: string; missingQuantity: number; unit: string }[]
  matchReasonTags: string[]
  llmSuggestion?: string | null
}

export interface IRecipeIngredient {
  id: number
  foodId: number
  foodName: string
  category: string
  quantity: number
  available: number
  missingQuantity: number
  unit: string
  note: string | null
  isOptional: number
}

export interface IRecipeStep {
  id: number
  stepNo: number
  description: string
  imgUrl: string | null
  durationSec: number | null
}

export interface IRecipeDetail extends IRecipe {
  portionCount: number
  ingredients: IRecipeIngredient[]
  steps: IRecipeStep[]
}

export interface IPlanInput {
  planDate: string
  mealSlot: MealSlot
  recipeId: number
  servings: number
  reuseExisting?: boolean
}

export interface IPlanRecord extends IPlanInput {
  id: number
  status: PlanStatus
  startedAt: string | null
  finishedAt: string | null
}

export interface IMealPlan extends IPlanRecord {
  recipeName: string
  coverImg: string | null
  cookingTime: number | null
}

export interface ILeftoverInput {
  recipeId: number
  description: string
  quantityDesc?: string
  storageType: 'fridge' | 'freeze' | 'fresh'
  expireDate: string
}

export interface ILeftover extends ILeftoverInput {
  id: number
  recipeName: string
  coverImg: string | null
  status: LeftoverStatus
  createdAt: string
  consumedAt: string | null
}
