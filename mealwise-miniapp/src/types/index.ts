export interface IResponse<T> {
  code: number | string
  msg: string
  data: T
}

export interface IPage<T> {
  records: T[]
  total: number
  current: number
  size: number
}

export interface IListQuery {
  keyword?: string
  category?: string
  status?: number
  page: number
  size: number
}

export interface IFoodItem {
  id: number
  name: string
  aliases: string[] | null
  category: string
  unitDefault: string
  unitOptions: string[] | null
  shelfDays: number | null
  fridgeDays: number | null
  freezeDays: number | null
}

export type StorageType = 'fresh' | 'fridge' | 'freeze'

export interface IInventoryInput {
  foodId: number | null
  customName?: string
  photo?: string
  quantity: number
  unit: string
  storageType: StorageType
  expireDate: string | null
  purchaseDate: string
  purchasePrice?: number | null
  note?: string
}

export interface ISavedInventory extends IInventoryInput {
  id: number
  status: 1 | 2 | 3 | 4
}

export interface IInventoryItem extends ISavedInventory {
  foodName: string
  category: string
}

export interface ICandidate {
  foodId: number | null
  name: string
  quantity: number | null
  unit: string | null
  confidence: number
  matchType: 'EXACT' | 'ALIAS' | 'FUZZY' | 'CONTAIN' | 'NONE'
}

export interface IRecognition {
  logId: number
  candidates: ICandidate[]
  photo?: string
}

export interface IItemDraft {
  foodId: number | null
  photo?: string
  foodName: string
  quantity: string
  unit: string
  storageType: StorageType
  expireDate: string
  purchaseDate: string
  purchasePrice: string
  note: string
  food?: IFoodItem
}

export interface IRecipeSuggestion {
  recipeId: number
  recipeName: string
  coverImg?: string | null
  cookingTime: number | null
  coverageRate: number
  coveredFoodNames?: string[]
  matchReasonTags: string[]
  missingItems: { foodId: number; foodName: string; quantity: number; unit: string }[]
  score?: number
  llmSuggestion?: string | null
}
