<script setup lang="ts">
defineProps<{ title: string; busy?: boolean }>()
const emit = defineEmits<{ close: [] }>()
</script>

<template>
  <view class="shade">
    <view class="backdrop" @tap="!busy && emit('close')" />
    <view class="panel" @tap.stop>
      <view class="between head">
        <text class="heading ellipsis">{{ title }}</text>
        <button aria-label="关闭" class="close" :disabled="busy" @tap="emit('close')">
          <uni-icons type="closeempty" size="22" color="#365346" />
        </button>
      </view>
      <slot />
    </view>
  </view>
</template>

<style scoped>
.shade { position: fixed; z-index: 15; inset: 0 0 var(--window-bottom, 0px); display: flex; align-items: flex-end; justify-content: center; }
.backdrop { position: absolute; inset: 0; background: rgba(15, 34, 25, .46); }
.panel { position: relative; width: 100%; max-width: 620px; padding: 30rpx 32rpx calc(28rpx + env(safe-area-inset-bottom)); background: #fffefa; border-radius: 40rpx 40rpx 0 0; max-height: 88%; overflow-y: auto; }
.head { margin-bottom: 22rpx; }
.close { flex-shrink: 0; display: flex; align-items: center; justify-content: center; height: 64rpx; width: 64rpx; background: #f0f3ed; border-radius: 50%; }
</style>
