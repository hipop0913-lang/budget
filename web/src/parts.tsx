// 여러 화면에서 같이 쓰는 부품 (안드로이드 ui/common · ui/assets/CardFace 와 같은 모양)
import { ComponentChildren } from 'preact'
import { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'preact/hooks'
import { Asset, AssetKind, Entry, Kind, MEMBER_COLORS, Member, Ownership, assetKind, rootOf, toneIndex } from './model'
import { State, getState, ownershipOf, subscribe } from './store'
import { evaluate, hasOp, press, pretty } from './calc'

/** 자산이 누구 것인지 (가족 공통 · 나만 · 다른 사람 것) */
export function useOwnership(): Ownership { const s = useStore(); return useMemo(() => ownershipOf(s), [s.user, s.household]) }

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

export function Avatar({ letter, color, size = 24, ring }: { letter: string; color: string; size?: number; ring?: boolean }) {
  return <span class="avatar" style={{ width: size, height: size, background: color, fontSize: size * 0.42, boxShadow: ring ? '0 0 0 2px var(--card)' : undefined }}>{letter}</span>
}

/** 분류 아이콘 (안드로이드 CategoryBadge). author 가 있으면 오른쪽 아래 쓴 사람 동그라미 */
export function Badge({ category, icon, kind, size = 40, author }: { category: string; icon: string; kind: number; size?: number; author?: Author }) {
  const root = rootOf(category)
  const t = toneIndex(root, kind)
  const bg = t < 0 ? 'var(--card2)' : `var(--t${t}b)`
  const fg = t < 0 ? 'var(--transfer)' : `var(--t${t}f)`
  const label = kind === Kind.TRANSFER ? '↔' : icon || (root ? [...root][0] : '?') // 분류 미정은 물음표 (0.55.2)
  return (
    <span class="badge" style={{ width: size, height: size, borderRadius: size * 0.35, background: bg, color: fg, fontSize: size * 0.38 }}>
      {label}
      {author && <span class="adot" style={{ background: author.color }} aria-label={`${author.name} 씀`}>{author.letter}</span>}
    </span>
  )
}

export function amountClass(e: Entry) { return e.kind === Kind.INCOME ? 'inc' : e.kind === Kind.TRANSFER ? 'trn' : 'exp' }

// ───── 선 아이콘 (안드로이드 Icons 와 같은 그림) ─────
const P: Record<string, string> = {
  home: 'M4 10.5L12 4L20 10.5V20H14.5V14H9.5V20H4Z', rows: 'M4 6H20M4 12H20M4 18H14',
  left: 'M15 6L9 12L15 18', right: 'M9 6L15 12L9 18', close: 'M6 6L18 18M18 6L6 18', plus: 'M12 5V19M5 12H19',
  search: 'M18 11A7 7 0 1 1 4 11A7 7 0 1 1 18 11M20 20L16.5 16.5',
  book: 'M5 4H16A3 3 0 0 1 19 7V20H8A3 3 0 0 1 5 17ZM5 17A3 3 0 0 1 8 14H19',
  chart: 'M5 20V10M12 20V4M19 20V13',
  wallet: 'M5 6H19A2 2 0 0 1 21 8V17A2 2 0 0 1 19 19H5A2 2 0 0 1 3 17V8A2 2 0 0 1 5 6ZM3 10H21M16 14.5H18',
  backspace: 'M21 6H9L3 12L9 18H21ZM17 10L13 14M13 10L17 14',
  swap: 'M7 4V20M4 7L7 4L10 7M17 20V4M14 17L17 20L20 17',
  trash: 'M4 7H20M10 11V17M14 11V17M6 7L7 20H17L18 7M9 7V4H15V7',
  pie: 'M20 12A8 8 0 1 1 4 12A8 8 0 1 1 20 12M12 4V12L17.7 17.7',
  repeat: 'M4.5 11A7.5 7.5 0 0 1 18 7M18.5 3.5V7.5H14.5M19.5 13A7.5 7.5 0 0 1 6 17M5.5 20.5V16.5H9.5',
  tag: 'M4 4H11.5L20 12.5L12.5 20L4 11.5ZM9.5 8A1.5 1.5 0 1 1 6.5 8A1.5 1.5 0 1 1 9.5 8',
  card: 'M5 6H19A2 2 0 0 1 21 8V16A2 2 0 0 1 19 18H5A2 2 0 0 1 3 16V8A2 2 0 0 1 5 6ZM3 10.5H21M15 14.5H18',
  inbox: 'M4 13L6.5 5H17.5L20 13V19H4ZM4 13H8.5L10 15.5H14L15.5 13H20',
  moon: 'M19.5 14.5A8 8 0 1 1 9.5 4.5A6.5 6.5 0 0 0 19.5 14.5Z',
  calendar: 'M5 5.5H19V20H5ZM5 10H19M9 3.5V7M15 3.5V7',
  info: 'M20 12A8 8 0 1 1 4 12A8 8 0 1 1 20 12M12 11V16M12 8V8.01',
  star: 'M12 3.5L14.6 8.9L20.5 9.6L16.1 13.6L17.3 19.5L12 16.6L6.7 19.5L7.9 13.6L3.5 9.6L9.4 8.9Z',
  gear: 'M15 12A3 3 0 1 1 9 12A3 3 0 1 1 15 12M12 2.5V5M12 19V21.5M2.5 12H5M19 12H21.5M5.3 5.3L7 7M17 17L18.7 18.7M5.3 18.7L7 17M17 7L18.7 5.3',
  bell: 'M6 16V11A6 6 0 0 1 18 11V16L20 18H4ZM10 20A2 2 0 0 0 14 20',
  pen: 'M4 20H8L19 9L15 5L4 16ZM13.5 6.5L17.5 10.5',
  note: 'M6 4H15L18 7V20H6ZM9 11H15M9 15H15',
  eye: 'M2 12C4 8 7.5 5 12 5C16.5 5 20 8 22 12C20 16 16.5 19 12 19C7.5 19 4 16 2 12ZM15 12A3 3 0 1 1 9 12A3 3 0 1 1 15 12',
  check: 'M5 12L10 17L19 7',
  up: 'M6 15L12 9L18 15', down: 'M6 9L12 15L18 9',
  bank: 'M3.5 9.5L12 4.5L20.5 9.5ZM5.5 10V17M10 10V17M14 10V17M18.5 10V17M3.5 19.5H20.5',
  phone: 'M8 3H16A1.5 1.5 0 0 1 17.5 4.5V19.5A1.5 1.5 0 0 1 16 21H8A1.5 1.5 0 0 1 6.5 19.5V4.5A1.5 1.5 0 0 1 8 3ZM11 18H13',
  copy: 'M10 8H18A2 2 0 0 1 20 10V18A2 2 0 0 1 18 20H10A2 2 0 0 1 8 18V10A2 2 0 0 1 10 8ZM16 8V5A1 1 0 0 0 15 4H5A1 1 0 0 0 4 5V15A1 1 0 0 0 5 16H8',
}
export type IconName = keyof typeof P | 'more'
export function Icon({ name, size = 22, color = 'currentColor' }: { name: IconName; size?: number; color?: string }) {
  if (name === 'more') return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill={color} aria-hidden="true"><circle cx="6" cy="12" r="1.8" /><circle cx="12" cy="12" r="1.8" /><circle cx="18" cy="12" r="1.8" /></svg>
  )
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke={color} stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d={P[name]} /></svg>
  )
}

