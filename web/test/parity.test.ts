// 안드로이드 시험(CalcTest · StatsCalcTest · BudgetSearchLockTest · PhotoWeekTest · EntryDateTest)과 같은 값
import { describe, expect, it } from 'vitest'
import { evaluate, press, pretty } from '../src/calc'
import { Entry, HighDays, Kind, Stats, blankEntry, defaultEntryDate, shortWon, weekStartOf } from '../src/model'
import { emptyQuery, remember, search } from '../src/search'

const type = (...keys: string[]) => keys.reduce((s, k) => press(s, k), '')
const e = (category: string, amount: number, date = '2026-11-03', o: Partial<Entry> = {}): Entry =>
  ({ ...blankEntry(date), id: Math.random().toString(36), category, amount, account: '현금', ...o })

describe('계산기 (CalcTest)', () => {
  it('곱하기 · 나누기 먼저, 반올림', () => {
    expect(evaluate('12000+3500*2')).toBe(19000)
    expect(evaluate('12000-7000')).toBe(5000)
    expect(evaluate('10000/3')).toBe(3333)
    expect(evaluate('10003/3')).toBe(3334)
    expect(evaluate('1000+500+')).toBe(1500)
    expect(evaluate('5/0')).toBeNull()
    expect(evaluate('1000-2000')).toBeNull()
    expect(evaluate('')).toBeNull()
    expect(evaluate('999999999999*10')).toBeNull()
  })
  it('키 누르기', () => {
    expect(type('1', '2', '00', '0', '+', '3', '5', '00')).toBe('12000+3500')
    expect(type('1', '2', '+', '*')).toBe('12*')
    expect(type('+')).toBe('')
    expect(type('0', '0', '7')).toBe('7')
    expect(type('12000', '+', '3500', '=')).toBe('15500')
    expect(type('1', '+', '2', 'C')).toBe('')
    expect(type('12', '+', '3', '⌫')).toBe('12+')
    expect(pretty('12000+3500*2')).toBe('12,000 + 3,500 × 2')
  })
})

describe('통계 (StatsCalcTest)', () => {
  it('분류별 · 기타 · 하위', () => {
    const list = [e('식비 › 점심식대', 9500), e('식비 › 외식', 20000), e('생활비', 5000), e('교통', 3000), e('문화', 2000), e('의료', 1500), e('통신', 1000), e('', 700),
      e('', 300000, undefined, { kind: Kind.TRANSFER, toAccount: '통장', fee: 500 }), e('급여', 3_000_000, undefined, { kind: Kind.INCOME })]
    const rows = Stats.byRoot(list)
    expect(rows[0]).toEqual(['식비', 29500])
    expect(new Map(rows).get(Stats.FEE)).toBe(500)
    expect(new Map(rows).get(Stats.NONE)).toBe(700)
    expect(new Map(rows).get('급여')).toBeUndefined()
    const top = Stats.topWithOther(rows)
    expect(top.length).toBe(6); expect(top[5][0]).toBe(Stats.OTHER)
    expect(top.reduce((a, r) => a + r[1], 0)).toBe(rows.reduce((a, r) => a + r[1], 0))
    expect(Stats.bySub(list, '식비')).toEqual([['외식', 20000], ['점심식대', 9500]])
  })
  it('% · 지난달 비교', () => {
    expect(Stats.percents([1, 1, 1]).reduce((a, b) => a + b, 0)).toBe(100)
    expect(Stats.percents([500, 300, 200])).toEqual([50, 30, 20])
    expect(Stats.percents([0, 0])).toEqual([0, 0])
    expect(Stats.change(118, 100)).toBe(18); expect(Stats.change(96, 100)).toBe(-4); expect(Stats.change(10, 0)).toBeNull()
  })
})

