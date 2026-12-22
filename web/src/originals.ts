// 알림 원문 (0.63.0, 시안 ②): 이 기기(브라우저)에만 30일. 서버 · 가족에게 안 감.
// 알림함 '원문 ›' · 그 알림으로 저장한 내역의 '알림 원문'에서 봄
const KEY = 'chagok.originals'
export const KEEP_DAYS = 30
const DAY = 86_400_000
const MAX = 500

export interface Original { text: string; at: number }
type Box = Record<string, Original>

function load(): Box {
  try {
    const o = JSON.parse(localStorage.getItem(KEY) ?? '{}') as unknown
    return o && typeof o === 'object' ? (o as Box) : {}
  } catch { return {} }
}
function save(o: Box) { try { localStorage.setItem(KEY, JSON.stringify(o)) } catch { /* 공간이 없으면 이번엔 안 남김 */ } }
const fresh = (v: Original | undefined, now: number): v is Original => !!v && typeof v.text === 'string' && typeof v.at === 'number' && now - v.at < KEEP_DAYS * DAY

/** 30일 지난 것 · 500건 넘는 오래된 것은 지움 */
function pruned(now: number): Box {
  const keep = Object.entries(load()).filter(([, v]) => fresh(v, now)).sort((a, b) => b[1].at - a[1].at).slice(0, MAX)
  return Object.fromEntries(keep)
}

export function keepOriginal(id: string, text: string, now = Date.now()) {
  const t = text.trim()
  if (!id || !t) return
  const o = pruned(now)
  o[id] = { text: t.slice(0, 2000), at: now }
  save(o)
}
export function getOriginal(id: string, now = Date.now()): Original | undefined {
  const v = load()[id]
  return fresh(v, now) ? v : undefined
}
export const keptUntil = (o: Original) => o.at + KEEP_DAYS * DAY
/** '1월 20일' (서울) */
export function untilLabel(o: Original): string {
  const d = new Date(keptUntil(o) + 9 * 3_600_000)
  return `${d.getUTCMonth() + 1}월 ${d.getUTCDate()}일`
}
export function clearOriginals() { try { localStorage.removeItem(KEY) } catch { /* 없음 */ } }

/** 카드 · 계좌번호처럼 긴 숫자와 이미 가려진 번호를 가림. 금액 · 날짜 · 시각은 그대로 (안드로이드 Matching.mask) */
export function maskNumbers(text: string): string {
  return text
    .replace(/\d*[*●•]{2,}[\d*●•-]*/g, '••••')
    .replace(/(^|[^\d,])(\d[\d*-]{6,}\d)(?![\d,])/g, (m, pre: string, v: string) =>
      (v.match(/\d/g) ?? []).length < 8 || /^20\d{2}-\d{1,2}-\d{1,2}$/.test(v) ? m : pre + '••••')
}
