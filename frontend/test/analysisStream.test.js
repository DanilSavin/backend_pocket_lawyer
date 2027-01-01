import test from 'node:test'
import assert from 'node:assert/strict'
import { readAnalysisStream } from '../src/api/documents.js'

function stream(events) {
  const bytes = new TextEncoder().encode(events.map((event) => JSON.stringify(event) + '\n').join(''))
  return new ReadableStream({
    start(controller) {
      for (let i = 0; i < bytes.length; i += 7) controller.enqueue(bytes.slice(i, i + 7))
      controller.close()
    },
  })
}

test('stream preserves UTF-8 and waits for the full report', async () => {
  const updates = [
    { completed: 0, total: 2 },
    { completed: 1, total: 2 },
    { completed: 2, total: 2 },
  ]
  const result = { summary: 'Общий итог', previewText: 'Последний пункт договора' }
  const received = []
  assert.deepEqual(
    await readAnalysisStream(stream([...updates, { result }]), (e) => received.push(e)),
    result,
  )
  assert.deepEqual(received, updates)
})

test('incomplete stream never returns a partial report', async () => {
  const first = { completed: 1, total: 3 }
  await assert.rejects(
    readAnalysisStream(stream([first]), () => {}),
    /прервалась/,
  )
  await assert.rejects(
    readAnalysisStream(stream([first, { message: 'Не завершено' }]), () => {}),
    /Не завершено/,
  )
})