describe('많이 쓴 날 · 주 (PhotoWeekTest)', () => {
  it('기준 금액', () => {
    expect(HighDays.threshold(300_000, 2_000_000, '2026-11-01', '2026-11-30', '2026-11-10')).toBe(66_666)
    expect(HighDays.threshold(300_000, 0, '2026-11-01', '2026-11-30', '2026-11-10')).toBe(45_000)
    expect(HighDays.threshold(300_000, 0, '2026-11-01', '2026-11-30', '2026-12-04')).toBe(15_000)
    expect(HighDays.threshold(0, 0, '2026-11-01', '2026-11-30', '2026-11-10')).toBe(0)
    const list = [e('식비', 40_000, '2026-11-02'), e('식비', 30_000, '2026-11-02'), e('식비', 66_000, '2026-11-03'), e('급여', 3_000_000, '2026-11-04', { kind: Kind.INCOME })]
    expect([...HighDays.of(list, 66_666)]).toEqual([['2026-11-02', 70_000]])
    expect(HighDays.of(list, 0).size).toBe(0)
  })
  it('짧은 금액 · 주 시작', () => {
    expect(shortWon(123_400)).toBe('12.3만'); expect(shortWon(50_000)).toBe('5만'); expect(shortWon(9_800)).toBe('9,800')
    expect(weekStartOf('2026-12-08', 0)).toBe('2026-12-06') // 화 → 그 주 일요일
    expect(weekStartOf('2026-12-08', 1)).toBe('2026-12-07')
    expect(weekStartOf('2026-12-06', 1)).toBe('2026-11-30')
  })
})

describe('찾기 (BudgetSearchLockTest)', () => {
  const list = [
    e('간식,음료', 5_600, '2026-12-03', { note: '스타벅스 강남점' }),
    e('간식,음료', 4_800, '2026-12-01', { counterparty: '스타벅스 역삼점' }),
    e('간식,음료', 12_300, '2026-11-28', { note: '커피', memo: '회의 #회의' }),
    e('급여', 3_000_000, '2026-11-25', { note: '급여', kind: Kind.INCOME, account: '생활비통장' }),
    e('교통', 45_000, '2026-08-02', { note: '택시' }),
  ]
  const today = '2026-12-05'
  const q = (o: Partial<typeof emptyQuery>) => ({ ...emptyQuery, ...o })
  it('칸 · 금액 · 태그 · 여러 말', () => {
    const r = search(list, q({ text: '스타벅스' }), today, 1)
    expect(r.hits.length).toBe(2)
    expect(r.hits[1].field).toBe('지출처')
    expect(r.income - r.expense).toBe(-10_400)
    expect(search(list, q({ text: '4,000~13000' }), today, 1).hits.length).toBe(3)
    expect(search(list, q({ text: '45000' }), today, 1).hits.length).toBe(1)
    expect(search(list, q({ text: '#회의' }), today, 1).hits.length).toBe(1)
    expect(search(list, q({ text: '스타벅스 강남' }), today, 1).hits.length).toBe(1)
    expect(search(list, q({ text: '농협' }), today, 1, n => (n === '생활비통장' ? '(농협) 생활비통장' : n)).hits.length).toBe(1)
  })
  it('칩 · 월 평균', () => {
    expect(search(list, q({ kind: Kind.EXPENSE, period: 'month' }), today, 1).hits.length).toBe(2)
    expect(search(list, q({ category: '간식,음료' }), today, 1).hits.length).toBe(3)
    expect(search(list, q({ period: 'months3' }), today, 1).hits.length).toBe(4)
    const all = search(list, q({ kind: Kind.EXPENSE }), today, 1)
    expect(all.months).toBe(5)
    expect(all.topMonth).toEqual({ y: 2026, m: 8 })
    expect(remember(['스타벅스', '택시'], ' 택시 ')).toEqual(['택시', '스타벅스'])
  })
})

describe('새 내역 날짜 (EntryDateTest)', () => {
  it('달력에서 고른 날 > 오늘 저장한 마지막 날짜 > 오늘', () => {
    expect(defaultEntryDate('2026-12-08', '2026-12-03', '2026-12-01', '2026-12-08')).toBe('2026-12-03')
    expect(defaultEntryDate('2026-12-08', '2026-12-08', '2026-12-01', '2026-12-08')).toBe('2026-12-01')
    expect(defaultEntryDate('2026-12-08', null, '2026-12-01', '2026-12-07')).toBe('2026-12-08')
    expect(defaultEntryDate('2026-12-08', null, '', '')).toBe('2026-12-08')
  })
})
