<script setup lang="ts">
import { computed, nextTick, onMounted, ref, shallowRef } from 'vue'
import { ElMessage } from 'element-plus/es/components/index'
import { ArrowDown, ArrowUp, Delete, Plus, Rank } from '@element-plus/icons-vue'
import AdminList from '@/components/AdminList.vue'
import ImageField from '@/components/ImageField.vue'
import IngredientPicker from '@/components/IngredientPicker.vue'
import RecordImage from '@/components/RecordImage.vue'
import { useEditor } from '@/composables/useEditor'
import { requestError } from '@/api/http'
import {
  createRecipe, deleteRecipe, getFoodItems, getRecipeDetail, getRecipes, updateRecipe,
  type FoodItem, type RecipeInput,
} from '@/api/admin'

const mealNames: Record<string, string> = { breakfast: '早餐', lunch: '午餐', dinner: '晚餐', snack: '点心' }
const meals = Object.values(mealNames)
const allFoods = shallowRef<FoodItem[]>([])
const foodsById = computed(() => new Map(allFoods.value.map(food => [food.id, food])))
const foodsLoading = ref(false)
const foodsError = ref('')
const detailLoading = ref<number | null>(null)
const draggedStep = ref<number | null>(null)
const ingredientsSection = ref<HTMLElement>()
const stepsSection = ref<HTMLElement>()

type Ingredient = RecipeInput['ingredients'][number]
type IngredientDraft = Omit<Ingredient, 'foodId' | 'quantity'> & { foodId?: number; quantity: number | null }
type RecipeDraft = Omit<RecipeInput, 'ingredients'> & { ingredients: IngredientDraft[] }

function emptyIngredient(): IngredientDraft {
  return { foodId: undefined, quantity: null, unit: '', isOptional: false, note: '', substituteIds: [] }
}

function emptyStep(stepNo: number) {
  return { stepNo, description: '', imgUrl: null, durationSec: null }
}

function emptyRecipe(): RecipeDraft {
  return {
    name: '', description: '', cuisineType: '中餐', mealType: null,
    cookingTime: 15, difficulty: 1, servings: 2, tags: [], applianceRequired: [],
    coverImg: null, calorieTotal: null, ingredients: [emptyIngredient()], steps: [emptyStep(1)],
  }
}

const { list, visible, editingId, form, error, saving, uploading, busy, deleting, open, close, save, remove } = useEditor('菜谱', emptyRecipe)
const listBusy = computed(() => deleting.value !== null || detailLoading.value !== null)

function mealName(value: string | null) {
  return value ? mealNames[value] || value : '—'
}

async function loadFoods() {
  if (foodsLoading.value) return
  foodsLoading.value = true
  foodsError.value = ''
  try {
    const foods: FoodItem[] = []
    let page = 1
    while (true) {
      const result = await getFoodItems({ page, size: 100 })
      foods.push(...result.records)
      if (!result.records.length || foods.length >= result.total) break
      page++
    }
    allFoods.value = foods
  } catch (reason) {
    foodsError.value = requestError(reason)
  } finally {
    foodsLoading.value = false
  }
}

async function openEdit(id: number) {
  if (listBusy.value) return
  detailLoading.value = id
  try {
    const detail = await getRecipeDetail(id)
    open(id, {
      name: detail.name, description: detail.description, cuisineType: detail.cuisineType, mealType: detail.mealType,
      cookingTime: detail.cookingTime ?? 20, difficulty: detail.difficulty ?? 1, servings: detail.servings ?? 1,
      tags: detail.tags || [], applianceRequired: detail.applianceRequired || [],
      coverImg: detail.coverImg, calorieTotal: detail.calorieTotal,
      ingredients: detail.ingredients.map(item => ({
        foodId: item.foodId, quantity: Number(item.quantity), unit: item.unit, isOptional: item.isOptional === 1,
        substituteIds: item.substituteIds || [], note: item.note,
      })),
      steps: detail.steps.map(step => ({
        stepNo: step.stepNo, description: step.description, imgUrl: step.imgUrl, durationSec: step.durationSec,
      })),
    })
  } catch (reason) {
    ElMessage.error(requestError(reason))
  } finally {
    detailLoading.value = null
  }
}

