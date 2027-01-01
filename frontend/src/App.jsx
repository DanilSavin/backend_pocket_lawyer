import { useState } from 'react'
import Hero from './components/Hero'
import { ContractTypes, Trust } from './components/LandingSections'
import HowItWorks from './components/HowItWorks'
import SiteHeader from './components/SiteHeader'
import ServiceDialog from './components/ServiceDialog'
import { useLawStatus } from './components/LawInfo'
import AnalysisResult from './components/AnalysisResult'
import ContactFooter from './components/ContactFooter'
import useDocumentAnalysis from './hooks/useDocumentAnalysis'
import useExamples from './hooks/useExamples'
import { demo } from './example'

export default function App() {
  const analysis = useDocumentAnalysis()
  const laws = useLawStatus()
  const [dialog, setDialog] = useState(null)
  const { sample, showExample, resetExample } = useExamples(analysis, setDialog)
  const result = sample?.report ?? analysis.result
  const activeExample = sample?.report ?? (demo ? analysis.result : null)
  const showPrivacy = () => setDialog({ kind: 'privacy' })
  const showLaws = () => setDialog({ kind: 'laws' })
  const chooseExample = () => setDialog({ kind: 'examples' })

  function openUpload(contract) {
    if (activeExample) goHome()
    if (demo && !contract) setDialog({ kind: 'examples', upload: true })
    else setDialog({ kind: 'upload', contract })
  }

  function goHome() {
    resetExample()
    analysis.clear()
    setDialog(null)
    window.scrollTo(0, 0)
  }

  function closeDialog() {
    if (analysis.loading) return
    if (dialog.kind === 'upload') analysis.clear()
    setDialog(null)
  }

  return (
    <>
      <SiteHeader
        result={result}
        sample={activeExample}
        onHome={goHome}
        onCheck={() => openUpload()}
        onPrivacy={showPrivacy}
      />
      <main>
        {result ? (
          <div className="container">
            <div className="report-nav">
              <button className="link back" onClick={goHome}>
                <span aria-hidden="true">←</span>{' '}
                {activeExample ? 'На главную' : 'Проверить другой договор'}
              </button>
              {activeExample && (
                <button className="link" onClick={chooseExample} aria-haspopup="dialog">
                  Другой пример <span aria-hidden="true">⌄</span>
                </button>
              )}
            </div>
            <AnalysisResult
              key={activeExample?.id ?? 'analysis'}
              result={result}
              file={sample?.file ?? analysis.file}
              sample={!!activeExample}
            />
          </div>
        ) : (
          <>
            <Hero
              onExample={showExample}
              onCheck={() => openUpload()}
              laws={laws}
              onLaws={showLaws}
              onArticle={(source) => setDialog({ kind: 'article', source })}
            />
            <HowItWorks onCheck={() => openUpload()} />
            <ContractTypes onSelect={openUpload} onExample={showExample} />
            <Trust
              onPrivacy={showPrivacy}
              onLaws={showLaws}
              onCheck={() => openUpload()}
              onExample={chooseExample}
            />
          </>
        )}
      </main>
      {!demo && (
        <div className="container">
          <ContactFooter />
        </div>
      )}
      {dialog && !(result && dialog.kind === 'upload') && (
        <ServiceDialog
          dialog={dialog}
          analysis={analysis}
          current={activeExample}
          laws={laws}
          onClose={closeDialog}
          onSelect={dialog.upload ? openUpload : showExample}
        />
      )}
    </>
  )
}
