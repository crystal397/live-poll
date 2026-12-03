import type { Track } from './sound'

/** 기본 배경 음악 (frontend/public/music, 출처는 MUSIC_CREDITS.md). 관리자가 파일을 올리면 그 장면은 올린 파일로 바뀐다. */
const credit = (title: string) => `"${title}" Kevin MacLeod (incompetech.com) · CC BY 3.0`

export const DEFAULT_MUSIC = {
  lobby: { url: '/music/lobby-easy-lemon.mp3', title: 'Easy Lemon' },
  question: { url: '/music/question-local-forecast-slower.mp3', title: 'Local Forecast - Slower' },
} as const

export type MusicScene = keyof typeof DEFAULT_MUSIC

export function track(scene: MusicScene, uploaded: string | null | undefined): Track {
  return uploaded ? { url: uploaded, credit: null } : { url: DEFAULT_MUSIC[scene].url, credit: credit(DEFAULT_MUSIC[scene].title) }
}