/** 하단 탭 아이콘 (0.57.0 시안 ②): 안 고르면 회색 선, 고르면 코랄로 채움 (안쪽 선은 바탕색으로 비움). 안드로이드 TabIcons 와 같은 모양 */
const TAB_ICON: Record<string, { o: string; d: string }> = {
  home: { o: 'M3.5 10.6L12 3.6l8.5 7V19a1.6 1.6 0 0 1-1.6 1.6H5.1A1.6 1.6 0 0 1 3.5 19Z', d: 'M9.5 20.6v-5.2h5v5.2' },
  calendar: { o: 'M6.5 5H17.5A3 3 0 0 1 20.5 8V17.6A3 3 0 0 1 17.5 20.6H6.5A3 3 0 0 1 3.5 17.6V8A3 3 0 0 1 6.5 5Z',
    d: 'M3.5 10h17M8 3v4M16 3v4M8.5 14.3h.01M12 14.3h.01M15.5 14.3h.01M8.5 17.4h.01M12 17.4h.01' },
  chart: { o: 'M11 4.2a8.2 8.2 0 1 0 8.8 8.8H11ZM14 2.8a7.4 7.4 0 0 1 7.2 7.2H14Z', d: '' },
  wallet: { o: 'M6 6H18A3 3 0 0 1 21 9V17.5A3 3 0 0 1 18 20.5H6A3 3 0 0 1 3 17.5V9A3 3 0 0 1 6 6Z', d: 'M21 10.5h-4.3a2.3 2.3 0 0 0 0 4.6H21M6 6l9.5-3 1 3' },
}
function TabIcon({ name, on }: { name: string; on: boolean }) {
  const p = TAB_ICON[name]
  return on ? (
    <svg width="22" height="22" viewBox="0 0 24 24" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
      <path d={p.o} fill="currentColor" stroke="currentColor" stroke-width="1.6" />
      {p.d && <path d={p.d} fill="none" stroke="var(--nav-cut)" stroke-width="1.7" />}
    </svg>
  ) : (
    <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
      <path d={p.o + p.d} />
    </svg>
  )
}

