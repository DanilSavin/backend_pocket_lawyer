import { demo, examples } from '../example'

export function ContractTypes({ onSelect, onExample }) {
  return <section className="container contracts">
    <div className="eyebrow">Ваш договор</div>
    <h2>Что вы собираетесь подписывать?</h2>
    <p>Выберите тип договора для проверки или откройте учебный отчёт без загрузки файла.</p>
    <div className="contract-grid">
      {examples.map((report, index) => (
        <article className="contract-card" key={report.id}>
          <button className="contract-select" onClick={() => onSelect(report)} aria-haspopup="dialog">
            <span aria-hidden="true">0{index + 1}</span>
            <strong>{report.name}</strong>
            <span>{report.topic}</span>
            <span aria-hidden="true">↗</span>
          </button>
          <button className="link card-example" onClick={() => onExample(report)}
            aria-label={'Пример отчёта — ' + report.name}>
            Пример отчёта <span aria-hidden="true">→</span>
          </button>
        </article>
      ))}
    </div>
  </section>
}

export function ExamplePicker({ current, onSelect }) {
  return <div className="example-picker">
    <div className="eyebrow">Без загрузки файла</div>
    <h2>Примеры отчётов</h2>
    <p>Выберите договор, чтобы увидеть спорные пункты, ссылки на закон и варианты правок.</p>
    {examples.map((report, index) => (
      <button key={report.id} onClick={() => onSelect(report)} aria-current={report === current || undefined}>
        <span className="example-number" aria-hidden="true">0{index + 1}</span>
        <span>
          <strong>{report.name}</strong>
          <small>{report.topic}</small>
        </span>
        <span aria-hidden="true">{report === current ? '✓' : '→'}</span>
      </button>
    ))}
  </div>
}

export function HowItWorks({ onCheck }) {
  return <>
    <h2>Как проходит проверка</h2>
    <ol className="steps">
      <li><b>Выберите договор.</b> Подойдёт PDF, DOCX или TXT до 40 МБ. До подтверждения отправки файл остаётся на устройстве.</li>
      <li><b>Получите разбор.</b> ИИ выделит обязательства, сильные стороны и условия, которые стоит уточнить.</li>
      <li><b>Сверьте выводы.</b> Найдите цитату в договоре. Если к замечанию подобрана статья закона, откройте её прямо в отчёте.</li>
      <li><b>Обсудите правки.</b> Используйте предложенные формулировки в переговорах со второй стороной.</li>
    </ol>
    <button onClick={onCheck}>Проверить договор →</button>
  </>
}

export function FilePrivacy() {
  if (demo) return 'В демоверсии используются только учебные договоры. Данные не отправляются.'
  return <>После вашего подтверждения мы передаём весь файл внешнему сервису для анализа.
    После проверки мы запрашиваем удаление файла из его хранилища. Гарантировать удаление мы не можем.</>
}

export function Trust({ onCheck, onExample, onLaws }) {
  return <section className="container trust" id="faq">
    <div className="eyebrow">Доверие и прозрачность</div>
    <h2>Ваш договор — ваши данные.</h2>
    <div className="trust-grid">
      <div className="privacy">
        <h3>Перед отправкой документа</h3>
        <h4>Оставьте только нужные данные.</h4>
        <p>Скройте лишние реквизиты, например номер паспорта и банковского счёта.</p>
        <h4>Проверьте условия обработки.</h4>
        <p>{demo ? 'В демоверсии отправка файлов отключена.' : 'После подтверждения мы передаём весь файл внешнему сервису для анализа.'}</p>
        <h4>Сверяйте выводы.</h4>
        <p>ИИ помогает подготовить вопросы, но может ошибаться.</p>
      </div>
      <div className="faq">
        <h3>Частые вопросы</h3>
        <details>
          <summary>Это заменяет консультацию юриста?</summary>
          <p>Нет. Разбор помогает заметить спорные условия. Юрист может учесть обстоятельства сделки и проверить выводы ИИ.</p>
        </details>
        <details>
          <summary>Как проверить, на чём основан вывод?</summary>
          <p>Сравните замечание с цитатой из договора. Если сервис подобрал норму, рядом будет ссылка на статью. Для некоторых рисков прямой ссылки на закон может не быть. <button className="link" onClick={onLaws} aria-haspopup="dialog">Какие законы учитываем</button></p>
        </details>
        <details>
          <summary>Какие документы поддерживаются?</summary>
          <p>Договоры в формате PDF, DOCX или TXT размером до 40 МБ. Для сверки цитат лучше выбрать файл, в котором можно выделить текст.</p>
        </details>
        <details>
          <summary>Можно ли сначала увидеть результат?</summary>
          <p>Да, можно <button className="link" onClick={onExample} aria-haspopup="dialog">выбрать пример отчёта</button> по одному из четырёх договоров без загрузки своего файла.</p>
        </details>
        <details>
          <summary>Что происходит с загруженным файлом?</summary>
          <p><FilePrivacy /></p>
        </details>
      </div>
    </div>
    <div className="final-check">
      <strong>Прежде чем подписать, проверьте.</strong>
      <button onClick={onCheck}>Проверить договор →</button>
    </div>
  </section>
}
