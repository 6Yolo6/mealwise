<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { getPreference, updatePreference } from '@/api/user'
import FoodPicker from '@/components/FoodPicker.vue'
import type { IFoodItem } from '@/types'
import type { IPreferenceInput } from '@/types/user'
import { notify } from '@/utils/request'

type FoodSelection = 'allergyIds' | 'dislikeIds'
type BudgetKey = 'timeBudgetMin' | 'timeBudgetWeekend'
const diets = [
  { value: 'normal', name: '均衡饮食' }, { value: 'vegetarian', name: '蛋奶素' },
  { value: 'vegan', name: '纯素' }, { value: 'halal', name: '清真' },
] as const
const spice = ['不辣', '微辣', '中辣', '重辣']
const tags = ['清淡', '酸甜', '鲜香', '麻辣', '咸香', '下饭', '快手菜', '汤羹']
const picks = [
  { key: 'allergyIds', title: '过敏食材', hint: '推荐将避开含这些食材的菜谱' },
  { key: 'dislikeIds', title: '不喜欢吃', hint: '推荐将避开以这些食材为必需用料的菜谱' },
] as const
const budgets = [{ key: 'timeBudgetMin', label: '工作日' }, { key: 'timeBudgetWeekend', label: '周末' }] as const
const form = ref<IPreferenceInput>()
const names = ref<Record<number, string>>({})
const flavors = computed(() => Array.from(new Set([...tags, ...form.value?.flavorTags ?? []])))
const choosing = ref<FoodSelection>()
const saving = ref(false)
const error = ref('')
const saveError = ref('')

async function load() {
  error.value = ''
  try {
    const { userId, foodNames, ...preferences } = await getPreference()
    names.value = foodNames
    form.value = preferences
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '偏好加载失败'
  }
}

function setSpice(event: { detail: { value: number } }) {
  if (form.value) form.value.spicyLevel = event.detail.value
}

function toggleTag(tag: string) {
  const current = form.value
  if (!current) return
  if (!current.flavorTags.includes(tag) && current.flavorTags.length >= 20) return notify('最多选择 20 个口味')
  current.flavorTags = current.flavorTags.includes(tag)
    ? current.flavorTags.filter(item => item !== tag) : [...current.flavorTags, tag]
}

function changeTime(key: BudgetKey, amount: number) {
  if (form.value) form.value[key] = Math.max(1, Math.min(1440, form.value[key] + amount))
  saveError.value = ''
}

function setTime(key: BudgetKey, event: Event) {
  if (!form.value) return
  const minutes = Number((event as CustomEvent<{ value: string }>).detail.value)
  form.value[key] = Number.isInteger(minutes) ? minutes : 0
  saveError.value = ''
}

function choose(food: IFoodItem) {
  if (!form.value || !choosing.value) return
  const ids = form.value[choosing.value]
  if (ids.includes(food.id)) return notify('这项食材已选中')
  if (ids.length >= 100) return notify('每组最多选择 100 项食材')
  names.value[food.id] = food.name
  ids.push(food.id)
  choosing.value = undefined
}

function remove(key: FoodSelection, id: number) {
  if (form.value) form.value[key] = form.value[key].filter(item => item !== id)
}

async function save() {
  if (!form.value || saving.value) return
  const current = form.value
  if (budgets.some(budget => current[budget.key] < 1 || current[budget.key] > 1440)) {
    saveError.value = '做饭时间需填写 1 至 1440 分钟'
    return
  }
  saveError.value = ''
  saving.value = true
  try {
    await updatePreference(form.value)
    uni.showToast({ title: '偏好已保存' })
    if (getCurrentPages().length > 1) uni.navigateBack()
    else uni.switchTab({ url: '/pages/profile/index' })
  } catch (reason) {
    saveError.value = reason instanceof Error ? reason.message : '保存失败，请重试'
  } finally {
    saving.value = false
  }
}

onLoad(load)
</script>

