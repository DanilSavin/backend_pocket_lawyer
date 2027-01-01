import { useState } from 'react'
import { downloadReport } from '../api/documents'
import FindingCard from './FindingCard'
import DocumentPreview from './DocumentPreview'
import RiskSummary from './RiskSummary'
export default function AnalysisResult({ result, file, sample }) {
  const [openedFindingAction, setOpenedFindingAction] = useState(null)
  const [downloadingReport, setDownloadingReport] = useState(false)
  const [error, setError] = useState('')
  const [filter, setFilter] = useState('ALL')
  const [tab, setTab] = useState('risks')
  const [view, setView] = useState('analysis')
  const [relatedQuote, setRelatedQuote] = useState(null)
  const [selected, setSelected] = useState(null)
  const findings = result.findings || []
  function showClause(index, quote = null) {
    setRelatedQuote(quote)
    setSelected(index)
    setView('document')
    if (selected === index && quote === relatedQuote && view === 'document') {
      document
        .querySelector('.document-panel mark, .selected-excerpt')
        ?.scrollIntoView({ block: 'center' })
    }
  }

  function returnToFinding() {
    setView('analysis')
    if (selected === null || tab !== 'risks') return
    requestAnimationFrame(() => {
      const card = document.getElementById('finding-' + selected)
      card?.focus({ preventScroll: true })
      card?.scrollIntoView({ block: 'start' })
    })
  }
  function toggleFindingAction(index, action) {
    const next = `${index}-${action}`
    setOpenedFindingAction((current) => (current === next ? null : next))
  }
  async function handleDownload() {
    setDownloadingReport(true)
    setError('')
    try {
      await downloadReport(result)
    } catch (e) {
      setError(e.message)
    } finally {
      setDownloadingReport(false)
    }
  }
  return (
    <article className="result">
      <div className="file-toolbar">
        <div>
          <strong>{result.fileName}</strong>
          <span className="analysis-complete">
            {sample ? 'Учебный пример · ' + result.role : 'Разбор готов'}
          </span>
        </div>
        {!sample && (
          <button className="secondary" disabled={downloadingReport} onClick={handleDownload}>
            {downloadingReport ? 'Собираем PDF…' : 'Скачать PDF'}
          </button>
        )}
      </div>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      <div className="mobile-view-switch" aria-label="Режим просмотра">
        <button aria-pressed={view === 'analysis'} onClick={returnToFinding}>
          Разбор
        </button>
        <button aria-pressed={view === 'document'} onClick={() => setView('document')}>
          Документ
        </button>
      </div>
      <div className={`review-workspace view-${view}`}>
        <DocumentPreview
          file={file}
          relatedQuote={relatedQuote}
          previewText={result.previewText}
          view={view}
          findings={findings}
          selected={selected}
          onBack={returnToFinding}
        />
        <section className="analysis-panel">
          <div className="panel-heading">
            <h2>Разбор договора</h2>
          </div>
          <RiskSummary
            result={result}
            filter={tab === 'risks' ? filter : 'ALL'}
            onSelect={(level) => {
              setFilter(level)
              setSelected(null)
              setRelatedQuote(null)
              setOpenedFindingAction(null)
              setTab('risks')
            }}
          />
          <div className="result-tabs" role="tablist" aria-label="Разделы заключения">
            {[
              ['risks', `Риски · ${findings.length}`],
              ['summary', 'Резюме'],
              ['strengths', 'Сильные стороны · ' + (result.strengths?.length ?? 0)],
            ].map(([id, label]) => (
              <button
                id={`tab-${id}`}
                role="tab"
                aria-selected={tab === id}
                aria-controls="result-panel"
                key={id}
                onClick={() => setTab(id)}
              >
                {label}
              </button>
            ))}
          </div>
          <div
            id="result-panel"
            role="tabpanel"
            aria-labelledby={`tab-${tab}`}
            key={tab}
            className="tab-content"
          >
            {tab === 'risks' &&
              (findings.length ? (
                <div className="findings">
                  {findings.map(
                    (finding, index) =>
                      (filter === 'ALL' || (finding.severity || 'MEDIUM') === filter) && (
                        <FindingCard
                          key={index}
                          finding={finding}
                          index={index}
                          openedFindingAction={openedFindingAction}
                          toggleFindingAction={toggleFindingAction}
                          showClause={showClause}
                          selected={selected === index}
                        />
                      ),
                  )}
                </div>
              ) : (
                <p>
                  Нет замечаний с подтверждённой цитатой. Ознакомьтесь с резюме и проверьте оригинал.
                </p>
              ))}
            {tab === 'summary' && (
              <div className="summary">
                <h3>Главное о документе</h3>
                <p>{result.summary}</p>
              </div>
            )}
            {tab === 'strengths' && (
              <div className="strengths">
                <h3>Что защищает ваши интересы</h3>
                {result.strengths?.length ? (
                  <ul>
                    {result.strengths.map((text, i) => (
                      <li key={i}>{text}</li>
                    ))}
                  </ul>
                ) : (
                  <p>Сильные стороны договора не найдены.</p>
                )}
              </div>
            )}
          </div>
        </section>
      </div>
      <footer className="disclaimer">
        {result.disclaimer || 'Автоматическая проверка не заменяет консультацию юриста.'}
      </footer>
    </article>
  )
}
