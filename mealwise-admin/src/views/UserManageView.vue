<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { getAdminUsers, type AdminUser } from '@/api/admin'

const dietMap: Record<string, string> = {
  normal: '均衡饮食',
  vegetarian: '蛋奶素',
  vegan: '纯素',
  halal: '清真',
}
const spicyLabels = ['不辣', '微辣', '中辣', '重辣']

const loading = ref(false)
const users = ref<AdminUser[]>([])
const total = ref(0)
const query = reactive({ keyword: '', page: 1, size: 15 })

async function load() {
  loading.value = true
  try {
    const res = await getAdminUsers(query)
    users.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page-card">
    <div class="toolbar">
      <div class="toolbar-left">
        <el-input v-model="query.keyword" placeholder="按用户 ID 或昵称搜索" clearable style="width: 240px" @keyup.enter="query.page = 1; load()" />
        <el-button type="primary" plain @click="query.page = 1; load()">查询</el-button>
      </div>
      <el-tag type="info" effect="plain">已脱敏：隐藏用户微信 openid</el-tag>
    </div>

    <el-table :data="users" v-loading="loading" stripe>
      <el-table-column prop="userId" label="ID" width="75" />
      <el-table-column label="用户昵称" min-width="150">
        <template #default="{ row }">
          <div class="user-name">{{ row.nickname }}</div>
          <div class="sub-text">{{ row.openidMasked }}</div>
        </template>
      </el-table-column>
      <el-table-column label="账号来源" width="110">
        <template #default="{ row }">
          <el-tag :type="row.wechatLinked ? 'success' : 'warning'" size="small">
            {{ row.wechatLinked ? '微信用户' : '开发体验' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="偏好概览" min-width="230">
        <template #default="{ row }">
          <div class="pref-line">
            <el-tag size="small" effect="light">{{ dietMap[row.dietType] || row.dietType }}</el-tag>
            <el-tag size="small" type="warning" effect="light">{{ spicyLabels[row.spicyLevel] ?? '中辣' }}</el-tag>
            <el-tag size="small" type="info" effect="plain">工作日 {{ row.timeBudgetMin }}m</el-tag>
          </div>
          <div v-if="row.flavorTags?.length" class="sub-text">口味：{{ row.flavorTags.join('、') }}</div>
        </template>
      </el-table-column>
      <el-table-column label="厨房活跃度" width="210">
        <template #default="{ row }">
          <span class="num">设备 {{ row.applianceCount }} · 库存 {{ row.inventoryCount }} · 烹饪 {{ row.mealsCookedCount }} 餐</span>
        </template>
      </el-table-column>
      <el-table-column label="注册时间" width="170">
        <template #default="{ row }">{{ row.createdAt ? row.createdAt.replace('T', ' ').slice(0, 16) : '-' }}</template>
      </el-table-column>
    </el-table>

    <div class="pager">
      <el-pagination v-model:current-page="query.page" :page-size="query.size" :total="total" layout="total, prev, pager, next" @current-change="load" />
    </div>
  </div>
</template>

<style scoped>
.user-name { font-weight: 600; color: #182f26; }
.sub-text { font-size: 12px; color: #6c7f74; margin-top: 2px; }
.pref-line { display: flex; gap: 6px; flex-wrap: wrap; }
.pager { display: flex; justify-content: flex-end; margin-top: 16px; }
</style>
