import assert from 'node:assert/strict'
import test from 'node:test'

import {
  decimalScale,
  normalizeNumberBoxValue,
  stepNumberBoxValue,
} from '../../frontends/mall-app-web/src/utils/numberBox.ts'

test('decimalScale preserves decimal step precision', () => {
  assert.equal(decimalScale(0.1), 10)
  assert.equal(decimalScale(0.025), 1000)
  assert.equal(decimalScale(2), 1)
})

test('stepNumberBoxValue applies decimal steps and clamps bounds', () => {
  assert.equal(stepNumberBoxValue(0.8, 0.1, 'add', 0, 1), 0.9)
  assert.equal(stepNumberBoxValue(0.9, 0.1, 'add', 0, 1), 1)
  assert.equal(stepNumberBoxValue(1, 0.1, 'add', 0, 1), 1)
  assert.equal(stepNumberBoxValue(0, 0.1, 'subtract', 0, 1), 0)
})

test('normalizeNumberBoxValue rejects non-finite input and clamps bounds', () => {
  assert.equal(normalizeNumberBoxValue('not-a-number', 0, 10, 4), 4)
  assert.equal(normalizeNumberBoxValue('15', 0, 10, 4), 10)
  assert.equal(normalizeNumberBoxValue('-1', 0, 10, 4), 0)
})
