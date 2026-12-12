// 문자 → 저장할 내역 추천 (안드로이드 collect/Suggest.kt 와 같은 규칙)
// 웹에서 더한 것: 문자에 카드 끝 4자리가 있으면 그 자산 (안드로이드의 '알림 온 앱에 연결한 자산' 자리)
import { Asset, Category, Entry, Kind, blankEntry, daysBetween } from './model'
import { Parsed } from './parser'

export interface Suggestion {
  entry: Entry
  /** "지난번 '스타벅스' 기록과 같은 분류" 같은 이유 */
  reason: string
  /** 금액 · 종류 · 분류가 확실 */
  quick: boolean
  /** 확인이 필요한 이유 */
  note: string
}

/** 문자에 적힌 카드 끝 4자리와 같은 자산 */
export function assetByLast4(body: string, assets: Asset[]): Asset | undefined {
  const matches = assets.filter(a => !a.archived && /^\d{4}$/.test(a.last4) &&
    new RegExp(`(?:[(\\[*]|(?:카드|체크)\\s*)${a.last4}(?:[)\\]]|(?!\\d))`).test(body))
  return matches.length === 1 ? matches[0] : undefined
}

/** entries: 최근 순 */
export function suggest(p: Parsed, body: string, entries: Entry[], categories: Category[], assets: Asset[]): Suggestion {
  const kind = p.kind === 'income' ? Kind.INCOME : p.kind === 'transfer' || p.kind === 'card_bill' ? Kind.TRANSFER : Kind.EXPENSE
  const live = new Set(assets.filter(a => !a.archived).map(a => a.name))
  const party = p.party.trim()
  const key = party.split(/\s+/).find(w => w.length >= 2) ?? party
  const past = !party ? undefined
    : entries.find(e => e.kind === kind && (e.counterparty === party || e.note === party))
      ?? entries.find(e => e.kind === kind && key.length >= 2 && (e.counterparty.includes(key) || e.note.includes(key)))
  const catOk = (name: string) => categories.some(c => c.name === name && c.income === (kind === Kind.INCOME) && !c.archived)
  let category = past && kind !== Kind.TRANSFER && catOk(past.category) ? past.category : ''
  const matched = past ? (past.counterparty === party || past.note === party ? party : past.counterparty || past.note) : party
  let reason = category ? `지난번 "${matched}" 기록과 같은 분류` : ''
  if (!category && kind === Kind.INCOME && (body + party).includes('급여') && catOk('급여')) { category = '급여'; reason = '"급여"라는 말로 짐작' }
  const card = assetByLast4(body, assets)
  const account = card?.name
    ?? (past && live.has(past.account) ? past.account : undefined)
    ?? entries.find(e => e.kind === kind && live.has(e.account))?.account
    ?? '미지정'
  if (card && !reason) reason = `문자의 카드 끝자리 ${card.last4}`
  const note =
    p.kind === 'cancel' ? '취소·환불 문자예요. 원래 내역을 찾아 고치거나 수입으로 넣어주세요'
    : p.kind === 'transfer' ? '본인 계좌끼리 옮긴 건지, 다른 사람에게 보낸 지출인지 확인해주세요'
    : p.kind === 'card_bill' ? '카드대금은 카드로 쓴 내역과 겹칠 수 있어요. 이체로 넣는 걸 권해요'
    : p.kind === 'unknown' ? (p.amount === 0 ? '금액을 찾지 못했어요. 고쳐서 저장해주세요' : '입금인지 지출인지 확인해주세요')
    : !p.dateFromText ? '문자에 날짜가 없어 오늘로 넣어요' : ''
  const entry: Entry = {
    ...blankEntry(p.date), kind, amount: p.amount, category, account,
    counterparty: kind === Kind.TRANSFER ? '' : party, time: p.time,
  }
  const quick = p.amount > 0 && (p.kind === 'expense' || p.kind === 'income') && category !== ''
  return { entry, reason, quick, note }
}

/** 같은 날짜(±1일) · 같은 금액 · 같은 종류 내역 (중복 의심) */
export function duplicate(e: Entry, entries: Entry[]): Entry | undefined {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(e.date)) return undefined
  return entries.find(x => x.id !== e.id && x.kind === e.kind && x.amount === e.amount && Math.abs(daysBetween(x.date, e.date)) <= 1)
}

/** 확인할 거래 알림 하나 → 추천 (원문 대신 담을 때 읽어 둔 값으로) */
export function suggestInbox(
  it: { kind: string; amount: number; party: string; date: string; time: string; dateFromText: boolean; account: string; salary: boolean },
  entries: Entry[], categories: Category[], assets: Asset[],
): Suggestion {
  const p: Parsed = { kind: it.kind, amount: it.amount, party: it.party, date: it.date, time: it.time, dateFromText: it.dateFromText }
  const g = suggest(p, it.salary ? '급여' : '', entries, categories, assets)
  const card = it.account ? assets.find(a => !a.archived && a.name === it.account) : undefined
  if (!card) return g
  return { ...g, entry: { ...g.entry, account: card.name }, reason: g.reason || `문자의 카드 끝자리 ${card.last4}` }
}

/** 담을 값: 문자에서 읽은 것 + 카드 끝자리로 찾은 자산 이름. 원문은 넣지 않음 */
export function inboxValues(p: Parsed, body: string, assets: Asset[]) {
  return {
    kind: p.kind, amount: p.amount, party: p.party.trim(), date: p.date, time: p.time, dateFromText: p.dateFromText,
    account: assetByLast4(body, assets)?.name ?? '', salary: /급여/.test(body),
  }
}
