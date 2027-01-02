// 정기 일정 · 할부: 안드로이드 data/Recur.kt · ui/recur/PlanCalc.kt · ui/budget/BudgetScreen.kt(BudgetCalc) 를 그대로 옮김.
// 문서 형식은 family/SyncTables.kt (schedules · schedule_runs · installments · installment_parts) 와 같음.
import { Entry, Kind, SEP, YM, addMonths, blankEntry, expenseAmount, daysBetween, daysIn, iso, rootOf, leafOf, todaySeoul } from './model'

type Doc = Record<string, unknown>
const str = (d: Doc, k: string) => (typeof d[k] === 'string' ? (d[k] as string) : '')
const num = (d: Doc, k: string) => (typeof d[k] === 'number' ? Math.trunc(d[k] as number) : 0)

export const Freq = { DAILY: 'daily', WEEKLY: 'weekly', MONTHLY: 'monthly', YEARLY: 'yearly' } as const
export const Mode = { AUTO: 'auto', CONFIRM: 'confirm' } as const

export interface Schedule {
  id: string; name: string; kind: number; amount: number; category: string; account: string; toAccount: string
  note: string; counterparty: string; fee: number; freq: string; anchor: number; startDate: string; mode: string; enabled: boolean; position: number
  /** 누구 것 (0.52.0): '' 가족 공통, uid 면 그 구성원 것 (보험료처럼 각자 내는 것) */
  owner: string
}
/** 일정이 돌아온 날: done(내역 uid) · skipped · pending(확인 대기) */
export interface Run { schedule: string; date: string; state: 'done' | 'skipped' | 'pending'; entry: string }
export interface Installment {
  id: string; name: string; total: number; months: number; startDate: string; category: string; account: string
  note: string; counterparty: string; closed: boolean
}
export interface Part { installment: string; number: number; entry: string; date: string }
export interface RecurData { schedules: Schedule[]; runs: Run[]; installments: Installment[]; parts: Part[] }

// ───── 문서 ↔ 값 ─────

export function scheduleFromDoc(id: string, d: Doc, today: string): Schedule {
  const freq = (Object.values(Freq) as string[]).includes(str(d, 'freq')) ? str(d, 'freq') : Freq.MONTHLY
  const kind = Math.min(Kind.TRANSFER, Math.max(Kind.EXPENSE, num(d, 'kind')))
  return {
    id, name: str(d, 'name'), kind, amount: num(d, 'amount'), category: str(d, 'category'), account: str(d, 'account') || '미지정',
    toAccount: str(d, 'toAccount'), note: str(d, 'note'), counterparty: str(d, 'counterparty'), fee: num(d, 'fee'), freq, anchor: num(d, 'anchor'),
    startDate: str(d, 'startDate') || str(d, 'nextDate') || today, mode: str(d, 'mode') === Mode.CONFIRM ? Mode.CONFIRM : Mode.AUTO,
    enabled: typeof d.enabled === 'boolean' ? d.enabled : true, position: num(d, 'position'), owner: str(d, 'owner'),
  }
}

/** 안드로이드 ScheduleDocs.toDoc 과 같은 칸 (nextDate 는 cal. 이 읽는 다음 날) */
export function scheduleToDoc(s: Schedule, today: string): Doc {
  return {
    name: s.name, kind: s.kind, amount: s.amount, category: s.category, account: s.account, freq: s.freq, anchor: s.anchor,
    nextDate: Recur.firstOnOrAfter(s.startDate > today ? s.startDate : today, s.freq, s.anchor), mode: s.mode, enabled: s.enabled, deleted: false,
    toAccount: s.toAccount, note: s.note, counterparty: s.counterparty, fee: s.fee, startDate: s.startDate, position: s.position, owner: s.owner,
  }
}

export function runFromDoc(id: string, d: Doc): Run {
  const st = str(d, 'state')
  const cut = id.lastIndexOf('_')
  return { schedule: str(d, 'schedule') || id.slice(0, cut), date: str(d, 'date') || id.slice(cut + 1), state: st === 'skipped' ? 'skipped' : st === 'done' ? 'done' : 'pending', entry: str(d, 'entry') }
}
export const runId = (scheduleId: string, date: string) => `${scheduleId}_${date}`

export function installmentFromDoc(id: string, d: Doc): Installment {
  return {
    id, name: str(d, 'name'), total: num(d, 'total'), months: Math.max(1, num(d, 'months')), startDate: str(d, 'startDate'), category: str(d, 'category'),
    account: str(d, 'account') || '미지정', note: str(d, 'note'), counterparty: str(d, 'counterparty'), closed: d.closed === true,
  }
}
export function installmentToDoc(i: Installment): Doc {
  return { name: i.name, total: i.total, months: i.months, startDate: i.startDate, category: i.category, account: i.account, note: i.note, counterparty: i.counterparty, closed: i.closed, deleted: false }
}
export function partFromDoc(id: string, d: Doc): Part {
  const cut = id.lastIndexOf('_')
  return { installment: str(d, 'installment') || id.slice(0, cut), number: num(d, 'number') || +id.slice(cut + 1), entry: str(d, 'entry'), date: str(d, 'date') }
}
export const partId = (installmentId: string, n: number) => `${installmentId}_${n}`

// ───── 날짜 ─────

const ymOf = (date: string): YM => ({ y: +date.slice(0, 4), m: +date.slice(5, 7) })
/** 1(월) ~ 7(일) */
const isoDow = (date: string) => { const w = new Date(Date.UTC(+date.slice(0, 4), +date.slice(5, 7) - 1, +date.slice(8, 10))).getUTCDay(); return w === 0 ? 7 : w }
const plusDays = (date: string, n: number) => { const t = new Date(Date.UTC(+date.slice(0, 4), +date.slice(5, 7) - 1, +date.slice(8, 10) + n)); return t.toISOString().slice(0, 10) }
const clamp = (v: number, lo: number, hi: number) => Math.min(hi, Math.max(lo, v))

