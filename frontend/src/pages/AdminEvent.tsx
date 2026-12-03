import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import {
  adminApi, step, TYPE_LABEL,
  type AdminLive, type EventDetail, type QuestionRequest, type QuestionType, type QuestionView,
} from '../api'
import { ResultView } from '../components/ResultView'
import { MusicSlots } from '../components/SoundControl'
import { DEFAULT_MUSIC } from '../music'
import { joinUrl, usePolling } from '../hooks'

type Tab = 'questions' | 'live' | 'settings'

/** 연말 토크콘서트 질문 초안(진행 큐시트 문서)과 같은 8개. 버튼 한 번으로 추가한다. */
const TEMPLATE: QuestionRequest[] = [
  { type: 'WORD_CLOUD', title: '올해를 한 단어로 표현한다면?', maxEntries: 3 },
  { type: 'SCALE', title: '올해의 나에게 점수를 준다면?', scaleMin: 1, scaleMax: 10 },
  { type: 'OPEN_ENDED', title: '올해 가장 뿌듯했던 순간은?', hideResultsInitially: true },
  { type: 'OPEN_ENDED', title: '올해 가장 힘들었던 순간, 그리고 나를 버티게 해준 것은?', hideResultsInitially: true },
  { type: 'MULTIPLE_CHOICE', title: '올해의 명장면을 뽑는다면?', options: ['명장면 1 (수정해 주세요)', '명장면 2', '명장면 3', '명장면 4'] },
  { type: 'OPEN_ENDED', title: '올해 고마웠던 사람에게 한마디 (이름은 빼고)', hideResultsInitially: true },
  { type: 'WORD_CLOUD', title: '내년에 꼭 해보고 싶은 것 한 가지는?', maxEntries: 1 },
  { type: 'WORD_CLOUD', title: '내년의 나에게 한 줄 응원', maxEntries: 1 },
]

export function AdminEvent() {
  const id = Number(useParams().id)
  const [event, setEvent] = useState<EventDetail | null>(null)
  const [tab, setTab] = useState<Tab>('questions')
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => adminApi.event(id).then(setEvent).catch((e) => setError(e.message)), [id])
  useEffect(() => { load() }, [load])

  /** 버튼 동작 공통: 실행하고, 오류는 위에 보여주고, 끝나면 새로고침. */
  const run = useCallback(async (action: () => Promise<unknown>) => {
    setError(null)
    try {
      const result = await action()
      if (result && typeof result === 'object' && 'questions' in result) setEvent(result as EventDetail)
      else await load()
    } catch (e) {
      setError(e instanceof Error ? e.message : '실패했어요')
    }
  }, [load])

  if (!event) return <div className="admin-page">{error ? <p className="error">{error}</p> : <div className="spinner" />}</div>

  return (
    <div className="admin-page">
      <header className="admin-header">
        <div>
          <Link to="/admin" className="muted small">‹ 행사 목록</Link>
          <h1>{event.title}</h1>
          <div className="muted small">참가 코드 <b>{event.code}</b> · 참가 주소 {joinUrl(event.code)}</div>
        </div>
        <a className="btn primary" href={`/present/${event.code}`} target="_blank" rel="noreferrer">진행자 화면 열기 ↗</a>
      </header>

      <nav className="tabs">
        <button className={tab === 'questions' ? 'on' : ''} onClick={() => setTab('questions')}>질문 ({event.questions.length})</button>
        <button className={tab === 'live' ? 'on' : ''} onClick={() => setTab('live')}>진행 · 답변 관리</button>
        <button className={tab === 'settings' ? 'on' : ''} onClick={() => setTab('settings')}>배경 · 설정</button>
      </nav>
      {error && <p className="error">{error}</p>}

      {tab === 'questions' && <QuestionsTab event={event} run={run} />}
      {tab === 'live' && <LiveTab event={event} run={run} />}
      {tab === 'settings' && <SettingsTab event={event} run={run} />}
    </div>
  )
}

type Run = (action: () => Promise<unknown>) => Promise<void>

// ================================================================ 질문 탭

