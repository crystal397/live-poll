import cloud from 'd3-cloud'
import { useEffect, useRef, useState } from 'react'
import type { WordCount } from '../api'

const COLORS = ['#ffb347', '#7fd1c7', '#ff8a7a', '#b9a7ff', '#f4f1de', '#8cc8ff']

interface Placed { text: string; size: number; x: number; y: number; rotate: number; color: string }

/**
 * 많이 나온 단어일수록 크게 그린다. 배치는 d3-cloud 가 나선형으로 빈자리를 찾아 계산한다.
 * 단어 목록이나 화면 크기가 바뀔 때만 다시 계산한다(1초마다 폴링해도 깜빡이지 않도록).
 */
export function WordCloud({ words }: { words: WordCount[] }) {
  const boxRef = useRef<HTMLDivElement>(null)
  const [size, setSize] = useState({ w: 0, h: 0 })
  const [placed, setPlaced] = useState<Placed[]>([])
  const key = JSON.stringify(words)

  useEffect(() => {
    const el = boxRef.current
    if (!el) return
    const ro = new ResizeObserver(([entry]) => {
      const { width, height } = entry.contentRect
      setSize((s) => (Math.abs(s.w - width) > 4 || Math.abs(s.h - height) > 4 ? { w: width, h: height } : s))
    })
    ro.observe(el)
    return () => ro.disconnect()
  }, [])

  useEffect(() => {
    if (size.w < 50 || size.h < 50 || words.length === 0) return
    const max = Math.max(...words.map((w) => w.count))
    const base = Math.min(size.w, size.h)
    let cancelled = false

    const run = (scale: number) => {
      const big = base * 0.2 * scale
      const small = Math.max(16, base * 0.045 * scale)
      cloud<cloud.Word & { count: number; color: string }>()
        .size([size.w, size.h])
        .words(words.map((w, i) => ({
          text: w.text,
          count: w.count,
          color: COLORS[i % COLORS.length],
          // 개수의 제곱근에 비례해 커지게 해서 1등 단어만 너무 커지지 않게 한다
          size: small + (big - small) * Math.sqrt((w.count - 0) / max),
        })))
        .padding(4)
        .rotate(0) // 한글은 세로로 돌리면 읽기 어려워서 모두 가로로 둔다
        .font('Pretendard, "Apple SD Gothic Neo", "Malgun Gothic", "Noto Sans KR", sans-serif')
        .fontWeight(800)
        .fontSize((d) => d.size ?? 16)
        .random(() => 0.5)
        .on('end', (out) => {
          if (cancelled) return
          // 다 못 그렸으면 글씨를 줄여서 한 번 더
          if (out.length < words.length && scale > 0.45) {
            run(scale * 0.8)
            return
          }
          setPlaced(out.map((d) => ({
            text: d.text ?? '', size: d.size ?? 16, x: d.x ?? 0, y: d.y ?? 0, rotate: d.rotate ?? 0, color: d.color,
          })))
        })
        .start()
    }
    run(1)
    return () => { cancelled = true }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key, size.w, size.h])

  return (
    <div className="wordcloud" ref={boxRef}>
      <svg width={size.w} height={size.h}>
        <g transform={`translate(${size.w / 2},${size.h / 2})`}>
          {(words.length > 0 ? placed : []).map((p) => (
            <text
              key={p.text}
              className="wordcloud-word"
              textAnchor="middle"
              transform={`translate(${p.x},${p.y}) rotate(${p.rotate})`}
              style={{ fontSize: p.size, fill: p.color }}
            >
              {p.text}
            </text>
          ))}
        </g>
      </svg>
    </div>
  )
}
