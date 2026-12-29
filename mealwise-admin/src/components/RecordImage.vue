<script setup lang="ts">
import { computed, ref } from 'vue'

const covers = import.meta.glob<string>('../../../mealwise-miniapp/src/static/recipes/*.webp', {
  eager: true, import: 'default', query: '?url',
})
const props = defineProps<{ src: string; preview?: boolean }>()
const imageUrl = computed(() => covers['../../../mealwise-miniapp/src' + props.src] ?? props.src)
const failed = ref('')
</script>

<template>
  <img v-if="failed !== imageUrl" :src="imageUrl" :alt="preview ? '当前图片' : ''" loading="lazy" @error="failed = imageUrl" />
  <span v-else-if="preview" class="muted">图片加载失败</span>
</template>
