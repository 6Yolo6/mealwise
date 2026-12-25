export type PurchaseStatus = 'active' | 'done' | 'archived'
export type Market = 'dingdong' | 'meituan'

export interface IPurchaseInfo {
  title: string
  targetDate: string | null
}

export interface IPurchaseList extends IPurchaseInfo {
  id: number
  status: PurchaseStatus
  totalEstPrice: number | null
  items: IPurchaseItem[]
}

export interface IPurchaseInput {
  foodId: number
  quantity: number
  unit: string
  estPrice: number | null
  actualPrice: number | null
  note: string | null
}

export interface IPurchaseItem extends IPurchaseInput {
  id: number
  listId: number
  foodName: string
  category: string
  unitOptions: string[]
  isChecked: 0 | 1
  source: 'manual' | 'recommend' | 'meal_plan'
}

export type PurchaseChanges = Partial<Omit<IPurchaseInput, 'foodId'>> & { isChecked?: boolean }

export interface IMarketChannel {
  provider: Market
  name: string
  enabled: boolean
}

export interface IMarketPreview {
  cartUrl: string
  appId: string | null
  miniProgramPath: string | null
}
