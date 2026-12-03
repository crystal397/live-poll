// 백엔드와 주고받는 데이터 모양과 호출 함수. (백엔드 Dto.java 와 짝)

export type QuestionType = 'WORD_CLOUD' | 'OPEN_ENDED' | 'MULTIPLE_CHOICE' | 'SCALE'

export const TYPE_LABEL: Record<QuestionType, string> = {
  WORD_CLOUD: '워드클라우드',
  OPEN_ENDED: '주관식',
  MULTIPLE_CHOICE: '객관식',
  SCALE: '척도',
}

export interface QuestionView {
  id: number
  type: QuestionType
  title: string
  options: string[]
  maxEntries: number
  scaleMin: number
  scaleMax: number
  hideResultsInitially: boolean
}

export interface WordCount { text: string; count: number }
export interface AnswerItem { id: number; text: string; hidden: boolean; createdAt: string }
export interface Results {
  words: WordCount[] | null
  answers: AnswerItem[] | null
  counts: number[] | null
  average: number | null
}

/** 장면별로 올린 음악 파일 주소. null 이면 기본 곡. */
export interface Music { lobby: string | null; question: string | null }

export interface ParticipantState {
  version: number
  title: string
  backgroundUrl: string | null
  question: QuestionView | null
  submitted: boolean
}

export interface ScreenState {
  version: number
  code: string
  title: string
  backgroundUrl: string | null
  question: QuestionView | null
  questionIndex: number
  questionCount: number
  resultsHidden: boolean
  participantCount: number
  responseCount: number
  results: Results | null
  music: Music
}

export interface EventSummary {
  id: number
  code: string
  title: string
  backgroundUrl: string | null
  questionCount: number
  createdAt: string
}

export interface EventDetail {
  id: number
  code: string
  title: string
  backgroundUrl: string | null
  currentQuestionId: number | null
  resultsHidden: boolean
  questions: QuestionView[]
  music: Music
}

export interface AdminLive {
  version: number
  currentQuestionId: number | null
  resultsHidden: boolean
  question: QuestionView | null
  participantCount: number
  responseCount: number
  results: Results | null
}

export interface QuestionRequest {
  type: QuestionType
  title: string
  options?: string[]
  maxEntries?: number
  scaleMin?: number
  scaleMax?: number
  hideResultsInitially?: boolean
}

