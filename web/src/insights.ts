// 홈 · 통계 계산 (안드로이드 data/Insights.kt 와 같은 규칙). 금액은 원 단위 정수
import { Entry, YM, addMonths, daysBetween, expenseAmount } from './model'

export interface BudgetInfo {
  /** 월 예산. 전체 예산이 없으면 분류 예산 합계, 둘 다 없으면 null */
  budget: number | null
  fromCategories: boolean
  spent: number
  usedPct: number | null
  /** 남은 예산 = 예산 − 지출 (넘으면 음수) */
  left: number | null
  /** 아직 내역이 안 된 이번 기간 예정 지출 */
  upcoming: number
  upcomingApprox: boolean
  /** 사용 가능 = 남은 예산 − 예정 지출 */
  usable: number | null
  /** 오늘 포함 남은 날 (지금 기간일 때만) */
  daysLeft: number | null
  /** 하루 예산 = 사용 가능 ÷ 남은 날 (0 이상일 때만, 버림) */
  perDay: number | null
}

export function budgetInfo(spent: number, whole: number, categorySum: number, upcoming: number, approx: boolean, start: string, end: string, today: string): BudgetInfo {
  const b = whole > 0 ? whole : categorySum > 0 ? categorySum : null
  const left = b === null ? null : b - spent
  const usable = left === null ? null : left - upcoming
  const current = today >= start && today <= end
  const days = current ? daysBetween(today, end) + 1 : null
  const perDay = usable !== null && days !== null && days > 0 && usable >= 0 ? Math.floor(usable / days) : null
  return { budget: b, fromCategories: b !== null && whole <= 0, spent, usedPct: b === null ? null : (spent * 100) / b, left, upcoming, upcomingApprox: approx, usable, daysLeft: days, perDay }
}

export interface CompareRow { name: string; now: number; avg: number }
export interface Compare { now: number; avg: number; months: number; sameDays: number | null; rows: CompareRow[]; used: YM[] }
export const rowPct = (r: { now: number; avg: number }) => (r.avg > 0 ? ((r.now - r.avg) * 100) / r.avg : null)
export const rowIsNew = (r: CompareRow) => r.avg === 0 && r.now > 0

/** 반올림 나눗셈 (안드로이드 floorDiv(sum*2+n, 2n)) */
const avgOf = (sum: number, n: number) => (n <= 0 ? 0 : Math.floor((sum * 2 + n) / (2 * n)))
const ymNum = (m: YM) => m.y * 12 + m.m

/**
 * 지금 달 vs 직전 완료 달들(최대 back개) 평균. 기록이 시작되기 전 달은 분모에서 빼고, 기록이 시작된 뒤 내역이 없는 달은 0원으로 셈.
 * sameDay 면 지금 달은 오늘까지, 지난 달들도 같은 날짜 수까지만.
 */
export function compare(entries: Entry[], month: YM, range: (m: YM) => [string, string], rootOf: (e: Entry) => string, today: string, sameDay: boolean, back = 6): Compare {
  const first = entries.reduce<string | null>((a, e) => (a === null || e.date < a ? e.date : a), null)
  const [curStart, curEnd] = range(month)
  const days = sameDay ? Math.max(1, daysBetween(curStart, today < curEnd ? today : curEnd) + 1) : null
  const window = (m: YM): [string, string] => {
    const [s, e] = range(m)
    if (days === null) return [s, e]
    const cut = addDaysIso(s, days - 1)
    return [s, cut < e ? cut : e]
  }
  const sums = (m: YM) => {
    const [s, e] = window(m)
    const out = new Map<string, number>()
    for (const x of entries) {
      const v = expenseAmount(x)
      if (x.date >= s && x.date <= e && v > 0) { const k = rootOf(x); out.set(k, (out.get(k) ?? 0) + v) }
    }
    return out
  }
  const used: YM[] = []
  for (let k = 1; k <= back; k++) {
    const m = addMonths(month, -k)
    const [s, e] = range(m)
    if (first !== null && !(e < first) && s < curStart) used.push(m)
  }
  used.sort((a, b) => ymNum(a) - ymNum(b))
  const nowRows = sums(month)
  const past = used.map(sums)
  const names = new Set<string>([...nowRows.keys(), ...past.flatMap(p => [...p.keys()])])
  const rows = [...names].map(n => ({ name: n, now: nowRows.get(n) ?? 0, avg: avgOf(past.reduce((a, p) => a + (p.get(n) ?? 0), 0), used.length) }))
    .sort((a, b) => b.now - a.now || b.avg - a.avg || (a.name < b.name ? -1 : a.name > b.name ? 1 : 0))
  const total = [...nowRows.values()].reduce((a, v) => a + v, 0)
  const avgTotal = avgOf(past.reduce((a, p) => a + [...p.values()].reduce((x, v) => x + v, 0), 0), used.length)
  return { now: total, avg: avgTotal, months: used.length, sameDays: days, rows, used }
}

/** 늘어난 분류 (증가액 큰 순, 0 이하 제외) */
export const increases = (c: Compare, n = 3) => c.rows.filter(r => r.now - r.avg > 0).sort((a, b) => (b.now - b.avg) - (a.now - a.avg)).slice(0, n)

/** "+14.2%" · "-3.0%" · "0.0%" (평균 0이면 "신규 지출" 또는 "변화 없음") */
export function pctLabel(pct: number | null, isNew: boolean): string {
  if (pct === null) return isNew ? '신규 지출' : '변화 없음'
  if (pct > 0) return `+${pct.toFixed(1)}%`
  if (pct < 0) return `-${(-pct).toFixed(1)}%`
  return '0.0%'
}

function addDaysIso(date: string, n: number): string {
  const d = new Date(date + 'T00:00:00Z'); d.setUTCDate(d.getUTCDate() + n); return d.toISOString().slice(0, 10)
}

/** 사람별 지출 (통계 '누가 썼나요', 0.56.0). 구성원이 아닌 사람 · 빈 칸은 '' 한 묶음. 많은 순, 0원은 빼고 */
export function byMember(entries: Entry[], members: string[]): { uid: string; amount: number }[] {
  const known = new Set(members)
  const m = new Map<string, number>()
  for (const e of entries) {
    const v = expenseAmount(e)
    if (v <= 0) continue
    const k = known.has(e.createdBy) ? e.createdBy : ''
    m.set(k, (m.get(k) ?? 0) + v)
  }
  return [...m.entries()].map(([uid, amount]) => ({ uid, amount }))
    .sort((a, b) => b.amount - a.amount || (a.uid === '' ? 1 : b.uid === '' ? -1 : members.indexOf(a.uid) - members.indexOf(b.uid)))
}
