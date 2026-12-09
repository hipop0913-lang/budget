import { useEffect, useRef, useState } from 'preact/hooks'

/*
 * 시작 화면 "집게 판" (안드로이드 newapp/.../ui/Intro.kt 와 같은 장면 · 같은 시간).
 *  크림 바탕에 코랄 집게 판이 톡 내려앉고, 줄만 남긴 영수증 네 장이 양옆에서 날아와 한 장씩 집게 밑으로 끼워진다.
 *  판이 작아지며 사라지면 맨 앞 영수증 합계 자리의 코랄 점이 통 튀어 올라, 획 순서대로 그려지는 moa. 의 마침표가 된다.
 *  약 2.3초 + 사라지기 0.3초. 누르면 바로 끝 장면으로. 화면 움직임 줄이기를 켜 두었거나 단축어로 열었으면 보여 주지 않음.
 *  좌표는 CSS px, 원점은 로고 가운데(화면 가로 가운데, 세로 47.5%). 로고 글자 단위 1 = 0.5px.
 */

const END = 2300, TOTAL = 2600
const CORAL = '#F25B50', CORAL_DARK = '#D2463C', CORAL_SHADE = '#B8352C'
// 밝은 화면 / 다크 모드 (다크 모드는 앱 바탕과 같은 색에서 시작해 그대로 이어짐)
const night = () => document.documentElement.dataset.theme === 'dark'
const pal = () => night()
  ? { bg: '#1C1E23', ink: '#F2F3F5', clip: '#3A3C44', tag: '#9AA1AC' }
  : { bg: '#F4F1EA', ink: '#1C1C1E', clip: '#2A2A2E', tag: '#9A9184' }
const S = 0.5, CXU = 191, CYU = 50
const DX = (380 - CXU) * S, DY = (85 - CYU) * S, DR = 15 * S

/* 로고 획: [모양, 길이(글자 단위), 시작 ms, 끝 ms] */
const STROKES: [string, number, number, number][] = [
  ['M0 87V35A22 22 0 0 1 44 35V87', 52 + Math.PI * 22 + 52, 0, 200],
  ['M44 35A22 22 0 0 1 88 35V87', Math.PI * 22 + 52, 110, 300],
  ['M173 13A37 37 0 1 0 173 87A37 37 0 1 0 173 13', Math.PI * 74, 80, 360],
  ['M295 13A37 37 0 1 0 295 87A37 37 0 1 0 295 13', Math.PI * 74, 160, 420],
  ['M332 13V87', 74, 320, 460],
]

/* 집게 판 (아이콘을 키운 모양). 판 묶음 원점은 로고 가운데에서 BY 아래 */
const BY = 6, BW = 150, BH = 188, BT = -100, RW = 113, RH = 140, RT = -76.7
const CLIP_D = 'M-33 -85A11.7 11.7 0 0 1 -21.3 -96.7H-11.7A11.7 11.7 0 0 1 11.7 -96.7H21.3A11.7 11.7 0 0 1 33 -85V-68.3A5 5 0 0 1 28 -63.3H-28A5 5 0 0 1 -33 -68.3Z'
const TOT: [number, number] = [RW / 2 - 22, RT + RH - 22]
/* 영수증 네 장: 날아오는 자리 x, y · 처음/끼운 뒤 기울기(도) · 옆으로 비낌 · 출발 ms · 줄 길이 */
const RCS: [number, number, number, number, number, number, number[]][] = [
  [-330, -250, -42, -4.5, -4, 240, [52, 22, 38, 18, 46, 26]],
  [330, -170, 38, 3.5, 4, 420, [44, 18, 54, 24, 36, 20]],
  [-330, 150, -30, -2, -1.5, 600, [58, 20, 40, 26, 48, 16]],
  [330, 260, 26, 0, 0, 780, [48, 22, 36, 18, 54, 24]],
]
const FLY = 300

const cl = (x: number) => Math.min(1, Math.max(0, x))
const k = (t: number, a: number, b: number) => cl((t - a) / (b - a))
const lerp = (a: number, b: number, t: number) => a + (b - a) * t
const eOC = (x: number) => 1 - (1 - x) ** 3
const eIQ = (x: number) => x * x
const eIOC = (x: number) => (x < 0.5 ? 4 * x * x * x : 1 - (-2 * x + 2) ** 3 / 2)
const eOB = (x: number, s = 1.7) => (x <= 0 ? 0 : x >= 1 ? 1 : 1 + (s + 1) * (x - 1) ** 3 + s * (x - 1) ** 2)
const bez = (a: number, c: number, b: number, e: number) => (1 - e) * (1 - e) * a + 2 * (1 - e) * e * c + e * e * b

let paths: { clip: Path2D; strokes: Path2D[] } | null = null
const P = () => (paths ??= { clip: new Path2D(CLIP_D), strokes: STROKES.map(s => new Path2D(s[0])) })

