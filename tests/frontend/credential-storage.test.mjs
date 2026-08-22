import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const sourceUrl = new URL('../../frontends/mall-app-web/src/stores/member.ts', import.meta.url)

test('member store never persists plaintext passwords', async () => {
  const source = await readFile(sourceUrl, 'utf8')
  assert.doesNotMatch(source, /setStorageSync\(\s*['"]password['"]/)
  assert.match(source, /removeStorageSync\(\s*['"]password['"]\s*\)/)
})
