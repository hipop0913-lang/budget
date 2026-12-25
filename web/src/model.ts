// 안드로이드 차곡과 같은 문서 형식 · 계산 (newapp/.../family/SyncTables.kt, data/Entities.kt, data/Settings.kt)

export const Kind = { EXPENSE: 0, INCOME: 1, TRANSFER: 2 } as const
export const SEP = ' › '

export interface Entry {
  id: string
  kind: number
  amount: number
  category: string
  note: string
  date: string // YYYY-MM-DD
  account: string
  toAccount: string
  counterparty: string
  fee: number
  memo: string
  remark: string
  time: string
  tags: string
  autoDebit: boolean
  createdAt: number
  createdBy: string
  updatedBy: string
}

export interface Category { id: string; income: boolean; name: string; icon: string; archived: boolean; position: number }
export interface Asset {
  id: string; name: string; groupName: string; kind: string; bankName: string; last4: string
  hidden: boolean; archived: boolean; position: number
  openingBalance: number; memo: string; color: number; border: number; payDay: number; payAccount: string
  /** 누구 것: '' 가족 공통, uid 면 그 사람 것 (안드로이드 AssetEntity.owner) */
  owner: string
}
export interface Budget { month: string; category: string; amount: number }
export interface Member { uid: string; name: string; role: string; joinedAt: number }

type Doc = Record<string, unknown>
const str = (d: Doc, k: string) => (typeof d[k] === 'string' ? (d[k] as string) : '')
const num = (d: Doc, k: string) => { const v = d[k]; return typeof v === 'number' ? Math.trunc(v) : 0 }
const bool = (d: Doc, k: string) => d[k] === true

export function entryFromDoc(id: string, d: Doc): Entry {
  return {
    id, kind: Math.min(2, Math.max(0, num(d, 'kind'))), amount: num(d, 'amount'), category: str(d, 'category'), note: str(d, 'note'),
    date: str(d, 'date'), account: str(d, 'account') || '미지정', toAccount: str(d, 'toAccount'), counterparty: str(d, 'counterparty'),
    fee: num(d, 'fee'), memo: str(d, 'memo'), remark: str(d, 'remark'), time: str(d, 'time'), tags: str(d, 'tags'),
    autoDebit: bool(d, 'autoDebit'), createdAt: num(d, 'createdAt'), createdBy: str(d, 'createdBy'), updatedBy: str(d, 'updatedBy'),
  }
}

/** 올릴 문서 (안드로이드 EntryTable.doc 과 같은 칸). updatedAt · updatedBy 는 올릴 때 붙임. 사진 칸은 없음 */
export function entryToDoc(e: Entry, me: string): Doc {
  return {
    kind: e.kind, amount: e.amount, category: e.category, note: e.note, date: e.date,
    account: e.account, toAccount: e.toAccount, counterparty: e.counterparty, fee: e.fee,
    memo: e.memo, remark: e.remark, time: e.time, tags: e.tags, autoDebit: e.autoDebit,
    createdAt: e.createdAt, createdBy: e.createdBy || me, deleted: false,
  }
}

export function categoryFromDoc(id: string, d: Doc): Category {
  return { id, income: bool(d, 'income'), name: str(d, 'name'), icon: str(d, 'icon'), archived: bool(d, 'archived'), position: num(d, 'position') }
}
export function assetFromDoc(id: string, d: Doc): Asset {
  return {
    id, name: str(d, 'name'), groupName: str(d, 'groupName'), kind: str(d, 'kind'), bankName: str(d, 'bankName'), last4: str(d, 'last4'),
    hidden: bool(d, 'hidden'), archived: bool(d, 'archived'), position: num(d, 'position'),
    openingBalance: num(d, 'openingBalance'), memo: str(d, 'memo'), color: num(d, 'color'), border: num(d, 'border'),
    payDay: num(d, 'payDay'), payAccount: str(d, 'payAccount'), owner: str(d, 'owner'),
  }
}
export const assetLabel = (a: Asset | undefined, name: string) => (a && a.bankName ? `(${a.bankName}) ${a.name}` : name)

