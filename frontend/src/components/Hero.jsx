import { useState } from 'react'
import { MAX_UPLOAD_MB } from '../api/documents'
import { demo, examples, services } from '../example'
import { LawSummary } from './LawInfo'
import Icon from './Icon'

const scenarios = {
  services: ['Услуги', 'без оплаты выполненных работ'],
  rental: ['Аренда', 'за три дня'],
  employment: ['Работа', 'один раз в месяц'],
  purchase: ['Покупка', 'сообщит позднее'],
}

function Highlight({ text, phrase }) {
  const offset = text.indexOf(phrase)
  if (offset < 0) return text
  return (
    <>
      {text.slice(0, offset)}
      <mark>{phrase}</mark>
      {text.slice(offset + phrase.length)}
    </>
  )
}

function Preview({ report, onChange, onArticle, onOpen }) {
  return (
    <div className="showcase" id="examples">
      <div className="scenario-picker" role="group" aria-label="Вид учебного договора">
        {Object.entries(scenarios).map(([id, [label]]) => (
          <button
            key={id}
            aria-pressed={report.id === id}
            onClick={() => onChange(examples.find((item) => item.id === id))}
          >
            {label}
          </button>
        ))}
      </div>
      <div className="preview-stack" aria-live="polite">
        {examples.map((item) => (
          <PreviewCard
            key={item.id}
            report={item}
            active={item.id === report.id}
            onArticle={onArticle}
            onOpen={onOpen}
          />
        ))}
      </div>
    </div>
  )
}

function PreviewCard({ report, active, onArticle, onOpen }) {
  const risk = report.findings[0]
  return (
    <article
      className="preview"
      aria-label="Пример разбора"
      aria-hidden={!active}
      inert={active ? undefined : ''}
    >
      <header>
        <span className="risk-label">
          <Icon name="alert" size={16} /> Риск · п. {risk.clause}
        </span>
        <span>Пример · {report.role}</span>
      </header>
      <h2>{risk.title}</h2>
      <blockquote>
        «<Highlight text={risk.quote} phrase={scenarios[report.id][1]} />»
      </blockquote>
      <p>{risk.description}</p>
      <div className="suggestion">
        <strong>
          <Icon name="check" size={18} /> Что предложить изменить
        </strong>
        {risk.recommendation}
      </div>
      <footer>
        <div className="preview-laws">
          <Icon name="book" size={17} />
          {risk.legalBasis.map((source) => (
            <button
              key={source.id}
              className="link"
              aria-haspopup="dialog"
              onClick={() => onArticle(source)}
            >
              {source.citation}
            </button>
          ))}
        </div>
        <button className="link" onClick={onOpen}>
          Весь отчёт <Icon name="arrow" size={16} />
        </button>
      </footer>
    </article>
  )
}

function Benefits({ laws, onLaws }) {
  return (
    <ul className="benefits">
      <li>
        <Icon name="shield" />
        <div>
          <h3>Контроль личных данных</h3>
          <p>Скройте лишнее перед проверкой.</p>
        </div>
      </li>
      <li>
        <Icon name="book" />
        <div>
          <h3>Ссылки на законы РФ</h3>
          <LawSummary laws={laws} onOpen={onLaws} />
        </div>
      </li>
      <li>
        <Icon name="layers" />
        <div>
          <h3>Единый отчёт в PDF</h3>
          <p>Даже для договоров до 1 млн знаков.</p>
        </div>
      </li>
    </ul>
  )
}

export default function Hero({ onExample, onCheck, laws, onLaws, onArticle }) {
  const [report, setReport] = useState(services)
  const open = () => onExample(report)
  return (
    <section className="hero">
      <div className="container">
        <div className="intro">
          <div className="pitch">
            <div className="eyebrow">
              {demo ? 'Демоверсия · учебные договоры' : 'Персональный юридический помощник'}
            </div>
            <h1>
              Проверьте договор <em>до подписания.</em>
            </h1>
            <p>
              Узнайте, где вы рискуете потерять деньги или взять на себя лишние обязательства. Покажем
              спорные пункты и предложим правки для переговоров.
            </p>
            <div className="hero-actions">
              <button onClick={onCheck}>
                {demo ? 'Попробовать на примере' : 'Проверить договор'} <Icon name="arrow" size={19} />
              </button>
              <button className="outline" onClick={open}>
                Пример без загрузки
              </button>
            </div>
            <small>
              {demo ? (
                'Используются только вымышленные данные'
              ) : (
                <>PDF, DOCX, TXT · до {MAX_UPLOAD_MB} МБ · без регистрации</>
              )}
            </small>
          </div>
          <Preview report={report} onChange={setReport} onArticle={onArticle} onOpen={open} />
        </div>
        <Benefits laws={laws} onLaws={onLaws} />
      </div>
    </section>
  )
}