function rr(c: CanvasRenderingContext2D, x: number, y: number, w: number, h: number, r: number, col: string, a = 1) {
  c.globalAlpha = a; c.fillStyle = col; c.beginPath(); c.roundRect(x, y, w, h, r); c.fill(); c.globalAlpha = 1
}
function disc(c: CanvasRenderingContext2D, x: number, y: number, r: number, col: string) {
  c.fillStyle = col; c.beginPath(); c.arc(x, y, Math.max(0, r), 0, Math.PI * 2); c.fill()
}
function receiptPath(c: CanvasRenderingContext2D) {
  const x0 = -RW / 2, x1 = RW / 2, y1 = RT + RH, n = 7, tw = RW / n
  c.beginPath(); c.moveTo(x0 + 6, RT); c.lineTo(x1 - 6, RT); c.quadraticCurveTo(x1, RT, x1, RT + 6); c.lineTo(x1, y1)
  for (let i = 0; i < n; i++) { c.lineTo(x1 - tw * (i + 0.5), y1 - 8); c.lineTo(x1 - tw * (i + 1), y1) }
  c.lineTo(x0, RT + 6); c.quadraticCurveTo(x0, RT, x0 + 6, RT); c.closePath()
}
function receipt(c: CanvasRenderingContext2D, rows: number[]) {
  c.save(); c.translate(1.5, 4); c.globalAlpha = 0.35; receiptPath(c); c.fillStyle = CORAL_SHADE; c.fill(); c.restore()
  receiptPath(c); c.fillStyle = '#fff'; c.fill()
  const x0 = -RW / 2 + 12, x1 = RW / 2 - 12
  rr(c, -24, RT + 20, 48, 8, 4, '#CFCFD6'); rr(c, -14, RT + 33, 28, 5, 2.5, '#E6E6EA')
  for (let i = 0; i < 3; i++) {
    const y = RT + 52 + i * 15
    rr(c, x0, y, rows[i * 2], 6, 3, '#DADAE0'); rr(c, x1 - rows[i * 2 + 1], y, rows[i * 2 + 1], 6, 3, '#DADAE0')
  }
  c.fillStyle = '#E2E2E7'; c.fillRect(x0, RT + RH - 36, x1 - x0, 1.4)
  rr(c, x0, TOT[1] - 3.5, 26, 7, 3.5, '#BEBEC6'); disc(c, TOT[0], TOT[1], 4.6, CORAL)
}
/** 판 · 영수증 · 집게 (판 묶음 좌표) */
function boardGroup(c: CanvasRenderingContext2D, t: number) {
  rr(c, -BW / 2, BT + 5, BW, BH, 20, CORAL_DARK); rr(c, -BW / 2, BT, BW, BH, 20, CORAL)
  let lift = 0
  for (const [sx, sy, r0, r1, dx, t0, rows] of RCS) {
    const arr = t0 + FLY, q = k(t, t0, arr - 10)
    if (q <= 0) continue
    const e = eOC(q)
    const x = bez(sx, lerp(sx, dx, 0.55), dx, e)
    const y = bez(sy, Math.min(sy, 22) - 120, 22, e) - 22 * eOC(k(t, arr - 10, arr + 70))
    lift += 8 * eOC(k(t, arr - 120, arr - 20)) * (1 - eIQ(k(t, arr - 10, arr + 50)))
    c.save(); c.translate(x, y); c.rotate((lerp(r0, r1, eOB(q, 1.2)) * Math.PI) / 180); receipt(c, rows); c.restore()
  }
  c.save(); c.translate(0, -lift); c.fillStyle = pal().clip; c.fill(P().clip); disc(c, 0, -96.7, 5, CORAL); rr(c, -26, -71, 52, 4, 2, '#fff', 0.25); c.restore()
}