/** 안드로이드 기기 안 uid 와 같은 모양: 소문자 16진 32자 */
export function newUid(): string {
  const b = new Uint8Array(16)
  crypto.getRandomValues(b)
  return Array.from(b, x => x.toString(16).padStart(2, '0')).join('')
}

export function blankEntry(date: string): Entry {
  return {
    id: '', kind: Kind.EXPENSE, amount: 0, category: '', note: '', date, account: '미지정', toAccount: '', counterparty: '', fee: 0,
    memo: '', remark: '', time: '', tags: '', autoDebit: false, createdAt: 0, createdBy: '', updatedBy: '',
  }
}

export const rootOf = (c: string) => c.split(SEP)[0]
export const leafOf = (c: string) => (c.includes(SEP) ? c.slice(c.indexOf(SEP) + SEP.length) : '')
export const expenseAmount = (e: Entry) => (e.kind === Kind.TRANSFER ? e.fee : e.kind === Kind.INCOME ? 0 : e.amount)
export const incomeAmount = (e: Entry) => (e.kind === Kind.INCOME ? e.amount : 0)

/** 내역 줄 제목 (0.56.7): 지출처 → 내용 → fallback. 안드로이드 rowTitle 과 같음 */
/** 띄어쓰기 하나로: 두 칸 · 탭 · 전각 공백(U+3000) · 줄 안 바꿈 공백 · 폭 없는 공백 → 보통 공백 한 칸, 앞뒤 공백 없앰 (문자에서 온 이름이 두 칸 띈 것처럼 보이던 것) */
export const oneSpace = (s: string) => s.replace(/[\s\u200b\ufeff]+/g, ' ').trim()
export const rowTitle = (e: Entry, fallback: string) => oneSpace(e.counterparty) || oneSpace(e.note) || fallback
/** 금액 위에 작게 보일 내용: 지출처가 제목일 때만 (같은 말이면 안 보임) */
export const rowNote = (e: Entry) => { const n = oneSpace(e.note), p = oneSpace(e.counterparty); return p && n && n !== p ? n : '' }

/** 목록 한 줄 제목 (안드로이드 HomeScreen 과 같은 순서) */
export function titleOf(e: Entry): string {
  return oneSpace(e.note) || oneSpace(e.counterparty) || (e.kind === Kind.TRANSFER ? '이체' : leafOf(e.category) || rootOf(e.category))
}

// ───── 색 (안드로이드 tone 과 같은 계산) ─────

/** 자바 String.hashCode */
export function javaHash(s: string): number {
  let h = 0
  for (let i = 0; i < s.length; i++) h = (Math.imul(h, 31) + s.charCodeAt(i)) | 0
  return h
}
/** 0..5 (자바 floorMod). 4(초록)는 수입 몫이라 지출에는 5로 */
export function toneIndex(root: string, kind: number): number {
  if (kind === Kind.TRANSFER || !root) return -1
  if (kind === Kind.INCOME) return 4
  let i = ((javaHash(root) % 6) + 6) % 6
  if (i === 4) i = 5
  return i
}
export const MEMBER_COLORS = ['#F25B50', '#2F6FE4', '#1E9E5A', '#8E5BD9', '#E58A1F', '#1AA3A3']

// ───── 기간 (안드로이드 Periods 와 같음) ─────