function QuestionsTab({ event, run }: { event: EventDetail; run: Run }) {
  const [editing, setEditing] = useState<number | 'new' | null>(null)
  const ids = event.questions.map((q) => q.id)

  const move = (index: number, delta: number) => {
    const next = [...ids]
    const [item] = next.splice(index, 1)
    next.splice(index + delta, 0, item)
    run(() => adminApi.reorder(event.id, next))
  }

  return (
    <div className="stack">
      {event.questions.length === 0 && (
        <div className="panel">
          <p>아직 질문이 없어요. 직접 만들거나, 연말 토크콘서트 질문 예시 8개를 한 번에 넣을 수 있어요.</p>
          <button className="btn" onClick={() => run(async () => {
            for (const q of TEMPLATE) await adminApi.addQuestion(event.id, q)
          })}>질문 예시 8개 넣기</button>
        </div>
      )}

      {event.questions.map((q, i) => (
        editing === q.id ? (
          <QuestionForm key={q.id} initial={q} onCancel={() => setEditing(null)}
            onSave={(req) => run(async () => { await adminApi.updateQuestion(q.id, req); setEditing(null) })} />
        ) : (
          <div key={q.id} className={`panel question-item ${event.currentQuestionId === q.id ? 'current' : ''}`}>
            <div className="question-no">{i + 1}</div>
            <div className="grow">
              <div className="question-item-title">{q.title}</div>
              <div className="muted small">
                {TYPE_LABEL[q.type]}
                {q.type === 'MULTIPLE_CHOICE' && ` · 보기 ${q.options.length}개`}
                {q.type === 'WORD_CLOUD' && ` · 1인 ${q.maxEntries}개`}
                {q.type === 'SCALE' && ` · ${q.scaleMin}~${q.scaleMax}`}
                {q.hideResultsInitially && ' · 결과 가린 채 시작'}
              </div>
            </div>
            <div className="row tight">
              <button className="icon" title="위로" disabled={i === 0} onClick={() => move(i, -1)}>↑</button>
              <button className="icon" title="아래로" disabled={i === ids.length - 1} onClick={() => move(i, 1)}>↓</button>
              <button className="btn small" onClick={() => setEditing(q.id)}>수정</button>
              <button className="btn small danger" onClick={() => {
                if (confirm(`"${q.title}" 질문과 답변을 삭제할까요?`)) run(() => adminApi.deleteQuestion(q.id))
              }}>삭제</button>
            </div>
          </div>
        )
      ))}

      {editing === 'new' ? (
        <QuestionForm onCancel={() => setEditing(null)}
          onSave={(req) => run(async () => { await adminApi.addQuestion(event.id, req); setEditing(null) })} />
      ) : (
        <button className="btn block dashed" onClick={() => setEditing('new')}>+ 질문 추가</button>
      )}
    </div>
  )
}

