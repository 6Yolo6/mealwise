<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown, ArrowUp, Delete, Plus, Rank, UploadFilled } from '@element-plus/icons-vue'
import {
  createRecipe, deleteRecipe, getFoodItems, getRecipeDetail, getRecipes, updateRecipe, uploadImage,
  type FoodItem, type Recipe, type RecipeInput,
} from '@/api/admin'

const loading = ref(false)
const recipes = ref<Recipe[]>([])
const allFoods = ref<FoodItem[]>([])
const total = ref(0)
const query = reactive({ keyword: '', mealType: '', page: 1, size: 10 })

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const saving = ref(false)
const uploading = ref(false)
const dragStepIndex = ref<number | null>(null)
const tagInput = ref('')

const form = reactive<RecipeInput>({
  name: '',
  description: '',
  cuisineType: '中餐',
  mealType: '晚餐',
  cookingTime: 15,
  difficulty: 1,
  servings: 2,
  tags: [],
  applianceRequired: [],
  coverImg: null,
  calorieTotal: 260,
  ingredients: [],
  steps: [],
})

async function load() {
  loading.value = true
  try {
    const res = await getRecipes(query)
    recipes.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

async function loadFoods() {
  const foods: FoodItem[] = []
  let page = 1
  while (true) {
    const result = await getFoodItems({ page, size: 100 })
    foods.push(...result.records)
    if (!result.records.length || foods.length >= result.total) break
    page++
  }
  allFoods.value = foods
}

function openCreate() {
  editingId.value = null
  Object.assign(form, {
    name: '', description: '', cuisineType: '中餐', mealType: '晚餐', cookingTime: 15, difficulty: 1,
    servings: 2, tags: ['快手菜'], applianceRequired: [], coverImg: null, calorieTotal: 240,
    ingredients: allFoods.value.length ? [{ foodId: allFoods.value[0].id, quantity: 1, unit: allFoods.value[0].unitDefault, isOptional: false, note: '' }] : [],
    steps: [{ stepNo: 1, description: '准备并清洗食材。', imgUrl: null, durationSec: 120 }],
  })
  dialogVisible.value = true
}

async function openEdit(recipe: Recipe) {
  const detail = await getRecipeDetail(recipe.id)
  editingId.value = recipe.id
  Object.assign(form, {
    name: detail.name,
    description: detail.description || '',
    cuisineType: detail.cuisineType || '中餐',
    mealType: detail.mealType || '晚餐',
    cookingTime: detail.cookingTime || 15,
    difficulty: detail.difficulty || 1,
    servings: detail.servings || 2,
    tags: [...(detail.tags || [])],
    applianceRequired: [...(detail.applianceRequired || [])],
    coverImg: detail.coverImg,
    calorieTotal: detail.calorieTotal,
    ingredients: detail.ingredients.map(i => ({
      foodId: i.foodId, quantity: Number(i.quantity), unit: i.unit, isOptional: i.isOptional === 1, note: i.note || '',
    })),
    steps: detail.steps.map(s => ({
      stepNo: s.stepNo, description: s.description, imgUrl: s.imgUrl, durationSec: s.durationSec ?? 60,
    })),
  })
  dialogVisible.value = true
}

function foodUnits(foodId: number): string[] {
  const food = allFoods.value.find(f => f.id === foodId)
  if (!food) return ['克', '个']
  return food.unitOptions?.length ? food.unitOptions : [food.unitDefault]
}

function onFoodChange(index: number, foodId: number) {
  const food = allFoods.value.find(f => f.id === foodId)
  if (food) form.ingredients[index].unit = food.unitDefault
}

function addIngredient() {
  const first = allFoods.value[0]
  form.ingredients.push({
    foodId: first ? first.id : 1,
    quantity: 1,
    unit: first ? first.unitDefault : '个',
    isOptional: false,
    note: '',
  })
}

function addStep() {
  form.steps.push({ stepNo: form.steps.length + 1, description: '', imgUrl: null, durationSec: 120 })
}

function renumberSteps() {
  form.steps.forEach((s, idx) => { s.stepNo = idx + 1 })
}

function moveStep(index: number, offset: number) {
  const target = index + offset
  if (target < 0 || target >= form.steps.length) return
  const [moved] = form.steps.splice(index, 1)
  form.steps.splice(target, 0, moved)
  renumberSteps()
}

function onStepDragStart(index: number) {
  dragStepIndex.value = index
}

function onStepDrop(targetIndex: number) {
  if (dragStepIndex.value === null || dragStepIndex.value === targetIndex) return
  const [moved] = form.steps.splice(dragStepIndex.value, 1)
  form.steps.splice(targetIndex, 0, moved)
  dragStepIndex.value = null
  renumberSteps()
}

function addTag() {
  const val = tagInput.value.trim()
  if (val && !form.tags.includes(val)) form.tags.push(val)
  tagInput.value = ''
}

async function onCoverUpload(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  uploading.value = true
  try {
    const res = await uploadImage(file)
    form.coverImg = res.url
    ElMessage.success('封面图上传成功')
  } finally {
    uploading.value = false
    input.value = ''
  }
}

async function save() {
  if (!form.name.trim()) return ElMessage.warning('请填写菜谱名称')
  if (!form.ingredients.length) return ElMessage.warning('请至少添加一项用料')
  if (!form.steps.length || form.steps.some(s => !s.description.trim())) {
    return ElMessage.warning('请填写完整烹饪步骤')
  }
  renumberSteps()
  saving.value = true
  try {
    if (editingId.value) {
      await updateRecipe(editingId.value, form)
      ElMessage.success('菜谱已更新')
    } else {
      await createRecipe(form)
      ElMessage.success('菜谱已创建')
    }
    dialogVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function remove(recipe: Recipe) {
  await ElMessageBox.confirm(`确定删除菜谱「${recipe.name}」吗？`, '删除确认', { type: 'warning' })
  await deleteRecipe(recipe.id)
  ElMessage.success('已删除')
  await load()
}

onMounted(() => {
  void load()
  void loadFoods()
})
</script>

<template>
  <div class="page-card">
    <div class="toolbar">
      <div class="toolbar-left">
        <el-input v-model="query.keyword" placeholder="搜索菜谱名称" clearable style="width: 240px" @keyup.enter="query.page = 1; load()" />
        <el-select v-model="query.mealType" placeholder="全部餐次" clearable style="width: 130px" @change="query.page = 1; load()">
          <el-option v-for="m in ['早餐', '午餐', '晚餐', '点心']" :key="m" :label="m" :value="m" />
        </el-select>
        <el-button type="primary" plain @click="query.page = 1; load()">查询</el-button>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreate">新增菜谱</el-button>
    </div>

    <el-table :data="recipes" v-loading="loading" stripe>
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column label="菜谱" min-width="200">
        <template #default="{ row }">
          <div class="recipe-cell">
            <img v-if="row.coverImg" :src="row.coverImg" class="thumb" />
            <div>
              <div class="recipe-name">{{ row.name }}</div>
              <div class="tags-row">
                <el-tag v-for="t in row.tags || []" :key="t" size="small" type="success" effect="plain">{{ t }}</el-tag>
              </div>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="cuisineType" label="菜系" width="90" />
      <el-table-column prop="mealType" label="餐次" width="90" />
      <el-table-column label="时长 / 份数" width="130">
        <template #default="{ row }">{{ row.cookingTime ?? '-' }} 分钟 · {{ row.servings ?? 2 }} 人份</template>
      </el-table-column>
      <el-table-column label="总热量" width="110">
        <template #default="{ row }"><span class="num">{{ row.calorieTotal ?? '-' }} kcal</span></template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pager">
      <el-pagination v-model:current-page="query.page" :page-size="query.size" :total="total" layout="total, prev, pager, next" @current-change="load" />
    </div>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑菜谱（含用料与步骤）' : '新增菜谱'" width="780px" top="5vh">
      <el-form label-width="96px">
        <div class="grid-2">
          <el-form-item label="菜谱名称" required><el-input v-model="form.name" /></el-form-item>
          <el-form-item label="菜系"><el-input v-model="form.cuisineType" /></el-form-item>
          <el-form-item label="餐次">
            <el-select v-model="form.mealType" style="width: 100%">
              <el-option v-for="m in ['早餐', '午餐', '晚餐', '点心']" :key="m" :label="m" :value="m" />
            </el-select>
          </el-form-item>
          <el-form-item label="总热量(kcal)"><el-input-number v-model="form.calorieTotal" :min="0" style="width: 100%" /></el-form-item>
          <el-form-item label="时长(分钟)"><el-input-number v-model="form.cookingTime" :min="1" :max="600" style="width: 100%" /></el-form-item>
          <el-form-item label="份数 / 难度">
            <div class="grid-2">
              <el-input-number v-model="form.servings" :min="1" :max="20" controls-position="right" />
              <el-input-number v-model="form.difficulty" :min="1" :max="5" controls-position="right" />
            </div>
          </el-form-item>
        </div>
        <el-form-item label="简介"><el-input v-model="form.description" type="textarea" :rows="2" /></el-form-item>
        <el-form-item label="标签">
          <div class="tag-editor">
            <el-tag v-for="t in form.tags" :key="t" closable @close="form.tags = form.tags.filter(x => x !== t)">{{ t }}</el-tag>
            <el-input v-model="tagInput" size="small" placeholder="新增标签" style="width: 130px" @keyup.enter="addTag" />
            <el-button size="small" @click="addTag">添加</el-button>
          </div>
        </el-form-item>
        <el-form-item label="封面图">
          <div class="upload-row">
            <img v-if="form.coverImg" :src="form.coverImg" class="preview-img" />
            <label class="upload-btn">
              <el-icon><UploadFilled /></el-icon>
              <span>{{ uploading ? '上传中…' : '上传菜谱封面' }}</span>
              <input type="file" accept="image/jpeg,image/png,image/webp" hidden @change="onCoverUpload" />
            </label>
          </div>
        </el-form-item>

        <el-divider content-position="left">用料明细</el-divider>
        <div v-for="(ing, idx) in form.ingredients" :key="idx" class="ing-row">
          <el-select v-model="ing.foodId" filterable placeholder="选择食材" style="width: 180px" @change="(val: number) => onFoodChange(idx, val)">
            <el-option v-for="f in allFoods" :key="f.id" :label="f.name" :value="f.id" />
          </el-select>
          <el-input-number v-model="ing.quantity" :min="0.1" :precision="1" controls-position="right" style="width: 110px" />
          <el-select v-model="ing.unit" style="width: 96px">
            <el-option v-for="u in foodUnits(ing.foodId)" :key="u" :label="u" :value="u" />
          </el-select>
          <el-checkbox v-model="ing.isOptional">可选</el-checkbox>
          <el-input v-model="ing.note" placeholder="备注（如切丝）" style="flex: 1" />
          <el-button type="danger" link :icon="Delete" @click="form.ingredients.splice(idx, 1)" />
        </div>
        <el-button size="small" plain :icon="Plus" @click="addIngredient">添加用料</el-button>

        <el-divider content-position="left">烹饪步骤（支持拖拽卡片调整顺序）</el-divider>
        <div
          v-for="(step, idx) in form.steps"
          :key="idx"
          class="step-card"
          draggable="true"
          @dragstart="onStepDragStart(idx)"
          @dragover.prevent
          @drop="onStepDrop(idx)"
        >
          <div class="step-handle">
            <el-icon><Rank /></el-icon>
            <span class="step-badge">第 {{ idx + 1 }} 步</span>
          </div>
          <el-input v-model="step.description" type="textarea" :rows="2" placeholder="描述该步骤操作要点" style="flex: 1" />
          <div class="step-ops">
            <el-input-number v-model="step.durationSec" :min="0" :step="30" controls-position="right" style="width: 108px" />
            <span class="sec-label">秒</span>
            <el-button size="small" circle :icon="ArrowUp" :disabled="idx === 0" @click="moveStep(idx, -1)" />
            <el-button size="small" circle :icon="ArrowDown" :disabled="idx === form.steps.length - 1" @click="moveStep(idx, 1)" />
            <el-button size="small" circle type="danger" plain :icon="Delete" @click="form.steps.splice(idx, 1); renumberSteps()" />
          </div>
        </div>
        <el-button size="small" plain :icon="Plus" @click="addStep">添加步骤</el-button>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存菜谱</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.recipe-cell { display: flex; align-items: center; gap: 10px; }
.thumb { width: 52px; height: 38px; border-radius: 8px; object-fit: cover; border: 1px solid #e4ebe1; }
.recipe-name { font-weight: 600; }
.tags-row { display: flex; gap: 4px; flex-wrap: wrap; margin-top: 3px; }
.pager { display: flex; justify-content: flex-end; margin-top: 16px; }
.grid-2 { display: grid; grid-template-columns: repeat(2, 1fr); gap: 8px 16px; }
.tag-editor { display: flex; flex-wrap: wrap; gap: 6px; align-items: center; }
.upload-row { display: flex; align-items: center; gap: 12px; }
.preview-img { width: 88px; height: 56px; border-radius: 10px; object-fit: cover; border: 1px solid #dfe6dc; }
.upload-btn {
  display: inline-flex; align-items: center; gap: 6px; padding: 8px 14px;
  border-radius: 8px; background: #eaf3ee; color: #145a43; font-size: 13px; font-weight: 600; cursor: pointer;
}
.ing-row { display: flex; align-items: center; gap: 8px; margin-bottom: 10px; }
.step-card {
  display: flex; align-items: center; gap: 10px; padding: 10px 12px; margin-bottom: 10px;
  border-radius: 10px; background: #f8faf6; border: 1px dashed #c8d7cb; cursor: grab;
}
.step-handle { display: flex; align-items: center; gap: 6px; color: #145a43; font-weight: 600; white-space: nowrap; }
.step-badge { font-size: 13px; }
.step-ops { display: flex; align-items: center; gap: 6px; }
.sec-label { font-size: 12px; color: #6c7f74; }
</style>
