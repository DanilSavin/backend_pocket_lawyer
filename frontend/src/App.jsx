import { useLayoutEffect, useRef, useState } from 'react'
import Hero, { DocumentIcon } from './components/Hero'
import { ContractTypes, ExamplePicker, Trust, HowItWorks, FilePrivacy } from './components/LandingSections'
import { useLawStatus, LawList, ArticlePreview } from './components/LawInfo'
import UploadForm from './components/UploadForm'
import AnalysisResult from './components/AnalysisResult'
import ContactFooter from './components/ContactFooter'
import useDocumentAnalysis from './hooks/useDocumentAnalysis'
import { demo, examples, sampleFile } from './example'

function exampleAtLocation() {
  const match = examples.find(report => window.location.hash === '#example/' + report.id)
  return match ? { report: match, file: sampleFile(match) } : null
}

export default function App() {
  const analysis = useDocumentAnalysis()
  const laws = useLawStatus()
  const showLaws = () => setDialog({ kind: 'laws' })
  const [sample, setSample] = useState(exampleAtLocation)
  const [dialog, setDialog] = useState(null)
  const result = sample?.report ?? analysis.result
  const activeExample = sample?.report ?? (demo ? analysis.result : null)

  useLayoutEffect(() => {
    function followExample() {
      const next = exampleAtLocation()
      if (!next && !sample) return
      if (analysis.loading || analysis.result || analysis.draft) return
      setDialog(null)
      setSample(next)
      if (next) window.scrollTo(0, 0)
    }
    window.addEventListener('hashchange', followExample)
    return () => window.removeEventListener('hashchange', followExample)
  }, [sample, analysis.loading, analysis.result, analysis.draft])

  function chooseExample() {
    setDialog({ kind: 'examples' })
  }

  function openUpload(contract) {
    if (demo && !contract) setDialog({ kind: 'examples', upload: true })
    else setDialog({ kind: 'upload', contract })
  }

  function showExample(report) {
    setDialog(null)
    analysis.clear()
    const path = '#example/' + report.id
    if (sample) window.history.replaceState(null, '', path)
    else window.history.pushState(null, '', path)
    setSample({ report, file: sampleFile(report) })
    window.scrollTo(0, 0)
  }

  function goHome() {
    if (window.location.hash.startsWith('#example/')) window.history.replaceState(null, '', '#home')
    setSample(null)
    analysis.clear()
    setDialog(null)
    window.scrollTo(0, 0)
  }

  function closeDialog() {
    if (analysis.loading) return
    if (dialog.kind === 'upload') analysis.clear()
    setDialog(null)
  }

  return <>
    <header className="site-header" id="home">
      <div className="container header-content">
        <a className="brand" href="#home" onClick={result ? goHome : undefined}>
          <DocumentIcon />
          <span>Карманный юрист<small>Проверка договоров</small></span>
        </a>
        {result ? (
          <button className="link" onClick={() => setDialog({ kind: 'privacy' })}>О данных</button>
        ) : <>
          <nav aria-label="О сервисе">
            <button className="link" onClick={() => setDialog({ kind: 'how' })}>Как работает</button>
            <button className="link" onClick={chooseExample} aria-haspopup="dialog">Примеры отчётов</button>
            <a href="#faq">Частые вопросы</a>
          </nav>
          <button className="header-check" onClick={() => openUpload()}>
            <span>Проверить<span className="wide-only"> договор</span></span>
            <span aria-hidden="true">↗</span>
          </button>
        </>}
      </div>
    </header>
    <main>
      {result ? <div className="container">
        <div className="report-nav">
          <button className="link back" onClick={goHome}>
            <span aria-hidden="true">←</span> {activeExample ? 'На главную' : 'Проверить другой договор'}
          </button>
          {activeExample && <button className="link" onClick={chooseExample} aria-haspopup="dialog">
            Другой пример <span aria-hidden="true">⌄</span>
          </button>}
        </div>
        <AnalysisResult key={activeExample?.id ?? 'analysis'} result={result}
          file={sample?.file ?? analysis.file} sample={!!activeExample}/>
      </div> : <>
        <Hero onExample={chooseExample} onCheck={() => openUpload()} laws={laws} onLaws={showLaws}
          onArticle={source => setDialog({ kind: 'article', source })} />
        <ContractTypes onSelect={openUpload} onExample={showExample} />
        <Trust onLaws={showLaws} onCheck={() => openUpload()} onExample={chooseExample} />
      </>}
    </main>
    {!demo && <div className="container"><ContactFooter/></div>}
    {dialog && (!result || dialog.kind === 'privacy' || dialog.kind === 'examples') && (
      <Modal kind={dialog.kind} onClose={closeDialog} loading={analysis.loading}>
          {dialog.kind === 'examples' && <ExamplePicker current={activeExample}
            onSelect={dialog.upload ? openUpload : showExample} />}
          {dialog.kind === 'upload' && <UploadForm {...analysis} contract={dialog.contract}/>}
          {dialog.kind === 'laws' && <LawList laws={laws} />}
          {dialog.kind === 'article' && <ArticlePreview source={dialog.source} />}
          {dialog.kind === 'how' && <HowItWorks onCheck={() => openUpload()} />}
          {dialog.kind === 'privacy' && <>
            <h2>Что происходит с файлом</h2>
            <p><FilePrivacy /></p>
            <button onClick={closeDialog}>Понятно</button>
          </>}
      </Modal>
    )}
  </>
}

const dialogLabels = {
  examples: 'Примеры отчётов',
  upload: 'Проверка договора',
  how: 'Как проходит проверка',
  privacy: 'О данных',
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

  return <dialog ref={ref} aria-label={dialogLabels[kind]}
    onCancel={event => {
      event.preventDefault()
      onClose()
    }}
    onClick={event => {
      if (event.target === event.currentTarget) onClose()
    }}>
    <div className="dialog-content">
      {!loading && <button className="dialog-close" aria-label="Закрыть" onClick={onClose}>×</button>}
      {children}
    </div>
  </dialog>
}
