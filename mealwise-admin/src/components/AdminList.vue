<script setup lang="ts" generic="Row extends { id: number } | { userId: number }">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import { useRoute } from 'vue-router'
import { Loading, Refresh, Search, Warning } from '@element-plus/icons-vue'
import type { PageResult } from '@/api/admin'
import { requestError } from '@/api/http'

const props = defineProps<{
  fetchPage: (params: { keyword?: string; page: number; size: number; category?: string; mealType?: string }) => Promise<PageResult<Row>>
  placeholder: string
  filter?: { key: 'category' | 'mealType'; label: string; options: string[] }
  keywordLimit?: number
}>()

const route = useRoute()
const keyword = ref('')
const choice = ref('')
const page = ref(1)
const size = ref(10)
const rows = shallowRef<Row[]>([])
const total = ref<number | null>(null)
const loading = ref(true)
const error = ref('')
const filtered = computed(() => !!(keyword.value.trim() || choice.value))
let revision = 0
let searchTimer: ReturnType<typeof setTimeout>

async function reload(createdName?: string) {
  clearTimeout(searchTimer)
  if (createdName) {
    keyword.value = createdName
    choice.value = ''
    page.value = 1
  }
  const request = ++revision
  loading.value = true
  error.value = ''
  try {
    const result = await props.fetchPage({
      page: page.value,
      size: size.value,
      keyword: keyword.value.trim() || undefined,
      ...(props.filter && choice.value ? { [props.filter.key]: choice.value } : {}),
    })
    if (request !== revision) return
    const lastPage = Math.max(1, Math.ceil(result.total / size.value))
    if (page.value > lastPage) {
      page.value = lastPage
      return reload()
    }
    rows.value = result.records
    total.value = result.total
  } catch (reason) {
    if (request !== revision) return
    error.value = requestError(reason)
    rows.value = []
    total.value = null
  } finally {
    if (request === revision) loading.value = false
  }
}

function search() {
  page.value = 1
  void reload()
}

function queueSearch(value: string) {
  clearTimeout(searchTimer)
  if (!value.trim()) return search()
  revision++
  loading.value = true
  searchTimer = setTimeout(search, 300)
}

function reset() {
  keyword.value = ''
  choice.value = ''
  search()
}

function changePage(nextPage: number) {
  page.value = nextPage
  window.scrollTo({ top: 0 })
  void reload()
}

onMounted(() => reload())
onBeforeUnmount(() => {
  revision++
  clearTimeout(searchTimer)
})
defineExpose({ reload })
</script>

<template>
  <header class="page-header">
    <div class="list-title">
      <h1>{{ route.meta.title }}</h1>
      <span v-if="total !== null && !loading" class="muted" aria-live="polite">共 {{ total.toLocaleString() }} 条</span>
    </div>
    <slot name="actions" />
  </header>
  <section class="panel" :aria-label="String(route.meta.title)">
    <form class="filters" role="search" @submit.prevent="search">
      <el-input v-model="keyword" class="search" :aria-label="placeholder" :placeholder="placeholder"
        :maxlength="keywordLimit || 64" clearable :prefix-icon="Search" @input="queueSearch" />
      <el-select v-if="filter" v-model="choice" class="filter" :aria-label="filter.label" :placeholder="filter.label"
        clearable :value-on-clear="''" @change="search">
        <el-option v-for="option in filter.options" :key="option" :label="option" :value="option" />
      </el-select>
      <el-button native-type="submit" type="primary" plain>查询</el-button>
      <el-button v-if="filtered" text @click="reset">重置</el-button>
      <el-button class="refresh" :icon="Refresh" :disabled="loading" aria-label="刷新列表" title="刷新列表" @click="reload()" />
    </form>
    <div v-if="error" class="request-state" role="alert">
      <el-icon><Warning /></el-icon>
      <span>{{ error }}</span>
      <el-button @click="reload()">重新加载</el-button>
    </div>
    <div v-else-if="!rows.length" class="request-state" role="status">
      <el-icon v-if="loading" class="is-loading"><Loading /></el-icon>
      <span>{{ loading ? '正在加载…' : filtered ? '没有符合条件的记录' : '暂无记录' }}</span>
      <el-button v-if="filtered && !loading" type="primary" plain @click="reset">清空筛选</el-button>
    </div>
    <div v-else v-loading="loading" :aria-busy="loading" :inert="loading">
      <table class="records">
        <thead><tr><slot name="columns" /></tr></thead>
        <tbody>
          <tr v-for="row in rows" :key="'id' in row ? row.id : row.userId"><slot name="row" :row="row" /></tr>
        </tbody>
      </table>
    </div>
    <footer v-if="total && total > 10 && rows.length" class="pagination">
      <el-select v-model="size" aria-label="每页条数" :disabled="loading" @change="changePage(1)">
        <el-option v-for="limit in [10, 20, 50, 100]" :key="limit" :label="'每页 ' + limit + ' 条'" :value="limit" />
      </el-select>
      <el-pagination :current-page="page" :page-size="size" :total="total" layout="prev, pager, next" :pager-count="5"
        :disabled="loading" @update:current-page="changePage" />
    </footer>
  </section>