export interface YM { y: number; m: number } // m: 1..12
const pad = (n: number) => String(n).padStart(2, '0')
export const ymKey = (p: YM) => `${p.y}-${pad(p.m)}`
export const iso = (y: number, m: number, d: number) => `${y}-${pad(m)}-${pad(d)}`
export const daysIn = (y: number, m: number) => new Date(Date.UTC(y, m, 0)).getUTCDate()
export function addMonths(p: YM, n: number): YM { const t = p.y * 12 + (p.m - 1) + n; return { y: Math.floor(t / 12), m: (t % 12) + 1 } }
export function periodStart(p: YM, monthStart: number): string { return iso(p.y, p.m, Math.min(monthStart, daysIn(p.y, p.m))) }
export function periodEnd(p: YM, monthStart: number): string { return addDays(periodStart(addMonths(p, 1), monthStart), -1) }
export function periodOf(date: string, monthStart: number): YM {
  const p = { y: +date.slice(0, 4), m: +date.slice(5, 7) }
  return date < periodStart(p, monthStart) ? addMonths(p, -1) : p
}
export function addDays(date: string, n: number): string {
  const t = new Date(Date.UTC(+date.slice(0, 4), +date.slice(5, 7) - 1, +date.slice(8, 10)) + n * 86400000)
  return iso(t.getUTCFullYear(), t.getUTCMonth() + 1, t.getUTCDate())
}
export function daysBetween(a: string, b: string): number {
  const t = (s: string) => Date.UTC(+s.slice(0, 4), +s.slice(5, 7) - 1, +s.slice(8, 10))
  return Math.round((t(b) - t(a)) / 86400000)
}
/** 서울 기준 오늘 YYYY-MM-DD */
export function todaySeoul(now = Date.now()): string {
  const d = new Date(now + 9 * 3600000)
  return iso(d.getUTCFullYear(), d.getUTCMonth() + 1, d.getUTCDate())
}
export const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토']
export function weekday(date: string): number { return new Date(Date.UTC(+date.slice(0, 4), +date.slice(5, 7) - 1, +date.slice(8, 10))).getUTCDay() }

export const numFmt = (n: number) => n.toLocaleString('ko-KR')

/** 받침이 있으면 withBatchim (예: 엄마가 / 아들이) */
export function josa(word: string, withBatchim: string, without: string): string {
  const c = word.charCodeAt(word.length - 1)
  const has = c >= 0xac00 && c <= 0xd7a3 ? (c - 0xac00) % 28 !== 0 : false
  return word + (has ? withBatchim : without)
}

// ───── 0.29 웹: 앱과 같은 화면용 ─────

export interface AssetGroup { id: string; name: string; isCard: boolean; position: number; archived: boolean }
export interface Favorite {
  id: string; name: string; kind: number; amount: number; category: string; account: string; toAccount: string
  note: string; counterparty: string; fee: number; position: number
}
export interface Note { id: string; month: string; body: string }

export function groupFromDoc(id: string, d: Doc): AssetGroup {
  return { id, name: str(d, 'name'), isCard: bool(d, 'isCard'), position: num(d, 'position'), archived: bool(d, 'archived') }
}
export function favoriteFromDoc(id: string, d: Doc): Favorite {
  return {
    id, name: str(d, 'name'), kind: Math.min(2, Math.max(0, num(d, 'kind'))), amount: num(d, 'amount'), category: str(d, 'category'),
    account: str(d, 'account'), toAccount: str(d, 'toAccount'), note: str(d, 'note'), counterparty: str(d, 'counterparty'), fee: num(d, 'fee'), position: num(d, 'position'),
  }
}
/** 안드로이드 FavoriteTable.doc 과 같은 칸 */
export function favoriteToDoc(f: Favorite): Doc {
  return {
    name: f.name, kind: f.kind, amount: f.amount, category: f.category, account: f.account, toAccount: f.toAccount,
    note: f.note, counterparty: f.counterparty, fee: f.fee, position: f.position, deleted: false,
  }
}
export function noteFromDoc(id: string, d: Doc): Note { return { id, month: str(d, 'month'), body: str(d, 'body') } }