export const Recur = {
  /** 매월 n일: 그 달에 없으면 말일 */
  dayIn(p: YM, day: number): string { return iso(p.y, p.m, Math.min(clamp(day, 1, 31), daysIn(p.y, p.m))) },
  yearly(year: number, mmdd: number): string { return Recur.dayIn({ y: year, m: clamp(Math.floor(mmdd / 100), 1, 12) }, mmdd % 100) },

  /** from 당일 또는 그 뒤로 처음 돌아오는 날 */
  firstOnOrAfter(from: string, freq: string, anchor: number): string {
    switch (freq) {
      case Freq.DAILY: return from
      case Freq.WEEKLY: { const t = clamp(anchor, 1, 7); let d = from; while (isoDow(d) !== t) d = plusDays(d, 1); return d }
      case Freq.YEARLY: { const y = +from.slice(0, 4); const d = Recur.yearly(y, anchor); return d < from ? Recur.yearly(y + 1, anchor) : d }
      default: { const d = Recur.dayIn(ymOf(from), anchor); return d < from ? Recur.dayIn(addMonths(ymOf(from), 1), anchor) : d }
    }
  },

  /** date 다음 번 */
  next(date: string, freq: string, anchor: number): string {
    switch (freq) {
      case Freq.DAILY: return plusDays(date, 1)
      case Freq.WEEKLY: return plusDays(date, 7)
      case Freq.YEARLY: return Recur.yearly(+date.slice(0, 4) + 1, anchor)
      default: return Recur.dayIn(addMonths(ymOf(date), 1), anchor)
    }
  },

  /** start 부터 돌아오는 날 중 [from, to] 안에 드는 날들 */
  between(start: string, freq: string, anchor: number, from: string, to: string): string[] {
    const out: string[] = []
    let d = Recur.firstOnOrAfter(start > from ? start : from, freq, anchor)
    let guard = 0
    while (d <= to && guard++ < 800) { if (d >= from && d >= start) out.push(d); d = Recur.next(d, freq, anchor) }
    return out
  },

  label(freq: string, anchor: number): string {
    switch (freq) {
      case Freq.DAILY: return '매일'
      case Freq.WEEKLY: return `매주 ${['월', '화', '수', '목', '금', '토', '일'][clamp(anchor - 1, 0, 6)]}요일`
      case Freq.YEARLY: return `매년 ${Math.floor(anchor / 100)}월 ${anchor % 100}일`
      default: return anchor >= 31 ? '매월 말일' : `매월 ${anchor}일`
    }
  },

  /** n회차 금액: 원 단위 나머지는 1회차에 */
  partAmount(total: number, months: number, n: number): number {
    const base = Math.trunc(total / months)
    return n === 1 ? total - base * (months - 1) : base
  },
  /** n회차 날짜: 첫 회와 같은 날(없는 달은 말일) */
  partDate(start: string, n: number): string { return Recur.dayIn(addMonths(ymOf(start), n - 1), +start.slice(8, 10)) },

  /** 정기지출이 그날 만든 내역의 전역 id (가족 폰 여러 대가 각자 넣어도 같은 id) */
  scheduleEntryUid: (scheduleId: string, date: string) => (scheduleId ? `sch_${scheduleId}_${date.replace(/-/g, '')}` : ''),
  partEntryUid: (installmentId: string, n: number) => (installmentId ? `ins_${installmentId}_${n}` : ''),

  /** 일정 하나 → 그날 들어갈 내역 */
  entryOf(s: Schedule, date: string, amount = s.amount): Entry {
    const t = s.kind === Kind.TRANSFER
    return {
      ...blankEntry(date), id: Recur.scheduleEntryUid(s.id, date), kind: s.kind, amount, category: t ? '' : s.category, note: s.note || s.name,
      account: s.account || '미지정', toAccount: t ? s.toAccount : '', counterparty: t ? '' : s.counterparty, fee: t ? s.fee : 0, createdAt: Date.now(),
      // 구성원 것이면 그 사람이 쓴 내역으로 (가족 목록의 쓴 사람 동그라미)
      createdBy: s.owner || '',
    }
  },

  partEntry(i: Installment, n: number): Entry {
    return {
      ...blankEntry(Recur.partDate(i.startDate, n)), id: Recur.partEntryUid(i.id, n), kind: Kind.EXPENSE, amount: Recur.partAmount(i.total, i.months, n),
      category: i.category, note: `${i.note || i.name} (${n}/${i.months})`, account: i.account || '미지정', counterparty: i.counterparty, createdAt: Date.now(),
    }
  },
}

// ───── 이번 기간 계획 (PlanCalc) ─────

export type PlanStatus = 'AUTO_DONE' | 'DONE' | 'CONFIRM' | 'SKIPPED' | 'TODAY' | 'SOON' | 'LATER'
export interface PlanItem {
  date: string; title: string; sub: string; amount: number; kind: number; approx: boolean; status: PlanStatus; daysLeft: number
  schedule?: Schedule; installment?: Installment; part?: number
  /** 할부 회차가 이미 내역으로 적혀 있음 (미리 적은 앞날 회차 포함). 그 내역이 '다가올 내역'으로 세지므로 예정 지출에서는 뺌 */
  written?: boolean
  /** 지난달 이전에 확인하지 않은 회차 (0.66.0: 따로 묶고 날짜를 '12/31'로) */
  overdue?: boolean
}
/** total · paid 는 지출만 (수입 · 이체 · 건너뜀 뺌, 0.66.0). transfer 는 저축 · 이체 합계, approx 는 남은 것에 '약' 금액이 있음 */
export interface Plan { items: PlanItem[]; total: number; paid: number; installmentLeft: number; transfer: number; approx: boolean }
export type FixedState = 'DONE' | 'CONFIRM' | 'PLANNED'
export interface FixedItem { date: string; name: string; category: string; amount: number; approx: boolean; state: FixedState; schedule: Schedule }
export interface Fixed { items: FixedItem[]; total: number; done: number; planned: number }

const byDateTitle = <T extends { date: string }>(name: (t: T) => string) => (a: T, b: T) => (a.date === b.date ? (name(a) < name(b) ? -1 : name(a) > name(b) ? 1 : 0) : a.date < b.date ? -1 : 1)
const counted = (items: PlanItem[]) => items.filter(i => i.kind === Kind.EXPENSE && i.status !== 'SKIPPED')
const isPaid = (i: PlanItem) => i.status === 'AUTO_DONE' || i.status === 'DONE'