/** 누르면 살짝 떴다가 제자리 (0.57.0): 0.45초, 4px 위 · 1.08배. 움직임 줄이기 설정이면 안 함 */
function pop(el: Element | null) {
  if (!el || typeof (el as HTMLElement).animate !== 'function') return
  if (window.matchMedia?.('(prefers-reduced-motion: reduce)').matches) return
  ;(el as HTMLElement).animate([
    { transform: 'none', easing: 'cubic-bezier(.2,.7,.3,1)' },
    { transform: 'translateY(-4px) scale(1.08)', offset: 0.44, easing: 'ease-in-out' },
    { transform: 'none' },
  ], { duration: 450 })
}

/** 하단 탭 (홈 · 달력 · 통계 · 자산). 0.58.0: 기록은 달력 탭 오른쪽 아래 + 버튼 (시안 ①), 고른 탭 배경 없음 · 아이콘과 이름 사이 2. 안드로이드 FloatingNav · AddFab 과 같음 */
export const TABS: [IconName, string][] = [['home', '홈'], ['calendar', '달력'], ['chart', '통계'], ['wallet', '자산']]
export function Nav({ active, onSelect, onAdd }: { active: number; onSelect: (i: number) => void; onAdd: () => void }) {
  return (
    <>
      {active === 1 && <button class="fab" aria-label="내역 추가" onClick={e => { pop(e.currentTarget); onAdd() }}><Icon name="plus" size={26} /></button>}
      <nav class="nav"><div>
        {TABS.map(([icon, label], i) => (
          <button key={label} class={`it ${i === active ? 'on' : ''}`} role="tab" aria-selected={i === active} aria-label={i === active ? `${label}, 선택됨` : label}
            onClick={e => { pop(e.currentTarget.querySelector('.pl')); onSelect(i) }}>
            <span class="pl"><TabIcon name={icon} on={i === active} /></span><span class="lb">{label}</span>
          </button>
        ))}
      </div></nav>
    </>
  )
}

