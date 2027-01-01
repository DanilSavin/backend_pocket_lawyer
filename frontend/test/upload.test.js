import test from 'node:test'
import assert from 'node:assert/strict'
import { fileSizeError } from '../src/api/documents.js'

test('accepts files through 200 MiB inclusive', () => {
  const max = 200 * 1024 * 1024
  assert.match(fileSizeError(0), /непустой/)
  assert.equal(fileSizeError(1), '')
  assert.equal(fileSizeError(max), '')
  assert.match(fileSizeError(max + 1), /200 МБ/)
})