<template>
  <view class="screen has-dock stack">
    <view v-if="error" class="empty card"><text class="caption">{{ error }}</text><button class="btn secondary" @tap="load">重新加载</button></view>
    <view v-else-if="!form" class="empty caption">正在加载偏好…</view>
    <template v-else>
      <view class="card">
        <view class="heading">平时怎么吃？</view>
        <view class="choices">
          <button v-for="diet in diets" :key="diet.value" class="chip diet" :class="{ chosen: form.dietType === diet.value }" @tap="form.dietType = diet.value">{{ diet.name }}</button>
        </view>
        <view class="between spice-title"><text>能吃多辣</text><text class="spice-value">{{ spice[form.spicyLevel] }}</text></view>
        <slider class="scale" :min="0" :max="3" :step="1" :value="form.spicyLevel" :block-size="20" block-color="#155b42" activeColor="#e9b948" backgroundColor="#edf0e6" @change="setSpice" />
        <view class="between scale-labels">
          <button v-for="(level, index) in spice" :key="level" :class="{ selected: form.spicyLevel === index }" @tap="form.spicyLevel = index">{{ level }}</button>
        </view>
      </view>
      <view class="card">
        <view class="row section-title"><text class="heading">常吃的口味</text><text class="caption">可多选</text></view>
        <view class="choices">
          <button v-for="tag in flavors" :key="tag" class="chip" :class="{ chosen: form.flavorTags.includes(tag) }" @tap="toggleTag(tag)">{{ tag }}</button>
        </view>
      </view>
      <view class="card">
        <view v-for="pick in picks" :key="pick.key" class="pick">
          <view class="between">
            <text class="heading">{{ pick.title }}</text>
            <button class="row add" :aria-label="'添加' + pick.title" @tap="choosing = pick.key"><uni-icons type="plusempty" size="15" color="#185c40" />添加</button>
          </view>
          <view class="caption">{{ pick.hint }}</view>
          <view v-if="form[pick.key].length" class="choices">
            <button v-for="id in form[pick.key]" :key="id" class="row chip ingredient" :aria-label="'移除' + names[id]" @tap="remove(pick.key, id)">
              {{ names[id] || '已下架食材' }}<uni-icons type="closeempty" size="14" color="#824d27" />
            </button>
          </view>
        </view>
      </view>
      <view class="card">
        <view class="heading">留给做饭的时间</view>
        <view v-for="budget in budgets" :key="budget.key" class="between budget">
          <text>{{ budget.label }}</text>
          <view class="row stepper">
            <button :disabled="form[budget.key] <= 1" :aria-label="budget.label + '减少五分钟'" @tap="changeTime(budget.key, -5)">−</button>
            <input type="number" :maxlength="4" :value="form[budget.key] || ''" :disabled="saving" :aria-label="budget.label + '分钟数'" @input="setTime(budget.key, $event)" />
            <text>分钟</text>
            <button :disabled="form[budget.key] >= 1440" :aria-label="budget.label + '增加五分钟'" @tap="changeTime(budget.key, 5)">+</button>
          </view>
        </view>
      </view>
      <view class="dock">
        <view v-if="saveError" class="save-error">{{ saveError }}</view>
        <view class="actions"><button class="btn primary" :disabled="saving" :loading="saving" @tap="save">保存偏好</button></view>
      </view>
      <FoodPicker v-if="choosing" @select="choose" @close="choosing = undefined" />
    </template>
  </view>
</template>

<style scoped>
.section-title { gap: 16rpx; }
.choices { display: flex; gap: 16rpx 12rpx; flex-wrap: wrap; margin-top: 24rpx; }
.chip { min-width: calc((100% - 36rpx) / 4); border-radius: 20rpx; padding: 17rpx 12rpx; background: #f2f4ed; font-size: 25rpx; color: #4e6053; }
.diet { flex: 1; padding-left: 2rpx; padding-right: 2rpx; }
.chosen { background: #18573f; color: #fff; font-weight: 600; }
.spice-title { margin-top: 34rpx; font-weight: 600; }
.spice-value { padding: 6rpx 18rpx; font-size: 24rpx; border-radius: 15rpx; color: #82581d; background: #fff3ba; }
.scale { margin: 24rpx 22rpx 8rpx; }
.scale-labels { color: #68796e; font-size: 25rpx; }
.scale-labels button { padding: 8rpx 0; }
.selected { color: #165239; font-weight: 700; }
.pick + .pick { margin-top: 30rpx; border-top: 1px solid #eef0e7; padding-top: 24rpx; }
.pick .caption { margin-top: 4rpx; font-size: 24rpx; }
.add { color: #185c40; gap: 8rpx; font-weight: 600; padding: 12rpx 18rpx; font-size: 26rpx; border-radius: 18rpx; background: #eaf2df; }
.ingredient { padding: 12rpx 18rpx; gap: 12rpx; background: #fff5df; color: #75401d; word-break: break-all; }
.budget { margin-top: 26rpx; }
.stepper input { width: 106rpx; text-align: center; font-weight: 600; font-size: 29rpx; }
.stepper text { margin-right: 18rpx; font-size: 25rpx; color: #5e7066; }
.save-error { text-align: center; font-size: 25rpx; margin-bottom: 12rpx; color: #b44130; }
.stepper button { font-size: 36rpx; width: 66rpx; line-height: 66rpx; border-radius: 18rpx; background: #edf3e6; color: #185c40; }
</style>