/** 칸 나눔 (지출/수입/이체) */
export function Segmented({ items, selected, onSelect, colors }: { items: string[]; selected: number; onSelect: (i: number) => void; colors?: string[] }) {
  return (
    <div class="seg" role="tablist">
      {items.map((label, i) => (
        <button key={label} role="tab" aria-selected={i === selected} class={i === selected ? 'on' : ''}
          style={i === selected ? { background: colors?.[i] ?? 'var(--pri)' } : undefined} onClick={() => onSelect(i)}>{label}</button>
      ))}
    </div>
  )
}

/** 아래에서 올라오는 창 (BudSheet). 바깥을 누르거나 닫기로 닫힘 */
export function Sheet({ title, text, onClose, children, close = true }: { title?: string; text?: string; onClose: () => void; children?: ComponentChildren; close?: boolean }) {
  // 그려지자마자 Esc · 스크롤 잠금이 걸리도록 (useEffect 는 한 박자 늦음)
  useLayoutEffect(() => {
    const f = (e: KeyboardEvent) => { if (e.key === 'Escape') onClose() }
    addEventListener('keydown', f)
    document.body.style.overflow = 'hidden'
    return () => { removeEventListener('keydown', f); document.body.style.overflow = '' }
  }, [])
  return (
    <div class="sheet-bg" onClick={onClose}>
      <div class="sheet" role="dialog" aria-label={title} onClick={e => e.stopPropagation()}>
        <div class="grab" />
        {title !== undefined && (
          <div class="sh">
            <h2>{title}</h2>
            {close && <button class="x" aria-label="닫기" onClick={onClose}><Icon name="close" size={16} /></button>}
          </div>
        )}
        {text && <div class="st">{text}</div>}
        {children}
      </div>
    </div>
  )
}

export function ConfirmSheet({ title, text, confirm, onConfirm, onClose, cancel = '취소' }: { title: string; text?: string; confirm: string; onConfirm: () => void; onClose: () => void; cancel?: string | null }) {
  return (
    <Sheet title={title} text={text} onClose={onClose}>
      <div class="btns">
        {cancel && <button class="sbtn gray" onClick={onClose}>{cancel}</button>}
        <button class="sbtn" onClick={onConfirm}>{confirm}</button>
      </div>
    </Sheet>
  )
}

export function Choice({ title, desc, on, onClick }: { title: string; desc?: string; on: boolean; onClick: () => void }) {
  return (
    <button class={`choice ${on ? 'on' : ''}`} role="radio" aria-checked={on} onClick={onClick}>
      <span class="o" />
      <span><div class="h">{title}</div>{desc && <div class="d">{desc}</div>}</span>
    </button>
  )
}

