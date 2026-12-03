import { QRCodeSVG } from 'qrcode.react'
import { useCallback, useEffect, useRef, useState } from 'react'
import { useParams } from 'react-router-dom'
import { adminApi, adminToken, ApiError, publicApi, step, type ScreenState } from '../api'
import { Backdrop } from '../components/Backdrop'
import { ResultView } from '../components/ResultView'
import { SoundControl } from '../components/SoundControl'
import { track } from '../music'
import { sound } from '../sound'
import { joinUrl, usePolling } from '../hooks'

/**
 * 프로젝터용 진행자 화면. 1초마다 결과를 새로 받는다.
 * 관리자로 로그인한 브라우저라면 키보드(또는 무선 프레젠터)로 질문을 넘길 수 있다.
 */
export function Present() {
  const { code = '' } = useParams()
  const [screen, setScreen] = useState<ScreenState | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [toast, setToast] = useState<string | null>(null)
  const [showHelp, setShowHelp] = useState(true)
  const eventId = useRef<number | null>(null)
  const busy = useRef(false)
  const [questionMusic, setQuestionMusic] = useStoredFlag('livepoll.sound.questionMusic', false)
  const [ding, setDing] = useStoredFlag('livepoll.sound.ding', true)
  usePollSound(screen, questionMusic, ding)

  usePolling(async () => {
    try {
      setScreen(await publicApi.screen(code))
      setError(null)
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) setError('행사를 찾을 수 없어요.')
      throw e
    }
  }, 1000)

  useEffect(() => {
    const t = window.setTimeout(() => setShowHelp(false), 6000)
    return () => window.clearTimeout(t)
  }, [])

  const flash = (message: string) => {
    setToast(message)
    window.setTimeout(() => setToast(null), 2500)
  }

  /** 관리자 API 는 행사 id 가 필요하다. 코드로 한 번 찾아 기억해 둔다. */
  const resolveEventId = useCallback(async () => {
    if (eventId.current != null) return eventId.current
    const events = await adminApi.events()
    const found = events.find((e) => e.code === code)
    if (!found) throw new ApiError(404, '행사를 찾을 수 없어요.')
    eventId.current = found.id
    return found.id
  }, [code])

  const control = useCallback(async (action: (id: number) => Promise<unknown>) => {
    if (!adminToken.get()) {
      flash('조작하려면 관리자 화면(/admin)에서 먼저 로그인하세요')
      return
    }
    if (busy.current) return
    busy.current = true
    try {
      await action(await resolveEventId())
      setScreen(await publicApi.screen(code))
    } catch (e) {
      flash(e instanceof Error ? e.message : '조작하지 못했어요')
    } finally {
      busy.current = false
    }
  }, [code, resolveEventId])

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.target instanceof HTMLInputElement || e.target instanceof HTMLTextAreaElement) return
      switch (e.key) {
        case 'ArrowRight': case 'PageDown': case ' ':
          e.preventDefault(); control((id) => step(id, 1)); break
        case 'ArrowLeft': case 'PageUp':
          e.preventDefault(); control((id) => step(id, -1)); break
        case 'h': case 'H': case 'b': case 'B':
          control((id) => adminApi.setResultsHidden(id, !screen?.resultsHidden)); break
        case 'f': case 'F':
          if (document.fullscreenElement) document.exitFullscreen()
          else document.documentElement.requestFullscreen().catch(() => {})
          break
        case '?':
          setShowHelp((s) => !s); break
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [control, screen?.resultsHidden])

  if (error) return <div className="present center"><h1>{error}</h1></div>
  if (!screen) return <div className="present center"><div className="spinner" /></div>

  const url = joinUrl(screen.code)
  const q = screen.question

  return (
    <Backdrop url={screen.backgroundUrl} className="present">
      {q == null ? (
        <div className="lobby">
          <h1 className="lobby-title">{screen.title}</h1>
          <div className="lobby-join">
            <div className="qr-box big"><QRCodeSVG value={url} size={300} marginSize={2} /></div>
            <div className="lobby-text">
              <p className="lobby-step">휴대폰 카메라로 QR을 찍거나</p>
              <p className="lobby-url">{window.location.host}</p>
              <p className="lobby-step">에서 코드를 입력하세요</p>
              <div className="lobby-code">{screen.code.slice(0, 3)} {screen.code.slice(3)}</div>
              <p className="lobby-count">지금 <b>{screen.participantCount}</b>명 접속</p>
            </div>
          </div>
        </div>
      ) : (
        <div className="stage">
          <header className="stage-header">
            <div className="stage-progress">{screen.questionIndex + 1} / {screen.questionCount}</div>
            <div className="stage-join">
              <span>{window.location.host} · 코드 <b>{screen.code}</b></span>
              <div className="qr-box small"><QRCodeSVG value={url} size={84} marginSize={1} /></div>
            </div>
          </header>
          <h1 className="stage-title">{q.title}</h1>
          <section className="stage-results">
            {screen.resultsHidden || !screen.results ? (
              <div className="collecting">
                <div className="collecting-count">{screen.responseCount}</div>
                <div>명이 답했어요</div>
              </div>
            ) : (
              <ResultView question={q} results={screen.results} />
            )}
          </section>
          <footer className="stage-footer">응답 {screen.responseCount}명 · 접속 {screen.participantCount}명</footer>
        </div>
      )}
      <SoundControl>
        <button className={`sound-toggle ${questionMusic ? 'on' : ''}`} onClick={() => setQuestionMusic(!questionMusic)}>
          질문 중 음악 {questionMusic ? '켬' : '끔'}
        </button>
        <button className={`sound-toggle ${ding ? 'on' : ''}`} onClick={() => setDing(!ding)}>
          새 답변 알림음 {ding ? '켬' : '끔'}
        </button>
      </SoundControl>
      {showHelp && (
        <div className="help">
          → / 스페이스 다음 · ← 이전 · H 결과 가리기/보이기 · F 전체화면 · M 음소거 · ? 도움말
        </div>
      )}
      {toast && <div className="toast">{toast}</div>}
    </Backdrop>
  )
}

