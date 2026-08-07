import assert from 'node:assert/strict'
import test from 'node:test'

import * as adminRuntime from '../../frontends/mall-admin-web/src/config/runtime.ts'
import * as appRuntime from '../../frontends/mall-app-web/src/config/runtime.ts'

test('admin frontend has usable local gateway and MinIO defaults', () => {
  assert.equal(adminRuntime.BASE_SERVER_URL, 'http://127.0.0.1:18201/mall-admin')
  assert.equal(adminRuntime.MINIO_UPLOAD_URL, '/minio/upload')
  assert.equal(adminRuntime.USE_OSS, false)
})

test('mall frontend has a usable local gateway default and disabled live payment', () => {
  assert.equal(appRuntime.API_BASE_URL, 'http://127.0.0.1:18201/mall-portal')
  assert.equal(appRuntime.USE_ALIPAY, false)
})