export const PlanCalc = {
  /** entries 를 주면 입력을 마친 회차는 실제 입력한 금액 (0.66.0) */
  plan(r: RecurData, from: string, to: string, today: string, entries: Entry[] = []): Plan {
    const real = new Map(entries.map(e => [e.id, e.amount]))
    const runs = new Map(r.runs.map(x => [runId(x.schedule, x.date), x]))
    const parts = new Map(r.parts.map(p => [partId(p.installment, p.number), p]))
    const items: PlanItem[] = []
    const future = (d: string): [PlanStatus, number] => {
      const left = daysBetween(today, d)
      return left === 0 ? ['TODAY', 0] : left >= 1 && left <= 7 ? ['SOON', left] : ['LATER', left]
    }
    for (const s of r.schedules.filter(s => s.enabled)) {
      for (const d of Recur.between(s.startDate, s.freq, s.anchor, from, to)) {
        const run = runs.get(runId(s.id, d))
        const [st, left]: [PlanStatus, number] = !run ? (d > today ? future(d) : [s.mode === Mode.CONFIRM ? 'CONFIRM' : 'TODAY', 0])
          : run.state === 'done' ? [s.mode === Mode.AUTO ? 'AUTO_DONE' : 'DONE', 0]
          : run.state === 'skipped' ? ['SKIPPED', 0] : ['CONFIRM', 0]
        const sub = Recur.label(s.freq, s.anchor) + ' · ' + (s.mode === Mode.CONFIRM ? '확인하고 입력' : s.kind === Kind.TRANSFER ? `${s.account} → ${s.toAccount}` : '자동 입력')
        const done = run?.state === 'done'
        const amount = done && run.entry ? real.get(run.entry) ?? s.amount : s.amount
        items.push({ date: d, title: s.name, sub, amount, kind: s.kind, approx: !done && s.mode === Mode.CONFIRM, status: st, daysLeft: left, schedule: s })
      }
    }
    for (const i of r.installments) {
      for (let n = 1; n <= i.months; n++) {
        const d = Recur.partDate(i.startDate, n)
        if (d < from) continue
        if (d > to) break
        const made = parts.get(partId(i.id, n))
        if (i.closed && !made) continue
        // 예전 앱이 미리 적어 둔 앞으로 회차는 '예정'으로 (0.54.4)
        const [st, left]: [PlanStatus, number] = made && d <= today ? ['AUTO_DONE', 0] : future(d)
        items.push({ date: d, title: i.name + ' 할부', sub: `${i.months}개월 중 ${n}회차`, amount: Recur.partAmount(i.total, i.months, n), kind: Kind.EXPENSE, approx: false, status: st, daysLeft: left, installment: i, part: n, written: !!made })
      }
    }
    items.sort(byDateTitle(i => i.title))
    const c = counted(items)
    // 지난달 이전에 확인하지 않은 일정은 맨 위에 (이번 달 합계에는 안 넣음)
    const byId = new Map(r.schedules.map(s => [s.id, s]))
    const overdue: PlanItem[] = r.runs.filter(x => x.state === 'pending' && x.date < from).flatMap(x => {
      const s = byId.get(x.schedule)
      // 꺼진 일정이거나, 날짜를 바꿔서 지금은 그날 나가는 일정이 아니면 남은 '확인 대기'는 보이지 않음 (0.55.2)
      if (!s || !s.enabled || Recur.between(s.startDate, s.freq, s.anchor, x.date, x.date).length === 0) return []
      return [{ date: x.date, title: s.name, sub: `${+x.date.slice(5, 7)}월 ${+x.date.slice(8, 10)}일 · 아직 확인 안 함`, amount: s.amount, kind: s.kind, approx: s.mode === Mode.CONFIRM, status: 'CONFIRM' as PlanStatus, daysLeft: 0, schedule: s, overdue: true }]
    }).sort((a, b) => (a.date < b.date ? -1 : a.date > b.date ? 1 : 0))
    const total = c.reduce((a, x) => a + x.amount, 0)
    const paid = c.filter(isPaid).reduce((a, x) => a + x.amount, 0)
    const left = r.installments.filter(i => !i.closed).reduce((a, i) => a + PlanCalc.remaining(i, r, today), 0)
    return { items: [...overdue, ...items], total, paid, installmentLeft: left, transfer: PlanCalc.transfer(items), approx: PlanCalc.approx(items) }
  },

  /** 정기지출: 정기 일정에 등록한 지출만. 완료는 실제 입력된 내역 금액 */
  fixed(r: RecurData, entries: Entry[], from: string, to: string, today: string): Fixed {
    const runs = new Map(r.runs.map(x => [runId(x.schedule, x.date), x]))
    const amountOf = new Map(entries.map(e => [e.id, e.kind === Kind.TRANSFER ? e.fee : e.kind === Kind.INCOME ? 0 : e.amount]))
    const items: FixedItem[] = []
    for (const s of r.schedules.filter(s => s.kind === Kind.EXPENSE)) {
      for (const d of Recur.between(s.startDate, s.freq, s.anchor, from, to)) {
        const run = runs.get(runId(s.id, d))
        if (run?.state === 'done') items.push({ date: d, name: s.name, category: s.category, amount: amountOf.get(run.entry) ?? s.amount, approx: false, state: 'DONE', schedule: s })
        else if (run?.state === 'skipped' || !s.enabled) continue
        else items.push({ date: d, name: s.name, category: s.category, amount: s.amount, approx: s.mode === Mode.CONFIRM, state: run || d < today ? 'CONFIRM' : 'PLANNED', schedule: s })
      }
    }
    items.sort(byDateTitle(i => i.name))
    const total = items.reduce((a, i) => a + i.amount, 0)
    const done = items.filter(i => i.state === 'DONE').reduce((a, i) => a + i.amount, 0)
    return { items, total, done, planned: total - done }
  },

  /**
   * 할부 회차가 지난 것으로 볼지: 입력됐고 그 날이 지났음. 예전 차곡 앱은 앞으로 회차 내역까지 미리 적어 둬서
   * 회차 수만 세면 진행 중인 할부가 '끝'으로 보였음 (0.54.4)
   */
  paid(i: Installment, r: RecurData, n: number, today: string = todaySeoul()): boolean {
    return Recur.partDate(i.startDate, n) <= today && r.parts.some(p => p.installment === i.id && p.number === n)
  },
  /** 할부 남은 금액 (아직 안 지난 회차) */
  remaining(i: Installment, r: RecurData, today: string = todaySeoul()): number {
    if (i.closed) return 0
    let sum = 0
    for (let n = 1; n <= i.months; n++) if (!PlanCalc.paid(i, r, n, today)) sum += Recur.partAmount(i.total, i.months, n)
    return sum
  },
  doneCount(i: Installment, r: RecurData, today: string = todaySeoul()): number {
    let c = 0
    for (let n = 1; n <= i.months; n++) if (PlanCalc.paid(i, r, n, today)) c++
    return c
  },
  finished: (i: Installment, r: RecurData, today: string = todaySeoul()) => i.closed || PlanCalc.doneCount(i, r, today) >= i.months,
  lastDate: (i: Installment) => Recur.partDate(i.startDate, i.months),
  nextPart(i: Installment, r: RecurData, today: string = todaySeoul()): number | null {
    for (let n = 1; n <= i.months; n++) if (!PlanCalc.paid(i, r, n, today)) return n
    return null
  },
  sum(items: PlanItem[]): [number, number] {
    const c = counted(items)
    return [c.reduce((a, x) => a + x.amount, 0), c.filter(isPaid).reduce((a, x) => a + x.amount, 0)]
  },
  /** 저축 · 이체 일정 합계 (건너뜀 뺌) */
  transfer(items: PlanItem[]): number {
    return items.filter(i => i.kind === Kind.TRANSFER && i.status !== 'SKIPPED' && !i.overdue).reduce((a, x) => a + x.amount, 0)
  },
  /** 아직 안 낸 지출에 '약' 금액이 있음 */
  approx(items: PlanItem[]): boolean {
    return counted(items).some(i => !isPaid(i) && i.approx && !i.overdue)
  },
}

