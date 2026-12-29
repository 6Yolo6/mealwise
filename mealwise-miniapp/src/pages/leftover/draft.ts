import { plusDays } from '@/api/kitchen'
import type { ILeftoverInput } from '@/types/kitchen'
import { today } from '@/utils/food'

export function leftoverDraft(recipeId = 0, description = ''): ILeftoverInput {
  return { recipeId, description, quantityDesc: '', storageType: 'fridge', expireDate: plusDays(today(), 1) }
}
