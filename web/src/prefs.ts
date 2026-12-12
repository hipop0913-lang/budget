// 이 기기에만 두는 화면 설정 (안드로이드도 기기마다 따로): 테마 · 주 시작 요일 · 달력/주간 · 자산 화면 · 최근 입력 날짜
import { useEffect, useState } from 'preact/hooks'

export interface Prefs {
  pasteButton: boolean
  theme: 'light' | 'dark' | 'system'
  weekStart: number // 0 일요일, 1 월요일
  calendarView: 'month' | 'week'
  assetView: 'list' | 'cards'
  lastEntryDate: string
  lastEntrySavedOn: string
  homeBudgetOpen: boolean
  statsFixedOpen: boolean
}
const DEFAULTS: Prefs = { pasteButton: true, theme: 'system', weekStart: 0, calendarView: 'month', assetView: 'list', lastEntryDate: '', lastEntrySavedOn: '', homeBudgetOpen: false, statsFixedOpen: false }
const KEY = 'chagok.prefs'

function load(): Prefs {
  try { return { ...DEFAULTS, ...(JSON.parse(localStorage.getItem(KEY) ?? '{}') as Partial<Prefs>) } } catch { return { ...DEFAULTS } }
}
let prefs = load()
const subs = new Set<() => void>()
export const getPrefs = () => prefs
export function setPrefs(p: Partial<Prefs>) {
  prefs = { ...prefs, ...p }
  try { localStorage.setItem(KEY, JSON.stringify(prefs)) } catch { /* 저장 못 해도 이번엔 씀 */ }
  applyTheme()
  subs.forEach(f => f())
}
export function usePrefs(): Prefs {
  const [p, setP] = useState(prefs)
  useEffect(() => { const f = () => setP(prefs); subs.add(f); return () => { subs.delete(f) } }, [])
  return p
}

const dark = () => prefs.theme === 'dark' || (prefs.theme === 'system' && matchMedia('(prefers-color-scheme: dark)').matches)
/** html 에 data-theme 을 달아 색을 바꿈 (휴대폰 설정이면 시스템을 따라감) */
export function applyTheme() {
  const d = dark()
  document.documentElement.dataset.theme = d ? 'dark' : 'light'
  document.querySelectorAll('meta[name="theme-color"]').forEach(m => m.setAttribute('content', d ? '#1C1E23' : '#F6F6F9'))
}
export function watchSystemTheme() {
  applyTheme()
  matchMedia('(prefers-color-scheme: dark)').addEventListener?.('change', applyTheme)
}
