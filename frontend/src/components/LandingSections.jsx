import { demo } from '../example'

const contracts = [
  ['Аренда квартиры', 'Залог, выселение, коммунальные платежи.'],
  ['Оказание услуг', 'Оплата, приёмка, сроки, расторжение.'],
  ['Трудовой договор', 'Обязанности, зарплата, испытательный срок.'],
  ['Купля-продажа', 'Цена, передача, гарантии и условия оплаты.'],
]

export function ContractTypes({ onSelect }) {
  return <section className="container contracts">
    <div className="eyebrow">Ваш договор</div>
    <h2>Что вы собираетесь подписывать?</h2>
    <p>У каждого договора свои риски. Начните с подходящего типа документа.</p>
    <div className="contract-grid">
      {contracts.map(([title, text], index) => (
        <button key={title} onClick={() => onSelect(title)}>
          <span aria-hidden="true">0{index + 1}</span>
          <strong>{title}</strong>
          <span>{text}</span>
          <span aria-hidden="true">→</span>
        </button>
      ))}
    </div>
  </section>
}

export function HowItWorks({ onCheck }) {
  return <>
    <h2>Как проходит проверка</h2>
    <ol className="steps">
      <li><b>Выберите договор.</b> Подойдёт PDF, DOCX или TXT до 40 МБ. До подтверждения отправки файл остаётся на устройстве.</li>
      <li><b>Получите разбор.</b> ИИ выделит обязательства, сильные стороны и условия, которые стоит уточнить.</li>
      <li><b>Сверьте цитаты.</b> Откройте нужный пункт в оригинале и обсудите правки со второй стороной.</li>
    </ol>
    <button onClick={onCheck}>Проверить договор →</button>
  </>
}

export function FilePrivacy() {
  if (demo) return 'В демоверсии используется только учебный договор. Данные не отправляются.'
  return <>Только после вашего подтверждения сервер передаёт файл целиком в GigaChat для анализа.
    После обработки сервер запрашивает удаление файла из хранилища GigaChat. Успешное удаление не гарантировано.</>
}

export function Trust({ onCheck, onExample }) {
  return <section className="container trust" id="faq">
    <div className="eyebrow">Доверие и прозрачность</div>
    <h2>Ваш договор — ваши данные.</h2>
    <div className="trust-grid">
      <div className="privacy">
        <h3>Перед отправкой документа</h3>
        <h4>Оставьте только нужные данные.</h4>
        <p>Скройте лишние реквизиты, например номер паспорта и банковского счёта.</p>
        <h4>Проверьте условия обработки.</h4>
        <p>{demo ? 'В демоверсии отправка файлов отключена.' : 'После подтверждения файл целиком передаётся в GigaChat для анализа.'}</p>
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
          <summary>Какие документы поддерживаются?</summary>
          <p>Договоры в формате PDF, DOCX или TXT размером до 40 МБ. Для сверки цитат лучше выбрать файл, в котором можно выделить текст.</p>
        </details>
        <details>
          <summary>Можно ли сначала увидеть результат?</summary>
          <p>Да, можно <button className="link" onClick={onExample}>посмотреть пример отчёта</button> по вымышленному договору без загрузки своего файла.</p>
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
