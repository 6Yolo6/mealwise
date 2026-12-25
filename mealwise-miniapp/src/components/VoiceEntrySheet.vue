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
  if (listening.value && recognition) {
    recognition.stop()
    listening.value = false
    return
  }
  const win = typeof window !== 'undefined' ? (window as unknown as Record<string, unknown>) : null
  const Ctor = (win?.SpeechRecognition || win?.webkitSpeechRecognition) as (new () => SpeechRecognitionLike) | undefined
  if (!Ctor) {
    uni.showToast({ title: '当前环境不支持实时麦克风，可直接输入或点下方示例', icon: 'none', duration: 2400 })
    return
  }
  try {
    recognition = new Ctor()
    recognition.lang = 'zh-CN'
    recognition.interimResults = false
    recognition.onresult = event => {
      const spoken = event.results?.[0]?.[0]?.transcript?.trim()
      if (spoken) text.value = text.value ? `${text.value}，${spoken}` : spoken
    }
    recognition.onerror = () => { listening.value = false }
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
  if (!content || busy.value) return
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
          <text class="caption">说出或输入买回来的食材，自动识别并归类</text>
        </view>
        <button class="close-btn" aria-label="关闭" :disabled="busy" @tap="close"><uni-icons type="closeempty" size="20" color="#66786d" /></button>
      </view>

      <view v-if="wechatClient" class="mic-row">
        <text class="caption">点击下方输入框，可使用手机键盘的语音输入，也可直接打字。</text>
      </view>
      <view v-else class="mic-row">
        <button class="mic-btn" :class="{ active: listening }" @tap="toggleListen">
          <uni-icons type="mic-filled" size="26" :color="listening ? '#145a43' : '#fff'" />
        </button>
        <text class="caption">{{ listening ? '正在聆听，请说食材与数量…' : '点击麦克风说话，或直接编辑下方文本' }}</text>
      </view>

      <textarea
        v-model="text"
        class="voice-input"
        maxlength="200"
        :disabled="busy"
        :adjust-position="false"
        :cursor-spacing="16"
        placeholder="例如：加了两个鸡蛋和三个西红柿"
        @focus="updateKeyboard"
        @keyboardheightchange="updateKeyboard"
      />

      <view class="sample-wrap">
        <text class="caption">试试这样说：</text>
        <view class="samples">
          <button v-for="sample in samples" :key="sample" class="sample-chip" :disabled="busy" @tap="text = sample">{{ sample }}</button>
        </view>
      </view>

      <button class="btn primary submit-btn" :loading="busy" :disabled="busy || !text.trim()" @tap="submit">
        解析并核对入库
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
.keyboard-open .sheet { padding-bottom: 24rpx; }
.close-btn { width: 64rpx; height: 64rpx; border-radius: 50%; background: #f3f6f0; display: flex; align-items: center; justify-content: center; }
.mic-row { display: flex; flex-direction: column; align-items: center; gap: 14rpx; margin: 26rpx 0; }
.mic-btn {
  width: 112rpx; height: 112rpx; border-radius: 50%;
  background: linear-gradient(135deg, #145a43 0%, #207b5a 100%);
  box-shadow: 0 12rpx 28rpx rgba(20, 90, 67, 0.28);
  display: flex; align-items: center; justify-content: center;
}
.mic-btn.active { background: #e5f476; box-shadow: 0 0 0 16rpx rgba(229, 244, 118, 0.35); }
.voice-input {
  width: 100%;
  height: 156rpx;
  padding: 20rpx 22rpx;
  border-radius: 22rpx;
  background: #f6f8f3;
  border: 1px solid #dfe6dc;
  font-size: 28rpx;
}
.sample-wrap { margin: 20rpx 0 26rpx; }
.samples { display: flex; flex-wrap: wrap; gap: 12rpx; margin-top: 12rpx; }
.sample-chip {
  padding: 10rpx 18rpx;
  border-radius: 999px;
  background: #eef4ec;
  color: #1c5f46;
  font-size: 23rpx;
}
.submit-btn { width: 100%; }
</style>
