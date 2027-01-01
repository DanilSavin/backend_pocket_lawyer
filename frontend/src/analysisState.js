import { fileSizeError } from './api/documents.js'

export const initialAnalysis = {
  file: null,
  draft: null,
  result: null,
  progress: null,
  phase: '',
  error: '',
}

// The source file leaves state as soon as the server returns a masked draft.
// A confirmation consumes that draft even if the request later fails.
export function analysisState(state, action) {
  switch (action.type) {
    case 'reset':
      return initialAnalysis
    case 'select': {
      const file = action.file
      const error = /\.(pdf|docx|txt)$/i.test(file.name)
        ? fileSizeError(file.size)
        : 'Выберите PDF, DOCX или TXT.'
      return { ...initialAnalysis, file: error ? null : file, error }
    }
    case 'prepare':
      return { ...state, error: '', phase: 'preparing' }
    case 'prepared':
      return { ...initialAnalysis, draft: action.draft }
    case 'expire':
      if (state.draft?.id !== action.id) return state
      return { ...initialAnalysis, error: 'Время проверки истекло. Загрузите договор заново.' }
    case 'confirm':
      return { ...initialAnalysis, phase: 'analyzing' }
    case 'progress':
      return { ...state, progress: action.progress }
    case 'complete':
      return { ...initialAnalysis, file: action.file, result: action.result }
    case 'failed':
      return { ...initialAnalysis, file: state.file, error: action.error }
    default:
      throw new Error('Неизвестный этап проверки')
  }
}
