type ViteImportMeta = ImportMeta & { env?: Record<string, string | undefined> }

const env = (import.meta as ViteImportMeta).env ?? {}

export const API_BASE_URL =
  env.VITE_API_BASE_URL || 'http://127.0.0.1:18201/mall-portal'
export const USE_ALIPAY = env.VITE_USE_ALIPAY === 'true'