// ───── 예산 (BudgetCalc) ─────

/** 지난 n달 (최근 달부터). 내역이 하나도 없는 달은 뺌 */
function monthly(monthOf: (m: YM) => Entry[], month: YM, n: number, spentOf: (list: Entry[]) => number): [YM, number][] {
  const out: [YM, number][] = []
  for (let k = 1; k <= n; k++) {
    const m = addMonths(month, -k), list = monthOf(m)
    if (list.length) out.push([m, spentOf(list)])
  }
  return out
}

/** 예산 화면 '예정 지출' (0.65.0, 안드로이드 BudgetCalc.upcoming): 홈 '남은 예산'에서 빼는 돈을 정기지출 · 할부 · 그 외 미리 적은 내역으로 */
export interface Upcoming { fixed: number; fixedCount: number; installment: number; installmentCount: number; other: number; otherCount: number; approx: boolean; total: number }
/** waiting: 아직 내역이 안 된 정기 · 할부 회차, later: 오늘 뒤 날짜로 미리 적은 내역 */
export function upcomingSplit(waiting: PlanItem[], later: Entry[], r: RecurData): Upcoming {
  const partIds = new Set(r.parts.map(p => p.entry).filter(Boolean)), runIds = new Set(r.runs.map(x => x.entry).filter(Boolean))
  const u = { fixed: 0, fixedCount: 0, installment: 0, installmentCount: 0, other: 0, otherCount: 0 }
  for (const w of waiting) if (w.installment) { u.installment += w.amount; u.installmentCount++ } else { u.fixed += w.amount; u.fixedCount++ }
  for (const e of later) {
    const a = expenseAmount(e)
    if (a <= 0) continue
    if (partIds.has(e.id) || PART_NOTE.test(e.note.trim())) { u.installment += a; u.installmentCount++ }
    else if (runIds.has(e.id)) { u.fixed += a; u.fixedCount++ }
    else { u.other += a; u.otherCount++ }
  }
  return { ...u, approx: waiting.some(w => !w.installment && w.approx), total: u.fixed + u.installment + u.other }
}

/** 정기지출 줄 아래 글자 (0.65.0): 완료 · 확인 필요 · 'D-N'(오늘), 그리고 결제수단 */
export function fixedSub(state: FixedState, date: string, account: string, today: string): string {
  const d = daysBetween(today, date)
  const head = state === 'DONE' ? '완료' : state === 'CONFIRM' ? '확인 필요' : d <= 0 ? '오늘' : `D-${d}`
  return !account.trim() || account === '미지정' ? head : `${head} · ${account}`
}

export const BudgetCalc = {
  /** 분류 예산에 잡히는 지출: 그 분류와 하위 분류의 지출 */
  spent: (entries: Entry[], category: string) =>
    entries.filter(e => e.kind === Kind.EXPENSE && (e.category === category || e.category.startsWith(category + SEP))).reduce((a, e) => a + e.amount, 0),
  /** 예산 없는 분류 (큰 분류 기준, 쓴 돈 많은 순) */
  unbudgeted(entries: Entry[], budgeted: Set<string>): [string, number][] {
    const m = new Map<string, number>()
    for (const e of entries) if (e.kind === Kind.EXPENSE && e.category.trim()) { const r = rootOf(e.category); m.set(r, (m.get(r) ?? 0) + e.amount) }
    return [...m].filter(([k, v]) => !budgeted.has(k) && v > 0).sort((a, b) => b[1] - a[1])
  },
  /** 분류 예산 정할 때 보는 지난 달들 (최근 달부터, 0.59.0). 내역이 하나도 없는 달은 뺌. fixedIds 는 정기지출이 만든 내역 */
  history(monthOf: (m: YM) => Entry[], fixedIds: Set<string>, category: string, month: YM, n = 6): [YM, number][] {
    return monthly(monthOf, month, n, list => BudgetCalc.spent(list.filter(e => !fixedIds.has(e.id)), category))
  },
  /** 전체 예산용: 그 달 지출 전부 (정기지출 포함, 위 전체 예산 카드와 같은 숫자, 0.59.1) */
  historyAll(monthOf: (m: YM) => Entry[], month: YM, n = 6): [YM, number][] {
    return monthly(monthOf, month, n, list => list.reduce((a, e) => a + expenseAmount(e), 0))
  },
  /** 평균: 10만 원 아래는 백 원, 그 위는 천 원 단위 반올림 */
  average(rows: [YM, number][]): number {
    if (!rows.length) return 0
    const a = Math.floor(rows.reduce((t, r) => t + r[1], 0) / rows.length)
    return a < 100_000 ? Math.floor((a + 50) / 100) * 100 : Math.floor((a + 500) / 1000) * 1000
  },
}

/** 할부 이름: 내용 → 지출처 → 하위 분류 → 큰 분류 → '할부' (안드로이드 createInstallment) */
export function installmentName(e: Entry): string {
  return e.note.trim() || e.counterparty.trim() || leafOf(e.category) || rootOf(e.category) || '할부'
}


// ───── 정기지출 ↔ 카드·은행 문자 합치기 (0.40.0, 시안 ①). 안드로이드 collect/RecurMatch.kt 와 같은 규칙 ─────

export type MatchState = 'POSTED' | 'WAITING' | 'EARLY'
export interface RecurMatch {
  schedule: Schedule
  /** 정기지출이 돌아오는 날 */
  date: string
  state: MatchState
  /** POSTED 일 때 그날 적힌 내역 */
  entry?: Entry
  /** 금액이 똑같거나 가게 이름이 맞음: 일괄 저장에서 바로 합침 */
  strong: boolean
  /** 묻지 않고 바로 합쳐도 되는 것: 이름이 맞고 금액 ±10%, 또는 금액이 똑같고 하루 안 */
  auto?: boolean
}

/**
 * 내 알림과 비교할 정기지출인지 (0.52.0, 안드로이드 RecurMatch.forMe): 가족 공통 · 내 것 · 가족을 나간 사람 것.
 * 다른 구성원 것(각자 내는 보험료 등)은 빼서 같은 금액의 남의 정기지출에 묶이지 않게
 */
export const forMe = (s: Schedule, me: string, members: Set<string>) => !me || !s.owner || s.owner === me || !members.has(s.owner)

/** 문자 날짜 앞뒤 며칠까지 같은 회차로 볼지 */
export const MATCH_WINDOW = 5

