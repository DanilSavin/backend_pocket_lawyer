import { example } from '../example'

export function DocumentIcon() {
  return <span className="document-icon" aria-hidden="true">
    <svg viewBox="0 0 24 28" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinejoin="round">
      <path d="M2 2h14l6 6v18H2z M16 2v6h6 M6 14h12 M6 19h12" />
    </svg>
  </span>
}

function ReportPreview() {
  const risk = example.findings[0]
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
      <p>Что это значит: {risk.description[0].toLowerCase() + risk.description.slice(1)}</p>
      <div className="suggestion">
        <strong><span aria-hidden="true">✓</span> Что предложить изменить</strong>
        {risk.recommendation}
      </div>
    </div>
    <footer>Вымышленный договор · пример разбора</footer>
  </article>
}

const benefits = [
  ['Риски по пунктам', 'Где можно потерять время и деньги'],
  ['Проверяемые цитаты', 'Выводы с исходным текстом'],
  ['Что обсудить до подписи', 'Конкретные шаги и правки'],
]

export default function Hero({ onExample, onCheck }) {
  return <section className="hero">
    <div className="container">
      <div className="intro">
        <div className="pitch">
          <div className="eyebrow">Договоры под контролем</div>
          <h1>Проверьте договор <em>до подписания.</em></h1>
          <p>Узнайте, какие условия могут быть невыгодны именно вам, чем они грозят и что стоит обсудить со второй стороной.</p>
          <div className="hero-actions">
            <button onClick={onCheck}>Проверить свой договор <span aria-hidden="true">→</span></button>
            <button className="outline" onClick={onExample}>Посмотреть пример отчёта</button>
          </div>
          <div className="sample-note">
            <span aria-hidden="true">✓</span> Пример <span className="wide-only">можно открыть </span>без загрузки договора
          </div>
          <small>PDF, DOCX, TXT · до 40 МБ</small>
        </div>
        <ReportPreview />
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
