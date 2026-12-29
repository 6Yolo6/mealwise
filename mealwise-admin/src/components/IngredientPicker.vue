<script setup lang="ts">
import { computed, ref } from 'vue'
import type { FoodItem } from '@/api/admin'

const props = defineProps<{ foods: FoodItem[]; loading: boolean }>()
const foodId = defineModel<number>()
const expanded = ref(false)
const keyword = ref('')
const choices = computed(() => {
  if (!expanded.value) return props.foods.filter(food => food.id === foodId.value)
  if (!keyword.value) return props.foods
  return props.foods.filter(food => [food.name, ...(food.aliases || [])].some(name => name.toLowerCase().includes(keyword.value)))
})

function filter(value: string) {
  keyword.value = value.trim().toLowerCase()
}

function toggle(open: boolean) {
  expanded.value = open
  keyword.value = ''
}
</script>

<template>
  <el-select v-model="foodId" filterable aria-label="选择食材" placeholder="食材名称或别名" :loading="loading"
    :filter-method="filter" @visible-change="toggle">
    <el-option v-for="food in choices" :key="food.id" :label="food.name" :value="food.id" />
  </el-select>
</template>
