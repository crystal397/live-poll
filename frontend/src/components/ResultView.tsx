import type { QuestionView, Results } from '../api'
import { WordCloud } from './WordCloud'

/** 질문 유형에 맞는 결과 그림. 진행자 화면(big)과 관리자 화면(작게) 둘 다 쓴다. */
export function ResultView({ question, results }: { question: QuestionView; results: Results }) {
  switch (question.type) {
    case 'WORD_CLOUD':
      return results.words && results.words.length > 0
        ? <WordCloud words={results.words} />
        : <Empty />
    case 'OPEN_ENDED':
      return <AnswerWall answers={(results.answers ?? []).filter((a) => !a.hidden).map((a) => ({ id: a.id, text: a.text }))} />
    case 'MULTIPLE_CHOICE':
      return <ChoiceBars labels={question.options} counts={results.counts ?? []} />
    case 'SCALE':
      return <ScaleBars min={question.scaleMin} counts={results.counts ?? []} average={results.average} />
  }
}

function Empty() {
  return <div className="result-empty">첫 답변을 기다리고 있어요</div>
}

function AnswerWall({ answers }: { answers: { id: number; text: string }[] }) {
  if (answers.length === 0) return <Empty />
  // 화면에는 최근 24개까지. 글이 길수록 카드 글씨를 줄인다.
  return (
    <div className="answer-wall">
      {answers.slice(0, 24).map((a) => (
        <div key={a.id} className={`answer-card ${a.text.length > 80 ? 'long' : ''}`}>{a.text}</div>
      ))}
    </div>
  )
}

function ChoiceBars({ labels, counts }: { labels: string[]; counts: number[] }) {
  const total = counts.reduce((s, c) => s + c, 0)
  const max = Math.max(1, ...counts)
  return (
    <div className="choice-bars">
      {labels.map((label, i) => {
        const c = counts[i] ?? 0
        const isTop = c > 0 && c === max
        return (
          <div key={i} className={`choice-row ${isTop ? 'top' : ''}`}>
            <div className="choice-label">{label}</div>
            <div className="choice-track">
              <div className="choice-fill" style={{ width: `${(c / max) * 100}%` }} />
            </div>
            <div className="choice-count">
              {c}<span>{total > 0 ? ` · ${Math.round((c / total) * 100)}%` : ''}</span>
            </div>
          </div>
        )
      })}
    </div>
  )
}

function ScaleBars({ min, counts, average }: { min: number; counts: number[]; average: number | null }) {
  const max = Math.max(1, ...counts)
  return (
    <div className="scale">
      <div className="scale-average">
        <div className="scale-average-value">{average ?? '–'}</div>
        <div className="scale-average-label">평균</div>
      </div>
      <div className="scale-bars">
        {counts.map((c, i) => (
          <div key={i} className="scale-col">
            <div className="scale-count">{c > 0 ? c : ''}</div>
            <div className="scale-track">
              <div className="scale-fill" style={{ height: `${(c / max) * 100}%` }} />
            </div>
            <div className="scale-label">{min + i}</div>
          </div>
        ))}
      </div>
    </div>
  )
}
