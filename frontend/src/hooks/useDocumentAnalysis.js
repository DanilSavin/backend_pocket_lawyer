import { useState, useEffect } from 'react'
import { analyzeDocument, prepareDocument, discardDocument } from '../api/documents'
import { demo } from '../example'
export default function useDocumentAnalysis(){
  const [file,setFile]=useState(null)
  const [result,setResult]=useState(null)
  const [error,setError]=useState('')
  const [phase,setPhase]=useState('')
  const loading=Boolean(phase)
  const [draft,setDraft]=useState(null)
  useEffect(()=>{
    if (!draft) return
    const discard=()=>{
      discardDocument(draft.id)
      setDraft(null)
    }
    const timer=setTimeout(()=>{
      discard()
      setError('Время проверки истекло. Загрузите договор заново.')
    }, Math.max(0,Date.parse(draft.expiresAt)-Date.now()))
    window.addEventListener('pagehide',discard)
    return ()=>{
      clearTimeout(timer)
      window.removeEventListener('pagehide',discard)
    }
  },[draft])

  function clear(){
    if (draft) discardDocument(draft.id)
    setDraft(null)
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
  async function submit(event, example){
    event.preventDefault()
    if (!file || loading) return
    setPhase(demo?'waiting':'preparing')
    setError('')
    try{
      if (demo) {
        await new Promise(resolve=>setTimeout(resolve,1100))
        setPhase('reading')
        await new Promise(resolve=>setTimeout(resolve,900))
        setResult(example)
      } else {
        const prepared=await prepareDocument(file)
        setFile(null)
        setDraft(prepared)
      }
      window.scrollTo(0,0)
    } catch(e){
      setError(e.message || 'Не удалось проверить договор. Попробуйте ещё раз.')
    } finally {setPhase('')}
  }
  async function confirm(masks){
    if (!draft || loading) return
    setPhase('analyzing')
    setDraft(null)
    try{
      const answer=await analyzeDocument(draft.id,masks)
      setFile(new File([answer.previewText],'Договор.txt',{type:'text/plain'}))
      setResult(answer)
      window.scrollTo(0,0)
    } catch(e){
      discardDocument(draft.id)
      setError(e.message || 'Не удалось проверить договор. Загрузите файл заново.')
    } finally {setPhase('')}
  }
  return {file,result,draft,error,loading,phase,select,clear,submit,confirm}
}
