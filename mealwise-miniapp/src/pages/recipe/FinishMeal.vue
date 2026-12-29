<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { getRecipe, updatePlanStatus } from '@/api/kitchen'
import type { IPlanRecord, IRecipeDetail } from '@/types/kitchen'
import { notify } from '@/utils/request'
import LeftoverFields from '../leftover/LeftoverFields.vue'
import { leftoverDraft } from '../leftover/draft'
import { recordStock, shortages, useRecipePurchase, type MissingFood } from './kitchen'

const props = defineProps<{ plan: IPlanRecord }>()
const emit = defineEmits<{ busy: [value: boolean]; close: []; done: [recorded: boolean] }>()
const recipe = ref<IRecipeDetail>()
const wantsLeftover = ref(false)
const draft = ref(leftoverDraft(props.plan.recipeId))
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const { buying, buy } = useRecipePurchase()
const missing = computed(() => shortages(recipe.value?.ingredients || []))
const deductions = computed(() => recipe.value?.ingredients.filter(item => !item.isOptional)
  .map(item => item.foodName + ' ' + item.quantity + item.unit).join('、'))

async function review() {
  loading.value = true
  error.value = ''
  try {
    recipe.value = await getRecipe(props.plan.recipeId, props.plan.servings)
    if (!draft.value.description) draft.value.description = recipe.value.name
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '库存暂时无法核对'
  } finally {
    loading.value = false
  }
}

function addStock(food: MissingFood) {
  emit('close')
  recordStock(food)
}

async function purchase() {
  emit('busy', true)
  await buy(props.plan.recipeId, props.plan.servings)
  emit('busy', false)
}

async function finish() {
  if (saving.value || loading.value || missing.value.length || !deductions.value) return
  const details = draft.value
  if (wantsLeftover.value && !details.description.trim()) {
    notify('请填写剩菜名称')
    return
  }
  saving.value = true
  emit('busy', true)
  try {
    const leftover = wantsLeftover.value ? {
      description: details.description.trim(), quantityDesc: details.quantityDesc?.trim(),
      storageType: details.storageType, expireDate: details.expireDate,
    } : undefined
    await updatePlanStatus(props.plan.id, 'done', leftover)
    emit('done', !!leftover)
  } catch (reason) {
    notify(reason)
    await review()
  } finally {
    saving.value = false
    emit('busy', false)
  }
}

onMounted(review)
</script>

<template>
  <view>
    <view class="between">
      <text class="heading">完成烹饪</text>
      <button class="close" aria-label="关闭" :disabled="saving || !!buying" @tap="emit('close')"><uni-icons type="closeempty" size="21" color="#496053" /></button>
    </view>
    <view v-if="loading" class="empty caption">正在核对用料…</view>
    <view v-else-if="error" class="empty"><text class="caption">{{ error }}</text><button class="btn small secondary" @tap="review">重新核对</button></view>
    <template v-else-if="recipe">
      <view class="dish">{{ recipe.name }} · {{ plan.servings }} 人份</view>
      <template v-if="missing.length">
        <view class="shortage">还缺 {{ missing.length }} 样食材，补齐库存后再完成。</view>
        <view v-for="item in missing" :key="item.foodId + item.unit" class="between missing-item">
          <text class="flex">{{ item.foodName }} · 缺 {{ item.quantity }} {{ item.unit }}</text>
          <button class="link" :disabled="!!buying" @tap="addStock(item)">补录库存</button>
        </view>
        <button class="btn primary submit" :loading="!!buying" :disabled="!!buying" @tap="purchase">采购缺料</button>
      </template>
      <template v-else-if="deductions">
        <view class="summary">
          <view class="caption">将从库存扣减，优先使用临期食材</view>
          <view class="amount">{{ deductions }}</view>
        </view>
        <button class="between leftover-toggle" :disabled="saving" @tap="wantsLeftover = !wantsLeftover">
          <text>有剩菜，记一份</text>
          <view class="check" :class="{ active: wantsLeftover }"><uni-icons v-if="wantsLeftover" type="checkmarkempty" size="16" color="#fff" /></view>
        </button>
        <LeftoverFields v-if="wantsLeftover" :draft="draft" :disabled="saving" />
        <button class="btn primary submit" :loading="saving" :disabled="saving" @tap="finish">{{ wantsLeftover ? '扣减库存并记录剩菜' : '完成并扣减库存' }}</button>
      </template>
      <view v-else class="shortage">菜谱缺少必需用料，暂时无法扣减库存。</view>
    </template>
  </view>
</template>

<style scoped>
.close { display: flex; align-items: center; justify-content: center; width: 66rpx; height: 66rpx; border-radius: 50%; background: #f1f4ee; }
.dish { margin: 14rpx 0 20rpx; color: #465b4e; overflow-wrap: anywhere; }
.summary, .shortage { padding: 22rpx; background: #ecf5eb; border-radius: 20rpx; }
.amount { color: #165b43; font-weight: 600; margin-top: 8rpx; overflow-wrap: anywhere; }
.leftover-toggle { width: 100%; min-height: 98rpx; margin-top: 10rpx; font-weight: 600; }
.shortage { background: #fff1df; color: #934911; font-size: 26rpx; }
.missing-item { min-height: 90rpx; border-bottom: 1px solid #edf0e9; }
.missing-item .link { padding: 16rpx 0; }
.submit { margin-top: 24rpx; }
</style>
