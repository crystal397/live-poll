import { useRef, useState } from 'react'
import { useParams } from 'react-router-dom'
import { ApiError, publicApi, type ParticipantState, type QuestionView } from '../api'
import { Backdrop } from '../components/Backdrop'
import { participantId, usePolling } from '../hooks'

/** 참가자 휴대폰 화면. 진행자가 띄운 질문이 1.5초 안에 자동으로 나타난다. */
export function Join() {
  const { code = '' } = useParams()
  const pid = useRef(participantId()).current
  const version = useRef(-1)
  const [state, setState] = useState<ParticipantState | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [offline, setOffline] = useState(false)
  // 방금 낸 질문 id. 서버가 다음 상태를 줄 때까지 "제출 완료"를 보여주기 위함.
  const [justSubmitted, setJustSubmitted] = useState<number | null>(null)

  usePolling(async () => {
    try {
      const next = await publicApi.state(code, version.current, pid)
      setOffline(false)
      if (next) {
        version.current = next.version
        setState(next)
        setError(null)
        // 질문이 바뀌었거나 관리자가 결과를 초기화했다면 서버의 submitted 값을 그대로 따른다.
        setJustSubmitted(null)
      }
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) setError('행사를 찾을 수 없어요. 코드를 다시 확인해 주세요.')
      else setOffline(true)
      throw e
    }
  }, 1500, !error)

  if (error) {
    return (
      <div className="phone-page center">
        <div className="home-card"><p>{error}</p><a className="btn block" href="/">코드 다시 입력</a></div>
      </div>
    )
  }
  if (!state) {
    return <div className="phone-page center"><div className="spinner" /></div>
  }

  const q = state.question
  const submitted = q != null && (state.submitted || justSubmitted === q.id)

  return (
    <Backdrop url={state.backgroundUrl} className="phone-page">
      <header className="phone-header">{state.title}</header>
      {offline && <div className="offline">연결이 불안정해요. 다시 연결하는 중…</div>}
      <main className="phone-main">
        {q == null ? (
          <div className="waiting">
            <div className="pulse-dot" />
            <h2>곧 질문이 시작돼요</h2>
            <p className="muted">이 화면을 켜 두세요. 질문이 나오면 자동으로 바뀝니다.</p>
          </div>
        ) : submitted ? (
          <div className="waiting">
            <div className="check">✓</div>
            <h2>답변이 전달됐어요</h2>
            <p className="muted">앞 화면을 봐 주세요. 다음 질문이 나오면 자동으로 바뀝니다.</p>
          </div>
        ) : (
          <AnswerForm
            key={q.id}
            question={q}
            onSubmit={async (answers) => {
              try {
                await publicApi.submit(code, q.id, pid, answers)
                setJustSubmitted(q.id)
              } catch (e) {
                if (e instanceof ApiError && e.status === 409 && e.message.includes('이미 답')) {
                  setJustSubmitted(q.id)
                  return
                }
                throw e
              }
            }}
          />
        )}
      </main>
      <footer className="phone-footer">익명으로 참여 중</footer>
    </Backdrop>
  )
}

function AnswerForm({ question: q, onSubmit }: { question: QuestionView; onSubmit: (answers: string[]) => Promise<void> }) {
  const [words, setWords] = useState<string[]>(Array(q.maxEntries).fill(''))
  const [text, setText] = useState('')
  const [picked, setPicked] = useState<number[]>([])
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState<string | null>(null)

  const answers: string[] =
    q.type === 'WORD_CLOUD' ? words.map((w) => w.trim()).filter(Boolean)
      : q.type === 'OPEN_ENDED' ? (text.trim() ? [text.trim()] : [])
        : picked.map(String)

  const toggle = (value: number) => {
    if (q.maxEntries <= 1) setPicked([value])
    else setPicked((p) => (p.includes(value) ? p.filter((v) => v !== value) : p.length < q.maxEntries ? [...p, value] : p))
  }

  const submit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (answers.length === 0 || busy) return
    setBusy(true)
    setMessage(null)
    try {
      await onSubmit(answers)
    } catch (err) {
      setMessage(err instanceof Error ? err.message : '제출하지 못했어요.')
      setBusy(false)
    }
  }

  return (
    <form className="answer-form" onSubmit={submit}>
      <h2 className="question-title">{q.title}</h2>

      {q.type === 'WORD_CLOUD' && (
        <div className="stack">
          <p className="muted small">단어 {q.maxEntries > 1 ? `${q.maxEntries}개까지` : '하나'} · 25자 이내</p>
          {words.map((w, i) => (
            <input
              key={i}
              className="text-input"
              maxLength={25}
              placeholder={`단어 ${i + 1}`}
              value={w}
              onChange={(e) => setWords((ws) => ws.map((x, j) => (j === i ? e.target.value : x)))}
            />
          ))}
        </div>
      )}

      {q.type === 'OPEN_ENDED' && (
        <div className="stack">
          <textarea
            className="text-input"
            rows={5}
            maxLength={300}
            placeholder="자유롭게 적어 주세요"
            value={text}
            onChange={(e) => setText(e.target.value)}
          />
          <p className="muted small right">{text.length} / 300</p>
        </div>
      )}

      {q.type === 'MULTIPLE_CHOICE' && (
        <div className="stack">
          {q.maxEntries > 1 && <p className="muted small">{q.maxEntries}개까지 고를 수 있어요</p>}
          {q.options.map((o, i) => (
            <button type="button" key={i} className={`option ${picked.includes(i) ? 'picked' : ''}`} onClick={() => toggle(i)}>
              {o}
            </button>
          ))}
        </div>
      )}

      {q.type === 'SCALE' && (
        <div className="scale-picker">
          {Array.from({ length: q.scaleMax - q.scaleMin + 1 }, (_, i) => q.scaleMin + i).map((v) => (
            <button type="button" key={v} className={`option square ${picked.includes(v) ? 'picked' : ''}`} onClick={() => toggle(v)}>
              {v}
            </button>
          ))}
        </div>
      )}

      {message && <p className="error">{message}</p>}
      <button className="btn primary block big" disabled={answers.length === 0 || busy}>
        {busy ? '보내는 중…' : '제출하기'}
      </button>
    </form>
  )
}
