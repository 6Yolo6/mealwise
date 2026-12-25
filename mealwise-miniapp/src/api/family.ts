import { request } from '@/utils/request'

export interface IHouseholdMember {
  userId: number
  nickname: string
  owner: boolean
}

export interface IHousehold {
  name: string | null
  owner: boolean
  members: IHouseholdMember[]
}

export interface IHouseholdInvite {
  code: string
  expiresAt: string
}

export function getHousehold() {
  return request<IHousehold>('/household')
}

export function createHousehold(name: string) {
  return request<IHousehold>('/household', 'POST', { name })
}

export function createHouseholdInvite() {
  return request<IHouseholdInvite>('/household/invite', 'POST')
}

export function joinHousehold(code: string) {
  return request<IHousehold>('/household/join', 'POST', { code })
}

export function leaveHousehold() {
  return request('/household', 'DELETE')
}

export function removeHouseholdMember(memberId: number) {
  return request(`/household/members/${memberId}`, 'DELETE')
}
