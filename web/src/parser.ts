// 은행·카드 문자 → 금액 · 종류 · 거래처 · 날짜 · 시각.
// 안드로이드 NotificationParser.kt 를 그대로 옮김 (같은 시험 문장으로 확인: test/parser.test.ts)
import { addDays, iso, todaySeoul } from './model'

export interface Parsed {
  /** expense · income · transfer · cancel · card_bill · unknown */
  kind: string
  amount: number
  party: string
  date: string
  time: string
  dateFromText: boolean
}

const MONEY = () => /(?<![\d,./-])(\d{1,3}(?:,\d{3})+|\d+)\s*(?:원|KRW)(?![A-Za-z])|₩\s*(\d{1,3}(?:,\d{3})+|\d+)(?![\d,])/gi
const NON_TRANSACTION = '잔액|누적(?:\\s*(?:이용|사용|승인)?\\s*(?:금액|액))?|누계|(?:잔여|가용|이용)?\\s*한도|출금가능(?:액|금액)?|포인트|적립|혜택|할인(?:금액|액)?|수수료'
const NEGATIVE_FIELD = new RegExp(`(?:${NON_TRANSACTION}|(?:결제|청구|출금)\\s*예정(?:\\s*금액)?)\\s*[:：]?\\s*$`)
const ACTION = /입금|출금|결제|승인|사용|취소|환불|송금|이체|금액/
const PARTY = () => /(?:^|[\s|])(?:(?:(?:이용|사용)\s*)?가맹점(?:명)?|지출처|사용처|이용처|매장(?:명)?|거래처|입금자(?:명)?|입금인|보낸\s*(?:분|사람)|송금인|의뢰인|받는\s*(?:분|사람)|수취인|출금처|출금기관|적요)[ \t]*[:：]?[ \t]*([^\n|]+)/g
const FULL_DATE = () => /(?<!\d)(20\d{2})[./-](\d{1,2})[./-](\d{1,2})(?!\d)/g
const SHORT_DATE = () => /(?<![\d./-])(\d{1,2})(?:[./-]|월\s*)(\d{1,2})(?:일)?(?![\d./-])/g
const TIME = () => /(?<![\d:])(?:(오전|오후|AM|PM)\s*)?([01]?\d|2[0-3]):([0-5]\d)(?::[0-5]\d)?(?:\s*(AM|PM)(?![A-Za-z]))?(?![\d:])/gi
const IGNORE = /(인증\s*번호|인증\s*코드|일회용\s*비밀번호|\bOTP\b|로그인|거절|미승인|잔액\s*부족|(?:승인|결제|이체|출금|송금)\s*(?:실패|불가|요청|대기)|\(광고\))/is
const VERB = /입금(?!자|계좌|통장)|출금(?!처|계좌|통장)|결제|승인|사용|취소|환불|송금|이체/
const DEPOSIT = /입금(?!자|계좌|통장)/
const WITHDRAW = /출금(?!처|계좌|통장)/
// 토스 · 카카오페이식 문장: "홍길동님이 50,000원을 보냈어요"(받음) · "홍길동님에게 50,000원을 보냈어요"(보냄)
const PERSON_IN = /([^\s,.:]{1,20}?)님이\s*(?:\d{1,3}(?:,\d{3})+|\d+)\s*원을?\s*(?:보냈|입금)/
const PERSON_OUT = /([^\s,.:]{1,20}?)님(?:에게|께)\s*(?:\d{1,3}(?:,\d{3})+|\d+)\s*원을?\s*보냈/
// 원 단위가 생략된 은행 문자. 거래 방향 바로 옆 금액만 허용한다.
const BANK_ACTION = '(?:전자금융|체크카드|자동이체|타행|당행|CMS|펌뱅킹)?(?:입금|출금)(?:금액|액)?(?![가-힣])'
const BARE = () => new RegExp(`(?:${BANK_ACTION}|승인|결제|이체|송금)[ \\t]*[:：]?[ \\t]*(?:\\r?\\n[ \\t]*)?(\\d{1,3}(?:,\\d{3})+|\\d{1,12})(?![\\d,./:*●•-]|\\s*(?:원|KRW))`, 'gi')
const BARE_BEFORE = () => new RegExp(`(?<![\\d,./:*●•-])(\\d{1,3}(?:,\\d{3})+|\\d{1,12})[ \\t]+${BANK_ACTION}`, 'gi')
// 은행 이름만 있는 줄 ("신한", "[KB]", "농협은행")
const BANK = /^\[?(?:KB|국민|신한|농협|NH|하나|우리|IBK|기업|SC|제일|씨티|카카오뱅크|케이뱅크|토스뱅크|토스|새마을|신협|우체국|수협|부산|경남|대구|광주|전북|제주|산업|KDB)(?:은행|뱅크)?\]?$/
const BANK_HEAD = /^(?:\[(?:KB국민|KB|국민|신한|NH농협|NH|농협|하나|우리|IBK기업|IBK|기업|SC제일|카카오뱅크|케이뱅크|토스뱅크|iM뱅크|새마을금고|신협|부산|경남|대구|광주|전북|제주|수협|우체국)(?:은행)?\]|(?:KB국민은행|국민은행|신한은행|NH농협은행|농협은행|하나은행|우리은행|IBK기업은행|기업은행|SC제일은행|카카오뱅크|케이뱅크|토스뱅크|농협|하나|우리|신한|기업)(?=[\s,\d]|입금|출금|$))[ \t,]*/
const NOISE_AMOUNT = () => new RegExp(`(?:${NON_TRANSACTION})[ \\t]*[:：]?[ \\t]*₩?[ \\t]*[\\d,]+(?:[ \\t]*(?:원|KRW))?`, 'gi')
const MASKED_ACCOUNT = /(?<![\d-])(?:\d[\d-]{0,12}[*●•][\d*●•-]{2,}|[*●•]{1,8}\d{3,})(?![\d-])/g
const INSTALLMENT = /^(?:\s*\(?(?:일시불|할부\s*\d+\s*개월|\d+\s*개월(?:\s*할부)?)\)?\s*)/
const ACCOUNT_HEAD = /^(?:[0-9*●•-]{5,}\s+)+/
/** 금액 바로 뒤에 결제·승인·사용이 붙은 자리 (이름이 금액 앞에 오는 문자) */
const HEAD_MONEY = () => /(?<![\d,./-])(?:\d{1,3}(?:,\d{3})+|\d+)\s*원\s*(?:결제|승인|사용)/
/** 맨 앞 [탐나는전] · [Web발신] 같은 꼬리표 */
const TAGS = /^(?:\s*\[[^\]]{1,20}\])+/
// 카드 이름 줄 ("현대카드 ZERO", "신한체크") · 끝에 붙은 가린 이름 ("홍*동") · 상태 말 ("결제 완료")
const CARD_LINE = /(?:카드|체크)(?:\s|$|\()/
const CARD_HEADER = /^\[[^\]]*(?:카드|체크)[^\]]*\]|^(?:BC|비씨|신한|삼성|현대|롯데|하나|우리|국민|KB|NH)(?:카드|체크)?\s*\d{4}$/i
const MASKED_TAIL = /\s+\S*[*●•]\S*$/
const STATUS = /(완료|정상\s*처리|되었습니다|됐어요)/
const LINES = /\n|\|/

