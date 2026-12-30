import { useLayoutEffect, useRef, useState } from 'react'
import Hero, { DocumentIcon } from './components/Hero'
import { ContractTypes, Trust, HowItWorks, FilePrivacy } from './components/LandingSections'
import UploadForm from './components/UploadForm'
import AnalysisResult from './components/AnalysisResult'
import ContactFooter from './components/ContactFooter'
import useDocumentAnalysis from './hooks/useDocumentAnalysis'
import { demo, example, sampleFile } from './example'

export default function App() {
  const analysis = useDocumentAnalysis()
  const [sample, setSample] = useState(null)
  const [dialog, setDialog] = useState(null)
  const result = sample ? example : analysis.result

  function openUpload(contract) {
    setDialog({ kind: 'upload', contract })
  }

  function showExample() {
    setSample(sampleFile())
    window.scrollTo(0, 0)
  }

  function goHome() {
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
            <button className="link" onClick={showExample}>Пример отчёта</button>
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
        <button className="link back" onClick={goHome}>
          {sample ? 'К выбору договора' : 'Проверить другой договор'}
        </button>
        <AnalysisResult result={result} file={sample || analysis.file} sample={demo || !!sample}/>
      </div> : <>
        <Hero onExample={showExample} onCheck={() => openUpload()} />
        <ContractTypes onSelect={openUpload} />
        <Trust onCheck={() => openUpload()} onExample={showExample} />
      </>}
    </main>
    {!demo && <div className="container"><ContactFooter/></div>}
    {dialog && (!result || dialog.kind === 'privacy') && (
      <Modal kind={dialog.kind} onClose={closeDialog} loading={analysis.loading}>
          {dialog.kind === 'upload' && <UploadForm {...analysis} contract={dialog.contract}/>}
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
  upload: 'Проверка договора',
  how: 'Как проходит проверка',
  privacy: 'О данных',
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
