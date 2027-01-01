// 0.65.0 예산 화면: 예정 지출을 정기지출 · 할부 · 그 외 미리 적은 내역으로. 안드로이드 BudgetUpcomingTest 와 같은 장면
import { describe, expect, it } from 'vitest'
import { Entry, Kind, blankEntry } from '../src/model'
import { Freq, Installment, Mode, PlanItem, RecurData, Schedule, fixedSub, upcomingSplit } from '../src/recur'

const sch = (p: Partial<Schedule>): Schedule => ({ id: '', name: '', kind: Kind.EXPENSE, amount: 0, category: '', account: '미지정', toAccount: '', note: '', counterparty: '',
  fee: 0, freq: Freq.MONTHLY, anchor: 1, startDate: '2026-01-01', mode: Mode.AUTO, enabled: true, position: 0, owner: '', ...p })
const water = sch({ id: 'w', name: '정수기 구독료', amount: 48900, anchor: 10 })
const phone = sch({ id: 'p', name: '휴대폰 요금', amount: 120500, anchor: 11 })
const fridge: Installment = { id: 'f', name: '냉장고', total: 1000000, months: 3, startDate: '2026-12-05', category: '', account: '미지정', note: '', counterparty: '', closed: false }
const item = (date: string, amount: number, p: Partial<PlanItem>): PlanItem => ({ date, title: '', sub: '', amount, kind: Kind.EXPENSE, approx: false, status: 'LATER', daysLeft: 0, ...p })
const ent = (id: string, amount: number, note: string, date: string, kind: number = Kind.EXPENSE): Entry => ({ ...blankEntry(date), id, kind, amount, note })

describe('예정 지출 나눔', () => {
  it('회차 · 미리 적은 내역을 정기지출 · 할부 · 그 외로', () => {
    const r: RecurData = { schedules: [water, phone], installments: [fridge], parts: [{ installment: 'f', number: 2, entry: 'e1', date: '2027-01-05' }],
      runs: [{ schedule: 'p', date: '2027-01-11', state: 'done', entry: 'e2' }] }
    const u = upcomingSplit([item('2027-01-10', 48900, { schedule: water, approx: true })], [
      ent('e1', 333333, '냉장고', '2027-01-05'), ent('e2', 120500, '휴대폰 요금', '2027-01-11'), ent('e3', 7000, '유산균(2/2)', '2027-01-19'),
      ent('e4', 30000, '축의금', '2027-01-20'), ent('e5', 100000, '용돈', '2027-01-21', Kind.INCOME),
    ], r)
    expect(u).toMatchObject({ fixed: 169400, fixedCount: 2, installment: 340333, installmentCount: 2, other: 30000, otherCount: 1, approx: true, total: 539733 })
  })
  it('아직 안 된 할부 회차는 할부', () => {
    const u = upcomingSplit([item('2027-01-05', 333334, { installment: fridge }), item('2027-01-11', 120500, { schedule: phone })], [], { schedules: [], runs: [], installments: [], parts: [] })
    expect(u).toMatchObject({ installment: 333334, fixed: 120500, other: 0, approx: false })
  })
  it('정기지출 줄 아래 글자', () => {
    expect(fixedSub('PLANNED', '2027-01-10', '생활 신용카드', '2027-01-01')).toBe('D-9 · 생활 신용카드')
    expect(fixedSub('PLANNED', '2027-01-01', '미지정', '2027-01-01')).toBe('오늘')
    expect(fixedSub('CONFIRM', '2026-12-30', '체크카드', '2027-01-01')).toBe('확인 필요 · 체크카드')
    expect(fixedSub('DONE', '2026-12-30', '', '2027-01-01')).toBe('완료')
  })
})
