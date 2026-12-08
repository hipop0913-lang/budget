// 금액 칸 계산기 (안드로이드 ui/entry/Calc.kt 와 같음).
// 식은 "12000+3500*2" 처럼 숫자와 + - * / 로만. 곱하기 · 나누기 먼저, 나누기는 원 단위 반올림
import { numFmt } from './model'

export const MAX = 999_999_999_999
const OPS = '+-*/'
const isOp = (ch: string) => OPS.includes(ch)
const isDigit = (ch: string) => ch >= '0' && ch <= '9'

export const hasOp = (expr: string) => [...expr].some(isOp)

/** 키 하나를 눌렀을 때 다음 식 */
export function press(cur: string, key: string): string {
  if (key === 'C') return ''
  if (key === '⌫') return cur.slice(0, -1)
  if (isOp(key)) {
    if (!cur) return cur
    return isOp(cur[cur.length - 1]) ? cur.slice(0, -1) + key : cur + key
  }
  if (key === '=') { const v = evaluate(cur); return v === null ? cur : String(v) }
  let i = cur.length
  while (i > 0 && isDigit(cur[i - 1])) i--
  const head = cur.slice(0, i)
  const next = (cur.slice(i) + key).replace(/^0+/, '')
  return next.length > 12 ? cur : head + next
}

/** 식 계산. 결과가 1원 미만이거나 너무 크면 null */
export function evaluate(expr: string): number | null {
  let e = expr
  while (e && isOp(e[e.length - 1])) e = e.slice(0, -1)
  if (!e) return null
  const nums: number[] = [], ops: string[] = []
  let sb = ''
  for (const ch of e) {
    if (isDigit(ch)) sb += ch
    else if (isOp(ch)) { if (!sb) return null; nums.push(Number(sb)); sb = ''; ops.push(ch) }
    else return null
  }
  if (!sb) return null
  nums.push(Number(sb))
  const n2 = [nums[0]], o2: string[] = []
  for (let i = 0; i < ops.length; i++) {
    if (ops[i] === '*') n2[n2.length - 1] *= nums[i + 1]
    else if (ops[i] === '/') { if (nums[i + 1] === 0) return null; n2[n2.length - 1] /= nums[i + 1] }
    else { o2.push(ops[i]); n2.push(nums[i + 1]) }
  }
  let r = n2[0]
  for (let i = 0; i < o2.length; i++) r = o2[i] === '+' ? r + n2[i + 1] : r - n2[i + 1]
  const v = Math.floor(r + 0.5) // 자바 Math.round
  return v >= 1 && v <= MAX ? v : null
}

/** 화면용: 12,000 + 3,500 × 2 */
export function pretty(expr: string): string {
  let out = '', sb = ''
  const flush = () => { if (sb) { out += numFmt(Number(sb)); sb = '' } }
  for (const ch of expr) {
    if (isDigit(ch)) sb += ch
    else { flush(); out += ch === '+' ? ' + ' : ch === '-' ? ' − ' : ch === '*' ? ' × ' : ' ÷ ' }
  }
  flush()
  return out
}