const normName = (s: string) => s.replace(/ /g, '').toLowerCase()

/** 가게 이름에서 뺄 흔한 말: 결제 방식 · 카드사 · 은행 (0.54.0). 'SKT(자동납부)(0000089)' → 'SKT' */
const GENERIC_WORDS = /자동납부|자동이체|자동결제|정기결제|정기출금|출금이체|펌뱅킹|cms|일시불|체크승인|결제|승인|출금|입금|이체|납부|취소/gi
const CARD_BANK = /(kb국민|국민|신한|우리|하나|삼성|현대|롯데|비씨|bc|nh농협|nh|농협|기업|ibk|씨티|sc제일|카카오|토스|케이|우체국|새마을|신협|수협|광주|전북|경남|부산|대구|제주)(카드|은행|뱅크)/gi
export function cleanName(party: string): string {
  return (party || '')
    .replace(/\([^)]*\)?/g, m => ` ${m.replace(/[()]/g, '')} `)
    .replace(CARD_BANK, ' ').replace(GENERIC_WORDS, ' ')
    .replace(/[0-9*#\-_/.:,·…]{3,}/g, ' ')
    .replace(/\s+/g, ' ').trim()
}

/** 문자 가게 이름과 정기지출 이름 · 알림 이름이 맞는지 (흔한 말을 빼고, 서로 포함). 맞으면 맞은 이름, 아니면 '' */
export function nameHit(party: string, s: Schedule): string {
  const raw = cleanName(party), p = normName(raw)
  if (p.length < 2) return ''
  return [s.name, s.counterparty, s.note].map(x => normName(cleanName(x))).some(x => x.length >= 2 && (x.includes(p) || p.includes(x))) ? raw : ''
}
export const sameScheduleName = (party: string, s: Schedule) => nameHit(party, s) !== ''
/** ±10% */
export const nearAmount = (amount: number, planned: number) => planned > 0 && amount > 0 && Math.abs(amount - planned) * 10 <= planned
/** 금액이 맞는지: ±10%, 이름이 맞으면 절반~두 배(요금이 바뀌는 정기지출) */
export const amountOk = (amount: number, planned: number, named: boolean) =>
  nearAmount(amount, planned) || (named && planned > 0 && amount > 0 && amount * 2 >= planned && amount <= planned * 2)

/**
 * 합친 뒤 기억할 이름: 흔한 말을 뺀 가게 이름. 정기지출 알림 이름이 비었거나 흔한 말뿐일 때만(0.54.0),
 * 이름이 아직 안 맞을 때만
 */
export function learnName(s: Schedule, party: string): string | null {
  const p = cleanName(party)
  return p.length >= 2 && cleanName(s.counterparty || '').length < 2 && !sameScheduleName(p, s) ? p : null
}

/** 카드에 쓰는 이유 한 줄: 이름이 맞아요(SKT) · 30,310원 차이 · 2일 늦게 */
export function matchWhy(m: RecurMatch, amount: number, party: string, date: string): string {
  const hit = nameHit(party, m.schedule)
  const dist = /^\d{4}-\d{2}-\d{2}$/.test(date) ? daysBetween(m.date, date) : 0
  return [
    hit ? `이름이 맞아요(${hit})` : '',
    amount === m.schedule.amount ? '금액이 같아요' : `${Math.abs(amount - m.schedule.amount).toLocaleString('ko-KR')}원 차이`,
    dist === 0 ? '같은 날' : dist < 0 ? `${-dist}일 먼저` : `${dist}일 늦게`,
  ].filter(Boolean).join(' · ')
}

/**
 * 같은 종류(지출 · 수입), 금액 ±10%, 돌아오는 날이 문자 날짜 앞뒤 5일 안. 매일 반복은 뺌.
 * 이체로 읽힌 출금 알림도 지출 정기지출과 비교. 이름이 맞으면 금액이 절반~두 배여도 같은 건.
 * 건너뛴 날, 이미 문자로 확인한 내역(시각이 채워진 내역)은 묶지 않음
 */
export function recurMatch(kind: string, amount: number, party: string, date: string, r: RecurData, entries: Entry[], today: string): RecurMatch | null {
  const k = kind === 'expense' || kind === 'transfer' ? Kind.EXPENSE : kind === 'income' ? Kind.INCOME : null
  if (k === null || !/^\d{4}-\d{2}-\d{2}$/.test(date)) return null
  const runs = new Map(r.runs.map(x => [runId(x.schedule, x.date), x]))
  const byId = new Map(entries.map(e => [e.id, e]))
  const found: [RecurMatch, number][] = []
  for (const s of r.schedules) {
    const named = sameScheduleName(party, s)
    if (!s.enabled || s.kind !== k || s.freq === Freq.DAILY || !amountOk(amount, s.amount, named)) continue
    for (const at of Recur.between(s.startDate, s.freq, s.anchor, plusDays(date, -MATCH_WINDOW), plusDays(date, MATCH_WINDOW))) {
      const run = runs.get(runId(s.id, at))
      const dist = Math.abs(daysBetween(date, at))
      const strong = amount === s.amount || named
      // 0.54.0: 이름만 맞고 금액이 ±10% 넘게 다르면 묻기만 (바로 합치지 않음)
      const auto = (named && nearAmount(amount, s.amount)) || (amount === s.amount && dist <= 1)
      let m: RecurMatch | null = null
      if (!run) m = { schedule: s, date: at, state: at > today ? 'EARLY' : 'WAITING', strong, auto }
      else if (run.state === 'pending') m = { schedule: s, date: at, state: 'WAITING', strong, auto }
      else if (run.state === 'done') {
        const e = byId.get(run.entry)
        if (e && !e.time && e.kind === k) m = { schedule: s, date: at, state: 'POSTED', entry: e, strong, auto }
      }
      if (m) found.push([m, dist])
    }
  }
  found.sort((a, b) => Number(sameScheduleName(party, b[0].schedule)) - Number(sameScheduleName(party, a[0].schedule))
    || Number(b[0].schedule.amount === amount) - Number(a[0].schedule.amount === amount) || a[1] - b[1])
  return found[0]?.[0] ?? null
}

/**
 * 회차 창(0.51.0): 이 정기지출 회차와 맞을 만한 알림. 같은 종류(지출 정기지출엔 지출 · 이체), 앞뒤 7일,
 * 금액 ±30% 이거나 이름이 맞음. 이름 → 금액 똑같음 → 금액 차이 → 날짜 차이 순. 안드로이드 RecurMatch.candidates 와 같은 규칙
 */
export function occurrenceCandidates<T extends { kind: string; amount: number; party: string; date: string; alt?: string }>(s: Schedule, date: string, items: T[]): { item: T; why: string }[] {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) return []
  const kindOf = (k: string) => (k === 'expense' || k === 'transfer' ? Kind.EXPENSE : k === 'income' ? Kind.INCOME : null)
  const out: { item: T; why: string; named: boolean; dist: number }[] = []
  for (const it of items) {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(it.date) || kindOf(it.kind) !== s.kind || it.amount <= 0) continue
    const dist = daysBetween(date, it.date)
    const named = sameScheduleName(it.party, s) || sameScheduleName(it.alt ?? '', s)
    if (Math.abs(dist) > 7 || (!named && Math.abs(it.amount - s.amount) * 10 > s.amount * 3)) continue
    const why = [
      named ? '이름이 맞아요' : '',
      it.amount === s.amount ? '금액이 같아요' : `${Math.abs(it.amount - s.amount).toLocaleString('ko-KR')}원 차이`,
      dist === 0 ? '같은 날' : dist < 0 ? `${-dist}일 먼저` : `${dist}일 늦게`,
    ].filter(Boolean).join(' · ')
    out.push({ item: it, why, named, dist: Math.abs(dist) })
  }
  out.sort((a, b) => Number(b.named) - Number(a.named) || Number(b.item.amount === s.amount) - Number(a.item.amount === s.amount)
    || Math.abs(a.item.amount - s.amount) - Math.abs(b.item.amount - s.amount) || a.dist - b.dist)
  return out.map(({ item, why }) => ({ item, why }))
}

