import type { MealSlot } from '@/types/kitchen'

export type RecipeFilter = 'all' | 'ready' | 'expiring' | 'quick' | 'catalog'

let preset: { filter: RecipeFilter; slot?: MealSlot } | undefined

export function openRecommendations(filter: RecipeFilter = 'all', slot?: MealSlot) {
  preset = { filter, slot }
  uni.switchTab({ url: '/pages/recommend/index', fail: () => { preset = undefined } })
}

export function takeRecommendationPreset() {
  const requested = preset
  preset = undefined
  return requested
}