/** 알림(제목 + 내용). 거래 알림이 아니면 null */
export function parse(title: string, body: string, postedAt: number): Parsed | null { return run(title, body, postedAt, true) }

/** 붙여넣은 문자 */
export function parsePasted(text: string, now: number): Parsed | null {
  // 카톡에서 복사한 발신자·수신 시각은 거래 시각보다 우선하지 않는다.
  const header = /^\s*\[[^\]\n]{1,40}\]\s*\[((?:오전|오후)?\s*\d{1,2}:\d{2})\]\s*/.exec(text)
  const body = text.slice(header?.[0].length ?? 0)
    .replace(/^[ \t]*[■▪●▶ㆍ•·◦-][ \t]*/gm, '')
    .replace(/^(결제처|구매처|상호명|결제\s*가맹점)\s*[:：]/gm, '가맹점: ')
    .replace(/^(결제|승인|입금|출금)\s+금액\s*[:：]/gm, '$1금액: ')
  const p = run('', body, now, false)
  if (p && !p.time && header) p.time = clock(header[1])
  return p
}

function validDate(y: number, m: number, d: number): string | null {
  if (m < 1 || m > 12 || d < 1) return null
  if (d > new Date(Date.UTC(y, m, 0)).getUTCDate()) return null
  return iso(y, m, d)
}

