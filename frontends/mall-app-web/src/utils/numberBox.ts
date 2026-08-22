export type NumberBoxDirection = 'subtract' | 'add'

export const decimalScale = (step: number): number => {
  const normalized = Number.isFinite(step) && step > 0 ? String(step) : '1'
  const fraction = normalized.split('.')[1]
  return fraction ? 10 ** fraction.length : 1
}

export const normalizeNumberBoxValue = (
  value: string | number,
  min: number,
  max: number,
  fallback: number,
): number => {
  const parsed = typeof value === 'number' ? value : Number(value)
  const safeFallback = Number.isFinite(fallback) ? fallback : min
  const candidate = Number.isFinite(parsed) ? parsed : safeFallback
  return Math.min(max, Math.max(min, candidate))
}

export const stepNumberBoxValue = (
  current: number,
  step: number,
  direction: NumberBoxDirection,
  min: number,
  max: number,
): number => {
  const scale = decimalScale(step)
  const currentScaled = Math.round(current * scale)
  const stepScaled = Math.round((Number.isFinite(step) && step > 0 ? step : 1) * scale)
  const nextScaled = currentScaled + (direction === 'add' ? stepScaled : -stepScaled)
  return normalizeNumberBoxValue(nextScaled / scale, min, max, current)
}
