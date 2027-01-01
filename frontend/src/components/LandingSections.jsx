import { demo, examples } from '../example'
import { MAX_UPLOAD_MB } from '../api/documents'
import Icon from './Icon'

const questions = {
  rental: 'Может ли собственник поднять плату или войти без предупреждения?',
  services: 'Что будет с оплатой, если заказчик отменит проект?',
  employment: 'Когда придёт зарплата и сколько продлится испытание?',
  purchase: 'Когда доставят товар и что делать, если обнаружится дефект?',
}

export function ContractTypes({ onSelect, onExample }) {
  return (
    <section className="contracts" id="contracts">
      <div className="container">
        <div className="eyebrow">Примеры отчётов</div>
        <h2>Что вы собираетесь подписывать?</h2>
        <p>Посмотрите разбор вымышленного договора. Свой файл загружать не нужно.</p>
        <div className="contract-grid">
          {examples.map((report) => (
            <article className="contract-card" key={report.id}>
              <Icon name={report.id} size={26} />
              <h3>{report.name}</h3>
              <p>{questions[report.id]}</p>
              <button
                className="link"
                onClick={() => onExample(report)}
                aria-label={'Пример отчёта — ' + report.name}
              >
                Открыть пример <Icon name="arrow" size={16} />
              </button>
              {!demo && (
                <button className="outline" onClick={() => onSelect(report)} aria-haspopup="dialog">
                  Проверить свой
                </button>
              )}
            </article>
          ))}
        </div>
      </div>
    </section>
  )
}

export function FilePrivacy() {
  if (demo) return <p>В демоверсии используются только учебные договоры. Данные не отправляются.</p>
  return (
    <>
      <p>
        Наш сервер извлекает текст из файла и скрывает найденные личные данные. Проверьте копию и скройте
        всё, что сервис пропустил.
      </p>
      <p>
        Только после вашего подтверждения мы передадим текст внешнему сервису искусственного интеллекта
        (ИИ). Файл и его имя не передаём. Для длинных договоров ИИ также получает выводы по частям, чтобы
        составить резюме.
      </p>
      <p>
        Черновик доступен до 15 минут. После отмены или отправки на проверку он удаляется из списка
        черновиков.
      </p>
    </>
  )
}

export function Trust({ onCheck, onExample, onLaws, onPrivacy }) {
  return (
    <section className="container trust" id="faq">
      <div className="trust-grid">
        <div>
          <div className="eyebrow">Частые вопросы</div>
          <h2>Перед проверкой</h2>
          <p>
            Автоматическая проверка может пропустить важное условие. Сверяйте выводы с договором и
            обсуждайте сложные случаи с юристом.
          </p>
          <button className="link" onClick={onLaws} aria-haspopup="dialog">
            <Icon name="book" /> Что входит в правовую базу
          </button>
        </div>
        <div className="faq">
          <details>
            <summary>Как проверить, на чём основан вывод?</summary>
            <p>
              Нажмите на номер пункта, чтобы найти цитату в тексте. Если к замечанию подобрана норма,
              откройте её текст и источник. Для коммерческого риска прямой ссылки на закон может не быть.
            </p>
          </details>
          <details>
            <summary>Кто увидит мой договор?</summary>
            <p>
              Сервер получит файл, чтобы подготовить копию. На проверку во внешний сервис уйдёт только
              текст, который вы подтвердите.{' '}
              <button className="link" onClick={onPrivacy} aria-haspopup="dialog">
                Подробнее о конфиденциальности
              </button>
            </p>
          </details>
          <details>
            <summary>Можно ли проверить большой договор?</summary>
            <p>
              Да, до 1 000 000 знаков в PDF, DOCX или TXT до {MAX_UPLOAD_MB} МБ. Длинный текст проверяем
              по частям. Повторяющиеся замечания объединяем и сохраняем связанные цитаты в одном отчёте.
              Оставьте вкладку открытой до окончания проверки.
            </p>
          </details>
          <details>
            <summary>Подойдёт фотография или скан?</summary>
            <p>
              Нужен документ, в котором можно выделить и скопировать текст. Если в PDF только
              изображения, сначала распознайте текст и проверьте его.
            </p>
          </details>
          <details>
            <summary>Можно ли сначала увидеть результат?</summary>
            <p>
              Да.{' '}
              <button className="link" onClick={onExample} aria-haspopup="dialog">
                Откройте учебный отчёт
              </button>{' '}
              и попробуйте найти цитату, посмотреть статью и предложенную правку.
            </p>
          </details>
        </div>
      </div>
      <div className="final-check">
        <strong>Уточните спорные условия до подписи</strong>
        <button onClick={onCheck}>
          {demo ? 'Открыть демоверсию' : 'Проверить договор'} <Icon name="arrow" size={18} />
        </button>
      </div>
    </section>
  )
}