/** 회차 창에서 고른 알림과 합칠 때 쓰는 회차 (이미 문자로 확인한 날은 null). 0.53.0: 건너뛴 날도 직접 고르면 연결 */
export function occurrenceMatch(s: Schedule, date: string, runs: Run[], entries: Entry[], today: string): RecurMatch | null {
  const run = runs.find(r => r.schedule === s.id && r.date === date)
  if (!run) return { schedule: s, date, state: date > today ? 'EARLY' : 'WAITING', strong: true }
  if (run.state === 'pending' || run.state === 'skipped') return { schedule: s, date, state: 'WAITING', strong: true }
  const e = entries.find(x => x.id === run.entry)
  return e && !e.time ? { schedule: s, date, state: 'POSTED', entry: e, strong: true } : null
}

// ───── 이미 적은 내역 ↔ 정기지출 회차 (0.53.0, 시안 ①). 안드로이드 RecurMatch.freeEntries · entryLinks 와 같은 규칙 ─────

/** 내역 이름: 내용 → 지출처 */
const entryName = (e: Entry) => e.note.trim() || e.counterparty.trim()

/**
 * 정기지출 회차에 묶을 수 있는 내역: 지출 · 수입만, 다른 회차 · 할부 회차에 안 묶였고, 정기지출 · 할부가 만든 내역(sch_ · ins_)이 아닌 것
 */
export function freeEntries(entries: Entry[], r: RecurData): Entry[] {
  const used = new Set([...r.runs.filter(x => x.state === 'done').map(x => x.entry), ...r.parts.map(p => p.entry)])
  return entries.filter(e => (e.kind === Kind.EXPENSE || e.kind === Kind.INCOME) && e.amount > 0 && !used.has(e.id) && !e.id.startsWith('sch_') && !e.id.startsWith('ins_'))
}

/** 회차 창 '이미 적은 내역': 앞뒤 7일, 이름이 맞거나 금액이 똑같은 것만 (0.54.1: 내역은 많아서 ±30% 는 엉뚱한 게 뜸) */
export function entryCandidates(s: Schedule, date: string, free: Entry[]): { item: Entry; why: string }[] {
  const items = free.filter(e => e.amount === s.amount || sameScheduleName(e.counterparty, s) || sameScheduleName(e.note, s))
    .map(e => ({ e, kind: e.kind === Kind.INCOME ? 'income' : 'expense', amount: e.amount, party: e.counterparty, alt: e.note, date: e.date }))
  return occurrenceCandidates(s, date, items).map(({ item, why }) => ({ item: item.e, why }))
}

export interface EntryLink { schedule: Schedule; date: string; entry: Entry; prev: Run | null }

/**
 * 알아서 연결할 것: 확인 전(기록 없음 · 확인 대기) 회차와 아직 안 묶인 내역 중
 * 금액이 똑같고 하루 안이거나, 이름이 맞고 금액 ±10% 이며 5일 안인 것. 매일 반복 · 이체 일정은 뺌.
 * 회차는 40일 전 ~ 5일 뒤. 한 회차에 한 건, 한 내역은 한 회차에만. 이름 → 금액 똑같음 → 날짜 차이 순으로 먼저 묶음.
 * 다른 구성원 것인 일정은 그 사람이 쓴(또는 쓴 사람이 없는) 내역만. 되돌린 내역(skip)은 다시 안 묶음
 */
export function entryLinks(r: RecurData, entries: Entry[], today: string, members: Set<string>, skip: Set<string>): EntryLink[] {
  const runs = new Map(r.runs.map(x => [runId(x.schedule, x.date), x]))
  const free = freeEntries(entries, r).filter(e => !skip.has(e.id))
  const from = plusDays(today, -40), to = plusDays(today, MATCH_WINDOW)
  const pairs: [EntryLink, boolean, boolean, number][] = []
  for (const s of r.schedules) {
    if (!s.enabled || s.freq === Freq.DAILY || s.kind === Kind.TRANSFER || s.amount <= 0) continue
    for (const at of Recur.between(s.startDate, s.freq, s.anchor, from, to)) {
      const run = runs.get(runId(s.id, at)) ?? null
      if (run && run.state !== 'pending') continue
      for (const e of free) {
        if (e.kind !== s.kind) continue
        if (s.owner && members.has(s.owner) && e.createdBy && e.createdBy !== s.owner) continue
        const dist = Math.abs(daysBetween(at, e.date))
        const named = sameScheduleName(e.counterparty, s) || sameScheduleName(entryName(e), s)
        const exact = e.amount === s.amount
        if (!((exact && dist <= 1) || (named && dist <= MATCH_WINDOW && nearAmount(e.amount, s.amount)))) continue
        pairs.push([{ schedule: s, date: at, entry: e, prev: run }, named, exact, dist])
      }
    }
  }
  pairs.sort((a, b) => Number(b[1]) - Number(a[1]) || Number(b[2]) - Number(a[2]) || a[3] - b[3])
  const usedRun = new Set<string>(), usedEntry = new Set<string>()
  const out: EntryLink[] = []
  for (const [l] of pairs) {
    const k = runId(l.schedule.id, l.date)
    if (usedRun.has(k) || usedEntry.has(l.entry.id)) continue
    usedRun.add(k); usedEntry.add(l.entry.id); out.push(l)
  }
  return out
}

