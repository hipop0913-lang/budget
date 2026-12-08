import { useEffect, useState } from 'preact/hooks'
import { Entry, Kind, MEMBER_COLORS, Member, numFmt, rootOf, toneIndex } from './model'
import { State, getState, subscribe } from './store'

export function useStore(): State {
  const [s, setS] = useState(getState())
  useEffect(() => {
    const off = subscribe(() => setS(getState()))
    setS(getState()) // 그려진 뒤 구독하기 전에 바뀐 것 (인터넷 없이 저장한 직후 등)
    return off
  }, [])
  return s
}

export interface Author { letter: string; color: string; name: string }
/** uid → 첫 글자 · 색 · 이름 (안드로이드와 같은 색 순서: 구성원 순서대로). 2명 이상일 때만 */
export function authorsOf(members: Member[]): Map<string, Author> {
  const m = new Map<string, Author>()
  if (members.length < 2) return m
  members.forEach((x, i) => m.set(x.uid, { letter: [...x.name][0] ?? '?', color: MEMBER_COLORS[i % MEMBER_COLORS.length], name: x.name }))
  return m
}
export function colorOf(members: Member[], uid: string): string {
  const i = members.findIndex(m => m.uid === uid)
  return i < 0 ? 'var(--mut)' : MEMBER_COLORS[i % MEMBER_COLORS.length]
}

export function Avatar({ letter, color, size = 24 }: { letter: string; color: string; size?: number }) {
  return <span class="avatar" style={{ width: size, height: size, background: color, fontSize: size * 0.42 }}>{letter}</span>
}

export function Badge({ category, icon, kind, size = 36, author }: { category: string; icon: string; kind: number; size?: number; author?: Author }) {
  const root = rootOf(category)
  const t = toneIndex(root, kind)
  const bg = t < 0 ? 'var(--card2)' : `var(--t${t}b)`
  const fg = t < 0 ? 'var(--transfer)' : `var(--t${t}f)`
  const label = kind === Kind.TRANSFER ? '↔' : icon || (root ? [...root][0] : '·')
  return (
    <span class="badge" style={{ width: size, height: size, borderRadius: size * 0.35, background: bg, color: fg, fontSize: size * 0.4 }}>
      {label}
      {author && <span class="dot" style={{ background: author.color }} aria-label={`${author.name} 씀`}>{author.letter}</span>}
    </span>
  )
}

export function amountClass(e: Entry) { return e.kind === Kind.INCOME ? 'inc' : e.kind === Kind.TRANSFER ? 'trn' : 'exp' }
export const won = (n: number) => `${numFmt(n)}원`

// 아이콘 (선 하나짜리 SVG)
const svg = (d: string, size = 22) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d={d} /></svg>
)
export const IconLeft = () => svg('M15 5l-7 7 7 7')
export const IconRight = () => svg('M9 5l7 7-7 7')
export const IconClose = () => svg('M6 6l12 12M18 6L6 18')
export const IconPlus = () => svg('M12 5v14M5 12h14', 28)
export const IconTrash = () => svg('M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13')
export const IconCheck = () => svg('M5 12l5 5 9-10', 16)