/** 한 장면 그리기. w, h 는 CSS px, dpr 은 화면 배율, off 는 판 묶음을 한 겹으로 흐리게 할 때 쓰는 캔버스 */
export function drawSplash(c: CanvasRenderingContext2D, t: number, w: number, h: number, dpr: number, off: HTMLCanvasElement) {
  const cy = h * 0.475
  c.setTransform(dpr, 0, 0, dpr, 0, 0); c.globalAlpha = 1
  c.fillStyle = pal().bg; c.fillRect(0, 0, w, h)
  c.translate(w / 2, cy)
  // 1) 집게 판 묶음: 톡 내려앉음 → 영수증 끼우기 → 작아지며 사라짐 (사라질 땐 한 겹으로)
  const ap = k(t, 0, 220), ex = k(t, 1280, 1500), fade = ap * (1 - ex)
  if (fade > 0) {
    const bs = lerp(0.86, 1, eOB(k(t, 0, 360))) * lerp(1, 0.72, eIQ(ex))
    const ty = BY + (1 - eOC(ap)) * -26 + eIQ(ex) * 18
    if (fade >= 1) { c.save(); c.translate(0, ty); c.scale(bs, bs); boardGroup(c, t); c.restore() }
    else {
      if (off.width !== c.canvas.width || off.height !== c.canvas.height) { off.width = c.canvas.width; off.height = c.canvas.height }
      const o = off.getContext('2d')!
      o.setTransform(1, 0, 0, 1, 0, 0); o.clearRect(0, 0, off.width, off.height)
      o.setTransform(dpr, 0, 0, dpr, 0, 0); o.translate(w / 2, cy + ty); o.scale(bs, bs); boardGroup(o, t)
      c.save(); c.setTransform(1, 0, 0, 1, 0, 0); c.globalAlpha = fade; c.drawImage(off, 0, 0); c.restore()
    }
  }
  // 2) 합계 자리 코랄 점 → 커지며 떠올라 → moa. 마침표로 통
  const sx0 = TOT[0], sy0 = TOT[1] + BY
  if (t >= 1100 && t < 1700) {
    if (t < 1480) disc(c, sx0, sy0, lerp(4.6, DR * 1.45, eOB(k(t, 1260, 1460))), CORAL)
    else {
      const q = eIOC(k(t, 1480, 1700))
      disc(c, bez(sx0, lerp(sx0, DX, 0.5), DX, q), bez(sy0, Math.min(sy0, DY) - 74, DY, q), lerp(DR * 1.45, DR, q), CORAL)
    }
  } else if (t >= 1700) {
    const d = (t - 1700) / 1000, b = Math.abs(Math.sin((d * Math.PI) / 0.15)) * 8 * Math.exp(-d * 13), sq = Math.exp(-(t - 1700) / 50) * 0.45
    c.save(); c.translate(DX, DY - b + DR); c.scale(1 + sq, 1 - sq * 0.75); disc(c, 0, -DR, DR, CORAL); c.restore()
  }
  // 3) moa. 글자: 획 순서대로
  const t0 = 1400
  if (t > t0) {
    c.save(); c.scale(S, S); c.translate(-CXU, -CYU)
    c.strokeStyle = pal().ink; c.lineWidth = 26; c.lineCap = 'round'; c.lineJoin = 'round'
    STROKES.forEach(([, len, a, b], i) => {
      const f = eOC(k(t, t0 + a, t0 + b))
      if (f <= 0) return
      c.setLineDash(f >= 1 ? [] : [len * f, len + 40]); c.stroke(P().strokes[i])
    })
    c.setLineDash([]); c.restore()
  }
  // 4) 우리 집 가계부
  const a = eOC(k(t, 1880, 2200))
  if (a > 0) {
    c.globalAlpha = a; c.fillStyle = pal().tag; c.font = '600 13px Pretendard, -apple-system, sans-serif'; c.textAlign = 'center'; c.textBaseline = 'top'
    try { (c as unknown as { letterSpacing: string }).letterSpacing = '1px' } catch { /* 옛 사파리 */ }
    c.fillText('우리 집 가계부', 0, 53 + (1 - a) * 6); c.globalAlpha = 1
  }
}

/** 앱을 열 때 한 번. 끝나면 onDone */
export function Splash({ onDone }: { onDone: () => void }) {
  const ref = useRef<HTMLCanvasElement>(null)
  const [fadeAt, setFadeAt] = useState<number | null>(null)
  const clock = useRef({ start: 0, skip: false })
  useEffect(() => {
    const cv = ref.current!, c = cv.getContext('2d')!, off = document.createElement('canvas')
    let raf = 0
    clock.current.start = performance.now()
    const frame = (now: number) => {
      const st = clock.current
      if (st.skip) { if (now - st.start < END) st.start = now - END; st.skip = false }
      const t = now - st.start
      const dpr = Math.min(3, devicePixelRatio || 1), w = cv.clientWidth, h = cv.clientHeight
      if (cv.width !== Math.round(w * dpr) || cv.height !== Math.round(h * dpr)) { cv.width = Math.round(w * dpr); cv.height = Math.round(h * dpr) }
      drawSplash(c, Math.min(t, END), w, h, dpr, off)
      if (t >= END) setFadeAt(f => f ?? now)
      if (t >= TOTAL) { onDone(); return }
      raf = requestAnimationFrame(frame)
    }
    raf = requestAnimationFrame(frame)
    return () => cancelAnimationFrame(raf)
  }, [])
  return (
    <div class={`splash${fadeAt ? ' out' : ''}`} role="img" aria-label="moa. 시작 화면" onPointerDown={() => { clock.current.skip = true }}>
      <canvas ref={ref} />
    </div>
  )
}

/** 시작 화면을 보여 줄지: 움직임 줄이기 · 단축어로 열었을 때는 건너뜀 */
export const wantSplash = () => {
  try { if (matchMedia('(prefers-reduced-motion: reduce)').matches) return false } catch { /* */ }
  return !location.hash.startsWith('#sms=')
}
