import test from 'node:test'
import assert from 'node:assert/strict'
import { applyMask } from '../src/masks.js'

test('masked preview uses sequential UTF-16 offsets, literal matching and undo', () => {
  const text = '😀 Код А.1\nА.1 А01 [ФИО_1]'
  const first = { start: 7, end: 10, all: true }
  const once = applyMask(text, { ...first, all: false })
  assert.equal(once, '😀 Код [СКРЫТО]\nА.1 А01 [ФИО_1]')
  const both = applyMask(text, first)
  assert.equal(both, '😀 Код [СКРЫТО]\n[СКРЫТО] А01 [ФИО_1]')
  const start = both.indexOf('А01')
  const history = [first, { start, end: start + 3, all: false }]
  assert.equal(history.reduce(applyMask, text), '😀 Код [СКРЫТО]\n[СКРЫТО] [СКРЫТО] [ФИО_1]')
  assert.equal(history.slice(0, -1).reduce(applyMask, text), both)
})
