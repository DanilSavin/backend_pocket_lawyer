import { useLayoutEffect, useState } from 'react'
import { examples, sampleFile } from '../example'
function exampleAtLocation() {
  const match = examples.find((report) => window.location.hash === '#example/' + report.id)
  return match ? { report: match, file: sampleFile(match) } : null
}

export default function useExamples(analysis, setDialog) {
  const [sample, setSample] = useState(exampleAtLocation)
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
  }, [sample, analysis.loading, analysis.result, analysis.draft, setDialog])

  function showExample(report) {
    setDialog(null)
    analysis.clear()
    const path = '#example/' + report.id
    if (sample) window.history.replaceState(null, '', path)
    else window.history.pushState(null, '', path)
    setSample({ report, file: sampleFile(report) })
    window.scrollTo(0, 0)
  }

  function resetExample() {
    if (window.location.hash.startsWith('#example/')) window.history.replaceState(null, '', '#home')
    setSample(null)
  }

  return { sample, showExample, resetExample }
}
