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

/** 목록 한 줄 제목 (안드로이드 HomeScreen 과 같은 순서) */
export function titleOf(e: Entry): string {
  return e.note || e.counterparty || (e.kind === Kind.TRANSFER ? '이체' : leafOf(e.category) || rootOf(e.category))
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
const daysIn = (y: number, m: number) => new Date(Date.UTC(y, m, 0)).getUTCDate()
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