function run(title: string, body: string, postedAt: number, needAction: boolean): Parsed | null {
  body = body.replace(/\r\n?/g, '\n').replace(/\u00a0/g, ' ')
  const all = `${title}\n${body}`
  if (IGNORE.test(all)) return null
  const personIn = PERSON_IN.exec(all)
  const personOut = personIn ? null : PERSON_OUT.exec(all)
  const cardUse = /(?:카드|체크)/.test(all) && /(?:체크카드이용|국내\s*이용|해외\s*이용|이용\s*(?:금액|완료))/.test(all)
  if (needAction && !ACTION.test(all) && !personIn && !personOut && !cardUse) return null
  const text = (VERB.test(body.replaceAll('입출금', '')) ? body : all).replaceAll('입출금', '')
  const dep = DEPOSIT.test(text)
  const wd = WITHDRAW.test(text)
  let kind =
    /(취소|환불)/.test(text) ? 'cancel'
    : /(카드\s*(대금|값)|신용카드\s*결제대금)/.test(text) ? 'card_bill'
    : dep && !wd ? 'income'
    : /(?:자동이체|자동납부|CMS)\s*출금|출금\s*(?:자동이체|자동납부|CMS)/i.test(text) ? 'expense'
    : /(이체|송금)/.test(text) ? 'transfer'
    : (wd && !dep) || (!dep && (/(승인|결제|사용)/.test(text) || cardUse)) ? 'expense'
    : 'unknown'
  if (personIn) kind = 'income'
  else if (personOut) kind = 'transfer'
  if (/(입금|출금|결제|이체|송금|자동납부|청구)\s*(예정|예고)/.test(text)) kind = 'unknown'
  const amt = amount(personIn || personOut || cardUse ? all : text)
  if (amt === 0 && kind !== 'cancel' && kind !== 'card_bill' && kind !== 'transfer') kind = 'unknown'

  const posted = todaySeoul(postedAt)
  let date = posted
  let fromText = true
  const f = FULL_DATE().exec(all)
  if (f) {
    const v = validDate(+f[1], +f[2], +f[3])
    if (v) date = v; else fromText = false
  } else {
    const s = SHORT_DATE().exec(all)
    if (s) {
      const y = +posted.slice(0, 4)
      const v = validDate(y, +s[1], +s[2])
      if (!v) fromText = false
      else {
        // 1월에 받은 12월 거래는 작년
        date = v > addDays(posted, 1) && +posted.slice(5, 7) === 1 && +s[1] === 12 ? iso(y - 1, 12, +s[2]) : v
      }
    } else fromText = false
  }
  const who = (personIn ?? personOut)?.[1] ?? ''
  return { kind, amount: amt, party: who || party(body, title, kind), date, time: clock(all), dateFromText: fromText }
}

/** 원 단위 금액 하나. 잔액·누적·한도 같은 금액은 빼고, 입금/출금/승인 옆 금액을 우선. 애매하면 0 */
export function amount(s: string): number {
  const found = new Set<number>()
  let best = -1
  for (const m of s.matchAll(MONEY())) {
    const start = m.index!
    const end = start + m[0].length
    const lineStart = Math.max(s.lastIndexOf('\n', start), s.lastIndexOf('|', start)) + 1
    const before = s.substring(Math.max(lineStart, start - 48), start)
    const prevLine = s.slice(0, start).match(/(?:^|\n)([^\n]+)\n[ \t]*$/)?.[1] ?? ''
    if (NEGATIVE_FIELD.test(before) || (before.trim() === '' && NEGATIVE_FIELD.test(prevLine)) || /(?:[억만천조]|[-−])\s*$/.test(before)) continue
    const v = Number((m[1] ?? m[2]).replaceAll(',', ''))
    if (!Number.isFinite(v) || v <= 0 || v > 999_999_999_999) continue
    let score = ACTION.test(before) || (before.trim() === '' && ACTION.test(prevLine)) ? 3 : 1
    if (/^\s*(입금|출금|승인|결제|취소)/.test(s.substring(end, Math.min(s.length, end + 10)))) score = Math.max(score, 3)
    if (score > best) { found.clear(); best = score }
    if (score === best) found.add(v)
  }
  // 금액만 원으로 적은 잔액과 단위가 생략된 거래 금액이 한 문자에 섞일 수 있다.
  if (best < 3) {
    const bare = new Set<number>()
    for (const m of [...s.matchAll(BARE()), ...s.matchAll(BARE_BEFORE())]) {
      if (NEGATIVE_FIELD.test(s.slice(Math.max(0, m.index! - 48), m.index))) continue
      const v = Number(m[1].replaceAll(',', ''))
      if (v > 0 && v <= 999_999_999_999) bare.add(v)
    }
    if (bare.size > 0) return bare.size === 1 ? [...bare][0] : 0
  }
  return found.size === 1 ? [...found][0] : 0
}