function QuestionForm({ initial, onSave, onCancel }: {
  initial?: QuestionView
  onSave: (req: QuestionRequest) => void
  onCancel: () => void
}) {
  const [type, setType] = useState<QuestionType>(initial?.type ?? 'WORD_CLOUD')
  const [title, setTitle] = useState(initial?.title ?? '')
  const [options, setOptions] = useState<string[]>(initial?.options.length ? initial.options : ['', ''])
  const [maxEntries, setMaxEntries] = useState(initial?.maxEntries ?? 1)
  const [scaleMin, setScaleMin] = useState(initial?.scaleMin ?? 1)
  const [scaleMax, setScaleMax] = useState(initial?.scaleMax ?? 10)
  const [hide, setHide] = useState(initial?.hideResultsInitially ?? false)

  return (
    <form className="panel question-form" onSubmit={(e) => {
      e.preventDefault()
      onSave({ type, title, options, maxEntries, scaleMin, scaleMax, hideResultsInitially: hide })
    }}>
      <div className="type-picker">
        {(Object.keys(TYPE_LABEL) as QuestionType[]).map((t) => (
          <button type="button" key={t} className={type === t ? 'on' : ''}
            onClick={() => { setType(t); if (t !== 'WORD_CLOUD' && t !== 'MULTIPLE_CHOICE') setMaxEntries(1) }}>
            {TYPE_LABEL[t]}
          </button>
        ))}
      </div>
      <input className="text-input" maxLength={300} placeholder="질문" autoFocus value={title} onChange={(e) => setTitle(e.target.value)} />

      {type === 'WORD_CLOUD' && (
        <label className="row">한 사람이 낼 수 있는 단어
          <select value={maxEntries} onChange={(e) => setMaxEntries(Number(e.target.value))}>
            {[1, 2, 3].map((n) => <option key={n} value={n}>{n}개</option>)}
          </select>
        </label>
      )}

      {type === 'MULTIPLE_CHOICE' && (
        <div className="stack">
          {options.map((o, i) => (
            <div key={i} className="row">
              <input className="text-input grow" maxLength={100} placeholder={`보기 ${i + 1}`} value={o}
                onChange={(e) => setOptions((os) => os.map((x, j) => (j === i ? e.target.value : x)))} />
              <button type="button" className="icon" disabled={options.length <= 2}
                onClick={() => setOptions((os) => os.filter((_, j) => j !== i))}>✕</button>
            </div>
          ))}
          <div className="row">
            <button type="button" className="btn small" disabled={options.length >= 8} onClick={() => setOptions((os) => [...os, ''])}>+ 보기 추가</button>
            <label className="row">복수 선택
              <select value={maxEntries} onChange={(e) => setMaxEntries(Number(e.target.value))}>
                {options.map((_, i) => <option key={i} value={i + 1}>{i === 0 ? '안 함' : `${i + 1}개까지`}</option>)}
              </select>
            </label>
          </div>
        </div>
      )}

      {type === 'SCALE' && (
        <label className="row">범위
          <select value={scaleMin} onChange={(e) => setScaleMin(Number(e.target.value))}>
            {[0, 1].map((n) => <option key={n} value={n}>{n}</option>)}
          </select>
          ~
          <select value={scaleMax} onChange={(e) => setScaleMax(Number(e.target.value))}>
            {[5, 7, 10].map((n) => <option key={n} value={n}>{n}</option>)}
          </select>
        </label>
      )}

      <label className="row check-row">
        <input type="checkbox" checked={hide} onChange={(e) => setHide(e.target.checked)} />
        이 질문은 결과를 가린 채 시작 (사회자가 골라 읽은 뒤 공개)
      </label>

      <div className="row end">
        <button type="button" className="btn ghost" onClick={onCancel}>취소</button>
        <button className="btn primary" disabled={!title.trim()}>저장</button>
      </div>
    </form>
  )
}

// ================================================================ 진행 탭

function LiveTab({ event, run }: { event: EventDetail; run: Run }) {
  const [live, setLive] = useState<AdminLive | null>(null)

  usePolling(async () => setLive(await adminApi.live(event.id)), 1500)

  const refresh = async () => setLive(await adminApi.live(event.id))
  const act = (action: () => Promise<unknown>) => run(async () => { await action(); await refresh() })

  const q = live?.question
  const textAnswers = q && (q.type === 'OPEN_ENDED' || q.type === 'WORD_CLOUD') ? live?.results?.answers ?? [] : []

  return (
    <div className="live-grid">
      <div className="stack">
        <div className="panel">
          <div className="row between">
            <b>지금 화면</b>
            <span className="muted small">접속 {live?.participantCount ?? 0}명</span>
          </div>
          <div className="row">
            <button className="btn" onClick={() => act(() => step(event.id, -1))}>← 이전</button>
            <button className="btn primary grow" onClick={() => act(() => step(event.id, 1))}>다음 →</button>
          </div>
          <button className={`btn block ${live?.resultsHidden ? 'primary' : ''}`}
            disabled={!q} onClick={() => act(() => adminApi.setResultsHidden(event.id, !live?.resultsHidden))}>
            {live?.resultsHidden ? '결과 공개하기' : '결과 가리기'}
          </button>
        </div>

        <div className="panel stack tight">
          <button className={`queue-item ${live?.currentQuestionId == null ? 'current' : ''}`}
            onClick={() => act(() => adminApi.goTo(event.id, null))}>
            <span className="question-no">⏸</span> 대기 화면 (QR 안내)
          </button>
          {event.questions.map((qq, i) => (
            <button key={qq.id} className={`queue-item ${live?.currentQuestionId === qq.id ? 'current' : ''}`}
              onClick={() => act(() => adminApi.goTo(event.id, qq.id))}>
              <span className="question-no">{i + 1}</span> {qq.title}
            </button>
          ))}
        </div>
      </div>

      <div className="stack">
        {!q ? (
          <div className="panel muted">대기 화면이 떠 있어요. 왼쪽에서 질문을 고르거나 "다음"을 누르세요.</div>
        ) : (
          <>
            <div className="panel">
              <div className="muted small">{TYPE_LABEL[q.type]} · 응답 {live?.responseCount ?? 0}명 {live?.resultsHidden && '· 결과 가려짐'}</div>
              <h2>{q.title}</h2>
              {live?.results && q.type !== 'OPEN_ENDED' && (
                <div className="admin-result"><ResultView question={q} results={live.results} /></div>
              )}
            </div>
            {textAnswers.length > 0 && (
              <div className="panel stack tight">
                <div className="muted small">답변 목록 (최신순) · 부적절한 답은 숨기면 큰 화면에서 바로 빠져요</div>
                {textAnswers.map((a) => (
                  <div key={a.id} className={`moderation-item ${a.hidden ? 'hidden' : ''}`}>
                    <span className="grow">{a.text}</span>
                    <button className="btn small" onClick={() => act(() => adminApi.hideResponse(a.id, !a.hidden))}>
                      {a.hidden ? '다시 보이기' : '숨기기'}
                    </button>
                  </div>
                ))}
              </div>
            )}
          </>
        )}
      </div>
    </div>
  )
}

