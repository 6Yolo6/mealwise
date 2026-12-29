import { computed, onUnmounted, ref, watch } from 'vue'
import { getRecipeIngredients, searchRecipes } from '@/api/kitchen'
import type { IRecipe, IRecipeIngredient } from '@/types/kitchen'

export function useRecipeSearch(checkStock = false) {
  const keyword = ref('')
  const recipes = ref<IRecipe[]>([])
  const ingredients = ref<Record<number, IRecipeIngredient[]>>({})
  const loading = ref(false)
  const error = ref('')
  const total = ref(0)
  const hasMore = computed(() => recipes.value.length < total.value)
  let version = 0
  let page = 0
  let debounce: ReturnType<typeof setTimeout> | undefined

  function cancel() {
    ++version
    clearTimeout(debounce)
    loading.value = false
  }

  async function load(next = false) {
    if (next && (loading.value || !hasMore.value)) return
    clearTimeout(debounce)
    const request = ++version
    loading.value = true
    error.value = ''
    try {
      const result = await searchRecipes({ keyword: keyword.value.trim(), page: next ? page + 1 : 1, size: 12 })
      if (version !== request) return
      const ids = result.records.map(recipe => recipe.id)
      const stock = checkStock && ids.length ? await getRecipeIngredients(ids).catch(() => ({})) : {}
      if (version !== request) return
      recipes.value = next ? [...recipes.value, ...result.records] : result.records
      ingredients.value = next ? { ...ingredients.value, ...stock } : stock
      total.value = result.total
      page = result.current
    } catch (reason) {
      if (request !== version) return
      if (!next) recipes.value = []
      error.value = reason instanceof Error ? reason.message : '菜谱暂时无法加载'
    } finally {
      if (request === version) loading.value = false
    }
  }

  watch(keyword, () => {
    cancel()
    recipes.value = []
    total.value = 0
    error.value = ''
    loading.value = true
    debounce = setTimeout(() => load(), 280)
  }, { flush: 'sync' })
  onUnmounted(cancel)
  return { keyword, recipes, ingredients, loading, error, total, hasMore, load, cancel }
}
