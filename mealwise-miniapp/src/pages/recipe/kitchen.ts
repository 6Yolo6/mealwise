import { ref } from 'vue'
import { mealLabels } from '@/api/kitchen'
import { createFromRecommend, openPurchaseList } from '@/api/purchase'
import type { IRecipeIngredient, MealSlot } from '@/types/kitchen'
import type { IRecipeSuggestion } from '@/types'
import { notify } from '@/utils/request'

export type MissingFood = IRecipeSuggestion['missingItems'][number]
export const mealSlots = Object.keys(mealLabels) as MealSlot[]

export function mealSlot(value?: string | null): MealSlot {
  const match = mealSlots.find(slot => value === slot || value === mealLabels[slot])
  if (match) return match
  const hour = new Date().getHours()
  if (hour < 10) return 'breakfast'
  if (hour < 15) return 'lunch'
  return 'dinner'
}

export function shortages(ingredients: IRecipeIngredient[]) {
  const missing = new Map<string, MissingFood>()
  for (const item of ingredients) {
    if (item.isOptional || item.missingQuantity <= 0) continue
    const { foodId, foodName, unit } = item
    const key = `${foodId}:${unit}`
    const amount = (missing.get(key)?.quantity || 0) + item.missingQuantity
    missing.set(key, { foodId, foodName, unit, quantity: Math.round(amount * 100) / 100 })
  }
  return [...missing.values()]
}

export function recordStock(item: MissingFood) {
  const query = 'foodId=' + item.foodId + '&quantity=' + item.quantity
  const labels = '&unit=' + encodeURIComponent(item.unit) + '&name=' + encodeURIComponent(item.foodName)
  uni.navigateTo({ url: '/pages/inventory/add?' + query + labels })
}

export function useRecipePurchase() {
  const buying = ref(0)
  async function buy(recipeId: number, servings?: number) {
    if (buying.value) return
    buying.value = recipeId
    try {
      const list = await createFromRecommend([recipeId], servings)
      openPurchaseList(list.id)
    } catch (reason) {
      notify(reason)
    } finally {
      buying.value = 0
    }
  }
  return { buying, buy }
}

export function stepPhoto(url?: string | null) {
  return url && !/^\/static\/(veg|egg|meat|grain|fruit|fish|seasoning|other)\.png$/.test(url) ? url : ''
}

export function durationText(seconds: number) {
  const minutes = Math.floor(seconds / 60)
  const rest = seconds % 60
  return [minutes && minutes + ' 分钟', rest && rest + ' 秒'].filter(Boolean).join(' ')
}

export function openCooking(planId: number) {
  uni.navigateTo({ url: '/pages/recipe/cooking?planId=' + planId })
}
