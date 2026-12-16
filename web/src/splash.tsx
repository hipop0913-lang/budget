import { useEffect, useRef, useState } from 'preact/hooks'

// 장부가 펼쳐지고 동전이 들어가면 꼬리에서 튄 점이 moa.의 마침표가 된다.
const END = 1970, TOTAL = END + 300
const CORAL = '#F25B50', PAPER = '#FFFAF3', GOLD = '#FFC32E'
const S = 0.36, CXU = 191, CYU = 50
const DX = (380 - CXU) * S, DY = (85 - CYU) * S, DR = 15 * S

/* 로고 획: [모양, 길이(글자 단위), 시작 ms, 끝 ms] */
const STROKES: [string, number, number, number][] = [
  ['M0 87V35A22 22 0 0 1 44 35V87', 52 + Math.PI * 22 + 52, 0, 200],
  ['M44 35A22 22 0 0 1 88 35V87', Math.PI * 22 + 52, 110, 300],
  ['M173 13A37 37 0 1 0 173 87A37 37 0 1 0 173 13', Math.PI * 74, 80, 360],
  ['M295 13A37 37 0 1 0 295 87A37 37 0 1 0 295 13', Math.PI * 74, 160, 420],
  ['M332 13V87', 74, 320, 460],
]

const phase = (t: number, from: number, to: number) => Math.min(1, Math.max(0, (t - from) / (to - from)))
const out = (x: number) => 1 - (1 - x) ** 3
const spring = (x: number) => 1 + 2.25 * (x - 1) ** 3 + 1.25 * (x - 1) ** 2

// 아이콘 좌표. 발바닥 (640,1065)을 기준으로 동전을 받을 때만 살짝 눌린다.
function makePaths() {
  return {
    body: new Path2D(`M223 627 Q237 571 273 521 V479 Q273 451 302 451
      C430 451 525 490 606 565 Q636 591 665 565
      C750 484 847 451 964 451 Q993 451 993 479 V521
      C1097 659 1052 852 914 942 L912 1024 Q912 1065 871 1065
      H779 Q738 1065 737 1025 L735 980 Q623 998 509 980 L506 1024
      Q504 1065 465 1065 H376 Q336 1065 336 1024 L335 942
      Q262 894 230 815 H154 Q111 815 111 772 V670 Q111 627 154 627 Z`),
    tail: new Path2D('M1015 671 C1152 716 1197 557 1109 574 C1065 583 1100 646 1134 649'),
    page: new Path2D('M0 0 C0 -130 152 -184 309 -175 C352 -173 354 -115 309 -117 Q111 -125 0 0Z'),
    strokes: STROKES.map(([d]) => new Path2D(d)),
  }
}
let paths: ReturnType<typeof makePaths> | undefined

function disc(c: CanvasRenderingContext2D, x: number, y: number, r: number) {
  c.beginPath()
  c.arc(x, y, r, 0, 2 * Math.PI)
  c.fill()
}

function ledger(c: CanvasRenderingContext2D, t: number, bg: string, art: ReturnType<typeof makePaths>) {
  const appear = spring(phase(t, 0, 340))
  const impact = phase(t, 825, 1185)
  const press = Math.sin(impact * Math.PI * 2) * (1 - impact) ** 2
  const scale = 0.16 * (0.76 + 0.24 * appear)
  c.save()
  c.globalAlpha = out(phase(t, 0, 155))
  c.translate(0, 15 * (1 - appear))
  c.scale(scale * (1 + press * 0.1), scale * (1 - press * 0.18))
  c.translate(-640, -1065)

  // 동전이 펼쳐진 장부 뒤로 들어간다.
  if (t > 145 && t < 890) {
    const rise = out(phase(t, 145, 445))
    const drop = phase(t, 590, 890) ** 2
    c.fillStyle = GOLD
    disc(c, 640, 420 - 165 * rise - 48 * Math.sin(phase(t, 145, 445) * Math.PI) + 470 * drop, 124 * rise)
  }

  c.strokeStyle = c.fillStyle = PAPER
  c.lineCap = 'round'
  c.lineWidth = 43
  c.save()
  c.translate(1020, 668)
  c.rotate(0.3 * press - 0.24 * Math.sin(Math.PI * phase(t, 942, 1130)))
  c.translate(-1020, -668)
  c.stroke(art.tail)
  c.restore()
  c.fill(art.body)

  for (const side of [-1, 1]) {
    const open = spring(phase(t, side < 0 ? 55 : 90, 440))
    c.save()
    c.translate(636 + side * 14, 530)
    c.scale(side * open, open)
    c.rotate((open - 1) * 0.85)
    c.fill(art.page)
    c.restore()
  }

  c.fillStyle = c.strokeStyle = bg
  c.lineWidth = 25
  c.beginPath()
  c.moveTo(163, 697)
  c.lineTo(163, 732)
  c.stroke()
  // 동전이 닿을 때 웃는 눈
  const wink = phase(t, 810, 865) - phase(t, 1040, 1110)
  if (wink === 0) {
    disc(c, 352, 664, 29)
  } else {
    c.lineWidth = 58 - 33 * wink
    c.beginPath()
    c.moveTo(352 - 32 * wink, 664 + 9 * wink)
    c.quadraticCurveTo(352, 664 - 49 * wink, 352 + 32 * wink, 664 + 9 * wink)
    c.stroke()
  }
  c.restore()
}

