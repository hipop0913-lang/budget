// 내역 찾기 계산 (안드로이드 ui/search/SearchCalc 와 같음)
import { Entry, Kind, YM, addMonths, expenseAmount, incomeAmount, periodEnd, periodOf, periodStart, ymKey } from './model'

export type SearchPeriod = 'all' | 'year' | 'months3' | 'month'
export const PERIOD_LABELS: Record<SearchPeriod, string> = { all: '전체 기간', year: '올해', months3: '최근 3개월', month: '이번 달' }

export interface SearchQuery {
  text: string; period: SearchPeriod; category: string; categoryIncome: boolean; account: string; minAmount: number; maxAmount: number
  /** -1 상관없음 */
  kind: number
}
export const emptyQuery: SearchQuery = { text: '', period: 'all', category: '', categoryIncome: false, account: '', minAmount: 0, maxAmount: 0, kind: -1 }
export const hasFilter = (q: SearchQuery) => q.period !== 'all' || !!q.category || !!q.account || q.minAmount > 0 || q.maxAmount > 0 || q.kind >= 0
export const isActive = (q: SearchQuery) => !!q.text.trim() || hasFilter(q)

export interface SearchHit { entry: Entry; field: string; value: string }
export interface SearchResult { hits: SearchHit[]; expense: number; income: number; months: number; topMonth: YM | null; topMonthAmount: number }

const digits = (s: string) => s.replace(/\D/g, '')
const has = (v: string, t: string) => v.toLowerCase().includes(t.toLowerCase())

/** 찾을 말 하나가 이 내역에 맞는지. 맞으면 [칸 이름, 칸 값] */
export function match(e: Entry, token: string, display: (n: string) => string): [string, string] | null {
  const t = token.trim()
  if (!t) return ['', '']
  const range = /^([0-9,]*)원?\s*[~-]\s*([0-9,]*)원?$/.exec(t)
  if (range && (range[1] || range[2])) {
    const lo = Number(digits(range[1]) || 0)
    const hi = digits(range[2]) ? Number(digits(range[2])) : Number.MAX_SAFE_INTEGER
    return e.amount >= lo && e.amount <= hi ? ['금액', ''] : null
  }
  if (t.startsWith('#') && t.length > 1) {
    const tag = t.slice(1)
    if (has(e.tags, tag)) return ['태그', e.tags]
    if (has(e.memo, t) || has(e.memo, tag)) return ['메모', e.memo]
    return null
  }
  const fields: [string, string][] = [
    ['내용', e.note], [e.kind === Kind.INCOME ? '수입처' : '지출처', e.counterparty], ['메모', e.memo], ['비고', e.remark], ['태그', e.tags],
    ['분류', e.category], ['자산', display(e.account)], ['자산', display(e.toAccount)], ['자산', e.account],
  ]
  const f = fields.find(([, v]) => v && has(v, t))
  if (f) return f
  const n = t.replace(/원$/, '').replace(/,/g, '')
  if (n && /^\d+$/.test(n) && String(e.amount).includes(n)) return ['금액', '']
  return null
}

export function inPeriod(date: string, q: SearchQuery, today: string, ms: number): boolean {
  const cur = periodOf(today, ms)
  switch (q.period) {
    case 'year': return date.startsWith(today.slice(0, 5))
    case 'months3': return date >= periodStart(addMonths(cur, -2), ms)
    case 'month': return date >= periodStart(cur, ms) && date <= periodEnd(cur, ms)
    default: return true
  }
}

export function search(entries: Entry[], q: SearchQuery, today: string, ms: number, display: (n: string) => string = n => n): SearchResult {
  const tokens = q.text.trim().split(/\s+/).filter(Boolean)
  const hits: SearchHit[] = []
  for (const e of entries) {
    if (!inPeriod(e.date, q, today, ms)) continue
    if (q.kind >= 0 && e.kind !== q.kind) continue
    if (q.category && (e.kind === Kind.INCOME) !== q.categoryIncome) continue
    if (q.category && e.category !== q.category && !e.category.startsWith(q.category + ' › ')) continue
    if (q.account && e.account !== q.account && e.toAccount !== q.account) continue
    if (q.minAmount > 0 && e.amount < q.minAmount) continue
    if (q.maxAmount > 0 && e.amount > q.maxAmount) continue
    let field = '', value = '', ok = true
    for (const t of tokens) {
      const m = match(e, t, display)
      if (!m) { ok = false; break }
      if (!field) [field, value] = m
    }
    if (ok) hits.push({ entry: e, field, value })
  }
  hits.sort((a, b) => (a.entry.date !== b.entry.date ? (a.entry.date < b.entry.date ? 1 : -1) : a.entry.time !== b.entry.time ? (a.entry.time < b.entry.time ? 1 : -1) : b.entry.createdAt - a.entry.createdAt))
  const expense = hits.reduce((a, h) => a + expenseAmount(h.entry), 0)
  const income = hits.reduce((a, h) => a + incomeAmount(h.entry), 0)
  const by = new Map<string, { m: YM; v: number }>()
  const useExp = expense > 0
  for (const h of hits) {
    const m = periodOf(h.entry.date, ms), k = ymKey(m)
    const x = by.get(k) ?? { m, v: 0 }
    x.v += useExp ? expenseAmount(h.entry) : incomeAmount(h.entry)
    by.set(k, x)
  }
  let top: { m: YM; v: number } | null = null
  for (const x of by.values()) if (!top || x.v > top.v) top = x
  const keys = [...by.values()].map(x => x.m.y * 12 + x.m.m)
  const months = keys.length ? Math.max(...keys) - Math.min(...keys) + 1 : 0
  return { hits, expense, income, months, topMonth: top?.m ?? null, topMonthAmount: top?.v ?? 0 }
}

/** 최근 찾은 말 (같은 말은 맨 앞으로, 8개까지) */
export function remember(recent: string[], text: string): string[] {
  const t = text.trim()
  return t ? [t, ...recent.filter(x => x !== t)].slice(0, 8) : recent
}
