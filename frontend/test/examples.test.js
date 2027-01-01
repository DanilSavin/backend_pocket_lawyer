import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { examples, sampleFile } from '../src/example.js'
import { locateQuote } from '../src/locateQuote.js'

const expected = {
  rental: ['GK', 'ZHK'],
  services: ['GK'],
  employment: ['TK'],
  purchase: ['ZPP', 'GK'],
}

test('each contract type has its own file and report', () => {
  assert.deepEqual(examples.map((report) => report.id).sort(), Object.keys(expected).sort())
  assert.equal(new Set(examples.map((r) => r.fileName)).size, examples.length)
  assert.equal(new Set(examples.map((r) => r.previewText)).size, examples.length)
})

const books = new Map()
for (const report of examples) {
  test(report.name + ' — quotes, clauses, and dated legal references', async () => {
    const file = sampleFile(report)
    const text = await file.text()
    assert.equal(file.name, report.fileName)
    assert.equal(text, report.previewText)
    assert.ok(report.summary && report.strengths.length && report.findings.length)
    const acts = new Set()
    for (const finding of report.findings) {
      assert.ok(locateQuote(text, finding.quote))
      assert.ok(text.includes(finding.clause + '. ' + finding.quote + '.'))
      assert.ok(finding.legalBasis.length && finding.suggestedRevision && finding.explanation)
      for (const source of finding.legalBasis) {
        const { law, article, url } = source
        acts.add(law)
        const key = law.toLowerCase()
        if (!books.has(law)) {
          const path = new URL('../../backend/src/main/resources/law/' + key + '.json', import.meta.url)
          books.set(law, JSON.parse(readFileSync(path, 'utf8')))
        }
        const book = books.get(law)
        const original = book.articles.find((a) => a.number === article)
        assert.equal(source.title, original.title)
        assert.ok(source.text && original.text.includes(source.text))
        assert.ok(source.citation.includes('ст. ' + article + ' '))
        assert.equal(source.retrievedOn, book.retrievedOn)
        assert.ok(source.edition.endsWith(book.asOf.split('-').reverse().join('.')))
        assert.equal(
          url,
          law === 'ZPP'
            ? 'https://legalacts.ru/doc/ZZPP/glava-ii/statja-' + article + '/'
            : 'https://pravo.ppt.ru/kodeks/' + key + '/st-' + article,
        )
      }
    }
    assert.deepEqual(acts, new Set(expected[report.id]))
  })
}
