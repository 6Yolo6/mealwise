<script setup lang="ts">
import { Plus } from '@element-plus/icons-vue'
import AdminList from '@/components/AdminList.vue'
import ImageField from '@/components/ImageField.vue'
import RecordImage from '@/components/RecordImage.vue'
import { useEditor } from '@/composables/useEditor'
import {
  createFoodItem, deleteFoodItem, getFoodItems, updateFoodItem,
  type FoodItem, type FoodItemInput,
} from '@/api/admin'

const categories = ['蔬菜', '肉类', '水产', '调味料', '主食', '奶蛋', '水果', '其他']
const storageFields = [
  { key: 'shelfDays', label: '常温' }, { key: 'fridgeDays', label: '冷藏' }, { key: 'freezeDays', label: '冷冻' },
] as const
const nutrients = [
  { key: 'caloriesPer100g', label: '热量', unit: '千卡' },
  { key: 'proteinPer100g', label: '蛋白质', unit: '克' },
  { key: 'fatPer100g', label: '脂肪', unit: '克' },
  { key: 'carbPer100g', label: '碳水', unit: '克' },
] as const

type FoodDraft = FoodItemInput & { aliases: string[]; unitOptions: string[] }

function emptyFood(): FoodDraft {
  return {
    name: '', category: '', unitDefault: '克', aliases: [], unitOptions: [], imgUrl: null,
    shelfDays: null, fridgeDays: null, freezeDays: null,
    caloriesPer100g: null, proteinPer100g: null, fatPer100g: null, carbPer100g: null,
  }
}

const { list, visible, editingId, form, error, saving, uploading, busy, deleting, open, close, save, remove } = useEditor('食材', emptyFood)

function openEdit(item: FoodItem) {
  open(item.id, {
    name: item.name, aliases: [...(item.aliases || [])], category: item.category,
    unitDefault: item.unitDefault, unitOptions: [...(item.unitOptions || [])], imgUrl: item.imgUrl,
    shelfDays: item.shelfDays, fridgeDays: item.fridgeDays, freezeDays: item.freezeDays,
    caloriesPer100g: item.caloriesPer100g, proteinPer100g: item.proteinPer100g,
    fatPer100g: item.fatPer100g, carbPer100g: item.carbPer100g,
  })
}

function saveFood() {
  void save(() => {
    const draft = form.value
    if (!draft.name.trim()) throw new Error('请填写食材标准名称')
    if (!draft.category) throw new Error('请选择食材分类')
    if (!draft.unitDefault.trim()) throw new Error('请填写默认单位')
    const unitDefault = draft.unitDefault.trim()
    const unitOptions = [...new Set([unitDefault, ...draft.unitOptions])]
    if (unitOptions.length > 16) throw new Error('含默认单位在内，最多可设置 16 个单位')
    const input = { ...draft, unitDefault, unitOptions, name: draft.name.trim() }
    return editingId.value ? updateFoodItem(editingId.value, input) : createFoodItem(input)
  })
}

function shelfLife(item: FoodItem) {
  const values = storageFields.filter(field => item[field.key] != null)
  return values.map(field => field.label + ' ' + item[field.key] + ' 天').join(' · ') || '—'
}

function otherUnits(item: FoodItem) {
  return item.unitOptions?.filter(unit => unit !== item.unitDefault).join('、')
}

function macros(item: FoodItem) {
  return nutrients.slice(1).filter(field => item[field.key] != null)
    .map(field => field.label + ' ' + item[field.key] + 'g').join(' · ')
}
</script>

