<script setup lang="ts">
import AdminList from '@/components/AdminList.vue'
import { getAdminUsers } from '@/api/admin'

const diets: Record<string, string> = {
  normal: '均衡饮食', vegetarian: '蛋奶素', vegan: '纯素', halal: '清真',
}
const spicyLabels = ['不辣', '微辣', '中辣', '重辣']

function dateTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}
</script>

<template>
  <AdminList :fetch-page="getAdminUsers" placeholder="按用户 ID 或昵称搜索">
    <template #columns>
      <th class="main-cell">用户 / ID</th>
      <th style="width: 11%">账号来源</th>
      <th style="width: 24%">饮食偏好</th>
      <th style="width: 20%">厨房使用情况</th>
      <th>最近登录 / 注册时间</th>
    </template>
    <template #row="{ row }">
      <td class="main-cell">
        <strong>{{ row.nickname || '未设置昵称' }}</strong>
        <span class="detail">ID {{ row.userId }} · {{ row.openidMasked }}</span>
      </td>
      <td data-label="账号来源"><span class="category">{{ row.wechatLinked ? '微信用户' : '开发体验' }}</span></td>
      <td data-label="饮食偏好">
        <div>
          {{ diets[row.dietType] || row.dietType || '未设置' }} · {{ spicyLabels[row.spicyLevel] ?? '未设置辣度' }}
          <span class="detail">工作日 {{ row.timeBudgetMin }} 分钟{{ row.flavorTags?.length ? ' · ' + row.flavorTags.join('、') : '' }}</span>
        </div>
      </td>
      <td data-label="厨房使用">
        <div>已烹饪 {{ row.mealsCookedCount }} 餐<span class="detail">库存 {{ row.inventoryCount }} 批 · 设备 {{ row.applianceCount }} 台</span></div>
      </td>
      <td data-label="最近登录">
        <div>{{ dateTime(row.lastLoginAt) }}<span class="detail">注册于 {{ dateTime(row.createdAt) }}</span></div>
      </td>
    </template>
  </AdminList>
</template>