function foodUnits(id?: number) {
  const food = id && foodsById.value.get(id)
  return food ? [...new Set([food.unitDefault, ...(food.unitOptions || [])])] : []
}

function changeFood(ingredient: IngredientDraft, id?: number) {
  if (ingredient.foodId === id) return
  ingredient.foodId = id
  ingredient.unit = foodUnits(id)[0] || ''
  ingredient.substituteIds = []
}

function addIngredient() {
  form.value.ingredients.push(emptyIngredient())
  void nextTick(() => ingredientsSection.value?.lastElementChild?.querySelector('input')?.focus())
}

function addStep() {
  form.value.steps.push(emptyStep(form.value.steps.length + 1))
  void nextTick(() => stepsSection.value?.lastElementChild?.querySelector('textarea')?.focus())
}

function moveStep(index: number | null, target: number) {
  draggedStep.value = null
  const steps = form.value.steps
  if (index === null || index === target || target < 0 || target >= steps.length) return
  const [moved] = steps.splice(index, 1)
  steps.splice(target, 0, moved)
}

function validateIngredient(item: IngredientDraft, index: number): Ingredient {
  const { foodId, quantity } = item
  if (!foodId || !item.unit) throw new Error('请选择第 ' + (index + 1) + ' 项用料的食材和单位')
  if (!quantity || quantity < 0.01) throw new Error('请填写第 ' + (index + 1) + ' 项用料的数量')
  return { ...item, foodId, quantity }
}

function saveRecipe() {
  void save(() => {
    const draft = form.value
    if (!draft.name.trim()) throw new Error('请填写菜谱名称')
    if (!draft.cookingTime || !draft.servings || !draft.difficulty) throw new Error('请填写时长、份数和难度')
    if (!draft.ingredients.length) throw new Error('请至少添加一项用料')
    const ingredients = draft.ingredients.map(validateIngredient)
    if (!draft.steps.length || draft.steps.some(step => !step.description.trim())) throw new Error('请填写完整烹饪步骤')
    const steps = draft.steps.map((step, index) => ({ ...step, stepNo: index + 1, description: step.description.trim() }))
    const input = { ...draft, name: draft.name.trim(), ingredients, steps }
    return editingId.value ? updateRecipe(editingId.value, input) : createRecipe(input)
  })
}

onMounted(loadFoods)
</script>

