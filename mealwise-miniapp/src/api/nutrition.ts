import { baseUrl, getToken, request, wechatClient } from '@/utils/request'

export interface IDailyNutrition {
  date: string
  calories: number
  protein: number
  fat: number
  carb: number
  mealsCount: number
}

export interface IWeeklyNutrition {
  startDate: string
  endDate: string
  daily: IDailyNutrition[]
  totalCalories: number
  avgDailyCalories: number
  totalProtein: number
  totalFat: number
  totalCarb: number
  totalMeals: number
  macroRatio: {
    proteinPct: number
    fatPct: number
    carbPct: number
  }
}

export function getWeeklyNutrition(endDate?: string) {
  return request<IWeeklyNutrition>('/nutrition/weekly', 'GET', endDate ? { endDate } : {})
}

export async function exportWeeklyReportPdf(startDate?: string): Promise<void> {
  const token = await getToken()
  const query = startDate ? `?startDate=${encodeURIComponent(startDate)}` : ''
  const url = `${baseUrl}/reports/weekly-pdf${query}`
  if (!wechatClient && typeof window !== 'undefined' && typeof fetch === 'function') {
    const res = await fetch(url, { headers: { Authorization: `Bearer ${token}` } })
    if (!res.ok) throw new Error('周报导出失败，请稍后重试')
    const blob = await res.blob()
    const objectUrl = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = objectUrl
    link.download = `mealwise-weekly-report-${startDate || 'latest'}.pdf`
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    setTimeout(() => URL.revokeObjectURL(objectUrl), 1500)
    return
  }
  await new Promise<void>((resolve, reject) => {
    uni.downloadFile({
      url,
      header: { Authorization: `Bearer ${token}` },
      success(res) {
        if (res.statusCode !== 200) return reject(new Error('周报下载失败'))
        uni.openDocument({
          filePath: res.tempFilePath,
          fileType: 'pdf',
          success: () => resolve(),
          fail: () => resolve(),
        })
      },
      fail: () => reject(new Error('周报下载失败，请检查网络')),
    })
  })
}
