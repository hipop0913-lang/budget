// 문자 → 저장할 내역 추천 (안드로이드 collect/Suggest.kt 와 같은 규칙)
// 웹에서 더한 것: 문자에 카드 끝 4자리가 있으면 그 자산 (안드로이드의 '알림 온 앱에 연결한 자산' 자리)
// 0.63.0: 끝자리가 없으면 글에 나온 카드사와 같은 카드가 하나뿐일 때 그 카드. 맞는 게 없으면 '최근 쓴 자산' 대신 미지정
import { Asset, AssetKind, Category, Entry, Kind, blankEntry, daysBetween } from './model'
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
  return assets.find(a => !a.archived && /^\d{4}$/.test(a.last4) &&
    new RegExp(`(?:[(\\[*]|카드\\s?)${a.last4}(?:[)\\]]|(?!\\d))`).test(body))
}

/** 글에 나온 카드사 · 은행 → 자산 화면의 카드사 이름 (manage.tsx BANKS · CARDS) */
const ISSUERS: [RegExp, string][] = [
  [/KB\s?국민|국민|\[KB\]|^KB\s/m, '국민'], [/신한/, '신한'], [/삼성/, '삼성'], [/현대/, '현대'], [/롯데/, '롯데'],
  [/우리/, '우리'], [/하나/, '하나'], [/비씨|BC카드|\[BC\]|^BC\s/m, 'BC'], [/NH|농협/, '농협'], [/카카오뱅크/, '카카오뱅크'], [/토스/, '토스'],
  [/씨티/, '씨티'], [/IBK|기업/, '기업'],
]
/**
 * 글의 카드사와 같은 카드(카드 알림이 아니면 같은 은행 자산)가 하나뿐이면 그 자산.
 * 여럿이면 다른 구성원 것을 빼고(공통 · 내 것), 그래도 여럿이면 내 것만 (0.63.1)
 */
export function assetByIssuer(body: string, assets: Asset[], me = ''): Asset | undefined {
  // 지역화폐 (0.63.2): "[탐나는전] 가게 4,000원 결제 되었습니다." → 이름에 '탐나는전'이 든 자산 (카드 · 통장 · 현금 상관없이)
  if (/탐나는전/.test(body)) return onlyOne(assets.filter(a => !a.archived && (a.name + a.bankName).includes('탐나는전')), me)
  const names = new Set(ISSUERS.filter(([re]) => re.test(body)).map(([, n]) => n))
  if (names.size !== 1) return undefined // 카드사가 안 나오거나 둘 이상(카드 + 출금 은행)이면 모름
  const n = [...names][0]
  const card = /카드|체크|승인|일시불|할부/.test(body) // 카톡 짧은 알림("현대 네이버 승인")도 '승인'으로
  const live = assets.filter(a => !a.archived && a.name !== '미지정' && (a.bankName === n || (!a.bankName && a.name.includes(n))))
  return onlyOne(live.filter(a => a.kind === (card ? AssetKind.CARD : AssetKind.BANK)), me)
}
/** 하나뿐이면 그것. 여럿이면 다른 구성원 것을 빼고, 그래도 여럿이면 내 것만 */
function onlyOne(list: Asset[], me: string): Asset | undefined {
  let pick = list
  const narrow = (f: (a: Asset) => boolean) => { if (pick.length > 1 && me) { const m = pick.filter(f); if (m.length) pick = m } }
  narrow(a => !a.owner || a.owner === me)
  narrow(a => a.owner === me)
  return pick.length === 1 ? pick[0] : undefined
}

/** entries: 최근 순 */
export function suggest(p: Parsed, body: string, entries: Entry[], categories: Category[], assets: Asset[], me = ''): Suggestion {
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
  const byLast4 = assetByLast4(body, assets)
  const card = byLast4 ?? assetByIssuer(body, assets, me)
  const account = card?.name
    ?? (past && live.has(past.account) ? past.account : undefined)
    ?? '미지정'
  if (card && !reason) reason = byLast4 ? `문자의 카드 끝자리 ${byLast4.last4}` : `문자의 카드사 (${card.bankName || card.name})`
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
  return { ...g, entry: { ...g.entry, account: card.name }, reason: g.reason || '문자에 나온 카드' }
}

/** 담을 값: 문자에서 읽은 것 + 카드 끝자리로 찾은 자산 이름. 원문은 넣지 않음 */
export function inboxValues(p: Parsed, body: string, assets: Asset[], me = '') {
  return {
    kind: p.kind, amount: p.amount, party: p.party.trim(), date: p.date, time: p.time, dateFromText: p.dateFromText,
    account: (assetByLast4(body, assets) ?? assetByIssuer(body, assets, me))?.name ?? '', salary: /급여/.test(body),
  }
}

