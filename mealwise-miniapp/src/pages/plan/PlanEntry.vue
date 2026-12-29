<script setup lang="ts">
import { ref } from 'vue'
import { createPlan, mealLabels, plusDays, recipeCover } from '@/api/kitchen'
import PurchaseSheet from '@/components/PurchaseSheet.vue'
import type { IPlanRecord, IRecipe, MealSlot } from '@/types/kitchen'
import { today } from '@/utils/food'
import { notify } from '@/utils/request'
import RecipePicker from '../recipe/RecipePicker.vue'
import { mealSlot, mealSlots } from '../recipe/kitchen'

const props = defineProps<{ recipe?: IRecipe; date?: string; slot?: MealSlot; servings?: number }>()
const emit = defineEmits<{ close: []; saved: [plan: IPlanRecord] }>()
const choice = ref(props.recipe)
const date = ref(props.date || today())
const slot = ref(props.slot || mealSlot(props.recipe?.mealType))
const servings = ref(props.servings || props.recipe?.servings || 1)
const saving = ref(false)

function select(recipe: IRecipe) {
  choice.value = recipe
  slot.value = mealSlot(recipe.mealType)
  servings.value = recipe.servings || 1
}

async function save() {
  if (!choice.value || saving.value) return
  saving.value = true
  try {
    const plan = await createPlan({
      recipeId: choice.value.id, planDate: date.value, mealSlot: slot.value, servings: servings.value, reuseExisting: true,
    })
    emit('saved', plan)
    const day = date.value === today() ? '今天' : date.value.slice(5).replace('-', '/')
    uni.showToast({ title: `已安排${day}${mealLabels[slot.value]}`, icon: 'none' })
  } catch (reason) {
    notify(reason)
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <PurchaseSheet :title="choice ? '加入餐单' : '选一道菜'" :busy="saving" @close="emit('close')">
    <RecipePicker v-if="!choice" @select="select" />
    <template v-else>
      <view class="row chosen">
        <image class="thumb" :src="recipeCover(choice.id, choice.coverImg)" mode="aspectFill" />
        <text class="flex name">{{ choice.name }}</text>
        <button v-if="!recipe" class="link" :disabled="saving" @tap="choice = undefined">换一道</button>
      </view>
      <view class="between field">
        <text>用餐日期</text>
        <picker mode="date" :value="date" :disabled="saving" :end="plusDays(today(), 365)" @change="date = $event.detail.value">
          <view class="row date link"><text>{{ date === today() ? '今天 · ' : '' }}{{ date }}</text><uni-icons type="calendar" size="19" color="#165b43" /></view>
        </picker>
      </view>
      <view class="row slots">
        <button v-for="item in mealSlots" :key="item" class="pill" :class="{ active: item === slot }" :disabled="saving" @tap="slot = item">{{ mealLabels[item] }}</button>
      </view>
      <view class="between field">
        <text>用餐人数</text>
        <view class="row portions">
          <button aria-label="减少一人份" :disabled="saving || servings <= 1" @tap="servings--">−</button>
          <text>{{ servings }} 人份</text>
          <button aria-label="增加一人份" :disabled="saving || servings >= 20" @tap="servings++">+</button>
        </view>
      </view>
      <button class="btn primary submit" :disabled="saving" :loading="saving" @tap="save">确认加入餐单</button>
    </template>
  </PurchaseSheet>
</template>

<style scoped>
.chosen { gap: 18rpx; background: #f3f5ef; border-radius: 20rpx; padding: 14rpx 20rpx 14rpx 14rpx; }
.thumb { width: 98rpx; height: 82rpx; border-radius: 14rpx; }
.name { font-weight: 600; overflow-wrap: anywhere; }
.field { min-height: 108rpx; }
.date { min-height: 80rpx; gap: 12rpx; }
.slots { gap: 12rpx; margin: 0 0 16rpx; }
.slots .pill { margin: 0; padding: 16rpx 0; flex: 1; }
.portions { gap: 20rpx; }
.portions button { width: 68rpx; line-height: 68rpx; color: #165b43; font-size: 36rpx; background: #eaf3ec; border-radius: 18rpx; }
.submit { margin-top: 18rpx; }
</style>
