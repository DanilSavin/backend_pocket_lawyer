import { useEffect, useState } from 'react'
import { demo } from '../example'

const acts = [
  ['GK', 'Гражданский кодекс РФ', 1719],
  ['TK', 'Трудовой кодекс РФ', 534],
  ['ZHK', 'Жилищный кодекс РФ', 241],
  ['ZPP', 'Закон РФ «О защите прав потребителей»', 52],
]

const demoLaws = Object.fromEntries(
  acts.map(([key, , articles]) => [key, { articles, asOf: '2026-12-28' }]),
)

const format = new Intl.NumberFormat('ru-RU')
const rules = new Intl.PluralRules('ru-RU')
function count(value, forms) {
  return format.format(value) + ' ' + forms[rules.select(value)]
}

export function useLawStatus() {
  const [laws, setLaws] = useState(demo ? demoLaws : null)

  useEffect(() => {
    if (demo) return
    const controller = new AbortController()
    async function refresh() {
      if (document.hidden) return
      try {
        const response = await fetch('/api/law/status', { signal: controller.signal, cache: 'no-store' })
        if (!response.ok) throw new Error()
        const { laws } = await response.json()
        if (
          !acts.every(([key]) => Number.isSafeInteger(laws?.[key]?.articles) && laws[key].articles > 0)
        ) {
          throw new Error()
        }
        setLaws(laws)
      } catch {
        if (!controller.signal.aborted) setLaws(null)
      }
    }
    refresh()
    document.addEventListener('visibilitychange', refresh)
    return () => {
      controller.abort()
      document.removeEventListener('visibilitychange', refresh)
    }
  }, [])

  return laws
}

export function LawSummary({ laws, onOpen }) {
  const total = laws && acts.reduce((sum, [key]) => sum + laws[key].articles, 0)
  return (
    <button className="law-summary" onClick={onOpen} aria-haspopup="dialog">
      {laws ? (
        <>
          {count(acts.length, { one: 'закон', few: 'закона', many: 'законов' })}
          <span className="separator" aria-hidden="true">
            ·
          </span>
          {count(total, { one: 'статья', few: 'статьи', many: 'статей' })} в базе
        </>
      ) : (
        'Какие законы учитываем'
      )}
      <svg width="16" height="16" viewBox="0 0 16 16" fill="none" aria-hidden="true">
        <path
          d="m6 3.5 4.5 4.5L6 12.5"
          stroke="currentColor"
          strokeWidth="1.65"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      </svg>
    </button>
  )
}

export function LawList({ laws }) {
  const dates = acts.map(([key]) => laws?.[key].asOf)
  const commonDate = dates[0] && dates.every((date) => date === dates[0])
  const states = acts.map(([key]) => laws?.[key].updateState)
  const checks = acts.map(([key]) => Date.parse(laws?.[key].lastSuccess))
  const checked =
    states.every((state) => state === 'ok') && checks.every(Number.isFinite)
      ? new Date(Math.min(...checks)).toLocaleDateString('ru-RU', { timeZone: 'Europe/Moscow' })
      : null
  return (
    <div className="law-info">
      <div className="eyebrow">Правовая база</div>
      <h2>Какие законы учитываем</h2>
      <p>
        Подбираем статьи по условиям договора. Если находим подходящую норму, в отчёте можно прочитать её
        текст и открыть источник.
      </p>
      <ul>
        {acts.map(([key, title]) => {
          const law = laws?.[key]
          return (
            <li key={key}>
              <span>
                {title}
                {!commonDate && law?.asOf && (
                  <small>Выпуск от {law.asOf.split('-').reverse().join('.')}</small>
                )}
                {law?.updateState === 'retry' && <small>Повторим проверку обновлений позже</small>}
              </span>
              {law && <b>{count(law.articles, { one: 'статья', few: 'статьи', many: 'статей' })}</b>}
            </li>
          )
        })}
      </ul>
      <div className="law-update">
        {demo
          ? 'В демоверсии показан пример базы.'
          : !laws
            ? 'Сейчас не удалось получить данные об обновлениях.'
            : states.includes('disabled')
              ? 'Автоматическая проверка обновлений отключена.'
              : states.includes('retry')
                ? 'Не все обновления удалось проверить.'
                : 'Проверяем обновления ежедневно.'}
        {checked && <small>Последняя проверка всех четырёх законов — {checked}</small>}
        {commonDate && <small>Выпуск «Гаранта» от {dates[0].split('-').reverse().join('.')}</small>}
      </div>
      <small>Уточните, какая редакция закона применима к вашей сделке на дату договора.</small>
    </div>
  )
}

export function ArticlePreview({ source }) {
  return (
    <div className="law-info">
      <div className="eyebrow">Пример отчёта · {source.citation}</div>
      <h2>{source.title}</h2>
      <blockquote>{source.text}</blockquote>
      <small>{source.edition}</small>
      <a className="article-link" href={source.url} target="_blank" rel="noopener noreferrer">
        Открыть статью целиком <span aria-hidden="true">↗</span>
      </a>
    </div>
  )
}
