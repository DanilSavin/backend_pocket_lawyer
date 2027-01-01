import { MAX_UPLOAD_MB } from '../api/documents'
import PrivacyReview from './PrivacyReview'
import { useState } from 'react'
import { demo, sampleFile } from '../example'

export default function UploadForm({
  file,
  loading,
  phase,
  error,
  select,
  clear,
  submit,
  contract,
  draft,
  confirm,
  progress,
}) {
  const [dragging, setDragging] = useState(false)
  if (draft) return <PrivacyReview draft={draft} onConfirm={confirm} onCancel={clear} />
  if (loading) return <Progress phase={phase} progress={progress} file={file} />
  return (
    <form
      className={'upload ' + (dragging ? 'drag' : '')}
      onSubmit={(event) => submit(event, contract)}
      onDragOver={(e) => {
        e.preventDefault()
        if (!demo && !loading) setDragging(true)
      }}
      onDragLeave={() => setDragging(false)}
      onDrop={(e) => {
        e.preventDefault()
        setDragging(false)
        if (!demo && !loading) select(e.dataTransfer.files[0])
      }}
    >
      <Folder />
      <h2>{file ? file.name : contract?.name || 'Выберите договор'}</h2>
      <p role="status">
        {file
          ? demo
            ? 'Учебный договор · Без отправки данных'
            : (file.size / 1024 / 1024).toLocaleString('ru', { maximumFractionDigits: 2 }) +
              ' МБ · Файл ещё не отправлен'
          : demo
            ? 'Попробуйте проверку на вымышленном договоре.'
            : `Перетащите сюда PDF, DOCX или TXT до ${MAX_UPLOAD_MB} МБ`}
      </p>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {file ? (
        <>
          <button key="submit" type="submit">
            {demo ? 'Открыть учебный разбор' : 'Скрыть данные и проверить текст'}
          </button>
          <button className="link" type="button" onClick={clear}>
            Убрать файл
          </button>
        </>
      ) : demo ? (
        <button type="button" onClick={() => select(sampleFile(contract))}>
          Выбрать учебный файл
        </button>
      ) : (
        <label className="choose">
          Выбрать файл
          <input
            type="file"
            accept=".pdf,.docx,.txt"
            onChange={(e) => {
              select(e.target.files[0])
              e.target.value = ''
            }}
          />
        </label>
      )}
      <div className="notice">
        <svg
          width="20"
          height="22"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="1.7"
          aria-hidden="true"
        >
          <rect x="4" y="10" width="16" height="12" rx="3" />
          <path d="M7 10V7a5 5 0 0 1 10 0v3M12 14v4" />
        </svg>
        {demo
          ? 'Ваши файлы не нужны. В демоверсии ничего не отправляется.'
          : 'Сервер скроет найденные личные данные. Вы сможете проверить копию до отправки во внешний сервис. Скан без текстового слоя не подойдёт.'}
      </div>
    </form>
  )
}

function Progress({ phase, progress, file }) {
  const preparing = phase === 'preparing'
  const multiple = phase === 'analyzing' && progress?.total > 1
  const merging = multiple && progress.completed === progress.total
  let detail = file?.name || 'Проверенная копия договора'
  if (multiple)
    detail = merging
      ? 'Все части проверены'
      : `Проверяем часть ${progress.completed + 1} из ${progress.total}`

  return (
    <section
      className="upload processing"
      role="status"
      onDragOver={(e) => e.preventDefault()}
      onDrop={(e) => e.preventDefault()}
    >
      <div className="scan" aria-hidden="true">
        <i />
        <i />
        <i />
        <i />
      </div>
      <h2>{preparing ? 'Скрываем данные' : merging ? 'Собираем единый отчёт' : 'Проверяем договор'}</h2>
      <p>{detail}</p>
      <progress
        aria-label="Подготовка разбора"
        value={multiple ? progress.completed : undefined}
        max={multiple ? progress.total : 1}
      />
      <small>
        {preparing
          ? 'Готовим копию для просмотра. Проверка ещё не началась.'
          : 'Оставьте вкладку открытой. Проверка может занять несколько минут.'}
      </small>
    </section>
  )
}

function Folder() {
  return (
    <svg className="folder" viewBox="0 0 180 120" width="168" height="112" aria-hidden="true">
      <ellipse cx="90" cy="108" rx="72" ry="7" fill="#e1ede7" />
      <path d="M26 94V36Q26 28 34 28H68L79 39H149Q157 39 157 47V94Z" fill="#166258" />
      <g transform="rotate(-9 92 64)">
        <rect x="55" y="9" width="80" height="86" rx="6" fill="#e2eee7" stroke="#90b6a7" />
      </g>
      <g transform="rotate(6 96 64)">
        <rect x="57" y="8" width="80" height="88" rx="6" fill="white" stroke="#a2c2b7" />
        <path
          d="M69 23h26m-26 10h52M69 41h44M69 49h32"
          stroke="#8ab6a7"
          strokeWidth="3"
          strokeLinecap="round"
        />
      </g>
      <path
        d="M21 57Q20 51 27 51H73L84 59H154Q162 59 160 66L153 99Q152 105 145 105H37Q30 105 29 99Z"
        fill="#6db39d"
      />
      <circle cx="91" cy="81" r="15" fill="white" />
      <path
        d="M91 89V74m-6 6 6-6 6 6"
        fill="none"
        stroke="#11685e"
        strokeWidth="2.4"
        strokeLinecap="round"
      />
    </svg>
  )
}
