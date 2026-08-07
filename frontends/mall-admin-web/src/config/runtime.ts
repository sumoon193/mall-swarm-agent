type ViteImportMeta = ImportMeta & { env?: Record<string, string | undefined> }

const env = (import.meta as ViteImportMeta).env ?? {}

export const BASE_SERVER_URL =
  env.VITE_BASE_SERVER_URL || 'http://127.0.0.1:18201/mall-admin'
export const MINIO_UPLOAD_URL = env.VITE_MINIO_UPLOAD_URL || '/minio/upload'
export const OSS_UPLOAD_URL = env.VITE_OSS_UPLOAD_URL || ''
export const USE_OSS = env.VITE_USE_OSS === 'true'
