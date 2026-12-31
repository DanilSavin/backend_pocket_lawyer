import { LawSummary, BookIcon } from './LawInfo'
import { services } from '../example'

export function DocumentIcon() {
  return <span className="document-icon" aria-hidden="true">
    <svg viewBox="0 0 24 28" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinejoin="round">
      <path d="M2 2h14l6 6v18H2z M16 2v6h6 M6 14h12 M6 19h12" />
    </svg>
  </span>
}

function ReportPreview({ onArticle }) {
  const risk = services.findings[0]
  return <article className="preview" aria-label="Пример разбора">
    <div className="preview-heading">
      <DocumentIcon />
      <div>
        <strong>Договор оказания услуг</strong>
        <p>Ваша сторона: исполнитель</p>
      </div>
      <span className="demo-label">Демо</span>
    </div>
    <div className="preview-body">
      <div className="preview-risk"><span aria-hidden="true">!</span> Риск для исполнителя · п. {risk.clause}</div>
      <h2>{risk.title}</h2>
      <blockquote>
        <strong>Цитата из примера договора</strong>
        «{risk.quote}».
      </blockquote>
      <p>{risk.description}</p>
      <div className="preview-laws" role="group" aria-label="Статьи для сверки">
        <BookIcon />
        {risk.legalBasis.map(source => (
          <button key={source.id} className="link" aria-haspopup="dialog" onClick={() => onArticle(source)}>
            {source.citation}
          </button>
        ))}
      </div>
      <div className="suggestion">
        <strong><span aria-hidden="true">✓</span> Что предложить изменить</strong>
        {risk.recommendation}
      </div>
    </div>
    <footer>Вымышленный договор · пример разбора</footer>
  </article>
}

const benefits = [
  ['Риски по пунктам', 'Где можно потерять деньги и время'],
  ['Ссылки на закон', 'Текст статьи рядом с выводом'],
  ['Варианты правок', 'Формулировки для переговоров'],
]

export default function Hero({ onExample, onCheck, laws, onLaws, onArticle }) {
  return <section className="hero">
    <div className="container">
      <div className="intro">
        <div className="pitch">
          <div className="eyebrow">С опорой на законы РФ</div>
          <h1>Проверьте договор <em>до подписания.</em></h1>
          <p>Покажем спорные пункты договора, объясним риски и предложим правки. Подходящие статьи закона можно открыть прямо в отчёте.</p>
          <LawSummary laws={laws} onOpen={onLaws} />
          <div className="hero-actions">
            <button onClick={onCheck}>Проверить свой договор <span aria-hidden="true">→</span></button>
            <button className="outline" onClick={onExample} aria-haspopup="dialog">Посмотреть примеры отчётов</button>
          </div>
          <div className="sample-note">
            <span aria-hidden="true">✓</span> Пример <span className="wide-only">можно открыть </span>без загрузки договора
          </div>
          <small>PDF, DOCX, TXT · до 40 МБ</small>
        </div>
        <ReportPreview onArticle={onArticle} />
      </div>
      <div className="benefits">
        {benefits.map(([title, text], index) => <div key={title}>
          <span aria-hidden="true">0{index + 1}</span>
          <div><h3>{title}</h3><p>{text}</p></div>
        </div>)}
      </div>
    </div>
  </section>
}