// ───── 안드로이드 Matching 과 같은 규칙 (0.48.0) ─────

export interface Dup { entry: Entry; strong: boolean; why: string }

const minutesOf = (t: string) => { const m = /^(\d{1,2}):(\d{2})/.exec(t); return m ? +m[1] * 60 + +m[2] : undefined }
const nearTime = (a: string, b: string, limit: number) => { const x = minutesOf(a), y = minutesOf(b); return x !== undefined && y !== undefined && Math.abs(x - y) <= limit }
export function sameParty(party: string, e: Pick<Entry, 'counterparty' | 'note'>): boolean {
  const p = party.replace(/ /g, '')
  if (p.length < 2) return false
  return [e.counterparty, e.note].map(x => x.replace(/ /g, '')).some(x => x.length > 0 && (x.includes(p) || p.includes(x)))
}

/** 같은 종류 · 금액 · 날짜(±1일) 내역 중 가장 그럴듯한 것과 그 까닭 */
export function duplicateOf(e: Entry, entries: Entry[]): Dup | undefined {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(e.date)) return undefined
  const same = entries.filter(x => x.id !== e.id && x.kind === e.kind && x.amount === e.amount && Math.abs(daysBetween(x.date, e.date)) <= 1)
  if (!same.length) return undefined
  const scored = same.map(x => {
    const why: string[] = []
    if (sameParty(e.counterparty || e.note, x)) why.push('거래처')
    if (e.time && x.time && nearTime(e.time, x.time, 10)) why.push('시각')
    if (e.account !== '미지정' && x.account === e.account) why.push('결제수단')
    return { x, why }
  }).sort((a, b) => b.why.length - a.why.length)
  const { x, why } = scored[0]
  return { entry: x, strong: why.length > 0, why: why.length ? `금액 · 날짜 · ${why.join(' · ')} 같아요` : '금액 · 날짜만 같아요' }
}

/** 확인 대기 알림끼리 같은 거래로 보이는 것 (카드 문자 + 은행 문자처럼): 알림 id → 먼저 온 알림. 같은 종류 · 금액 · 날짜 · 3분 안 */
export function sameInInbox<T extends { id: string; kind: string; amount: number; date: string; receivedAt: number }>(items: T[]): Map<string, T> {
  const out = new Map<string, T>()
  const sorted = items.filter(i => i.amount > 0).sort((a, b) => a.receivedAt - b.receivedAt)
  sorted.forEach((b, i) => {
    const a = sorted.slice(0, i).find(a => a.amount === b.amount && a.kind === b.kind && a.date === b.date && Math.abs(a.receivedAt - b.receivedAt) <= 3 * 60000)
    if (a) out.set(b.id, a)
  })
  return out
}

/** 취소 문자의 원거래 후보: 지출, 취소 금액 이상, 취소일 90일 전 ~ 취소일. 거래처 · 결제수단이 맞는 것 먼저 */
export function cancelCandidates(it: { amount: number; party: string; date: string; account: string }, entries: Entry[]): Entry[] {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(it.date) || it.amount <= 0) return []
  const score = (e: Entry) => [sameParty(it.party, e) ? 1 : 0, it.account && e.account === it.account ? 1 : 0, e.amount === it.amount ? 1 : 0]
  return entries.filter(e => e.kind === Kind.EXPENSE && e.amount >= it.amount && e.date <= it.date && daysBetween(e.date, it.date) <= 90)
    .map(e => ({ e, s: score(e) }))
    .sort((a, b) => b.s[0] - a.s[0] || b.s[1] - a.s[1] || b.s[2] - a.s[2] || b.e.date.localeCompare(a.e.date))
    .slice(0, 20).map(x => x.e)
}

export const cancelMarker = (amount: number, date: string) => `[취소 ${amount.toLocaleString('en-US')}원 ${date.slice(5).replace('-', '/')}]`

export type Cancel = { type: 'remove'; original: Entry } | { type: 'reduce'; updated: Entry } | { type: 'tooMuch'; remaining: number } | { type: 'already' }

/** 취소를 원래 내역에 반영한 결과. force 면 이미 반영된 것 같아도 진행 */
export function applyCancel(original: Entry, amount: number, date: string, force = false): Cancel {
  const mark = cancelMarker(amount, date)
  if (!force && original.remark.includes(mark)) return { type: 'already' }
  if (amount > original.amount) return { type: 'tooMuch', remaining: original.amount }
  if (amount === original.amount) return { type: 'remove', original }
  return { type: 'reduce', updated: { ...original, amount: original.amount - amount, remark: `${original.remark} ${mark}`.trim() } }
}