/** 자산 종류 (안드로이드 AssetKind: 모르는 값은 현금) */
export const AssetKind = { CASH: 'cash', BANK: 'bank', CARD: 'card' } as const
export function assetKind(a: Asset): string {
  return a.kind === AssetKind.BANK || a.kind === AssetKind.CARD ? a.kind : AssetKind.CASH
}

/** 기간 안 내역의 지출 · 수입 */
export interface Summary { expense: number; income: number; balance: number }
export function summary(list: Entry[]): Summary {
  let expense = 0, income = 0
  for (const e of list) { expense += expenseAmount(e); income += incomeAmount(e) }
  return { expense, income, balance: income - expense }
}
/** 포인트 · 할인 (지출의 fee) */
export const pointsOf = (e: Entry) => (e.kind === Kind.EXPENSE ? e.fee : 0)
export const inRange = (list: Entry[], from: string, to: string) => list.filter(e => e.date >= from && e.date <= to)

/** 자산 잔액 (안드로이드 balances 와 같음) */
export function balances(entries: Entry[], assets: Asset[]): Map<string, number> {
  const m = new Map<string, number>()
  const add = (k: string, v: number) => m.set(k, (m.get(k) ?? 0) + v)
  for (const e of entries) {
    if (e.kind === Kind.INCOME) add(e.account, e.amount)
    else if (e.kind === Kind.EXPENSE) add(e.account, -e.amount)
    else { add(e.account, -e.amount - e.fee); add(e.toAccount, e.amount) }
  }
  const out = new Map<string, number>()
  for (const a of assets) out.set(a.name, a.openingBalance + (m.get(a.name) ?? 0))
  return out
}

/** 그 주의 첫날 (weekStart 0 = 일요일) */
export function weekStartOf(date: string, weekStart: number): string {
  return addDays(date, -(((weekday(date) - weekStart) % 7) + 7) % 7)
}

/** 달력 칸 · 막대용 짧은 금액: 1.2만 · 3억 */
export function shortWon(v: number): string {
  if (v >= 100_000_000) return `${(Math.round(v / 10_000_000) / 10).toString()}억`
  if (v >= 10_000) return `${(Math.round(v / 1000) / 10).toString()}만`
  return numFmt(v)
}

/** 많이 쓴 날 (안드로이드 HighDays) */
export const HighDays = {
  threshold(expense: number, budget: number, start: string, end: string, today: string): number {
    const days = daysBetween(start, end) + 1
    if (budget > 0) return Math.floor(budget / days)
    if (today < start) return 0
    const elapsed = today > end ? days : daysBetween(start, today) + 1
    return expense <= 0 ? 0 : Math.floor((expense * 3) / (2 * elapsed))
  },
  of(entries: Entry[], threshold: number): Map<string, number> {
    const out = new Map<string, number>()
    if (threshold <= 0) return out
    const by = new Map<string, number>()
    for (const e of entries) by.set(e.date, (by.get(e.date) ?? 0) + expenseAmount(e))
    for (const [d, v] of by) if (v > threshold) out.set(d, v)
    return out
  },
}

/** 통계 계산 (안드로이드 StatsCalc) */
export const Stats = {
  FEE: '이체 수수료', NONE: '미분류', OTHER: '기타',
  rootOf(e: Entry): string { return e.kind === Kind.TRANSFER ? '이체 수수료' : rootOf(e.category) || '미분류' },
  byRoot(list: Entry[]): [string, number][] {
    const m = new Map<string, number>()
    for (const e of list) { const v = expenseAmount(e); if (v > 0) m.set(Stats.rootOf(e), (m.get(Stats.rootOf(e)) ?? 0) + v) }
    return [...m].sort((a, b) => b[1] - a[1])
  },
  topWithOther(rows: [string, number][], n = 5): [string, number][] {
    if (rows.length <= n + 1) return rows
    return [...rows.slice(0, n), ['기타', rows.slice(n).reduce((a, r) => a + r[1], 0)]]
  },
  percents(values: number[]): number[] {
    const total = values.reduce((a, b) => a + b, 0)
    if (total <= 0) return values.map(() => 0)
    const p = values.map(v => Math.round((v * 100) / total))
    const diff = 100 - p.reduce((a, b) => a + b, 0)
    if (diff !== 0 && p.length) p[values.indexOf(Math.max(...values))] += diff
    return p
  },
  change(now: number, before: number): number | null { return before <= 0 ? null : Math.round(((now - before) * 100) / before) },
  bySub(list: Entry[], root: string): [string, number][] {
    const m = new Map<string, number>()
    for (const e of list) {
      const v = expenseAmount(e)
      if (v <= 0 || Stats.rootOf(e) !== root) continue
      const k = e.kind === Kind.TRANSFER ? '이체 수수료' : leafOf(e.category) || '그 밖'
      m.set(k, (m.get(k) ?? 0) + v)
    }
    return [...m].sort((a, b) => b[1] - a[1])
  },
}

