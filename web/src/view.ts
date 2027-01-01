// 보고 있는 달 · 탭 · 고른 날 (안드로이드 LedgerViewModel.view 와 같은 움직임). 가계부와 통계가 같이 씀
import { useEffect, useState } from 'preact/hooks'
import { YM, addMonths, periodOf, periodStart, todaySeoul, ymKey } from './model'
import { getState } from './store'

/** day: 화면이 알고 있는 오늘. 켜 둔 채 자정을 넘기면 rollDay()가 바꾼다 */
export interface View { month: YM; tab: number; selected: string; day: string }
const ms = () => getState().monthStart
let view: View = { month: periodOf(todaySeoul(), 1), tab: 0, selected: todaySeoul(), day: todaySeoul() }
const subs = new Set<() => void>()
function set(v: Partial<View>) { view = { ...view, ...v }; subs.forEach(f => f()) }
export const getView = () => view
export function useView(): View {
  const [v, setV] = useState(view)
  useEffect(() => { const f = () => setV(view); subs.add(f); return () => { subs.delete(f) } }, [])
  return v
}

const sameYM = (a: YM, b: YM) => ymKey(a) === ymKey(b)
const pick = (m: YM) => { const t = todaySeoul(); return sameYM(m, periodOf(t, ms())) ? t : periodStart(m, ms()) }

export function moveMonth(delta: number) { const m = addMonths(view.month, delta); set({ month: m, selected: pick(m) }) }
export function showMonth(m: YM) { set({ month: m, selected: pick(m) }) }
export function goToday() { const t = todaySeoul(); set({ month: periodOf(t, ms()), selected: t, day: t }) }
/** 날짜가 바뀌었으면 새 오늘에 맞춘다. 어제(그때의 오늘)를 보고 있었으면 오늘로, 다른 날을 보고 있었으면 그대로 */
export function rollDay(now = Date.now()) {
  const t = todaySeoul(now)
  if (view.day === t) return
  set(view.selected === view.day ? { month: periodOf(t, ms()), selected: t, day: t } : { day: t })
}
export function setTab(t: number) { set({ tab: t }) }
export function select(d: string) { set({ selected: d, month: periodOf(d, ms()) }) }
export function openMonth(m: YM) { set({ month: m, tab: 0, selected: periodStart(m, ms()) }) }
/** 가족 설정(한 달 시작일)을 받으면 오늘이 든 달로 */
export function resetForMonthStart() { goToday() }