/** 합친 결과: 저장할 내역과 남길 기록(POSTED 는 기록 그대로라 null). 분류 · 메모 · 이름은 정기지출 것 */
export function mergedEntry(m: RecurMatch, sms: Entry): { entry: Entry; run: Run | null } {
  const account = sms.account && sms.account !== '미지정' ? sms.account : ''
  if (m.state === 'POSTED' && m.entry) {
    const e = m.entry
    return { entry: { ...e, amount: sms.amount, date: sms.date, time: sms.time, account: account || e.account, counterparty: e.counterparty || sms.counterparty }, run: null }
  }
  const base = Recur.entryOf(m.schedule, m.date, sms.amount)
  return {
    entry: { ...base, date: sms.date, time: sms.time, account: account || base.account, counterparty: base.counterparty || sms.counterparty },
    run: { schedule: m.schedule.id, date: m.date, state: 'done', entry: base.id },
  }
}

/** 카드에 쓰는 한 줄 */
export function describeMatch(m: RecurMatch, amount: number): string {
  const md = `${+m.date.slice(5, 7)}월 ${+m.date.slice(8, 10)}일`
  const won = (v: number) => `${v.toLocaleString('ko-KR')}원`
  const diff = amount !== m.schedule.amount
  switch (m.state) {
    case 'POSTED': return diff ? `${won(m.entry?.amount ?? m.schedule.amount)} → 실제 금액 ${won(amount)}으로 고쳐요` : `${md} 자동으로 적힌 ${won(m.entry?.amount ?? amount)}`
    case 'WAITING': return `${md} 정기지출로 적어요` + (diff ? ` · 실제 금액 ${won(amount)}` : '')
    default: return `${md} 예정 · 미리 입력됨`
  }
}

// ───── 할부로 안 묶인 회차 내역 (0.55.2) ─────
// 예전 앱 등에서 '유산균 4개월치(2/2)' 처럼 회차 표시만 있고 할부 기록은 없는 내역. 할부 탭에서 '할부로 묶기'로 이어 줌

export interface LooseInstallment { name: string; months: number; account: string; category: string; counterparty: string; start: string; total: number; last: string; found: { n: number; e: Entry }[] }

const PART_NOTE = /^(.*?)\s*\((\d{1,3})\/(\d{1,3})\)\s*$/

/** 내용 끝의 '(회차/개월)' → [이름, 회차, 개월] */
export function partOfNote(note: string): [string, number, number] | null {
  const m = PART_NOTE.exec(note.trim())
  if (!m || !m[1].trim()) return null
  const k = +m[2], n = +m[3]
  return n >= 2 && n <= 120 && k >= 1 && k <= n ? [m[1].trim(), k, n] : null
}

/** 아직 끝나지 않은(마지막 회차가 오늘 이후) 묶이지 않은 할부 내역. 같은 이름의 할부가 이미 있으면 뺌 */
export function looseInstallments(entries: Entry[], r: RecurData, today: string): LooseInstallment[] {
  const linked = new Set(r.parts.map(p => p.entry).filter(Boolean))
  const names = new Set(r.installments.map(i => i.name))
  const groups = new Map<string, { n: number; e: Entry }[]>()
  for (const e of entries) {
    if (e.kind !== Kind.EXPENSE || linked.has(e.id)) continue
    const p = partOfNote(e.note)
    if (!p || names.has(p[0])) continue
    const key = `${p[0]}|${p[2]}|${e.account}`
    groups.set(key, [...(groups.get(key) ?? []), { n: p[1], e }])
  }
  const out: LooseInstallment[] = []
  for (const [key, list] of groups) {
    const [name, m] = key.split('|')
    const months = +m
    const found = [...new Map(list.map(x => [x.n, x])).values()].sort((a, b) => a.n - b.n)
    const first = found[0]
    const start = Recur.dayIn(addMonths(ymOf(first.e.date), -(first.n - 1)), +first.e.date.slice(8, 10))
    const last = Recur.partDate(start, months)
    if (last < today) continue
    const each = (found.find(x => x.n > 1) ?? first).e.amount
    let total = 0
    for (let n = 1; n <= months; n++) total += found.find(x => x.n === n)?.e.amount ?? each
    out.push({ name, months, account: first.e.account, category: first.e.category, counterparty: first.e.counterparty, start, total, last, found })
  }
  return out.sort((a, b) => (a.last < b.last ? -1 : 1))
}

export type SoonRow = { item?: PlanItem; entry?: Entry; next?: 'head' | 'row' }

/**
 * 홈 '지출 예정' 줄 (0.56.0): 이번 달 정기 · 할부와 미리 적은 내역을 날짜 순으로, 칸이 남으면 다음 달 건을 흐리게 이어 붙임.
 * 같은 일정이 두 번 나오지 않게 이름 · 설명으로 거름. max 를 넘는 이번 달 건은 more 로 셈
 */
export function upcomingRows(now: PlanItem[], later: Entry[], next: PlanItem[], max: number): { rows: SoonRow[]; more: number } {
  const seen = new Set<string>()
  const uniq = (l: PlanItem[]) => l.filter(i => { const k = i.title + '|' + i.sub; if (seen.has(k)) return false; seen.add(k); return true })
  const mine: SoonRow[] = [...uniq(now).map(item => ({ item, d: item.date })), ...later.map(entry => ({ entry, d: entry.date }))]
    .sort((a, b) => (a.d < b.d ? -1 : a.d > b.d ? 1 : 0)).map(({ d: _d, ...x }) => x)
  const rows = mine.slice(0, max)
  const left = max - rows.length
  const nx = left > 0 ? uniq(next).slice(0, left) : []
  if (nx.length) rows.push({ next: 'head' }, ...nx.map(item => ({ item, next: 'row' as const })))
  return { rows, more: Math.max(0, mine.length - max) }
}

// ───── 내역 ↔ 정기지출 연계 (0.64.0). 안드로이드 RecurMatch.linkOf · slotsFor · history 와 같은 규칙 ─────

/** 이 내역이 묶인 정기지출 회차 */
export function linkOf(id: string, r: RecurData): { schedule: Schedule; date: string } | null {
  const run = r.runs.find(x => x.state === 'done' && x.entry === id)
  const s = run ? r.schedules.find(x => x.id === run.schedule) : undefined
  return run && s ? { schedule: s, date: run.date } : null
}

export interface Slot { schedule: Schedule; date: string; why: string; best: boolean }
export const SLOT_DAYS = 20

/**
 * 내역 화면 '정기지출 연결하기': 묶을 수 있는 내역(freeEntries)일 때, 같은 종류의 정기지출 회차 중
 * 내역 날짜 앞뒤 20일 안이고 아직 내역이 없는 것(기록 없음 · 확인 대기 · 건너뜀). 매일 반복 · 이체 · 꺼진 일정 · 다른 구성원 것은 뺌.
 * 이름 맞음 → 금액 똑같음 → ±10% → 날짜 차이 순, 8개까지. 이름이나 금액이 똑같은 첫 줄이 '추천'
 */