<template>
  <AdminList ref="list" :fetch-page="getFoodItems" placeholder="搜索食材名称或别名"
    :filter="{ key: 'category', label: '全部分类', options: categories }">
    <template #actions>
      <el-button type="primary" :icon="Plus" :disabled="deleting !== null" @click="open()">新增食材</el-button>
    </template>
    <template #columns>
      <th class="main-cell">食材 / 别名</th>
      <th style="width: 11%">分类</th>
      <th style="width: 14%">默认单位</th>
      <th style="width: 18%">保质期</th>
      <th>每 100 克营养</th>
      <th class="action-cell">操作</th>
    </template>
    <template #row="{ row }">
      <td class="main-cell">
        <div class="record-title">
          <RecordImage v-if="row.imgUrl" :src="row.imgUrl" />
          <div><strong>{{ row.name }}</strong><span v-if="row.aliases?.length" class="detail">{{ row.aliases.join('、') }}</span></div>
        </div>
      </td>
      <td data-label="分类"><span class="category">{{ row.category }}</span><span class="detail">ID {{ row.id }}</span></td>
      <td data-label="默认单位">{{ row.unitDefault }}<span v-if="otherUnits(row)" class="detail">可选 {{ otherUnits(row) }}</span></td>
      <td data-label="保质期">{{ shelfLife(row) }}</td>
      <td data-label="每 100 克">
        <div>{{ row.caloriesPer100g == null ? '—' : row.caloriesPer100g + ' 千卡' }}<span v-if="macros(row)" class="detail">{{ macros(row) }}</span></div>
      </td>
      <td class="action-cell">
        <el-button link type="primary" :disabled="deleting !== null" @click="openEdit(row)">编辑</el-button>
        <el-button link type="danger" :loading="deleting === row.id" :disabled="deleting !== null" @click="remove(row, deleteFoodItem)">删除</el-button>
      </td>
    </template>
  </AdminList>

  <el-dialog v-model="visible" :title="editingId ? '编辑食材' : '新增食材'" class="editor-modal" align-center destroy-on-close
    :before-close="close" :close-on-click-modal="false" :show-close="!busy">
    <el-form label-position="top" :disabled="saving" @submit.prevent>
      <div class="editor-grid">
        <el-form-item label="标准名称" required><el-input v-model="form.name" :maxlength="64" placeholder="如西红柿" /></el-form-item>
        <el-form-item label="食材分类" required>
          <el-select v-model="form.category" placeholder="选择分类">
            <el-option v-for="category in categories" :key="category" :label="category" :value="category" />
          </el-select>
        </el-form-item>
      </div>
      <el-form-item label="别名">
        <el-input-tag v-model="form.aliases" :max="30" :maxlength="64" :delimiter="/[,，、]/" placeholder="输入别名，按回车或逗号分隔" />
      </el-form-item>
      <div class="editor-grid">
        <el-form-item label="默认单位" required><el-input v-model="form.unitDefault" :maxlength="16" placeholder="如克、个" /></el-form-item>
        <el-form-item label="可选单位（自动包含默认单位）">
          <el-input-tag v-model="form.unitOptions" :max="16" :maxlength="16" :delimiter="/[,，、]/" placeholder="回车或逗号分隔" />
        </el-form-item>
      </div>
      <h2 class="editor-section">保质期（天）</h2>
      <div class="editor-grid thirds">
        <el-form-item v-for="field in storageFields" :key="field.key" :label="field.label">
          <el-input-number v-model="form[field.key]" :min="1" :max="2147483647" :precision="0" placeholder="未设置" controls-position="right" />
        </el-form-item>
      </div>
      <h2 class="editor-section">每 100 克营养</h2>
      <div class="editor-grid quarters">
        <el-form-item v-for="field in nutrients" :key="field.key" :label="field.label + '（' + field.unit + '）'">
          <el-input-number v-model="form[field.key]" :min="0" :max="99999.99" :precision="2" placeholder="未设置" controls-position="right" />
        </el-form-item>
      </div>
      <el-form-item label="食材图片"><ImageField v-model="form.imgUrl" v-model:uploading="uploading" /></el-form-item>
    </el-form>
    <template #footer>
      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" />
      <el-button :disabled="busy" @click="close">取消</el-button>
      <el-button type="primary" :loading="saving" :disabled="uploading" @click="saveFood">保存食材</el-button>
    </template>
  </el-dialog>
</template>
