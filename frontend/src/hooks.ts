import { useEffect, useRef } from 'react'

/**
 * fn 을 intervalMs 마다 부른다. 이전 호출이 끝난 뒤에 다음 호출을 예약하므로 요청이 겹치지 않는다.
 * 탭이 백그라운드에 있으면(휴대폰 화면 꺼짐 등) 5초 간격으로 늦춰 서버 부담을 줄인다.
 */
export function usePolling(fn: () => Promise<void>, intervalMs: number, enabled = true) {
  const fnRef = useRef(fn)
  useEffect(() => {
    fnRef.current = fn
  })

  useEffect(() => {
    if (!enabled) return
    let stopped = false
    let timer: number | undefined

    const tick = async () => {
      try {
        await fnRef.current()
      } catch {
        // 일시적인 네트워크 오류는 다음 주기에 다시 시도한다.
      }
      if (stopped) return
      timer = window.setTimeout(tick, document.hidden ? Math.max(intervalMs, 5000) : intervalMs)
    }
    const wake = () => {
      if (!document.hidden && !stopped) {
        window.clearTimeout(timer)
        tick()
      }
    }

    tick()
    document.addEventListener('visibilitychange', wake)
    return () => {
      stopped = true
      window.clearTimeout(timer)
      document.removeEventListener('visibilitychange', wake)
    }
  }, [intervalMs, enabled])
}

/** 이 브라우저의 익명 참가자 번호. 이름과 연결되지 않고, 같은 질문에 두 번 답하는 것만 막는 데 쓴다. */
export function participantId(): string {
  const KEY = 'livepoll.participantId'
  let id = localStorage.getItem(KEY)
  if (!id) {
    id = typeof crypto.randomUUID === 'function'
      ? crypto.randomUUID()
      : Array.from(crypto.getRandomValues(new Uint8Array(16)), (b) => b.toString(16).padStart(2, '0')).join('')
    localStorage.setItem(KEY, id)
  }
  return id
}

export function joinUrl(code: string): string {
  return `${window.location.origin}/j/${code}`
}