/** 서버가 {"message": "..."} 로 알려준 오류. message 는 화면에 그대로 보여줘도 된다. */
export class ApiError extends Error {
  readonly status: number
  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

async function request<T>(method: string, url: string, body?: unknown, headers: Record<string, string> = {}): Promise<T> {
  const init: RequestInit = { method, headers: { ...headers } }
  if (body instanceof FormData) {
    init.body = body
  } else if (body !== undefined) {
    init.body = JSON.stringify(body)
    ;(init.headers as Record<string, string>)['Content-Type'] = 'application/json'
  }
  let res: Response
  try {
    res = await fetch(url, init)
  } catch {
    throw new ApiError(0, '서버에 연결할 수 없어요. 인터넷 연결을 확인해 주세요.')
  }
  if (res.status === 204) return undefined as T
  if (!res.ok) {
    let message = `오류가 발생했어요 (${res.status})`
    try {
      const data = await res.json()
      if (data?.message) message = data.message
    } catch { /* 본문이 JSON 이 아니면 기본 문구 */ }
    throw new ApiError(res.status, message)
  }
  const type = res.headers.get('Content-Type') ?? ''
  return (type.includes('application/json') ? res.json() : res.text()) as Promise<T>
}

// ------------------------------------------------------------ 참가자·진행자 화면

export const publicApi = {
  /** 바뀐 게 없으면 undefined (서버가 204). */
  state: (code: string, version: number, pid: string) =>
    request<ParticipantState | undefined>('GET', `/api/p/${code}/state?v=${version}&pid=${encodeURIComponent(pid)}`),
  submit: (code: string, questionId: number, participantId: string, answers: string[]) =>
    request<void>('POST', `/api/p/${code}/responses`, { questionId, participantId, answers }),
  screen: (code: string) => request<ScreenState>('GET', `/api/p/${code}/screen`),
}

// ------------------------------------------------------------ 관리자

const TOKEN_KEY = 'livepoll.adminToken'

export const adminToken = {
  get: () => localStorage.getItem(TOKEN_KEY),
  set: (t: string) => localStorage.setItem(TOKEN_KEY, t),
  clear: () => localStorage.removeItem(TOKEN_KEY),
}

function admin<T>(method: string, url: string, body?: unknown): Promise<T> {
  return request<T>(method, url, body, { Authorization: `Bearer ${adminToken.get() ?? ''}` }).catch((e) => {
    if (e instanceof ApiError && e.status === 401) {
      adminToken.clear()
      window.dispatchEvent(new Event('livepoll:logout'))
    }
    throw e
  })
}

export const adminApi = {
  login: (password: string) => request<{ token: string }>('POST', '/api/admin/login', { password }),
  events: () => admin<EventSummary[]>('GET', '/api/admin/events'),
  createEvent: (title: string) => admin<EventDetail>('POST', '/api/admin/events', { title }),
  event: (id: number) => admin<EventDetail>('GET', `/api/admin/events/${id}`),
  renameEvent: (id: number, title: string) => admin<EventDetail>('PUT', `/api/admin/events/${id}`, { title }),
  deleteEvent: (id: number) => admin<void>('DELETE', `/api/admin/events/${id}`),
  uploadBackground: (id: number, file: File) => {
    const form = new FormData()
    form.append('file', file)
    return admin<EventDetail>('POST', `/api/admin/events/${id}/background`, form)
  },
  clearBackground: (id: number) => admin<EventDetail>('DELETE', `/api/admin/events/${id}/background`),
  uploadMusic: (id: number, scene: string, file: File) => {
    const form = new FormData()
    form.append('file', file)
    return admin<EventDetail>('POST', `/api/admin/events/${id}/music/${scene}`, form)
  },
  clearMusic: (id: number, scene: string) => admin<EventDetail>('DELETE', `/api/admin/events/${id}/music/${scene}`),
  addQuestion: (eventId: number, q: QuestionRequest) => admin<QuestionView>('POST', `/api/admin/events/${eventId}/questions`, q),
  updateQuestion: (questionId: number, q: QuestionRequest) => admin<QuestionView>('PUT', `/api/admin/questions/${questionId}`, q),
  deleteQuestion: (questionId: number) => admin<EventDetail>('DELETE', `/api/admin/questions/${questionId}`),
  reorder: (eventId: number, questionIds: number[]) =>
    admin<EventDetail>('PUT', `/api/admin/events/${eventId}/question-order`, { questionIds }),
  goTo: (eventId: number, questionId: number | null) => admin<EventDetail>('POST', `/api/admin/events/${eventId}/goto`, { questionId }),
  setResultsHidden: (eventId: number, hidden: boolean) =>
    admin<EventDetail>('POST', `/api/admin/events/${eventId}/results-hidden`, { hidden }),
  live: (eventId: number) => admin<AdminLive>('GET', `/api/admin/events/${eventId}/live`),
  hideResponse: (responseId: number, hidden: boolean) => admin<void>('POST', `/api/admin/responses/${responseId}/hidden`, { hidden }),
  resetResponses: (eventId: number) => admin<void>('DELETE', `/api/admin/events/${eventId}/responses`),
  exportCsv: async (eventId: number, code: string) => {
    const res = await fetch(`/api/admin/events/${eventId}/export.csv`, { headers: { Authorization: `Bearer ${adminToken.get() ?? ''}` } })
    if (!res.ok) throw new ApiError(res.status, 'CSV 를 내려받지 못했어요.')
    const url = URL.createObjectURL(await res.blob())
    const a = document.createElement('a')
    a.href = url
    a.download = `live-poll-${code}.csv`
    a.click()
    URL.revokeObjectURL(url)
  },
}

/** 다음 질문 / 이전 질문 / 대기 화면 이동. 진행자 화면 키보드와 관리자 화면 버튼이 같이 쓴다. */
export async function step(eventId: number, direction: 1 | -1): Promise<EventDetail> {
  const ev = await adminApi.event(eventId)
  const ids = ev.questions.map((q) => q.id)
  const index = ev.currentQuestionId == null ? -1 : ids.indexOf(ev.currentQuestionId)
  const next = index + direction
  if (next < 0) return adminApi.goTo(eventId, null)
  if (next >= ids.length) return ev
  return adminApi.goTo(eventId, ids[next])
}
