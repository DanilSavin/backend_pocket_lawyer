import { useLayoutEffect, useRef } from 'react'
import { examples } from '../example'
import { LawList, ArticlePreview } from './LawInfo'
import { FilePrivacy } from './LandingSections'
import UploadForm from './UploadForm'

export default function ServiceDialog({ dialog, analysis, laws, current, onClose, onSelect }) {
  const { kind } = dialog
  return (
    <Modal key={kind} kind={kind} onClose={onClose} loading={analysis.loading}>
      {kind === 'examples' && <ExamplePicker current={current} onSelect={onSelect} />}
      {kind === 'upload' && <UploadForm {...analysis} contract={dialog.contract} />}
      {kind === 'laws' && <LawList laws={laws} />}
      {kind === 'article' && <ArticlePreview source={dialog.source} />}
      {kind === 'privacy' && (
        <>
          <h2>Конфиденциальность</h2>
          <FilePrivacy />
          <button onClick={onClose}>Понятно</button>
        </>
      )}
    </Modal>
  )
}
function ExamplePicker({ current, onSelect }) {
  return (
    <div className="example-picker">
      <div className="eyebrow">Без загрузки файла</div>
      <h2>Примеры отчётов</h2>
      <p>Выберите договор, чтобы увидеть спорные пункты, ссылки на закон и варианты правок.</p>
      {examples.map((report, index) => (
        <button
          key={report.id}
          onClick={() => onSelect(report)}
          aria-current={report === current || undefined}
        >
          <span className="example-number" aria-hidden="true">
            0{index + 1}
          </span>
          <span>
            <strong>{report.name}</strong>
            <small>{report.topic}</small>
          </span>
          <span aria-hidden="true">{report === current ? '✓' : '→'}</span>
        </button>
      ))}
    </div>
  )
}

const dialogLabels = {
  examples: 'Примеры отчётов',
  upload: 'Проверка договора',

  privacy: 'Конфиденциальность',
  laws: 'Какие законы учитываем',
  article: 'Текст нормы из примера отчёта',
}

function Modal({ kind, onClose, loading, children }) {
  const ref = useRef(null)
  useLayoutEffect(() => {
    const element = ref.current
    element.showModal()
    return () => element.close()
  }, [])

  return (
    <dialog
      ref={ref}
      aria-label={dialogLabels[kind]}
      onCancel={(event) => {
        event.preventDefault()
        onClose()
      }}
      onClick={(event) => {
        if (event.target === event.currentTarget) onClose()
      }}
    >
      <div className="dialog-content">
        {!loading && (
          <button className="dialog-close" aria-label="Закрыть" onClick={onClose}>
            ×
          </button>
        )}
        {children}
      </div>
    </dialog>
  )
}