function wordmark(c: CanvasRenderingContext2D, t: number, art: ReturnType<typeof makePaths>) {
  c.save()
  c.translate(0, 47)
  c.save()
  c.scale(S, S)
  c.translate(-CXU, -CYU)
  c.strokeStyle = PAPER
  c.lineWidth = 26
  c.lineCap = c.lineJoin = 'round'
  STROKES.forEach(([, len, a, b], i) => {
    const f = out(phase(t - 935, a, b))
    if (f <= 0) return
    c.setLineDash(f >= 1 ? [] : [len * f, len + 40])
    c.stroke(art.strokes[i])
  })
  c.restore()

  // 꼬리에서 포물선을 그리며 날아와 한 번 튕긴다.
  const flight = phase(t, 1000, 1410)
  const bounce = Math.sin(Math.PI * phase(t, 1410, 1560))
  const x = 78 + (DX - 78) * flight + 28 * Math.sin(Math.PI * flight)
  const y = -125 + (DY + 125) * flight ** 2 - 22 * Math.sin(Math.PI * flight) - 7 * bounce
  c.fillStyle = GOLD
  disc(c, x, y, DR * spring(phase(t, 1000, 1150)))

  const tag = out(phase(t, 1340, 1610))
  c.globalAlpha = tag
  c.fillStyle = PAPER
  c.font = '600 14px Pretendard, -apple-system, sans-serif'
  c.textAlign = 'center'
  c.textBaseline = 'middle'
  c.fillText('우리 집 가계부', 0, 44 + (1 - tag) * 7)
  c.restore()
}

export function drawSplash(c: CanvasRenderingContext2D, t: number, w: number, h: number, dpr: number) {
  const bg = document.documentElement.dataset.theme === 'dark' ? '#1C1E23' : CORAL
  const size = Math.min(1, w / 290, h / 350)
  c.setTransform(dpr, 0, 0, dpr, 0, 0)
  c.fillStyle = bg
  c.fillRect(0, 0, w, h)
  c.translate(w / 2, h * 0.48)
  c.scale(size, size)
  c.translate(0, 64 - 39 * out(phase(t, 745, 1040)))
  paths ??= makePaths()
  ledger(c, t, bg, paths)
  if (t > 935) wordmark(c, t, paths)
}

/** 동작 줄이기: 움직이지 않는 로고를 잠깐 (0.54.8) */
const STILL_HOLD = 700

/** 앱을 열 때 한 번. 끝나면 onDone. still 이면 다 그려진 로고를 잠깐 보여 주고 사라짐 */
export function Splash({ onDone, still = stillSplash() }: { onDone: () => void; still?: boolean }) {
  const ref = useRef<HTMLCanvasElement>(null)
  const [fadeAt, setFadeAt] = useState<number | null>(null)
  const clock = useRef({ start: 0, skip: false })
  useEffect(() => {
    const cv = ref.current!, c = cv.getContext('2d')!
    let raf = 0
    clock.current.start = performance.now()
    const frame = (now: number) => {
      const st = clock.current
      if (st.skip) { if (now - st.start < END) st.start = now - END; st.skip = false }
      // still: 처음부터 다 그려진 로고(END)에서 STILL_HOLD 만큼 머문 뒤 사라짐
      const t = still ? END + Math.max(0, now - st.start - STILL_HOLD) : now - st.start
      const dpr = Math.min(3, devicePixelRatio || 1), w = cv.clientWidth, h = cv.clientHeight
      if (cv.width !== Math.round(w * dpr) || cv.height !== Math.round(h * dpr)) { cv.width = Math.round(w * dpr); cv.height = Math.round(h * dpr) }
      drawSplash(c, Math.min(t, END), w, h, dpr)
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

/** 시작 화면을 보여 줄지: 단축어로 열었을 때만 건너뜀 (동작 줄이기면 움직이지 않는 로고, 0.54.8) */
export const wantSplash = () => !location.hash.startsWith('#sms=') && !(window as { __moaNoSplash?: boolean }).__moaNoSplash // __moaNoSplash: 브라우저 시험용

/** 동작 줄이기가 켜져 있으면 움직이지 않는 로고 */
export const stillSplash = () => {
  try { return matchMedia('(prefers-reduced-motion: reduce)').matches } catch { return false }
}
