import type { ISavedInventory } from '@/types'
import type {
  IMarketChannel, IMarketPreview, IPurchaseInfo, IPurchaseInput, IPurchaseItem,
  IPurchaseList, Market, PurchaseChanges, PurchaseStatus,
} from '@/types/purchase'
import { request } from '@/utils/request'

const path = '/purchase-lists'
let requestedList: number | undefined

export function openPurchaseList(id: number) {
  requestedList = id
  uni.switchTab({ url: '/pages/purchase/list', fail: () => { requestedList = undefined } })
}

export function takeRequestedList() {
  const id = requestedList
  requestedList = undefined
  return id
}

export function getPurchaseLists(status: PurchaseStatus = 'active') {
  return request<IPurchaseList[]>(path, 'GET', { status })
}

export function createPurchaseList(info: IPurchaseInfo) {
  return request<IPurchaseList>(path, 'POST', info)
}

export function updatePurchaseList(id: number, info: IPurchaseInfo) {
  return request<IPurchaseList>(`${path}/${id}`, 'PUT', info)
}

export function deletePurchaseList(id: number) {
  return request(`${path}/${id}`, 'DELETE')
}

export function createPurchaseItem(listId: number, input: IPurchaseInput) {
  return request<IPurchaseItem>(`${path}/${listId}/items`, 'POST', input)
}

export function updatePurchaseItem(listId: number, itemId: number, changes: PurchaseChanges) {
  return request<IPurchaseItem>(`${path}/${listId}/items/${itemId}`, 'PUT', changes)
}

export function deletePurchaseItem(listId: number, itemId: number) {
  return request(`${path}/${listId}/items/${itemId}`, 'DELETE')
}

export function createFromRecommend(recipeIds: number[], servings?: number) {
  return request<IPurchaseList>(`${path}/from-recommend`, 'POST', { recipeIds, ...(servings ? { servings } : {}) })
}

export function importPurchase(listId: number) {
  return request<ISavedInventory[]>(`${path}/${listId}/import-to-inventory`, 'POST')
}

export function getMarketChannels() {
  return request<IMarketChannel[]>(`${path}/markets`)
}

export function createMarketPreview(listId: number, provider: Market) {
  return request<IMarketPreview>(`${path}/${listId}/markets/${provider}/preview`, 'POST')
}
