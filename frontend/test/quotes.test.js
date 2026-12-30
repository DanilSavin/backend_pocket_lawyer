import test from 'node:test'
import assert from 'node:assert/strict'
import { locateQuote } from '../src/locateQuote.js'

test('preserves original offsets across line breaks and punctuation', () => {
  const text = '1. Цена\n  (45 ₽). Далее'
  const { start, end } = locateQuote(text, 'Цена (45 ₽).')
  assert.equal(text.slice(start, end), 'Цена\n  (45 ₽).')
})

test('does not highlight missing, repeated or blank quotes', () => {
  assert.equal(locateQuote('1x2', '1.2'), null)
  assert.equal(locateQuote('залог и залог', 'залог'), null)
  assert.equal(locateQuote('договор', ' '), null)
})
