import CopyButton from './CopyButton'
export default function FindingCard({
  finding,
  index,
  openedFindingAction,
  toggleFindingAction,
  showClause,
  selected,
}) {
  return (
    <div
      className={`finding ${finding.severity || 'MEDIUM'} ${selected ? 'selected' : ''}`}
      id={`finding-${index}`}
      tabIndex={-1}
    >
      <span className="level">
        {{ HIGH: 'Существенный риск', LOW: 'Низкий риск' }[finding.severity] || 'Стоит уточнить'}
      </span>
      <div>
        <h3> {finding.title} </h3>
        {(finding.clause || finding.quote) && (
          <button className="finding-clause" onClick={() => showClause(index)}>
            {finding.clause ? 'Показать пункт ' + finding.clause : 'Показать цитату'}
          </button>
        )}
        {finding.quote && <blockquote>«{finding.quote}»</blockquote>}
        {finding.related?.length > 0 && (
          <details>
            <summary>Другие фрагменты с этим риском ({finding.related.length})</summary>
            {finding.related.map((item, position) => (
              <div key={position}>
                <button className="finding-clause" onClick={() => showClause(index, item.quote)}>
                  {item.clause ? 'Показать пункт ' + item.clause : 'Показать цитату'}
                </button>
                <blockquote>«{item.quote}»</blockquote>
              </div>
            ))}
          </details>
        )}
        <b>Что это значит для вас</b>
        <p>{finding.description}</p>
        {finding.legalBasis?.length > 0 && (
          <section className="legal-basis">
            <h4>Нормы закона для сверки</h4>
            {finding.legalBasis.map((source) => (
              <details key={source.id}>
                <summary>
                  {source.citation} · {source.title}
                </summary>
                <p>{source.text}</p>
                <small>
                  {source.edition} · Текст загружен {source.retrievedOn.split('-').reverse().join('.')}
                </small>
                <a href={source.url} target="_blank" rel="noopener noreferrer">
                  Открыть источник ↗
                </a>
              </details>
            ))}
          </section>
        )}
        <b>Что можно сделать</b>
        <p>{finding.recommendation}</p>
        <div className="finding-actions">
          <button
            type="button"
            className="finding-action"
            aria-expanded={openedFindingAction === `${index}-explanation`}
            onClick={() => toggleFindingAction(index, 'explanation')}
          >
            Объяснить
          </button>
          <button
            type="button"
            className="finding-action"
            aria-expanded={openedFindingAction === `${index}-revision`}
            onClick={() => toggleFindingAction(index, 'revision')}
          >
            Предложить правку
          </button>
        </div>
        {openedFindingAction === `${index}-explanation` && (
          <div className="finding-detail">
            <strong>Простое объяснение</strong>
            <p>{finding.explanation || finding.description}</p>
          </div>
        )}
        {openedFindingAction === `${index}-revision` && (
          <div className="finding-detail">
            <strong>Вариант более безопасной редакции</strong>
            <p>{finding.suggestedRevision || finding.recommendation}</p>
            <CopyButton text={finding.suggestedRevision || finding.recommendation}>
              Скопировать правку
            </CopyButton>
            <small>
              Это пример для обсуждения со второй стороной, а не готовая юридическая консультация.
            </small>
          </div>
        )}
      </div>
    </div>
  )
}
