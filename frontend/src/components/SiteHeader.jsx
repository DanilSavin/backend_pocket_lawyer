import Icon from './Icon'
import { demo } from '../example'

export default function SiteHeader({ result, sample, onHome, onCheck, onPrivacy }) {
  return (
    <header className="site-header" id="home">
      <div className="container header-content">
        <a className="brand" href="#home" onClick={result ? onHome : undefined}>
          <span className="document-icon">
            <Icon name="file" size={26} />
          </span>
          Карманный юрист
        </a>
        {!result && (
          <nav aria-label="О сервисе">
            <a href="#how">Как работает</a>
            <a href="#contracts">Примеры отчётов</a>
            <button className="link" onClick={onPrivacy} aria-haspopup="dialog">
              О данных
            </button>
            <a href="#faq">Вопросы</a>
          </nav>
        )}
        {result && !sample ? (
          <button className="link" onClick={onPrivacy}>
            О данных
          </button>
        ) : (
          <button className="header-check" onClick={onCheck} aria-haspopup="dialog">
            {demo ? (
              'Демоверсия'
            ) : (
              <span>
                Проверить<span className="wide-only">{sample ? ' свой договор' : ' договор'}</span>
              </span>
            )}
            <span aria-hidden="true">↗</span>
          </button>
        )}
      </div>
    </header>
  )
}