<template>
  <AdminList ref="list" :fetch-page="getRecipes" placeholder="搜索菜谱名称" :keyword-limit="128"
    :filter="{ key: 'mealType', label: '全部餐次', options: meals }">
    <template #actions>
      <el-button type="primary" :icon="Plus" :disabled="listBusy" @click="open()">新增菜谱</el-button>
    </template>
    <template #columns>
      <th class="main-cell">菜谱 / 标签</th>
      <th style="width: 15%">菜系与餐次</th>
      <th>时长与份数</th>
      <th>所需设备</th>
      <th>总热量</th>
      <th class="action-cell">操作</th>
    </template>
    <template #row="{ row }">
      <td class="main-cell">
        <div class="record-title">
          <RecordImage v-if="row.coverImg" :src="row.coverImg" />
          <div><strong>{{ row.name }}</strong><span class="detail">ID {{ row.id }}{{ row.tags?.length ? ' · ' + row.tags.join('、') : '' }}</span></div>
        </div>
      </td>
      <td data-label="菜系与餐次">{{ row.cuisineType || '—' }}<span class="detail">{{ mealName(row.mealType) }}</span></td>
      <td data-label="时长与份数">
        {{ row.cookingTime == null ? '—' : row.cookingTime + ' 分钟' }}
        <span class="detail">{{ row.servings == null ? '—' : row.servings + ' 人份' }} · 难度 {{ row.difficulty ?? '—' }}</span>
      </td>
      <td data-label="所需设备">{{ row.applianceRequired?.join('、') || '—' }}</td>
      <td data-label="总热量">{{ row.calorieTotal == null ? '—' : row.calorieTotal + ' 千卡' }}</td>
      <td class="action-cell">
        <el-button link type="primary" :loading="detailLoading === row.id" :disabled="listBusy" @click="openEdit(row.id)">编辑</el-button>
        <el-button link type="danger" :loading="deleting === row.id" :disabled="listBusy" @click="remove(row, deleteRecipe)">删除</el-button>
      </td>
    </template>
  </AdminList>

  <el-dialog v-model="visible" :title="editingId ? '编辑菜谱' : '新增菜谱'" class="editor-modal" style="--editor-width: 830px"
    align-center destroy-on-close :before-close="close" :close-on-click-modal="false" :show-close="!busy">
    <el-form label-position="top" :disabled="saving" @submit.prevent>
      <div class="editor-grid thirds">
        <el-form-item label="菜谱名称" required><el-input v-model="form.name" :maxlength="128" /></el-form-item>
        <el-form-item label="菜系"><el-input v-model="form.cuisineType" :maxlength="32" /></el-form-item>
        <el-form-item label="餐次">
          <el-select :model-value="form.mealType ? mealName(form.mealType) : null" clearable placeholder="不限餐次"
            :value-on-clear="null" @update:model-value="form.mealType = $event">
            <el-option v-for="meal in meals" :key="meal" :label="meal" :value="meal" />
          </el-select>
        </el-form-item>
      </div>
      <div class="editor-grid quarters">
        <el-form-item label="时长（分钟）" required><el-input-number v-model="form.cookingTime" :min="1" :max="600" :precision="0" controls-position="right" /></el-form-item>
        <el-form-item label="份数（人）" required><el-input-number v-model="form.servings" :min="1" :max="20" :precision="0" controls-position="right" /></el-form-item>
        <el-form-item label="难度（1–5）" required><el-input-number v-model="form.difficulty" :min="1" :max="5" :precision="0" controls-position="right" /></el-form-item>
        <el-form-item label="总热量（千卡）"><el-input-number v-model="form.calorieTotal" :min="0" :max="999999.99" :precision="2" placeholder="未设置" controls-position="right" /></el-form-item>
      </div>
      <el-form-item label="简介"><el-input v-model="form.description" type="textarea" :rows="2" :maxlength="512" /></el-form-item>
      <div class="editor-grid">
        <el-form-item label="标签"><el-input-tag v-model="form.tags" :max="20" :maxlength="32" :delimiter="/[,，、]/" placeholder="回车或逗号分隔" /></el-form-item>
        <el-form-item label="所需设备"><el-input-tag v-model="form.applianceRequired" :max="10" :maxlength="64" :delimiter="/[,，、]/" placeholder="如烤箱、电饭锅" /></el-form-item>
      </div>
      <el-form-item label="封面图"><ImageField v-model="form.coverImg" v-model:uploading="uploading" /></el-form-item>

      <h2 class="editor-section">用料明细</h2>
      <el-alert v-if="foodsError" title="食材词典加载失败" type="error" :closable="false">
        {{ foodsError }} <el-button link type="primary" @click="loadFoods">重新加载</el-button>
      </el-alert>
      <div ref="ingredientsSection">
        <div v-for="(item, index) in form.ingredients" :key="index" class="ingredient-row">
          <IngredientPicker :model-value="item.foodId" :foods="allFoods" :loading="foodsLoading" @update:model-value="changeFood(item, $event)" />
          <el-input-number v-model="item.quantity" aria-label="用料数量" :min="0.01" :max="99999999.99" :precision="2" placeholder="数量" controls-position="right" />
          <el-select v-model="item.unit" :disabled="!item.foodId" aria-label="用料单位" placeholder="单位">
            <el-option v-for="unit in foodUnits(item.foodId)" :key="unit" :label="unit" :value="unit" />
          </el-select>
          <el-input v-model="item.note" class="ingredient-note" aria-label="用料备注" placeholder="备注，如切丝" :maxlength="128" />
          <el-checkbox v-model="item.isOptional">可选</el-checkbox>
          <el-button text type="danger" :icon="Delete" aria-label="删除用料" title="删除用料" @click="form.ingredients.splice(index, 1)" />
        </div>
      </div>
      <el-button plain :icon="Plus" :disabled="form.ingredients.length >= 50" @click="addIngredient">添加用料</el-button>

      <h2 class="editor-section">烹饪步骤</h2>
      <div ref="stepsSection">
        <div v-for="(step, index) in form.steps" :key="index" class="step-row" @dragover.prevent @drop.prevent="moveStep(draggedStep, index)">
          <div class="step-handle" title="拖动调整顺序" draggable="true" @dragstart="draggedStep = index" @dragend="draggedStep = null">
            <el-icon><Rank /></el-icon> 第 {{ index + 1 }} 步
          </div>
          <el-input v-model="step.description" type="textarea" :rows="2" :maxlength="1024" placeholder="描述操作要点" />
          <div class="step-ops">
            <el-input-number v-model="step.durationSec" :min="0" :max="36000" :step="30" :precision="0" aria-label="步骤计时秒数" placeholder="计时" controls-position="right" />
            <span>秒</span>
            <el-button text :icon="ArrowUp" :disabled="!index" aria-label="上移步骤" title="上移步骤" @click="moveStep(index, index - 1)" />
            <el-button text :icon="ArrowDown" :disabled="index === form.steps.length - 1" aria-label="下移步骤" title="下移步骤" @click="moveStep(index, index + 1)" />
            <el-button text type="danger" :icon="Delete" aria-label="删除步骤" title="删除步骤" @click="form.steps.splice(index, 1)" />
          </div>
        </div>
      </div>
      <el-button plain :icon="Plus" :disabled="form.steps.length >= 50" @click="addStep">添加步骤</el-button>
    </el-form>
    <template #footer>
      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" />
      <el-button :disabled="busy" @click="close">取消</el-button>
      <el-button type="primary" :loading="saving" :disabled="uploading" @click="saveRecipe">保存菜谱</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.ingredient-row, .step-row { display: grid; gap: 10px; align-items: center; margin: 0 0 12px; }
