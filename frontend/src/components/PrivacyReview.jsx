import { useLayoutEffect, useRef, useState } from 'react'
import { applyMask } from '../masks'
import '../privacy.css'

const labels = {
  ФИО: 'ФИО',
  АДРЕС: 'Адрес',
  ПАСПОРТ: 'Паспорт',
  ПОЧТА: 'Почта',
  ТЕЛЕФОН: 'Телефон',
  ДОКУМЕНТ: 'Документ',
  ДАТА_РОЖДЕНИЯ: 'Дата рождения',
  РЕКВИЗИТЫ: 'Реквизиты',
  ИДЕНТИФИКАТОР: 'Номер',
  КАРТА: 'Карта',
  СЧЁТ: 'Счёт',
}

export default function PrivacyReview({ draft, onConfirm, onCancel }) {
  const field = useRef(null)
  const scroll = useRef(0)
  const [masks, setMasks] = useState([])
  const [text, setText] = useState(draft.text)
  const [checked, setChecked] = useState(false)
  const [selection, setSelection] = useState(null)
  const [error, setError] = useState('')
  const counts = Object.entries(draft.counts)
  const expiry = new Date(draft.expiresAt).toLocaleTimeString('ru', {
    hour: '2-digit',
    minute: '2-digit',
  })

  useLayoutEffect(() => {
    field.current.scrollTop = scroll.current
  }, [text])

  // Touch selection handles can move without a key or mouse event.
  useLayoutEffect(() => {
    const input = field.current
    const handle = select
    input.addEventListener('select', handle)
    return () => input.removeEventListener('select', handle)
  }, [])

  function select(event) {
    const { selectionStart: start, selectionEnd: end } = event.currentTarget
    const value = event.currentTarget.value.slice(start, end)
    setSelection(value.trim() && value !== '[СКРЫТО]' ? { start, end } : null)
  }

  function update(next, changes) {
    if (next.length > 1_250_000) return setError('Слишком много замен. Выделите более длинный фрагмент.')
    scroll.current = field.current.scrollTop
    setChecked(false)
    setSelection(null)
    setError('')
    setText(next)
    setMasks(changes)
  }

  function hide(all) {
    const mask = { ...selection, all }
    update(applyMask(text, mask), [...masks, mask])
  }

  function undo() {
    const previous = masks.slice(0, -1)
    update(previous.reduce(applyMask, draft.text), previous)
  }

  const canHide = selection && masks.length < 100
  const readable = /\p{L}{2,}/u.test(text.replace(/\[[А-ЯЁ_0-9]{2,40}\]/g, ' '))
  return (
    <section className="privacy-review">
      <div className="eyebrow">Перед проверкой · Черновик до {expiry}</div>
      <h2>Проверьте текст договора</h2>
      <p id="review-tip">
        Автоматическая проверка может пропустить личные данные. Проверьте имена, адреса и реквизиты.
        Выделите всё, что хотите скрыть.
      </p>
      {(text.length > 40000 || new Blob([text]).size > 80000) && (
        <p>
          В копии {text.length.toLocaleString('ru-RU')} знаков. Проверим договор по частям и соберём один
          отчёт.
        </p>
      )}
      <div className="mask-counts" aria-live="polite">
        {counts.length ? (
          <>
            Скрыто автоматически
            {counts.map(([name, count]) => (
              <span key={name}>
                {labels[name] || name} · {count}
              </span>
            ))}
          </>
        ) : (
          'Личные данные автоматически не найдены. Проверьте текст вручную.'
        )}
        {!!masks.length && <span>Вручную · {masks.length}</span>}
      </div>
      <textarea
        ref={field}
        readOnly
        value={text}
        spellCheck={false}
        autoComplete="off"
        onSelect={select}
        onMouseUp={select}
        onKeyUp={select}
        aria-label="Копия для проверки"
        aria-describedby="review-tip"
      />
      <div className="mask-actions">
        <button disabled={!canHide} onClick={() => hide(false)}>
          Скрыть выделенное
        </button>
        <button disabled={!canHide} onClick={() => hide(true)}>
          Скрыть все совпадения
        </button>
        <button className="link" disabled={!masks.length} onClick={undo}>
          ↶ Отменить
        </button>
      </div>
      {(error || !readable || masks.length === 100) && (
        <p role="alert">
          {error ||
            (!readable
              ? 'Для проверки нужен текст договора. Отмените последнее скрытие.'
              : 'Достигнут предел в 100 ручных скрытий.')}
        </p>
      )}
      <label>
        <input
          type="checkbox"
          checked={checked}
          onChange={(event) => setChecked(event.target.checked)}
        />
        Я проверил копию, скрыл личные данные и согласен отправить этот текст внешнему сервису ИИ для
        проверки договора.
      </label>
      <div className="review-submit">
        <button className="link" onClick={onCancel}>
          Удалить черновик
        </button>
        <button disabled={!checked || !readable || !!error} onClick={() => onConfirm(masks)}>
          Начать проверку →
        </button>
      </div>
    </section>
  )
}
