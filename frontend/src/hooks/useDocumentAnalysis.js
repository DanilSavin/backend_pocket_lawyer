import { useReducer, useEffect } from 'react'
import { analyzeDocument, prepareDocument, discardDocument } from '../api/documents'
import { demo } from '../example'
import { analysisState, initialAnalysis } from '../analysisState'

export default function useDocumentAnalysis() {
  const [state, dispatch] = useReducer(analysisState, initialAnalysis)
  const { file, draft, phase } = state
  const loading = Boolean(phase)

  useEffect(() => {
    if (!draft) return
    const discard = () => {
      discardDocument(draft.id)
      dispatch({ type: 'expire', id: draft.id })
    }
    const timer = setTimeout(discard, Math.max(0, Date.parse(draft.expiresAt) - Date.now()))
    window.addEventListener('pagehide', discard)
    return () => {
      clearTimeout(timer)
      window.removeEventListener('pagehide', discard)
    }
  }, [draft])

  function clear() {
    if (draft) discardDocument(draft.id)
    dispatch({ type: 'reset' })
  }

  function select(next) {
    if (next && !loading && !draft) dispatch({ type: 'select', file: next })
  }

  async function submit(event, example) {
    event.preventDefault()
    if (!file || loading) return
    if (demo) {
      dispatch({ type: 'complete', file, result: example })
      window.scrollTo(0, 0)
      return
    }
    dispatch({ type: 'prepare' })
    try {
      dispatch({ type: 'prepared', draft: await prepareDocument(file) })
    } catch (e) {
      dispatch({
        type: 'failed',
        error: e.message || 'Не удалось подготовить договор. Попробуйте ещё раз.',
      })
    }
  }

  async function confirm(masks) {
    if (!draft || loading) return
    dispatch({ type: 'confirm' })
    try {
      const result = await analyzeDocument(draft.id, masks, (progress) =>
        dispatch({ type: 'progress', progress }),
      )
      const copy = new File([result.previewText], 'Договор.txt', { type: 'text/plain' })
      dispatch({ type: 'complete', result, file: copy })
      window.scrollTo(0, 0)
    } catch (e) {
      discardDocument(draft.id)
      dispatch({
        type: 'failed',
        error: e.message || 'Не удалось проверить договор. Загрузите файл заново.',
      })
    }
  }
  return { ...state, loading, select, clear, submit, confirm }
}