.ingredient-row { grid-template-columns: 1.15fr 130px 100px 1fr auto 34px; }
.ingredient-row > *, .step-row > * { min-width: 0; }
.ingredient-row .el-button, .step-ops .el-button { width: 34px; margin: 0; padding: 0; }
.step-row { grid-template-columns: auto minmax(0, 1fr) auto; padding: 12px; border-radius: 9px; background: var(--wash); }
.step-handle, .step-ops { display: flex; align-items: center; gap: 6px; }
.step-handle { color: var(--green); font-weight: 600; cursor: grab; user-select: none; }
.step-ops .el-input-number { width: 110px; }
@media (max-width: 760px) {
  .ingredient-row { grid-template-columns: 1fr minmax(90px, .65fr) minmax(72px, .45fr); gap: 8px; padding-bottom: 12px; border-bottom: 1px solid var(--line); }
  .ingredient-row .el-button { justify-self: end; }
  .step-row { grid-template-columns: minmax(0, 1fr); }
  .step-ops { gap: 3px; }
  .step-ops span { margin-right: auto; }
}
@media (max-width: 480px) {
  .ingredient-row { grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) 34px; }
  .ingredient-row .el-button { grid-area: 1 / 3; }
  .ingredient-row > :first-child { grid-column: 1 / 3; }
  .ingredient-row .el-checkbox { grid-area: 3 / 1; }
  .ingredient-row .ingredient-note { grid-area: 3 / 2 / 4 / -1; }
  .ingredient-row > .el-select:nth-child(3) { grid-column: 2 / -1; }
}
</style>
