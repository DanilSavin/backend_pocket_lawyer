export const MAX_UPLOAD_MB = 200

export function fileSizeError(size) {
  return size > 0 && size <= MAX_UPLOAD_MB * 1024 * 1024
    ? ''
    : `Выберите непустой файл размером до ${MAX_UPLOAD_MB} МБ.`
}

export function prepareDocument(file) {
  const body = new FormData()
  body.append('file', file, 'contract.' + file.name.split('.').at(-1).toLowerCase())
  return request('prepare', { body })
}

function json(data) {
  return { headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(data) }
}

export function analyzeDocument(id, masks, onProgress) {
  return request('analyze?progress=true', json({ id, masks, confirmed: true }), onProgress)
}

export async function readAnalysisStream(body, onProgress) {
  const reader = body.getReader()
  const decoder = new TextDecoder()
  let pending = ''
  try {
    while (true) {
      const { value, done } = await reader.read()
      if (done && !pending.trim()) break
      pending += done ? decoder.decode() + '\n' : decoder.decode(value, { stream: true })
      const lines = pending.split('\n')
      pending = lines.pop()
      for (const line of lines) {
        if (!line.trim()) continue
        let event
        try {
          event = JSON.parse(line)
        } catch {
          throw new Error('Проверка прервалась. Полный отчёт не получен. Загрузите документ заново.')
        }
        if (event.message) throw new Error(event.message)
        if (event.result) return event.result
        onProgress(event)
      }
    }
  } finally {
    reader.releaseLock()
  }
  throw new Error('Проверка прервалась. Полный отчёт не получен. Загрузите документ заново.')
}

export function discardDocument(id) {
  // The server expires abandoned drafts even when the browser is offline.
  return request('discard', { ...json({ id }), keepalive: true }).catch(() => {})
}

async function request(action, options, onProgress) {
  if (import.meta.env.MODE === 'demo') throw new Error('В демоверсии загрузка отключена.')
  const response = await fetch('/api/documents/' + action, { method: 'POST', ...options })
  if (response.status === 413) throw new Error(`Размер файла превышает ${MAX_UPLOAD_MB} МБ.`)
  if (response.status === 204) return
  if (
    response.ok &&
    onProgress &&
    response.headers.get('Content-Type')?.includes('application/x-ndjson')
  )
    return readAnalysisStream(response.body, onProgress)
  let payload
  try {
    payload = await response.json()
  } catch {
    throw new Error('Сервер вернул некорректный ответ. Повторите попытку.')
  }
  if (!response.ok) throw new Error(payload.message || 'Не удалось обработать документ.')
  return payload
}
export async function downloadReport(result) {
  if (import.meta.env.MODE === 'demo') throw new Error('В демоверсии выгрузка отключена.')
  const { previewText, ...report } = result
  const response = await fetch('/api/documents/report', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    body: JSON.stringify(report),
  })
  if (!response.ok || !response.headers.get('Content-Type')?.includes('application/pdf')) {
    throw new Error('Не удалось сформировать PDF-отчёт.')
  }
  const url = URL.createObjectURL(await response.blob())
  const link = document.createElement('a')
  link.href = url
  link.download = 'zaklyuchenie-karmannogo-yurista.pdf'
  document.body.appendChild(link)
  link.click()
  link.remove()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}