export function slotsFor(e: Entry, r: RecurData, me = '', members: Set<string> = new Set()): Slot[] {
  if (!freeEntries([e], r).length) return []
  const done = new Set(r.runs.filter(x => x.state === 'done').map(x => runId(x.schedule, x.date)))
  const from = plusDays(e.date, -SLOT_DAYS), to = plusDays(e.date, SLOT_DAYS)
  const rows: [Slot, boolean, boolean, boolean, number][] = []
  for (const s of r.schedules) {
    if (!s.enabled || s.freq === Freq.DAILY || s.kind !== e.kind || !forMe(s, me, members)) continue
    for (const at of Recur.between(s.startDate, s.freq, s.anchor, from, to)) {
      if (done.has(runId(s.id, at))) continue
      const named = sameScheduleName(e.counterparty, s) || sameScheduleName(entryName(e), s)
      const exact = e.amount === s.amount
      const near = nearAmount(e.amount, s.amount)
      const why = named ? '이름 같음' : exact ? '금액 같음' : near ? '금액 비슷' : ''
      rows.push([{ schedule: s, date: at, why, best: false }, named, exact, near, Math.abs(daysBetween(at, e.date))])
    }
  }
  rows.sort((a, b) => Number(b[1]) - Number(a[1]) || Number(b[2]) - Number(a[2]) || Number(b[3]) - Number(a[3]) || a[4] - b[4])
  const out = rows.slice(0, 8).map(x => x[0])
  if (out.length && (rows[0][1] || rows[0][2])) out[0] = { ...out[0], best: true }
  return out
}

export interface HistRow { date: string; state: 'done' | 'skipped' | 'none'; entry?: Entry }

/** 정기지출 '지난 내역': 오늘까지 돌아온 회차 최근 n번, 최근 먼저. 묶인 내역이 지워졌으면 '내역 없음' */
export function scheduleHistory(s: Schedule, r: RecurData, entries: Entry[], today: string, n = 6): HistRow[] {
  const span = s.freq === Freq.DAILY ? n : s.freq === Freq.WEEKLY ? 7 * n : s.freq === Freq.YEARLY ? 366 * n : 31 * n + 31
  const dates = Recur.between(s.startDate, s.freq, s.anchor, plusDays(today, -span), today).slice(-n).reverse()
  const byId = new Map(entries.map(e => [e.id, e]))
  return dates.map(date => {
    const run = r.runs.find(x => x.schedule === s.id && x.date === date)
    if (run?.state === 'skipped') return { date, state: 'skipped' as const }
    const e = run?.state === 'done' ? byId.get(run.entry) : undefined
    return e ? { date, state: 'done' as const, entry: e } : { date, state: 'none' as const }
  })
}

/** 지난 내역 평균 (묶인 내역만, 원 단위 반올림). 없으면 0 */
export function historyAverage(rows: HistRow[]): number {
  const xs = rows.filter(x => x.entry).map(x => x.entry!.amount)
  return xs.length ? Math.round(xs.reduce((a, b) => a + b, 0) / xs.length) : 0
}

// ───── 내역 합치기 (0.64.0). 안드로이드 EntryMerge 와 같은 규칙 ─────

export interface MergePlan { merged: Entry; base: Entry; rest: Entry[]; left: number }

/**
 * 고른 내역을 하나로: 정기지출 · 할부에 묶였거나 그것들이 만든 내역은 빼고(left 건),
 * 남은 것이 2건 이상이고 종류가 같아야 함(이체는 보낸 · 받은 자산도 같아야). 가장 이른 내역(날짜 → 시각 → 만든 때)이 바탕.
 * 금액 · 포인트(수수료)는 더하고, 내용 · 지출처는 바탕이 비었으면 다른 것에서, 메모는 서로 다른 것을 ' / ' 로 이어 붙임
 */
export function mergePlan(list: Entry[], r: RecurData): MergePlan | string {
  const bound = new Set([...r.runs.filter(x => x.state === 'done').map(x => x.entry), ...r.parts.map(p => p.entry)])
  const ok = list.filter(e => !bound.has(e.id) && !e.id.startsWith('sch_') && !e.id.startsWith('ins_'))
  if (ok.length < 2) return list.length - ok.length > 0 ? '정기지출 · 할부 내역은 합칠 수 없어요' : '두 건 이상 골라 주세요'
  if (new Set(ok.map(e => e.kind)).size > 1) return '지출 · 수입 · 이체가 섞여 있으면 합칠 수 없어요'
  if (ok[0].kind === Kind.TRANSFER && new Set(ok.map(e => `${e.account}>${e.toAccount}`)).size > 1) return '보낸 · 받은 자산이 다른 이체는 합칠 수 없어요'
  const sorted = [...ok].sort((a, b) => a.date.localeCompare(b.date) || (a.time || '99').localeCompare(b.time || '99') || a.createdAt - b.createdAt)
  const [base, ...rest] = sorted
  const pick = (f: (e: Entry) => string) => f(base).trim() || sorted.map(f).find(x => x.trim()) || ''
  const memos = [...new Set(sorted.map(e => e.memo.trim()).filter(Boolean))]
  const merged: Entry = {
    ...base,
    amount: sorted.reduce((a, e) => a + e.amount, 0),
    fee: sorted.reduce((a, e) => a + e.fee, 0),
    note: pick(e => e.note), counterparty: pick(e => e.counterparty), memo: memos.join(' / '),
  }
  return { merged, base, rest, left: list.length - ok.length }
}

/** 정기·할부 줄의 딱지와 아래 글 (0.66.0, 예산 화면처럼 '완료' · 'D-N' · '확인 필요' + 결제수단) */
export function planLine(p: PlanItem): { label: string; sub: string } {
  const label = p.status === 'AUTO_DONE' || p.status === 'DONE' ? '완료' : p.status === 'SKIPPED' ? '건너뜀' : p.status === 'CONFIRM' ? '확인 필요'
    : p.status === 'TODAY' ? '오늘' : `D-${p.daysLeft}`
  const pay = (a: string | undefined) => (a && a !== '미지정' ? a : '')
  const detail = p.schedule ? (p.schedule.kind === Kind.TRANSFER ? [pay(p.schedule.account), pay(p.schedule.toAccount)].filter(Boolean).join(' → ') : pay(p.schedule.account))
    : p.installment ? [`${p.part}/${p.installment.months}회차`, pay(p.installment.account)].filter(Boolean).join(' · ') : ''
  return { label, sub: detail ? `${label} · ${detail}` : label }
}