/** 앱 숫자판. ⌫ 는 꾹 누르면 0.4초 뒤부터 연속으로 지움 */
export function NumberPad({ accent, onKey, onDone, onClose, doneLabel = '완료', ops = true }: {
  accent: string; onKey: (k: string) => void; onDone: () => void; onClose?: () => void; doneLabel?: string; ops?: boolean
}) {
  const timer = useRef<number[]>([])
  const repeated = useRef(false)
  const stop = () => { timer.current.forEach(t => { clearTimeout(t); clearInterval(t) }); timer.current = [] }
  useEffect(() => stop, [])
  const labels: Record<string, string> = { '/': '÷', '*': '×', '-': '−', '+': '+' }
  const names: Record<string, string> = { '/': '나누기', '*': '곱하기', '-': '빼기', '+': '더하기', C: '모두 지우기', '⌫': '지우기', '.': '소수점', done: doneLabel }
  const key = (k: string, cls = '') => {
    const op = k in labels, done = k === 'done', bs = k === '⌫'
    return (
      <button key={k} type="button" class={`key ${op ? 'op' : ''} ${done ? 'done' : ''} ${k === 'C' ? 'c' : ''} ${cls}`} aria-label={names[k] ?? `숫자 ${k}`}
        style={done ? { background: accent } : undefined}
        onPointerDown={bs ? (e => { e.preventDefault(); repeated.current = false; stop(); timer.current.push(window.setTimeout(() => { timer.current.push(window.setInterval(() => { repeated.current = true; onKey('⌫') }, 55)) }, 400)) }) : undefined}
        onPointerUp={bs ? stop : undefined} onPointerLeave={bs ? stop : undefined} onPointerCancel={bs ? stop : undefined}
        onClick={() => { if (done) onDone(); else if (bs) { if (!repeated.current) onKey(k); repeated.current = false } else onKey(k) }}>
        {bs ? <Icon name="backspace" /> : done ? doneLabel : labels[k] ?? k}
      </button>
    )
  }
  return (
    <div class="pad">
      {onClose ? <button class="grab" aria-label="키패드 닫기" onClick={onClose}><i /></button> : <div style={{ height: 10 }} />}
      {ops ? (
        <div class="g">
          {['1', '2', '3', '+', '⌫', '4', '5', '6', '-', 'C', '7', '8', '9', '*'].map(k => key(k))}
          {key('done')}
          {key('00')}{key('0')}{key('.')}{key('/')}
        </div>
      ) : (
        <div class="g" style={{ gridTemplateColumns: 'repeat(4, 1fr)' }}>
          {['1', '2', '3', '⌫', '4', '5', '6', 'C', '7', '8', '9'].map(k => key(k))}
          {key('done')}
          <button class="key" style={{ gridColumn: 'span 3' }} aria-label="숫자 0" onClick={() => onKey('0')}>0</button>
        </div>
      )}
    </div>
  )
}

// ───── 카드 · 은행 색 (안드로이드 SWATCHES) ─────
export const SWATCHES: [string, string, string, string][] = [
  ['코랄', '#F25B50', '#FF9466', '#FFFFFF'], ['네이비', '#2B3654', '#465680', '#FFFFFF'], ['블루', '#2176FF', '#5AA0FF', '#FFFFFF'],
  ['그린', '#14965B', '#3CC283', '#FFFFFF'], ['퍼플', '#7B4DEB', '#A584FF', '#FFFFFF'], ['골드', '#E2A229', '#F6CC6A', '#3B2A06'],
  ['화이트', '#F7F7F9', '#FFFFFF', '#222428'], ['블랙', '#16171A', '#3A3C42', '#FFFFFF'],
]
export const swatch = (i: number) => SWATCHES[((i % 8) + 8) % 8]
const light = (i: number) => swatch(i)[0] === '화이트'

export function BankPill({ a, height = 30 }: { a: Asset; height?: number }) {
  const k = assetKind(a)
  const [, from, , ink] = swatch(a.color)
  const label = k === AssetKind.CASH ? '현금' : a.bankName || (k === AssetKind.CARD ? '카드' : '은행')
  const cash = k === AssetKind.CASH
  return (
    <span class="bankpill" style={{
      height, borderRadius: height / 2, background: cash ? 'var(--card2)' : from, color: cash ? 'var(--sub)' : ink,
      fontSize: label.length > 4 ? 10 : 12, boxShadow: light(a.color) && !cash ? 'inset 0 0 0 1px var(--line)' : undefined,
    }}>{label}</span>
  )
}

