<template>
  <view class="uni-numbox">
    <view class="uni-numbox-minus" @click="_calcValue('subtract')">
      <text class="yticon icon-jianhao" :class="minDisabled ? 'uni-numbox-disabled' : ''"></text>
    </view>
    <input class="uni-numbox-value" type="number" :disabled="disabled" :value="String(inputValue)" @blur="_onBlur" />
    <view class="uni-numbox-plus" @click="_calcValue('add')">
      <text class="yticon icon-jia" :class="maxDisabled ? 'uni-numbox-disabled' : ''"></text>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { normalizeNumberBoxValue, stepNumberBoxValue } from '@/utils/numberBox'

const props = defineProps<{
  isMax?: boolean
  isMin?: boolean
  index?: number
  value?: number
  min?: number
  max?: number
  step?: number
  disabled?: boolean
}>()

const emit = defineEmits<{
  eventChange: [{ number: number; index: number }]
}>()

const min = () => props.min ?? -Infinity
const max = () => props.max ?? Infinity
const inputValue = ref(normalizeNumberBoxValue(props.value ?? 0, min(), max(), 0))
const minDisabled = ref(false)
const maxDisabled = ref(false)

watch(() => props.isMax, (val) => { maxDisabled.value = val || false }, { immediate: true })
watch(() => props.isMin, (val) => { minDisabled.value = val || false }, { immediate: true })
watch(inputValue, (number) => emit('eventChange', { number, index: props.index || 0 }))

const _calcValue = (type: 'subtract' | 'add') => {
  const newValue = stepNumberBoxValue(inputValue.value, props.step ?? 1, type, min(), max())
  if (newValue === inputValue.value) return
  inputValue.value = newValue
  minDisabled.value = newValue <= min()
  maxDisabled.value = newValue >= max()
}

const _onBlur = (event: { detail: { value: string } }) => {
  const value = normalizeNumberBoxValue(event.detail.value, min(), max(), 0)
  inputValue.value = value
  minDisabled.value = value <= min()
  maxDisabled.value = value >= max()
}
</script>

<style scoped>
.uni-numbox { position: absolute; left: 30rpx; bottom: 0; display: flex; justify-content: flex-start; align-items: center; width: 230rpx; height: 70rpx; background: #f5f5f5; }
.uni-numbox-minus, .uni-numbox-plus { margin: 0; background-color: #f5f5f5; width: 70rpx; height: 100%; line-height: 70rpx; text-align: center; position: relative; }
.uni-numbox-minus .yticon, .uni-numbox-plus .yticon { font-size: 36rpx; color: #555; }
.uni-numbox-minus { border-right: none; border-top-left-radius: 6rpx; border-bottom-left-radius: 6rpx; }
.uni-numbox-plus { border-left: none; border-top-right-radius: 6rpx; border-bottom-right-radius: 6rpx; }
.uni-numbox-value { position: relative; background-color: #f5f5f5; width: 90rpx; height: 50rpx; text-align: center; padding: 0; font-size: 30rpx; }
.uni-numbox-disabled.yticon { color: #d6d6d6; }
</style>
