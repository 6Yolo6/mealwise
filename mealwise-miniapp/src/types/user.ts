export interface ILoginResult {
  token: string
  userId: number
  isNewUser: boolean
}

export interface IUserProfile {
  userId: number
  nickname: string
  avatarUrl: string | null
  wechatLinked: boolean
}

export interface IUserStats {
  month: string
  availableLots: number
  mealsCooked: number
  expiredLots: number
}

export interface IExpiryReminder {
  configured: boolean
  enabled: boolean
  templateId: string | null
}

export interface IPreferenceInput {
  spicyLevel: number
  dietType: 'normal' | 'vegetarian' | 'vegan' | 'halal'
  allergyIds: number[]
  dislikeIds: number[]
  flavorTags: string[]
  timeBudgetMin: number
  timeBudgetWeekend: number
}

export interface IUserPreference extends IPreferenceInput {
  userId: number
  foodNames: Record<number, string>
}

export interface IApplianceInput {
  appliance: string
  brand?: string
  model?: string
}

export interface IUserAppliance extends IApplianceInput {
  id: number
  userId: number
}