const BORDERS = ['', 'linear-gradient(135deg,#B8862B,#F5D98B,#B8862B)', 'linear-gradient(135deg,#9EA3AB,#F1F3F6,#9EA3AB)', 'linear-gradient(135deg,#B76E79,#F4C7C3,#B76E79)', '#fff', '#16171A', '#F25B50', '#2176FF']
/** 카드 테두리 (안드로이드 borderStyle · borderColorIndex 와 같은 값 읽기) */
function borderOf(b: number, ink: string, compact: boolean): { width: number; paint: string } | null {
  if (b <= 0) return null
  const style = b < 10 ? (b === 1 ? 1 : b === 2 ? 3 : 2) : Math.min(3, Math.max(1, b % 10))
  const color = b < 10 ? (b === 3 ? 1 : 0) : Math.min(7, Math.max(0, Math.floor(b / 10) - 1))
  const w = (style === 1 ? 1.5 : style === 2 ? 3 : 5) * (compact ? 0.4 : 1)
  return { width: w, paint: color === 0 ? ink + 'B3' : BORDERS[color] }
}
function cardBg(a: Asset, compact: boolean, flip = false): Record<string, string> {
  const [, from, to, ink] = swatch(a.color)
  const grad = `linear-gradient(135deg, ${flip ? to : from}, ${flip ? from : to})`
  const br = borderOf(a.border, ink, compact)
  if (!br) return { background: grad, boxShadow: light(a.color) ? 'inset 0 0 0 1px rgba(0,0,0,.13)' : '' }
  return { border: `${br.width}px solid transparent`, background: `${grad} padding-box, ${br.paint} border-box` }
}

export function MiniCard({ a }: { a: Asset }) {
  return <span class="minicard" style={cardBg(a, true)} />
}

/** 카드 앞면 (실물 비율). 카드번호 · CVC 는 저장하지 않고 끝 4자리만 */
export function CardFront({ a }: { a: Asset }) {
  const [, , , ink] = swatch(a.color)
  return (
    <div class="cardface" style={{ ...cardBg(a, false), color: ink }}>
      <span class="ring" style={{ background: ink + '14' }} />
      <div class="row" style={{ position: 'relative' }}>
        <b class="grow ell" style={{ fontSize: 16, fontWeight: 800 }}>{a.name || '새 카드'}</b>
        {a.bankName && <span style={{ fontSize: 13, fontWeight: 700, opacity: 0.85 }}>{a.bankName}</span>}
      </div>
      <span class="cchip" />
      <div class="no" style={{ opacity: 0.9 }}>**** **** **** {/^\d{4}$/.test(a.last4) ? a.last4 : '****'}</div>
    </div>
  )
}

export function AssetMark({ a }: { a: Asset }) {
  return assetKind(a) === AssetKind.CARD ? <MiniCard a={a} /> : <BankPill a={a} />
}

/** 잠깐 뜨는 알림 (안드로이드 Toast). action 이 있으면 오른쪽에 버튼(되돌리기 등), 조금 더 오래 */
export interface ToastAction { label: string; run: () => void }
let toastSet: ((t: string, a?: ToastAction) => void) | null = null
export function toast(t: string, action?: ToastAction) { toastSet?.(t, action) }
export function ToastHost() {
  const [t, setT] = useState<{ text: string; action?: ToastAction } | null>(null)
  useEffect(() => {
    let h = 0
    toastSet = (v, a) => { setT(v ? { text: v, action: a } : null); clearTimeout(h); h = window.setTimeout(() => setT(null), a ? 6000 : 2200) }
    return () => { toastSet = null; clearTimeout(h) }
  }, [])
  // 되돌리기 바 · 고른 내역 막대가 떠 있으면 그 위로 올려 겹치지 않게 (0.55.2, 0.56.0). 화면이 바뀐 뒤에 보고 정함
  const [pos, setPos] = useState('')
  useLayoutEffect(() => {
    if (!t) return
    const at = () => setPos(document.querySelector('.undobar') ? ' up' : document.querySelector('.selbar') ? ' sel' : '')
    at()
    const o = new MutationObserver(at)
    o.observe(document.body, { childList: true, subtree: true })
    return () => o.disconnect()
  }, [t])
  if (!t) return null
  return (
    <div class={(t.action ? 'toast act' : 'toast') + pos} role="status">
      <span>{t.text}</span>
      {t.action && <button onClick={() => { const a = t.action!; setT(null); a.run() }}>{t.action.label}</button>}
    </div>
  )
}