function cleanParty(s: string): string {
  const t = s.split(/\s+(?:잔액|금액|거래일시|거래시간|누적|누계|계좌|카드번호|일시불|할부)\s*[:：]?/)[0].trim()
  let end = t.length
  for (const p of [MONEY, FULL_DATE, SHORT_DATE, TIME]) { const m = p().exec(t); if (m) end = Math.min(end, m.index) }
  const r = t.substring(0, end).trim()
  return !r || r.includes('\n') || r.includes('\r') || /^[:：\s]+$/.test(r) ? '' : r.slice(0, 80)
}

/** "오후 2:05" → "14:05", "13:20" → "13:20" */
export function clock(s: string): string {
  const m = TIME().exec(s)
  if (!m) return ''
  let h = +m[2]
  const ampm = m[1] ?? m[4]
  if (ampm) {
    if (h < 1 || h > 12) return ''
    const pm = ampm === '오후' || ampm.toUpperCase() === 'PM'
    h = (h % 12) + (pm ? 12 : 0)
  }
  return `${String(h).padStart(2, '0')}:${m[3]}`
}

function bankParty(body: string, title: string): string {
  const lines = body.split(LINES)
  if (!BANK.test(title.trim()) && !lines.some(line => BANK_HEAD.test(line.trim().replace(/^\[(?:Web발신|국외발신)\]\s*/i, '')))) return ''
  const names = new Set<string>()
  for (const raw of lines) {
    if (/(?:→|->|▶)/.test(raw)) continue
    let name = raw.trim().replace(/^\[(?:Web발신|국외발신)\]\s*/i, '').replace(BANK_HEAD, '')
      .replace(NOISE_AMOUNT(), ' ').replace(FULL_DATE(), ' ').replace(TIME(), ' ').replace(SHORT_DATE(), ' ')
      .replace(BARE(), ' ').replace(BARE_BEFORE(), ' ').replace(MONEY(), ' ').replace(MASKED_ACCOUNT, ' ')
      .replace(/\b(?:1[5-8]\d{2}-\d{4}|0\d{1,2}-\d{3,4}-\d{4}|\d{2,6}-\d{2,6}-\d{5,}|\d{7,})\b/g, ' ')
      .replace(new RegExp(BANK_ACTION, 'gi'), ' ').replace(/^\s*(?:자동이체|자동납부|CMS|전자금융)\s+/i, '')
      .replace(/^[\s,·:]+|[\s,·:]+$/g, '').replace(/[ \t]+/g, ' ')
    name = cleanParty(name)
    if (!name || !/[가-힣A-Za-z]/.test(name) || BANK.test(name) || /[\[\]*●•]|잔액|계좌|누적|누계|인증|내역|안내|승인|결제예정/.test(name)) continue
    names.add(name)
  }
  return names.size === 1 ? [...names][0] : ''
}

