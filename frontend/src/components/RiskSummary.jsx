const labels = {
  HIGH: 'Высокий риск',
  MEDIUM: 'Требует внимания',
  LOW: 'Низкий риск',
}

export default function RiskSummary({ result, filter, onSelect }) {
  const findings = result.findings ?? []
  const counts = { HIGH: 0, MEDIUM: 0, LOW: 0 }
  for (const finding of findings) counts[finding.severity || 'MEDIUM']++
  const choices = Object.keys(labels).filter((level) => counts[level])
  return (
    <div className={'risk ' + result.riskLevel}>
      <strong>{labels[result.riskLevel] || labels.MEDIUM}</strong>
      <span>Замечаний: {findings.length}</span>
      {choices.length > 1 && (
        <div className="levels" role="group" aria-label="Фильтр по уровню риска">
          {['ALL', ...choices].map((level) => (
            <button key={level} aria-pressed={filter === level} onClick={() => onSelect(level)}>
              {level === 'ALL' ? 'Все' : labels[level] + ' · ' + counts[level]}
            </button>
          ))}
        </div>
      )}
    </div>
  )
}
