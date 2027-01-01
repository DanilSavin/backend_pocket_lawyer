export function locateQuote(text, quote) {
  if (!text || !quote?.trim()) return null
  const words = quote.trim().split(/\s+/)
  const escaped = words.map((word) => word.replace(/[.*+?^$()|[\]\\]/g, '\\$&'))
  const pattern = new RegExp(escaped.join('\\s+'), 'gu')
  const hit = pattern.exec(text)
  if (!hit || pattern.exec(text)) return null
  return { start: hit.index, end: hit.index + hit[0].length }
}
