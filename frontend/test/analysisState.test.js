import test from 'node:test'
import assert from 'node:assert/strict'
import { analysisState, initialAnalysis } from '../src/analysisState.js'
import { readAnalysisStream } from '../src/api/documents.js'

test('only the draft survives preparation and confirmation removes it', () => {
  const file = { name: 'personal.txt', size: 128 }
  const picked = analysisState(initialAnalysis, { type: 'select', file })
  assert.equal(picked.file, file)
  const draft = { id: 'a', text: '[ФИО_1]' }
  const prepared = analysisState(picked, { type: 'prepared', draft })
  assert.equal(prepared.file, null)
  assert.equal(prepared.draft, draft)
  const analyzing = analysisState(prepared, { type: 'confirm' })
  assert.equal(analyzing.draft, null)
  assert.equal(analysisState(analyzing, { type: 'expire', id: 'a' }), analyzing)
  const failed = analysisState(analyzing, { type: 'failed', error: 'Ошибка' })
  assert.equal(failed.file, null)
  assert.equal(failed.draft, null)
  assert.equal(failed.phase, '')
})

test('expired and invalid uploads cannot be reused', () => {
  const state = analysisState(initialAnalysis, { type: 'prepared', draft: { id: 'b' } })
  const expired = analysisState(state, { type: 'expire', id: 'b' })
  assert.equal(expired.draft, null)
  assert.ok(expired.error)
  assert.equal(analysisState(expired, { type: 'select', file: { name: 'bad.exe', size: 6 } }).file, null)
})

test('accept complete final event without newline but reject truncated JSON', async () => {
  const body = (s) => new Blob([s]).stream()
  const result = { summary: 'Итог' }
  assert.deepEqual(await readAnalysisStream(body(JSON.stringify({ result }))), result)
  await assert.rejects(readAnalysisStream(body('{"result":')), /прервалась/)
})
