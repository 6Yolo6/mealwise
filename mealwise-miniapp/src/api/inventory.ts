import type { IInventoryInput, IInventoryItem, IListQuery, IPage, ISavedInventory } from '@/types'
import { request } from '@/utils/request'

export interface InventoryOverview {
  available: number
  expiring: number
  expired: number
  items: IInventoryItem[]
}

export function getInventoryOverview() {
  return request<InventoryOverview>('/inventory/overview')
}

export function getInventory(query: IListQuery) {
  return request<IPage<IInventoryItem>>('/inventory', 'GET', query)
}

export function getExpiringInventory(days = 2) {
  return request<IInventoryItem[]>('/inventory/expiring', 'GET', { days })
}

export function createInventory(item: IInventoryInput) {
  return request<ISavedInventory>('/inventory', 'POST', item)
}

export function createInventoryBatch(items: IInventoryInput[]) {
  return request<ISavedInventory[]>('/inventory/batch', 'POST', items)
}

export function updateInventory(id: number, item: Partial<IInventoryInput>) {
  return request<ISavedInventory>(`/inventory/${id}`, 'PUT', item)
}

export function deleteInventory(id: number) {
  return request(`/inventory/${id}`, 'DELETE')
}

export function batchDeleteInventory(ids: number[]) {
  return request('/inventory/batch-delete', 'POST', ids)
}