// ================================================================ 설정 탭

function SettingsTab({ event, run }: { event: EventDetail; run: Run }) {
  const [title, setTitle] = useState(event.title)
  const navigate = useNavigate()

  return (
    <div className="stack">
      <form className="panel row" onSubmit={(e) => { e.preventDefault(); run(() => adminApi.renameEvent(event.id, title)) }}>
        <input className="text-input grow" maxLength={200} value={title} onChange={(e) => setTitle(e.target.value)} />
        <button className="btn" disabled={!title.trim() || title === event.title}>이름 바꾸기</button>
      </form>

      <div className="panel stack">
        <b>배경 이미지</b>
        <p className="muted small">진행자 화면과 참가자 휴대폰에 같이 쓰여요. 가로 1920px 정도의 PNG·JPG·WEBP, 10MB 이하. 글씨가 잘 보이도록 자동으로 어둡게 덮어요.</p>
        {event.backgroundUrl && <img className="bg-preview" src={event.backgroundUrl} alt="현재 배경" />}
        <div className="row">
          <label className="btn">
            이미지 올리기
            <input type="file" accept="image/png,image/jpeg,image/webp,image/gif" hidden onChange={(e) => {
              const file = e.target.files?.[0]
              if (file) run(() => adminApi.uploadBackground(event.id, file))
              e.target.value = ''
            }} />
          </label>
          {event.backgroundUrl && <button className="btn ghost" onClick={() => run(() => adminApi.clearBackground(event.id))}>배경 지우기</button>}
        </div>
      </div>

      <MusicSlots
        slots={[
          { scene: 'lobby', label: '대기 화면', hint: 'QR 안내가 떠 있을 때', uploaded: event.music.lobby, fallback: DEFAULT_MUSIC.lobby },
          { scene: 'question', label: '질문 중', hint: "진행자 화면에서 '질문 중 음악'을 켰을 때만", uploaded: event.music.question, fallback: DEFAULT_MUSIC.question },
        ]}
        onUpload={(scene, file) => run(() => adminApi.uploadMusic(event.id, scene, file))}
        onClear={(scene) => run(() => adminApi.clearMusic(event.id, scene))}
      />

      <div className="panel stack">
        <b>결과</b>
        <div className="row">
          <button className="btn" onClick={() => run(() => adminApi.exportCsv(event.id, event.code))}>CSV 내려받기 (엑셀)</button>
          <button className="btn danger" onClick={() => {
            if (confirm('모든 질문의 답변을 지울까요? 리허설이 끝난 뒤 본 행사 전에 쓰세요. 되돌릴 수 없어요.')) {
              run(() => adminApi.resetResponses(event.id))
            }
          }}>답변 모두 지우기 (리허설 후)</button>
        </div>
      </div>

      <div className="panel stack">
        <b>행사 삭제</b>
        <button className="btn danger" onClick={() => {
          if (confirm(`"${event.title}" 행사와 모든 질문·답변을 삭제할까요? 되돌릴 수 없어요.`)) {
            run(async () => { await adminApi.deleteEvent(event.id); navigate('/admin') })
          }
        }}>행사 삭제</button>
      </div>
    </div>
  )
}
