import CopyButton from './CopyButton'
const SUPPORT_EMAIL = 'sdm260493@gmail.com'

export default function ContactFooter() {
  return (
    <footer className="contact-footer" id="contact">
      <div>
        <strong>Есть вопрос или предложение?</strong>
        <p>Напишите нам. Не прикладывайте договор и личные данные.</p>
      </div>
      <CopyButton text={SUPPORT_EMAIL} className="contact-email">
        {SUPPORT_EMAIL} · Копировать
      </CopyButton>
    </footer>
  )
}
