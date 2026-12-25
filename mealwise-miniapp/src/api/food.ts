import type { IFoodItem, IListQuery, IPage } from '@/types'
import { request } from '@/utils/request'

export function getFoodItems(query: IListQuery) {
  return request<IPage<IFoodItem>>('/food-items', 'GET', query)
}

export function getFoodItem(id: number) {
  return request<IFoodItem>(`/food-items/${id}`)
}