</template>

<style scoped>
.list-title { display: flex; align-items: baseline; gap: 12px; }
.filters, .pagination { display: flex; align-items: center; flex-wrap: wrap; gap: 10px; padding: 18px 20px; }
.filters .el-button { margin: 0; }
.filters .search { width: min(100%, 300px); }
.filters .filter { width: 140px; }
.filters .refresh { margin-left: auto; }
.pagination { justify-content: space-between; border-top: 1px solid var(--line); }
.pagination .el-select { width: 122px; }
@media (max-width: 720px) {
  .filters, .pagination { padding: 14px; gap: 8px; }
  .filters .search { width: 100%; }
  .filters .filter { width: 114px; }
  .filters .el-button { padding-inline: 10px; }
  .pagination { justify-content: center; }
}
@media (max-width: 390px) {
  .list-title { gap: 6px; }
  .list-title .muted { font-size: 12px; }
  .filters { gap: 6px; padding: 12px; }
  .filters .filter { width: 108px; }
  .filters .el-button { padding-inline: 8px; }
}
</style>

<style>
.records { width: 100%; border-collapse: collapse; table-layout: fixed; text-align: left; }
.records :is(th, td) { padding: 13px 12px; overflow-wrap: anywhere; }
.records :is(th, td):first-child { padding-left: 20px; }
.records :is(th, td):last-child { padding-right: 20px; }
.records th { background: var(--wash); font-size: 13px; font-weight: 500; color: #52665b; }
.records td { border-top: 1px solid var(--line); }
.records tr:hover td { background: #fafbf8; }
.records .main-cell { width: 23%; }
.records .action-cell { width: 122px; text-align: right; white-space: nowrap; }
.records .action-cell .el-button { height: 32px; }
.records .record-title { display: flex; align-items: center; gap: 10px; }
.records .record-title img { width: 40px; height: 40px; flex: none; object-fit: cover; border-radius: 8px; }
.records .detail { display: block; color: var(--muted); font-size: 12px; margin-top: 3px; }
.records .category { display: inline-block; padding: 2px 8px; background: #edf4ed; color: var(--green); border-radius: 5px; font-size: 13px; }
@media (max-width: 1120px) and (min-width: 981px), (max-width: 900px) and (min-width: 761px) {
  .records :is(th, td) { padding-inline: 6px; font-size: 13px; }
  .records .action-cell { width: 112px; }
  .records .record-title img { width: 28px; height: 28px; }
}
@media (max-width: 760px) {
  .records, .records tbody { display: block; }
  .records thead { position: absolute; width: 1px; height: 1px; clip-path: inset(50%); overflow: hidden; }
  .records tr { display: grid; grid-template-columns: minmax(0, 1fr) auto; align-items: center; gap: 7px 8px; padding: 14px 16px; border-top: 1px solid var(--line); }
  .records td, .records td:first-child, .records td:last-child { grid-column: 1 / -1; border: 0; width: auto; padding: 0; }
  .records tr:hover td { background: transparent; }
  .records td.main-cell { grid-area: 1 / 1; min-width: 0; font-size: 16px; }
  .records td.action-cell { grid-area: 1 / 2; }
  .records .action-cell .el-button { min-width: 38px; height: 40px; }
  .records td[data-label] { display: flex; align-items: baseline; gap: 8px; flex-wrap: wrap; font-size: 13px; }
  .records td[data-label]::before { content: attr(data-label); flex: 0 0 78px; color: var(--muted); font-size: 12px; }
  .records td[data-label] .detail { margin: 0; }
  .records td[data-label] .category { padding: 0; background: none; }
}
</style>