function party(body: string, title: string, kind: string): string {
  for (const m of body.matchAll(PARTY())) { const p = cleanParty(m[1]); if (p) return p }
  const found = new Set<string>()
  for (const raw of body.split(LINES)) {
    const line = raw.trim()
    if (!line || line === title) continue
    // "홍길동 → 내 입출금통장(1234)": 내 통장이 아닌 쪽
    const arrow = line.split(/\s*(?:→|->|▶)\s*/)
    if (arrow.length === 2) {
      const other = arrow.filter(x => x && !/(^내(\s|$)|통장|계좌|\(\d{3,4}\)|[*●•])/.test(x))
      if (other.length === 1) { const c = cleanParty(other[0]); if (c && !BANK.test(c)) found.add(c) }
      continue
    }
    const hasMoney = MONEY().test(line) || TIME().test(line)
    let r = line.replace(FULL_DATE(), ' ').replace(SHORT_DATE(), ' ').replace(TIME(), ' ').replace(MONEY(), ' ')
    if (hasMoney) {
      r = r.trim().replace(/^(?:승인|결제|사용|출금|입금)\s*[:：]?\s*/, '')
        .replace(/\s*(?:일시불|할부\s*\d+\s*개월|\d+\s*개월\s*할부)\s*$/, '')
        .trim()
    }
    r = r.trim().replace(INSTALLMENT, '').replace(/\s+(?:승인|결제|사용|이용)$/, '') // "6,500원 이마트성수 사용" · "올리브영 승인"
    if (/\(\d{4}\)/.test(r) || CARD_LINE.test(r) || CARD_HEADER.test(r)) continue // "KB국민체크(5678)" · "현대카드 ZERO" 같은 카드 이름 줄
    r = r.replace(MASKED_TAIL, '')
    r = r.trim().replace(/^[0-9*●•-]{5,}\s+/, '')
    if (r && r.length <= 80 && !STATUS.test(r) &&
      !/(입금|출금|승인|결제|취소|환불|송금|이체|잔액|누적|누계|한도|포인트|일시불|할부|계좌|거래일시|거래시간|고객|발신|수신|이용안내|내역|확인해|감사합니다|[*●•])/s.test(r) &&
      !/(?:카드|은행)(?:알림)?$/.test(r) && !/^\[.*\]$/.test(r) && !/^[\d\s:/.*(),-]+$/.test(r) && !BANK.test(r)) {
      const c = cleanParty(r)
      if (c) found.add(c)
    }
  }
  if (kind === 'income' || kind === 'expense' || kind === 'transfer') {
    const bankName = bankParty(body, title)
    if (bankName) return bankName
  }
  if (found.size === 1) return [...found][0]
  // 한 줄 문자: "신한카드(1234)승인 12,000원(일시불)12/09 22:15 스타벅스" → 금액·시각 바로 뒤에 오는 이름
  const tails = new Set<string>()
  for (const raw of body.split(LINES)) {
    for (const p of [MONEY, TIME]) for (const m of raw.matchAll(p())) {
      const t = cleanParty(raw.slice(m.index! + m[0].length).replace(/^\s*\((?:일시불|할부[^)]*|\d+개월)\)/, '').trim().replace(ACCOUNT_HEAD, '').replace(/\s+(?:승인|결제|사용)$/, '').replace(MASKED_TAIL, '').trim())
      if (t && t.length <= 40 && !/(입금|출금|승인|결제|취소|환불|송금|이체|잔액|누적|누계|한도|포인트|일시불|할부|계좌|[*●•])/.test(t) && !/^[\d\s:/.*(),-]+$/.test(t) && !BANK.test(t)) tails.add(t)
    }
  }
  if (tails.size) return tails.size === 1 ? [...tails][0] : ''
  // 이름이 금액 앞에 오는 한 줄 문자: "[탐나는전] 카페오르덴 4,000원 결제 되었습니다."
  const heads = new Set<string>()
  for (const raw of body.split(LINES)) {
    const m = HEAD_MONEY().exec(raw)
    if (!m) continue
    const h = cleanParty(raw.slice(0, m.index).replace(TAGS, '').replace(ACCOUNT_HEAD, '').replace(MASKED_TAIL, '').trim())
    if (h && h.length <= 40 && !/\(\d{4}\)/.test(h) && !CARD_LINE.test(h) && !/(입금|출금|승인|결제|취소|환불|송금|이체|잔액|누적|누계|한도|포인트|일시불|할부|계좌|[*●•])/.test(h) && !/^[\d\s:/.*(),-]+$/.test(h) && !BANK.test(h)) heads.add(h)
  }
  return heads.size === 1 ? [...heads][0] : ''
}

