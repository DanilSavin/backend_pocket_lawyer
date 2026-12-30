import { useState } from 'react'
import { analyzeDocument } from '../api/documents'
import { demo, example } from '../example'
export default function useDocumentAnalysis(){
  const [file,setFile]=useState(null)
  const [result,setResult]=useState(null)
  const [error,setError]=useState('')
  const [phase,setPhase]=useState('')
  const loading=Boolean(phase)
  function clear(){
    setFile(null)
    setResult(null)
    setError('')
  }
  function select(next){
    if (!next || loading) return
    clear()
    if (!/\.(pdf|docx|txt)$/i.test(next.name)) setError('Выберите PDF, DOCX или TXT.')
    else if (!next.size || next.size>40*1024*1024) setError('Выберите непустой файл размером до 40 МБ.')
    else setFile(next)
  }
  async function submit(event){
    event.preventDefault()
    if (!file || loading) return
    setPhase('waiting')
    setError('')
    try{
      if (demo) {
        await new Promise(resolve=>setTimeout(resolve,1100))
        setPhase('reading')
        await new Promise(resolve=>setTimeout(resolve,900))
        setResult(example)
      } else {
        setResult(await analyzeDocument(file,()=>setPhase('reading')))
      }
      window.scrollTo(0,0)
    } catch(e){
      setError(e.message || 'Не удалось проверить договор. Попробуйте ещё раз.')
    } finally {setPhase('')}
  }
  return {file,result,error,loading,phase,select,clear,submit}
}
