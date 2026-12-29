<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus/es/components/index'
import { Upload } from '@element-plus/icons-vue'
import { uploadImage } from '@/api/admin'
import { requestError } from '@/api/http'
import RecordImage from './RecordImage.vue'

const url = defineModel<string | null>({ required: true })
const uploading = defineModel<boolean>('uploading', { required: true })
const fileInput = ref<HTMLInputElement>()

async function upload(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file || uploading.value) return
  if (!file.size || file.size > 10 * 1024 * 1024) return ElMessage.warning('请选择 10 MB 以内的有效图片')
  uploading.value = true
  try {
    const result = await uploadImage(file)
    url.value = result.url
  } catch (reason) {
    ElMessage.error(requestError(reason))
  } finally {
    uploading.value = false
  }
}
</script>

<template>
  <div class="image-field">
    <input ref="fileInput" hidden type="file" accept="image/jpeg,image/png,image/webp" @change="upload" />
    <RecordImage v-if="url" :src="url" preview />
    <el-button :icon="Upload" :loading="uploading" @click="fileInput?.click()">{{ url ? '更换图片' : '上传图片' }}</el-button>
    <el-button v-if="url" text type="danger" :disabled="uploading" @click="url = null">移除</el-button>
    <span v-else class="muted">JPG、PNG、WebP，最大 10 MB</span>
  </div>
</template>

<style scoped>
.image-field { display: flex; gap: 10px; flex-wrap: wrap; align-items: center; }
.image-field :deep(img) { width: 68px; height: 52px; border-radius: 7px; object-fit: cover; }
.image-field .el-button { margin: 0; }
</style>