/** 여러 문자를 한 번에 붙여넣었을 때 문자 하나씩으로 나눔 (빈 줄 · [Web발신] 기준, 한 줄에 하나씩 쓴 경우도) */
export function splitMessages(text: string, now: number): string[] {
  const chunks = text.replace(/\r\n?/g, '\n')
    .split(/\n(?=\[[^\]\n]{1,40}\][ \t]*\[(?:오전|오후)?\s*\d{1,2}:\d{2}\])|(?=\[Web발신\])/)
    .flatMap(block => {
      // 알림톡 한 건 안의 빈 줄은 보존하고 거래가 여러 건일 때만 나눈다.
      const parts = block.split(/\n\s*\n/)
      return parts.filter(t => (parsePasted(t, now)?.amount ?? 0) > 0).length > 1 ? parts : [block]
    }).map(s => s.trim()).filter(Boolean)
  const out: string[] = []
  for (const c of chunks) {
    const lines = c.split('\n').map(s => s.trim()).filter(Boolean)
    const each = lines.filter(l => { const p = parsePasted(l, now); return p !== null && p.amount > 0 && p.dateFromText })
    if (lines.length >= 2 && each.length === lines.length) out.push(...lines)
    else out.push(c)
  }
  return out
}

/** 종류 이름 */
export function label(kind: string): string {
  return ({ income: '입금', expense: '출금·결제', cancel: '취소', transfer: '이체 확인', card_bill: '카드대금 확인' } as Record<string, string>)[kind] ?? '확인 필요'
}

// ───── 단축어가 사파리 없이 보낸 문자 (0.40.0) ─────

/**
 * 단축어 '텍스트 바꾸기'(정규 표현식)에 붙여넣는 가리는 식. iOS(ICU)와 자바스크립트에서 똑같이 동작하는 문법만 씀.
 * 잔액·누적·한도 금액, 가운데가 가려진 긴 계좌·카드번호, 가린 이름(홍*동)을 지움. 카드 끝 4자리 (1234)는 카드를 고르는 데 써서 남김
 */
export const SHORTCUT_MASK = '(잔액|누적|누계|(?:이용|사용|가용|잔여)?\\s*한도|가용)[^\\d\\n]{0,12}\\n?[ \\t]*[\\d,]+원?|\\d[\\d-]{0,12}[*●•][\\d*●•-]{2,}|[*●•]{1,8}\\d{5,}|\\d{2,6}-\\d{2,6}-\\d{5,}|[가-힣]\\*[가-힣]{1,2}'

/** 단축어와 같은 방식으로 가림 (받은 뒤 한 번 더) */
export const maskSms = (t: string) => t.replace(new RegExp(SHORTCUT_MASK, 'g'), '')

/**
 * 단축어가 보낸 '현재 날짜' 글 → ms. ISO 8601, '2026년 12월 10일 오후 5:54', '2026. 12. 10. 오후 5:54' 같은 한국어 표기.
 * 못 읽으면 fallback (그 경우 문자 속 날짜·시각이 있으면 그것을 씀)
 */
export function shortcutTime(s: unknown, fallback: number): number {
  if (typeof s !== 'string' || !s.trim()) return fallback
  const t = s.trim()
  if (/^\d{4}-\d{2}-\d{2}T/.test(t)) { const v = Date.parse(t); return Number.isFinite(v) ? v : fallback }
  const m = /(\d{4})\s*[년.\-/]\s*(\d{1,2})\s*[월.\-/]\s*(\d{1,2})\s*일?\.?\s*(?:(오전|오후|AM|PM)\s*)?(\d{1,2}):(\d{2})/i.exec(t)
  if (!m) return fallback
  let h = +m[5]
  const ap = (m[4] ?? '').toUpperCase()
  if ((ap === '오후' || ap === 'PM') && h < 12) h += 12
  if ((ap === '오전' || ap === 'AM') && h === 12) h = 0
  if (+m[2] < 1 || +m[2] > 12 || +m[3] < 1 || +m[3] > 31 || h > 23 || +m[6] > 59) return fallback
  return Date.UTC(+m[1], +m[2] - 1, +m[3], h - 9, +m[6]) // 서울 시각
}
