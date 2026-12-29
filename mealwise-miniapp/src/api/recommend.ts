import type { IRecipeSuggestion } from '@/types'
import { request } from '@/utils/request'

export function getRecommendations(mealSlot: string, topN = 3) {
  return request<IRecipeSuggestion[]>('/recommend', 'GET', { mealSlot, topN, includeNearMatches: true })
}
