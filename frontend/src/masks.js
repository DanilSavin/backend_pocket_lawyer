// Offsets are UTF-16 indices in the current preview, as in DocumentReviews.confirm.
export function applyMask(text, { start, end, all }) {
  const selected = text.slice(start, end)
  if (!selected.trim()) return text
  return all
    ? text.replaceAll(selected, '[СКРЫТО]')
    : text.slice(0, start) + '[СКРЫТО]' + text.slice(end)
}
