import { useEffect, useRef, useState } from 'react'

export default function CopyButton({ text, children, className = 'link' }) {
  const [message, setMessage] = useState('')
  const timer = useRef(null)
  useEffect(() => () => window.clearTimeout(timer.current), [])
  async function copy() {
    try {
      await navigator.clipboard.writeText(text)
      setMessage('Скопировано')
    } catch {
      setMessage('Выделите текст и скопируйте вручную.')
    }
    clearTimeout(timer.current)
    timer.current = setTimeout(() => setMessage(''), 3500)
  }
  return (
    <div>
      <button className={className} type="button" onClick={copy}>
        {children}
      </button>
      <div role="status">{message}</div>
    </div>
  )
}
