// 안드로이드 InsightsTest 와 같은 검산 (명세 3.2 · 3.3)
import { describe, expect, it } from 'vitest'
import { budgetInfo, compare, increases, pctLabel, rowIsNew, rowPct } from '../src/insights'
import { Entry, Kind, YM, addMonths, blankEntry, daysIn, iso, rootOf } from '../src/model'

const cal = (m: YM): [string, string] => [iso(m.y, m.m, 1), iso(m.y, m.m, daysIn(m.y, m.m))]
const ex = (date: string, amount: number, cat: string): Entry => ({ ...blankEntry(date), kind: Kind.EXPENSE, amount, category: cat })
const root = (e: Entry) => rootOf(e.category)
const DEC: YM = { y: 2026, m: 12 }

describe('홈 예산 (명세 3.2)', () => {
  it('예시 검산', () => {
    const b = budgetInfo(1_284_500, 2_500_000, 0, 38_500 + 245_000, false, '2026-12-01', '2026-12-31', '2026-12-08')
    expect(b.usedPct!.toFixed(1)).toBe('51.4')
    expect(b.left).toBe(1_215_500); expect(b.usable).toBe(932_000); expect(b.daysLeft).toBe(24); expect(b.perDay).toBe(38_833)
  })
  it('예산 없음 · 분류 예산 · 초과 · 지난 달', () => {
    const none = budgetInfo(100_000, 0, 0, 0, false, '2026-12-01', '2026-12-31', '2026-12-08')
    expect(none.budget).toBeNull(); expect(none.usedPct).toBeNull(); expect(none.left).toBeNull(); expect(none.perDay).toBeNull()
    const cats = budgetInfo(100_000, 0, 400_000, 0, false, '2026-12-01', '2026-12-31', '2026-12-08')
    expect(cats.budget).toBe(400_000); expect(cats.fromCategories).toBe(true)
    const over = budgetInfo(2_600_000, 2_500_000, 0, 50_000, true, '2026-12-01', '2026-12-31', '2026-12-08')
    expect(over.left).toBe(-100_000); expect(over.usable).toBe(-150_000); expect(over.perDay).toBeNull(); expect(over.upcomingApprox).toBe(true)
    expect(budgetInfo(0, 2_500_000, 0, 0, false, '2026-12-01', '2026-12-31', '2027-01-03').perDay).toBeNull()
  })
})

describe('통계 6개월 평균 (명세 3.3)', () => {
  it('합계 검산', () => {
    const past: Record<string, number> = { 식비: 350_000, 고정지출: 360_000, 육아: 180_000, '교통/차량': 130_000, 기타: 105_000 }
    const now: Record<string, number> = { 식비: 420_000, 고정지출: 360_000, 육아: 245_000, '교통/차량': 105_000, 기타: 154_500 }
    const e: Entry[] = []
    for (let k = 1; k <= 6; k++) { const m = addMonths(DEC, -k); for (const [c, v] of Object.entries(past)) e.push(ex(iso(m.y, m.m, 10), v, c)) }
    for (const [c, v] of Object.entries(now)) e.push(ex('2026-12-05', v, c))
    const c = compare(e, DEC, cal, root, '2026-12-08', false)
    expect(c.months).toBe(6); expect(c.now).toBe(1_284_500); expect(c.avg).toBe(1_125_000)
    expect(pctLabel(rowPct(c), false)).toBe('+14.2%')
    const r = Object.fromEntries(c.rows.map(x => [x.name, x]))
    expect(r['고정지출'].avg).toBe(360_000); expect(r['육아'].avg).toBe(180_000)
    expect(pctLabel(rowPct(r['교통/차량']), false)).toBe('-19.2%')
    expect(increases(c).map(x => x.name)).toEqual(['식비', '육아', '기타'])
  })
  it('짧은 기록 · 신규 분류 · 같은 날짜까지', () => {
    const e = [ex('2026-09-15', 300_000, '식비'), ex('2026-11-03', 90_000, '식비'), ex('2026-11-25', 210_000, '식비'), ex('2026-12-02', 50_000, '식비'), ex('2026-12-03', 20_000, '선물')]
    const c = compare(e, DEC, cal, root, '2026-12-08', false)
    expect(c.used).toEqual([{ y: 2026, m: 9 }, { y: 2026, m: 10 }, { y: 2026, m: 11 }])
    expect(c.months).toBe(3); expect(c.avg).toBe(200_000)
    const gift = c.rows.find(x => x.name === '선물')!
    expect(rowIsNew(gift)).toBe(true); expect(rowPct(gift)).toBeNull(); expect(pctLabel(rowPct(gift), rowIsNew(gift))).toBe('신규 지출')
    const s = compare(e, DEC, cal, root, '2026-12-08', true)
    expect(s.sameDays).toBe(8); expect(s.avg).toBe(30_000); expect(s.now).toBe(70_000)
    const only = compare([ex('2026-12-02', 50_000, '식비')], DEC, cal, root, '2026-12-08', false)
    expect(only.months).toBe(0); expect(only.avg).toBe(0); expect(rowPct(only)).toBeNull()
  })
})
