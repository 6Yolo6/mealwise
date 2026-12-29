<script setup lang="ts">
import { onUnmounted, ref } from 'vue'
import { parseVoiceInventory } from '@/api/recognition'
import { useInventoryStore } from '@/store/inventory'
import { notify, wechatClient } from '@/utils/request'

const emit = defineEmits<{ close: [] }>()
const store = useInventoryStore()
const text = ref('')
const listening = ref(false)
const busy = ref(false)
const keyboardHeight = ref(0)
const samples = [
  '加了两个鸡蛋和三个西红柿',
  '刚买了一斤土豆和两根黄瓜',
  '冰箱放了一盒牛奶和200克鸡胸肉',
]

interface SpeechRecognitionLike {
  lang: string
  interimResults: boolean
  onresult: ((event: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void) | null
  onerror: (() => void) | null
  onend: (() => void) | null
  start: () => void
  stop: () => void
}

let recognition: SpeechRecognitionLike | null = null
const browser = typeof window !== 'undefined' ? (window as unknown as Record<string, unknown>) : null
const SpeechRecognition = (browser?.SpeechRecognition || browser?.webkitSpeechRecognition) as (new () => SpeechRecognitionLike) | undefined

function close() {
  if (busy.value) return
  uni.hideKeyboard()
  emit('close')
}

function updateKeyboard(event: { detail?: number | { height?: number } }) {
  const height = typeof event.detail === 'object' ? event.detail?.height : undefined
  if (typeof height === 'number') keyboardHeight.value = Math.max(0, height)
}

onUnmounted(() => { recognition?.stop() })

function toggleListen() {
  if (busy.value || !SpeechRecognition) return
  if (listening.value && recognition) {
    recognition.stop()
    listening.value = false
    return
  }
  try {
    recognition = new SpeechRecognition()
    recognition.lang = 'zh-CN'
    recognition.interimResults = false
    recognition.onresult = event => {
      const spoken = event.results?.[0]?.[0]?.transcript?.trim()
      if (spoken && !busy.value) text.value = (text.value ? `${text.value}，${spoken}` : spoken).slice(0, 200)
    }
    recognition.onerror = () => {
      if (listening.value) notify('没有听清，请再试一次或直接输入')
      listening.value = false
    }
    recognition.onend = () => { listening.value = false }
    listening.value = true
    recognition.start()
  } catch {
    listening.value = false
    notify('未能启动麦克风，请直接输入语音内容')
  }
}

async function submit() {
  const content = text.value.trim()
  if (!content || busy.value || listening.value) return
  busy.value = true
  uni.hideKeyboard()
  try {
    const result = await parseVoiceInventory(content)
    store.recognition = result
    emit('close')
    uni.navigateTo({ url: '/pages/inventory/confirm' })
  } catch (reason) {
    notify(reason)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <view class="mask" :class="{ 'keyboard-open': keyboardHeight > 0 }" :style="{ bottom: keyboardHeight ? `${keyboardHeight}px` : 'var(--window-bottom, 0px)' }">
    <view class="backdrop" @tap="close" />
    <view class="sheet" @tap.stop>
      <view class="between sheet-head">
        <view>
          <view class="heading">语音快速入库</view>
          <text class="caption">多种食材用逗号或“和”隔开</text>
        </view>
        <button class="close-btn" aria-label="关闭" :disabled="busy" @tap="close"><uni-icons type="closeempty" size="20" color="#66786d" /></button>
      </view>

      <view v-if="wechatClient || !SpeechRecognition" class="keyboard-tip">
        <uni-icons type="mic-filled" size="18" color="#165b43" />
        <text>点下方输入框，用键盘麦克风说话或直接打字</text>
      </view>
      <view v-else class="mic-row">
        <button class="mic-btn" :disabled="busy" :class="{ active: listening }" :aria-label="listening ? '停止录音' : '开始录音'" @tap="toggleListen">
          <uni-icons type="mic-filled" size="24" color="#fff" />
        </button>
        <text class="caption">{{ listening ? '正在听，再点一次结束' : '点麦克风说话，也可以直接打字' }}</text>
      </view>

      <textarea
        v-model="text"
        class="voice-input"
        maxlength="200"
        :disabled="busy"
        :fixed="true"
        :adjust-position="false"
        :hold-keyboard="true"
        :cursor-spacing="16"
        placeholder="例如，两个鸡蛋、一斤土豆和一盒牛奶"
        @focus="updateKeyboard"
        @keyboardheightchange="updateKeyboard"
      />

      <view class="between text-meta">
        <button v-if="text" class="link" :disabled="busy || listening" @tap="text = ''">清空</button>
        <text v-else class="caption">点示例试一试</text>
        <text class="caption">{{ text.length }}/200</text>
      </view>
      <scroll-view scroll-x :show-scrollbar="false" class="sample-wrap">
        <view class="samples">
          <button v-for="sample in samples" :key="sample" class="sample-chip" :disabled="busy" @tap="text = sample">{{ sample }}</button>
        </view>
      </scroll-view>

      <button class="btn primary submit-btn" :loading="busy" :disabled="busy || listening || !text.trim()" @tap="submit">
        {{ busy ? '正在解析…' : '解析并核对入库' }}
      </button>
    </view>
  </view>
</template>

<style scoped>
.mask {
  position: fixed;
  inset: 0;
  z-index: 1200;
  display: flex;
  align-items: flex-end;
  justify-content: center;
}
.backdrop { position: absolute; inset: 0; background: rgba(16, 36, 28, 0.45); }
.sheet {
  position: relative;
  width: 100%;
  max-width: 620px;
  max-height: 100%;
  overflow-y: auto;
  background: #fff;
  border-radius: 36rpx 36rpx 0 0;
  padding: 34rpx 32rpx calc(36rpx + env(safe-area-inset-bottom));
}
.keyboard-open .sheet { padding-top: 20rpx; padding-bottom: 20rpx; }
.keyboard-open .sample-wrap, .keyboard-open .keyboard-tip, .keyboard-open .sheet-head .caption { display: none; }
.keyboard-open .voice-input { margin-top: 16rpx; height: 130rpx; }
.keyboard-open .text-meta { margin-bottom: 8rpx; }
.close-btn { width: 72rpx; height: 72rpx; border-radius: 50%; background: #f3f6f0; display: flex; align-items: center; justify-content: center; }
.mic-row, .keyboard-tip { display: flex; align-items: center; gap: 18rpx; margin: 24rpx 0; }
.keyboard-tip { color: #386a52; font-size: 26rpx; gap: 10rpx; }
.mic-btn {
  width: 90rpx; height: 90rpx; border-radius: 50%;
  background: #165b43;
  display: flex; align-items: center; justify-content: center;
}
.mic-btn.active { background: #c75223; box-shadow: 0 0 0 10rpx #ffeddf; }
.voice-input {
  width: 100%;
  height: 156rpx;
  padding: 20rpx 22rpx;
  border-radius: 22rpx;
  background: #f8f9f6;
  border: 1px solid #dce5dd;
  font-size: 30rpx;
}
.text-meta { min-height: 66rpx; }
.text-meta .link { line-height: 66rpx; }
.sample-wrap { width: 100%; white-space: nowrap; margin-bottom: 26rpx; }
.samples { display: flex; gap: 14rpx; }
.sample-chip {
  flex-shrink: 0;
  padding: 14rpx 18rpx;
  border-radius: 999px;
  background: #eef4ec;
  color: #1c5f46;
  font-size: 25rpx;
}
.submit-btn { width: 100%; }
</style>
