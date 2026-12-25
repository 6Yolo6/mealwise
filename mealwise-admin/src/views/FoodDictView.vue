<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, UploadFilled } from '@element-plus/icons-vue'
import {
  createFoodItem, deleteFoodItem, getFoodItems, updateFoodItem, uploadImage,
  type FoodItem, type FoodItemInput,
} from '@/api/admin'

const categories = ['蔬菜', '肉类', '水产', '奶蛋', '主食', '调味料', '水果', '其他']
const loading = ref(false)
const items = ref<FoodItem[]>([])
const total = ref(0)
const query = reactive({ keyword: '', category: '', page: 1, size: 12 })

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const saving = ref(false)
const uploading = ref(false)
const aliasInput = ref('')
const unitInput = ref('')

const form = reactive<FoodItemInput>({
  name: '',
  aliases: [],
  category: '蔬菜',
  unitDefault: '克',
  unitOptions: ['克'],
  shelfDays: null,
  fridgeDays: 5,
  freezeDays: null,
  caloriesPer100g: 30,
  proteinPer100g: 2,
  fatPer100g: 0.3,
  carbPer100g: 5,
  imgUrl: null,
})

async function load() {
  loading.value = true
  try {
    const res = await getFoodItems(query)
    items.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  Object.assign(form, {
    name: '', aliases: [], category: '蔬菜', unitDefault: '克', unitOptions: ['克', '个'],
    shelfDays: null, fridgeDays: 5, freezeDays: null,
    caloriesPer100g: 30, proteinPer100g: 2, fatPer100g: 0.3, carbPer100g: 5, imgUrl: null,
  })
  dialogVisible.value = true
}

function openEdit(item: FoodItem) {
  editingId.value = item.id
  Object.assign(form, {
    name: item.name,
    aliases: [...(item.aliases || [])],
    category: item.category,
    unitDefault: item.unitDefault,
    unitOptions: [...(item.unitOptions || [item.unitDefault])],
    shelfDays: item.shelfDays,
    fridgeDays: item.fridgeDays,
    freezeDays: item.freezeDays,
    caloriesPer100g: item.caloriesPer100g,
    proteinPer100g: item.proteinPer100g,
    fatPer100g: item.fatPer100g,
    carbPer100g: item.carbPer100g,
    imgUrl: item.imgUrl,
  })
  dialogVisible.value = true
}

function addAlias() {
  const val = aliasInput.value.trim()
  if (val && !(form.aliases || []).includes(val)) {
    form.aliases = [...(form.aliases || []), val]
  }
  aliasInput.value = ''
}

function removeAlias(tag: string) {
  form.aliases = (form.aliases || []).filter(item => item !== tag)
}

function addUnit() {
  const val = unitInput.value.trim()
  if (val && !(form.unitOptions || []).includes(val)) {
    form.unitOptions = [...(form.unitOptions || []), val]
  }
  unitInput.value = ''
}

function removeUnit(unit: string) {
  form.unitOptions = (form.unitOptions || []).filter(item => item !== unit)
}

async function onUpload(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  uploading.value = true
  try {
    const res = await uploadImage(file)
    form.imgUrl = res.url
    ElMessage.success('图片上传成功')
  } finally {
    uploading.value = false
    input.value = ''
  }
}

async function save() {
  if (!form.name.trim()) return ElMessage.warning('请填写食材标准名称')
  saving.value = true
  try {
    if (editingId.value) {
      await updateFoodItem(editingId.value, form)
      ElMessage.success('食材已更新')
    } else {
      await createFoodItem(form)
      ElMessage.success('食材已新增')
    }
    dialogVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function remove(item: FoodItem) {
  await ElMessageBox.confirm(`确定删除食材「${item.name}」吗？`, '删除确认', { type: 'warning' })
  await deleteFoodItem(item.id)
  ElMessage.success('已删除')
  await load()
}

onMounted(load)
</script>

<template>
  <div class="page-card">
    <div class="toolbar">
      <div class="toolbar-left">
        <el-input v-model="query.keyword" placeholder="搜索食材名称或别名" clearable style="width: 240px" @keyup.enter="query.page = 1; load()" />
        <el-select v-model="query.category" placeholder="全部分类" clearable style="width: 140px" @change="query.page = 1; load()">
          <el-option v-for="c in categories" :key="c" :label="c" :value="c" />
        </el-select>
        <el-button type="primary" plain @click="query.page = 1; load()">查询</el-button>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreate">新增食材</el-button>
    </div>

    <el-table :data="items" v-loading="loading" stripe>
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column label="食材" min-width="170">
        <template #default="{ row }">
          <div class="food-cell">
            <img v-if="row.imgUrl" :src="row.imgUrl" class="thumb" />
            <div>
              <div class="food-name">{{ row.name }}</div>
              <div class="aliases-row">
                <el-tag v-for="a in (row.aliases || []).slice(0, 3)" :key="a" size="small" type="info">{{ a }}</el-tag>
              </div>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="category" label="分类" width="90">
        <template #default="{ row }"><el-tag size="small" effect="light">{{ row.category }}</el-tag></template>
      </el-table-column>
      <el-table-column label="默认 / 可选单位" width="160">
        <template #default="{ row }">{{ row.unitDefault }} ({{ (row.unitOptions || []).join('/') }})</template>
      </el-table-column>
      <el-table-column label="保质期 (常温/冷藏/冷冻)" width="180">
        <template #default="{ row }">{{ row.shelfDays ?? '-' }} / {{ row.fridgeDays ?? '-' }} / {{ row.freezeDays ?? '-' }} 天</template>
      </el-table-column>
      <el-table-column label="每 100g 营养 (千卡/蛋/脂/碳)" min-width="200">
        <template #default="{ row }">
          <span class="num">{{ row.caloriesPer100g ?? '-' }} kcal · P{{ row.proteinPer100g ?? '-' }} / F{{ row.fatPer100g ?? '-' }} / C{{ row.carbPer100g ?? '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pager">
      <el-pagination
        v-model:current-page="query.page"
        :page-size="query.size"
        :total="total"
        layout="total, prev, pager, next"
        @current-change="load"
      />
    </div>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑食材词典' : '新增食材'" width="620px">
      <el-form label-width="110px">
        <el-form-item label="标准名称" required><el-input v-model="form.name" placeholder="如：西红柿" /></el-form-item>
        <el-form-item label="食材分类" required>
          <el-select v-model="form.category" style="width: 100%">
            <el-option v-for="c in categories" :key="c" :label="c" :value="c" />
          </el-select>
        </el-form-item>
        <el-form-item label="别名 JSON">
          <div class="tag-editor">
            <el-tag v-for="tag in form.aliases || []" :key="tag" closable @close="removeAlias(tag)">{{ tag }}</el-tag>
            <el-input v-model="aliasInput" size="small" placeholder="输入别名回车添加" style="width: 150px" @keyup.enter="addAlias" />
            <el-button size="small" @click="addAlias">添加</el-button>
          </div>
        </el-form-item>
        <el-form-item label="默认单位" required><el-input v-model="form.unitDefault" style="width: 160px" /></el-form-item>
        <el-form-item label="可选单位">
          <div class="tag-editor">
            <el-tag v-for="u in form.unitOptions || []" :key="u" closable @close="removeUnit(u)">{{ u }}</el-tag>
            <el-input v-model="unitInput" size="small" placeholder="新增单位" style="width: 120px" @keyup.enter="addUnit" />
            <el-button size="small" @click="addUnit">添加</el-button>
          </div>
        </el-form-item>
        <el-form-item label="保质天数">
          <div class="row-3">
            <el-input-number v-model="form.shelfDays" :min="1" placeholder="常温" controls-position="right" />
            <el-input-number v-model="form.fridgeDays" :min="1" placeholder="冷藏" controls-position="right" />
            <el-input-number v-model="form.freezeDays" :min="1" placeholder="冷冻" controls-position="right" />
          </div>
        </el-form-item>
        <el-form-item label="每 100g 营养">
          <div class="row-4">
            <el-input-number v-model="form.caloriesPer100g" :min="0" :precision="1" placeholder="热量" controls-position="right" />
            <el-input-number v-model="form.proteinPer100g" :min="0" :precision="1" placeholder="蛋白" controls-position="right" />
            <el-input-number v-model="form.fatPer100g" :min="0" :precision="1" placeholder="脂肪" controls-position="right" />
            <el-input-number v-model="form.carbPer100g" :min="0" :precision="1" placeholder="碳水" controls-position="right" />
          </div>
        </el-form-item>
        <el-form-item label="示意图">
          <div class="upload-row">
            <img v-if="form.imgUrl" :src="form.imgUrl" class="preview-img" />
            <label class="upload-btn">
              <el-icon><UploadFilled /></el-icon>
              <span>{{ uploading ? '上传中…' : '上传图片到 MinIO' }}</span>
              <input type="file" accept="image/jpeg,image/png,image/webp" hidden @change="onUpload" />
            </label>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.food-cell { display: flex; align-items: center; gap: 10px; }
.thumb { width: 38px; height: 38px; border-radius: 8px; object-fit: cover; border: 1px solid #e4ebe1; }
.food-name { font-weight: 600; }
.aliases-row { display: flex; gap: 4px; flex-wrap: wrap; margin-top: 3px; }
.pager { display: flex; justify-content: flex-end; margin-top: 16px; }
.tag-editor { display: flex; flex-wrap: wrap; gap: 6px; align-items: center; }
.row-3 { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; width: 100%; }
.row-4 { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; width: 100%; }
.upload-row { display: flex; align-items: center; gap: 12px; }
.preview-img { width: 56px; height: 56px; border-radius: 10px; object-fit: cover; border: 1px solid #dfe6dc; }
.upload-btn {
  display: inline-flex; align-items: center; gap: 6px; padding: 8px 14px;
  border-radius: 8px; background: #eaf3ee; color: #145a43; font-size: 13px; font-weight: 600; cursor: pointer;
}
</style>
