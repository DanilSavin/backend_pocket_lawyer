import { useEffect, useMemo, useRef, useState } from 'react'
import { locateQuote } from '../locateQuote'

export default function DocumentPreview({
  file,
  previewText,
  relatedQuote,
  findings,
  selected,
  view,
  onBack,
}) {
  const [url, setUrl] = useState('')
  const [text, setText] = useState(previewText || '')
  const [reading, setReading] = useState(/\.txt$/i.test(file.name))
  const panel = useRef(null)
  const quote = relatedQuote ?? findings[selected]?.quote
  const match = useMemo(() => locateQuote(text, quote), [text, quote])
  const pdf = /\.pdf$/i.test(file.name)
  useEffect(() => {
    const src = URL.createObjectURL(file)
    setUrl(src)
    let active = true
    if (/\.txt$/i.test(file.name)) {
      file
        .text()
        .then((value) => {
          if (active) setText(value)
        })
        .catch(() => {
          if (active) setText('')
        })
        .finally(() => {
          if (active) setReading(false)
        })
    }
    return () => {
      active = false
      URL.revokeObjectURL(src)
    }
  }, [file])
  useEffect(() => {
    if (view !== 'document' || reading) return
    const target = panel.current.querySelector('mark, .selected-excerpt')
    if (target) target.scrollIntoView({ block: 'center' })
    else panel.current.scrollIntoView({ block: 'start' })
  }, [view, selected, reading, match])
  return (
    <section className="document-panel" ref={panel}>
      <div className="panel-heading">
        <h2>{pdf || /\.docx$/i.test(file.name) ? 'Текст договора' : 'Документ'}</h2>
        {url &&
          (pdf ? (
            <a href={url} target="_blank" rel="noreferrer">
              Открыть PDF
            </a>
          ) : (
            <a href={url} download={file.name}>
              Скачать копию
            </a>
          ))}
      </div>
      {selected !== null && (
        <button className="text-button" onClick={onBack}>
          К замечанию
        </button>
      )}
      {reading ? (
        <p>Открываем текст…</p>
      ) : (
        <>
          {selected !== null && !match && (
            <div className="selected-excerpt">
              <b>Не удалось однозначно найти цитату</b>
              {quote && <blockquote>{quote}</blockquote>}
              <p>Сверьте замечание с оригиналом.</p>
            </div>
          )}
          {text ? (
            <pre className="document-text">
              {match ? (
                <>
                  {text.slice(0, match.start)}
                  <mark>{text.slice(match.start, match.end)}</mark>
                  {text.slice(match.end)}
                </>
              ) : (
                text
              )}
            </pre>
          ) : (
            <p>Текст недоступен. Откройте исходный файл для сверки.</p>
          )}
          {pdf && url && (
            <details open={!text}>
              <summary>Оригинал PDF</summary>
              <iframe title="Исходный PDF-документ" src={url} loading="lazy" />
            </details>
          )}
        </>
      )}
    </section>
  )
}
