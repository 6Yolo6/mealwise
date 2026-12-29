import type { ICandidate, IFoodItem, IInventoryInput, IInventoryItem, IItemDraft, StorageType } from '@/types'

export const storageLabels: Record<StorageType, string> = { fresh: '常温', fridge: '冷藏', freeze: '冷冻' }
export const categories = ['蔬菜', '肉类', '水产', '调味料', '主食', '奶蛋', '水果', '其他']
const categoryIcons: Record<string, string> = {
  蔬菜: 'veg', 肉类: 'meat', 水产: 'fish', 调味料: 'seasoning', 主食: 'grain', 奶蛋: 'egg', 水果: 'fruit',
}

export function foodIcon(category: string) {
  return `/static/${categoryIcons[category] || 'other'}.png`
}

export function today() {
  return new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 10)
}

export function expiryText(item: IInventoryItem) {
  if (item.status === 4) return '已用完'
  if (!item.expireDate) return '未设到期日'
  const current = today()
  const days = Math.round((Date.parse(item.expireDate) - Date.parse(current)) / 86400000)
  if (days < 0) return `已过期 ${-days} 天`
  if (days === 0) return '今天到期'
  if (days === 1) return '明天到期'
  if (days === 2) return '后天到期'
  const date = item.expireDate.slice(0, 4) === current.slice(0, 4) ? item.expireDate.slice(5) : item.expireDate
  return `${date.replace(/-/g, '/')} 到期`
}

export function makeDraft(item?: IInventoryItem | ICandidate): IItemDraft {
  const saved = item && 'id' in item ? item : undefined
  return {
    foodId: item?.foodId ?? null,
    photo: saved?.photo,
    foodName: item && 'name' in item ? item.name : saved?.foodName || '',
    quantity: String(item?.quantity ?? ''),
    unit: item?.unit || '个',
    storageType: saved?.storageType || 'fridge',
    expireDate: saved?.expireDate || '',
    purchaseDate: saved?.purchaseDate || today(),
    purchasePrice: String(saved?.purchasePrice ?? ''),
    note: saved?.note || '',
  }
}

export function selectFood(draft: IItemDraft, food: IFoodItem) {
  if (draft.foodId !== food.id) {
    draft.unit = draft.quantity && food.unitOptions?.includes(draft.unit) ? draft.unit : food.unitDefault
  }
  draft.foodId = food.id
  draft.foodName = food.name
  draft.food = food
}

export function selectCustomFood(draft: IItemDraft, name: string) {
  draft.foodId = null
  draft.food = undefined
  draft.foodName = name
}

export function toInput(draft: IItemDraft, allowZero = false): IInventoryInput {
  const name = draft.foodName.trim()
  if (!draft.foodId && !name) throw new Error('请输入食材名称或从词典选择')
  if (!draft.foodId && name.length > 64) throw new Error('食材名称最多 64 个字')
  if (!/^\d{1,8}(\.\d{1,2})?$/.test(draft.quantity) || (!allowZero && Number(draft.quantity) === 0)) {
    throw new Error(allowZero ? '请输入有效数量，最多两位小数' : `${draft.foodName}数量必须大于 0，最多两位小数`)
  }
  if (!draft.unit) throw new Error(`请选择${draft.foodName}的单位`)
  if (draft.purchasePrice && !/^\d{1,6}(\.\d{1,2})?$/.test(draft.purchasePrice)) {
    throw new Error('请填写有效金额，最多两位小数')
  }
  return {
    foodId: draft.foodId,
    customName: draft.foodId ? undefined : name,
    photo: draft.photo,
    quantity: Number(draft.quantity),
    unit: draft.unit,
    storageType: draft.storageType,
    expireDate: draft.expireDate || null,
    purchaseDate: draft.purchaseDate,
    purchasePrice: draft.purchasePrice ? Number(draft.purchasePrice) : null,
    note: draft.note.trim(),
  }
}
