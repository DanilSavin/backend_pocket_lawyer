export function prepareDocument(file) {
  const body = new FormData()
  body.append('file', file, 'contract.' + file.name.split('.').at(-1).toLowerCase())
  return request('prepare', { body })
}

function json(data) {
  return { headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(data) }
}

export function analyzeDocument(id, masks) {
  return request('analyze', json({ id, masks, confirmed: true }))
}

export function discardDocument(id) {
  // The server expires abandoned drafts even when the browser is offline.
  return request('discard', { ...json({ id }), keepalive: true }).catch(() => {})
}

async function request(action, options) {
  if (import.meta.env.MODE === 'demo') throw new Error('В демоверсии загрузка отключена.')
  const response = await fetch('/api/documents/' + action, { method: 'POST', ...options })
  if (response.status === 204) return
  let payload
  try {
    payload = await response.json()
  } catch {
    throw new Error('Сервер вернул некорректный ответ. Повторите попытку.')
  }
  if (!response.ok)
    throw new Error(payload.message || 'Не удалось обработать документ.')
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
  if (
    !response.ok ||
    !response.headers.get('Content-Type')?.includes('application/pdf')
  ) {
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