/** 예전에 쓴 내용 · 지출처 추천 (같은 종류만, 자주 쓴 순 → 최근 순, 3개) */
export interface Suggestion { value: string; count: number; last: Entry }
export function suggestions(entries: Entry[], kind: number, query: string, field: (e: Entry) => string): Suggestion[] {
  const q = query.trim().toLowerCase()
  if (!q) return []
  const map = new Map<string, Entry[]>()
  for (const e of entries) {
    if (e.kind !== kind) continue
    const v = field(e).trim()
    if (!v || v.toLowerCase() === q || !v.toLowerCase().includes(q)) continue
    const l = map.get(v); if (l) l.push(e); else map.set(v, [e])
  }
  return [...map].map(([v, l], i) => ({ v, l, i })).sort((a, b) => b.l.length - a.l.length || a.i - b.i)
    .slice(0, 3).map(x => ({ value: x.v, count: x.l.length, last: x.l[0] }))
}

/** 날짜 글: 12월 8일 (화), 다른 해면 2025년 12월 8일 (화) */
export function dateLabel(d: string, today: string): string {
  const s = `${+d.slice(5, 7)}월 ${+d.slice(8, 10)}일 (${WEEKDAYS[weekday(d)]})`
  return d.slice(0, 4) === today.slice(0, 4) ? s : `${d.slice(0, 4)}년 ${s}`
}
/** 새 내역 날짜 (안드로이드 EntryDate.default): 달력에서 고른 날 > 오늘 저장한 마지막 날짜 > 오늘 */
export function defaultEntryDate(today: string, calendarDay: string | null, lastDate: string, savedOn: string): string {
  if (calendarDay && calendarDay !== today) return calendarDay
  if (lastDate && savedOn === today) return lastDate
  return today
}

/** 자산이 누구 것인지 (안드로이드 data/Ownership 과 같은 규칙). 나간 사람 것은 공통으로 봄 */
export class Ownership {
  constructor(readonly me: string, readonly names: Map<string, string>) {}
  get inFamily() { return this.me !== '' }
  /** 입력 창에서 고르고, 고치고, 지울 수 있는지 */
  mine(a: Asset) { return !this.me || !a.owner || a.owner === this.me || !this.names.has(a.owner) }
  ownerName(a: Asset) { return this.mine(a) ? null : this.names.get(a.owner) ?? null }
  onlyMe(a: Asset) { return this.inFamily && a.owner === this.me }
  /** 정기지출 주인 이름 (가족 공통 · 나간 사람 것이면 null) */
  scheduleOwner(s: { owner: string }) { return this.inFamily && s.owner ? this.names.get(s.owner) || null : null }
  clashText(other: Asset) {
    const who = this.ownerName(other)
    return who ? `${who}의 '${other.name}'와 이름이 같아요. '${(this.names.get(this.me) ?? '내').slice(0, 4)} ${other.name}'처럼 다르게 지어 주세요` : '같은 이름의 자산이 이미 있어요'
  }
}