/** 화면 위 줄: 뒤로(또는 닫기) · 제목 · 오른쪽 버튼 */
export function TopBar({ title, onBack, right, close }: { title: string; onBack: () => void; right?: ComponentChildren; close?: boolean }) {
  return (
    <div class="ed-top" style={{ padding: '6px 6px 4px' }}>
      <button class="icon-btn" aria-label={close ? '닫기' : '뒤로'} onClick={onBack}><Icon name={close ? 'close' : 'left'} /></button>
      <div class="tt">{title}</div>
      {right}
    </div>
  )
}

/** 오른쪽 위 '+ 추가' 버튼 */
export function AddPill({ label = '추가', aria, onClick }: { label?: string; aria: string; onClick: () => void }) {
  return <button class="addpill" aria-label={aria} onClick={onClick}><Icon name="plus" size={16} /><span>{label}</span></button>
}

/**
 * 금액 · 개월 입력 창 (안드로이드 AmountSheet): 큰 숫자 + 앱 숫자판, 숫자판의 큰 버튼이 저장.
 * money 면 + − × ÷ 계산, 아니면 숫자만 (maxDigits 자리)
 */
export function AmountSheet({ title, hint, initial, onSave, onClose, money = true, suffix = '원', maxDigits = 12, extra, check, below }: {
  title: string; hint?: string; initial: number; onSave: (v: number) => void; onClose: () => void; money?: boolean; suffix?: string; maxDigits?: number
  extra?: { label: string; onClick: () => void }; check?: (v: number) => string | null
  /** 금액 아래 덧붙이는 칸 (지금 입력한 값을 받음) */
  below?: (v: number | null) => ComponentChildren
}) {
  const [expr, setExpr] = useState(initial > 0 ? String(initial) : '')
  const [error, setError] = useState('')
  const calc = money && hasOp(expr)
  const value = calc ? evaluate(expr) : expr ? Number(expr) : null
  const shown = !expr ? '0' : value === null ? '?' : money ? value.toLocaleString('ko-KR') : String(value)
  const chk = check ?? (v => (v <= 0 ? '금액을 넣어 주세요' : null))
  return (
    <Sheet title={title} onClose={onClose}>
      <div class="amt" aria-label={`${title} ${value ?? 0}${suffix}`}>
        {calc && <div class="ex">{pretty(expr)}<i class="caret" /></div>}
        <div class="v">
          {!expr && <i class="caret big" />}
          <b class={!expr ? 'mut' : ''} style={{ fontSize: shown.length > 11 ? 30 : 38 }}>{(calc ? '= ' : '') + shown}</b>
          {!calc && expr && <i class="caret big" />}
          <span>{suffix}</span>
        </div>
        {error ? <div class="err">{error}</div> : hint && <div class="hint">{hint}</div>}
        {extra && <button class="xbtn" onClick={extra.onClick}>{extra.label}</button>}
      </div>
      {below?.(value)}
      <NumberPad accent="var(--pri)" ops={money} doneLabel="저장" onKey={k => {
        setError('')
        setExpr(cur => money ? press(cur, k) : k === 'C' ? '' : k === '⌫' ? cur.slice(0, -1) : (cur + k).replace(/^0+/, '').slice(0, maxDigits))
      }} onDone={() => {
        const v = money && hasOp(expr) ? evaluate(expr) : Number(expr || '0')
        if (v === null) { setError('계산할 수 없는 식이에요'); return }
        const e = chk(v)
        if (e) setError(e); else onSave(v)
      }} />
    </Sheet>
  )
}

/** 켜고 끄는 스위치 */
export function Toggle({ on }: { on: boolean }) { return <span class={`tgl ${on ? 'on' : ''}`}><i /></span> }

/** 상태 꼬리표 (자동 입력됨 · 확인 필요 · 예정 …) */
export type Tone = 'inc' | 'pri' | 'gray' | 'mut' | 'ok'
export function Tag({ text, tone }: { text: string; tone: Tone }) { return <span class={`tag ${tone}`}>{text}</span> }