/** 이 브라우저에 저장되는 켬/끔 설정. */
function useStoredFlag(key: string, initial: boolean): [boolean, (v: boolean) => void] {
  const [value, setValue] = useState(() => {
    const saved = localStorage.getItem(key)
    return saved == null ? initial : saved === '1'
  })
  return [value, (v: boolean) => {
    localStorage.setItem(key, v ? '1' : '0')
    setValue(v)
  }]
}

/**
 * 장면에 맞는 소리.
 * - 대기 화면: 대기 음악 / 질문 중: "질문 중 음악"을 켰을 때만 잔잔한 음악 (토크 진행에 방해되지 않게 기본은 조용히)
 * - 같은 질문에 새 답변이 들어오면 작은 "띵" (너무 자주 울리지 않게 0.4초에 한 번까지)
 */
function usePollSound(s: ScreenState | null, questionMusic: boolean, ding: boolean) {
  const loaded = s != null
  const onQuestion = s?.question != null
  const { lobby, question } = s?.music ?? { lobby: null, question: null }
  useEffect(() => {
    if (!loaded) return
    sound.playMusic(onQuestion ? (questionMusic ? track('question', question) : null) : track('lobby', lobby))
  }, [loaded, onQuestion, questionMusic, lobby, question])

  const last = useRef<{ question: number | null; count: number; at: number } | null>(null)
  const questionId = s?.question?.id ?? null
  const count = s?.responseCount ?? 0
  useEffect(() => {
    const before = last.current
    const now = Date.now()
    if (before && ding && questionId != null && before.question === questionId && count > before.count && now - before.at > 400) {
      sound.sfx('ding')
      last.current = { question: questionId, count, at: now }
      return
    }
    last.current = { question: questionId, count, at: before?.at ?? 0 }
  }, [questionId, count, ding])

  useEffect(() => () => sound.playMusic(null), [])
}
