import { useState } from 'react'
import Icon from './Icon'
import { demo } from '../example'
import { MAX_UPLOAD_MB } from '../api/documents'

function PrivacyExample() {
  const [masked, setMasked] = useState(true)
  return (
    <div className="proof" id="privacy">
      <header>
        <Icon name="shield" size={25} /> Как скрываются данные
      </header>
      <div className="mask-toggle" role="group" aria-label="Учебный пример обезличивания">
        <button aria-pressed={!masked} onClick={() => setMasked(false)}>
          Исходник
        </button>
        <button aria-pressed={masked} onClick={() => setMasked(true)}>
          Копия для проверки
        </button>
      </div>
      <div className="mock-document" aria-live="polite">
        <strong>2. Порядок оплаты</strong>
        <p>
          2.1. Исполнитель <mark>{masked ? '[ФИО_1]' : 'Иванов Иван Иванович'}</mark> направляет акт на
          адрес <mark>{masked ? '[ПОЧТА_1]' : 'client@example.org'}</mark>.
        </p>
        <p>2.2. Заказчик оплачивает услуги в течение 10 рабочих дней после подписания акта.</p>
      </div>
      <small>Вымышленный пример. Перед отправкой проверьте, все ли личные данные скрыты.</small>
    </div>
  )
}

export default function HowItWorks({ onCheck }) {
  return (
    <section className="container process" id="how">
      <div>
        <div className="eyebrow">Как это работает</div>
        <h2>Ваши данные под вашим контролем</h2>
        <ol>
          <li>
            <h3>Загрузите договор</h3>
            <p>
              Сервер прочитает PDF, DOCX или TXT до {MAX_UPLOAD_MB} МБ и скроет найденные имена, контакты
              и реквизиты. Нужен файл с текстовым слоем.
            </p>
          </li>
          <li>
            <h3>Проверьте обезличенную копию</h3>
            <p>
              Если в тексте остались личные данные, выделите и скройте их. Проверка договора начнётся
              только после вашего подтверждения.
            </p>
          </li>
          <li>
            <h3>Получите разбор договора</h3>
            <p>
              Сверьте риски с цитатами и статьями законов РФ. Скопируйте подходящие формулировки для
              переговоров и сохраните отчёт в PDF.
            </p>
          </li>
        </ol>
        <button className="link" onClick={onCheck}>
          {demo ? 'Попробовать демоверсию' : 'Выбрать файл'} <Icon name="arrow" size={17} />
        </button>
      </div>
      <PrivacyExample />
    </section>
  )
}
