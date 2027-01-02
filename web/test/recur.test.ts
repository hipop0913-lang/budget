// 안드로이드 RecurTest · BudgetSearchLockTest 와 같은 값으로 정기 · 할부 · 예산 계산을 확인
import { describe, expect, it } from 'vitest'
import { Entry, Kind, blankEntry } from '../src/model'
import { BudgetCalc, Freq, Installment, Mode, Part, PlanCalc, Recur, RecurData, Run, Schedule, looseInstallments, partOfNote, planLine } from '../src/recur'

const sch = (p: Partial<Schedule>): Schedule => ({
  id: 's', name: '', kind: Kind.EXPENSE, amount: 0, category: '', account: '미지정', toAccount: '', note: '', counterparty: '', fee: 0,
  freq: Freq.MONTHLY, anchor: 1, startDate: '2026-01-01', mode: Mode.AUTO, enabled: true, position: 0, owner: '', ...p,
})
const inst = (p: Partial<Installment>): Installment => ({ id: 'i', name: '', total: 0, months: 1, startDate: '2026-01-01', category: '', account: '미지정', note: '', counterparty: '', closed: false, ...p })
const ent = (id: string, kind: number, amount: number, category: string, date: string): Entry => ({ ...blankEntry(date), id, kind, amount, category })

describe('Recur 날짜', () => {
  it('안드로이드 RecurTest.dates 와 같음', () => {
    expect(Recur.next('2027-01-31', Freq.MONTHLY, 31)).toBe('2027-02-28')
    expect(Recur.next('2027-02-28', Freq.MONTHLY, 31)).toBe('2027-03-31')
    expect(Recur.firstOnOrAfter('2026-12-03', Freq.MONTHLY, 25)).toBe('2026-12-25')
    expect(Recur.firstOnOrAfter('2026-12-03', Freq.MONTHLY, 1)).toBe('2027-01-01')
    expect(Recur.firstOnOrAfter('2026-12-03', Freq.WEEKLY, 1)).toBe('2026-12-07')
    expect(Recur.firstOnOrAfter('2026-12-03', Freq.YEARLY, 305)).toBe('2027-03-05')
    expect(Recur.between('2026-11-01', Freq.WEEKLY, 1, '2026-12-01', '2026-12-31')).toEqual(['2026-12-07', '2026-12-14', '2026-12-21', '2026-12-28'])
    expect(Recur.label(Freq.MONTHLY, 31)).toBe('매월 말일')
    let sum = 0
    for (let n = 1; n <= 12; n++) sum += Recur.partAmount(2_390_000, 12, n)
    expect(sum).toBe(2_390_000)
    expect(Recur.partAmount(2_390_000, 12, 1)).toBe(199_174)
    expect(Recur.partAmount(2_390_000, 12, 2)).toBe(199_166)
    expect(Recur.partDate('2026-12-31', 3)).toBe('2027-02-28')
    expect(Recur.scheduleEntryUid('abc', '2026-12-05')).toBe('sch_abc_20261205')
    expect(Recur.partEntryUid('xyz', 3)).toBe('ins_xyz_3')
  })
})

describe('PlanCalc', () => {
  // 안드로이드 RecurRunner 가 2026-12-20 에 돌고 난 뒤와 같은 자료
  const netflix = sch({ id: 'n', name: '넷플릭스', amount: 17_000, category: '문화', anchor: 17, startDate: '2026-10-17' })
  const bill = sch({ id: 'b', name: '관리비', amount: 180_000, category: '고정', anchor: 31, startDate: '2026-11-30', mode: Mode.CONFIRM })
  const laptop = inst({ id: 'l', name: '노트북', total: 2_390_000, months: 12, startDate: '2026-10-10', category: '문화', account: '카드' })
  const runs: Run[] = ['2026-10-17', '2026-11-17', '2026-12-17'].map(d => ({ schedule: 'n', date: d, state: 'done' as const, entry: Recur.scheduleEntryUid('n', d) }))
  runs.push({ schedule: 'b', date: '2026-11-30', state: 'pending', entry: '' })
  const parts: Part[] = [1, 2, 3].map(n => ({ installment: 'l', number: n, entry: Recur.partEntryUid('l', n), date: Recur.partDate('2026-10-10', n) }))
  const r: RecurData = { schedules: [netflix, bill], runs, installments: [laptop], parts }
  const entries = runs.filter(x => x.state === 'done').map(x => ent(x.entry, Kind.EXPENSE, 17_000, '문화', x.date))

  it('이번 달 계획: 자동 입력됨 · 지난달 확인 안 한 건 맨 위', () => {
    const plan = PlanCalc.plan(r, '2026-12-01', '2026-12-31', '2026-12-20')
    expect(plan.items.find(i => i.title === '넷플릭스' && i.date === '2026-12-17')?.status).toBe('AUTO_DONE')
    expect(plan.items.find(i => i.title === '노트북 할부')?.status).toBe('AUTO_DONE')
    expect(plan.items[0]).toMatchObject({ title: '관리비', date: '2026-11-30', status: 'CONFIRM' })
    expect(plan.paid).toBe(17_000 + 199_166)
    expect(plan.total).toBe(17_000 + 199_166 + 180_000)
    expect(plan.installmentLeft).toBe(2_390_000 - 199_174 - 199_166 * 2)
  })

  it('날짜를 바꾼 일정 · 꺼진 일정에 남은 확인 대기는 미확인으로 안 나옴 (정수기 11일 → 10일)', () => {
    const water = sch({ id: 'w', name: '정수기 구독료', amount: 48_900, category: '고정', anchor: 10, startDate: '2026-10-10', mode: Mode.CONFIRM })
    const off = sch({ id: 'o', name: '멈춘 구독', amount: 9_900, category: '문화', anchor: 5, startDate: '2026-10-05', mode: Mode.CONFIRM, enabled: false })
    const rr: RecurData = { schedules: [water, off], installments: [], parts: [], runs: [
      { schedule: 'w', date: '2026-12-10', state: 'done', entry: 'x' },
      { schedule: 'w', date: '2026-12-11', state: 'pending', entry: '' }, // 예전 날짜(11일)에 남은 것
      { schedule: 'w', date: '2026-11-10', state: 'pending', entry: '' }, // 진짜 지난달 미확인
      { schedule: 'o', date: '2026-12-05', state: 'pending', entry: '' },
    ] }
    const plan = PlanCalc.plan(rr, '2026-12-16', '2027-01-25', '2026-12-16')
    expect(plan.items.filter(i => i.status === 'CONFIRM' && i.date < '2026-12-16').map(i => i.date)).toEqual(['2026-11-10'])
  })

  it('통계 정기지출: 할부는 빼고 정기 일정 지출만', () => {
    const f = PlanCalc.fixed(r, entries, '2026-12-01', '2026-12-31', '2026-12-20')
    expect(f.items.map(i => i.name)).toEqual(['넷플릭스', '관리비'])
    expect(f.items.map(i => i.state)).toEqual(['DONE', 'PLANNED'])
    expect(f.done).toBe(17_000)
    expect(f.total).toBe(197_000)
    expect(PlanCalc.fixed(r, entries, '2026-11-01', '2026-11-30', '2026-12-20').items.find(i => i.name === '관리비')?.state).toBe('CONFIRM')
  })

  it('fixedCountsOnlyScheduledExpenses', () => {
    const s = (id: string, name: string, kind: number, enabled: boolean) => sch({ id, name, kind, enabled, amount: 50_000, category: '금융 › 보험료', anchor: 5, startDate: '2026-10-05' })
    const rr: RecurData = {
      schedules: [s('1', '실손보험', Kind.EXPENSE, true), s('2', '적금', Kind.TRANSFER, true), s('3', '월급', Kind.INCOME, true), s('4', '멈춘 구독', Kind.EXPENSE, false), s('5', '건너뛴 회비', Kind.EXPENSE, true)],
      runs: [{ schedule: '1', date: '2026-12-05', state: 'done', entry: 'e10' }, { schedule: '4', date: '2026-12-05', state: 'done', entry: 'e11' }, { schedule: '5', date: '2026-12-05', state: 'skipped', entry: '' }],
      installments: [inst({ id: 'x', name: '노트북', total: 1_200_000, months: 12, startDate: '2026-12-10' })], parts: [],
    }
    const es = [ent('e10', Kind.EXPENSE, 52_000, '금융 › 보험료', '2026-12-05'), ent('e11', Kind.EXPENSE, 9_900, '문화/여가', '2026-12-05')]
    const f = PlanCalc.fixed(rr, es, '2026-12-01', '2026-12-31', '2026-12-20')
    expect(f.items.map(i => i.name)).toEqual(['멈춘 구독', '실손보험'])
    expect(f.total).toBe(52_000 + 9_900)
    expect(PlanCalc.fixed(rr, es, '2027-01-01', '2027-01-31', '2026-12-20').items.map(i => i.name)).toEqual(['건너뛴 회비', '실손보험'])
  })

  it('installmentTab', () => {
    const i = inst({ id: '1', name: '노트북', total: 1_200_000, months: 3, startDate: '2026-11-10' })
    const part = (n: number): Part => ({ installment: '1', number: n, entry: `e${n}`, date: '2026-12-10' })
    const rr = (ps: Part[]): RecurData => ({ schedules: [], runs: [], installments: [i], parts: ps })
    expect(PlanCalc.lastDate(i)).toBe('2027-01-10')
    expect(PlanCalc.nextPart(i, rr([part(1)]))).toBe(2)
    expect(PlanCalc.finished(i, rr([part(1), part(2)]))).toBe(false)
    expect(PlanCalc.finished(i, rr([part(1), part(2), part(3)]), '2027-01-10')).toBe(true)
    expect(PlanCalc.nextPart(i, rr([part(1), part(2), part(3)]), '2027-01-10')).toBe(null)
    // 예전 앱이 앞으로 회차까지 미리 적어 둔 할부: 회차 수가 다 차도 마지막 날 전에는 진행 중 (0.54.4)
    const all = rr([part(1), part(2), part(3)])
    expect(PlanCalc.finished(i, all, '2026-12-20')).toBe(false)
    expect(PlanCalc.doneCount(i, all, '2026-12-20')).toBe(2)
    expect(PlanCalc.nextPart(i, all, '2026-12-20')).toBe(3)
    expect(PlanCalc.remaining(i, all, '2026-12-20')).toBe(400_000)
    expect(PlanCalc.plan(all, '2027-01-01', '2027-01-31', '2026-12-20').items.find(x => x.part === 3)?.status).toBe('LATER')
    expect(PlanCalc.plan(all, '2026-12-01', '2026-12-31', '2026-12-20').installmentLeft).toBe(400_000)
    expect(PlanCalc.finished({ ...i, closed: true }, rr([]))).toBe(true)
    const plan = PlanCalc.plan(rr([part(1), part(2)]), '2026-12-01', '2026-12-31', '2026-12-20')
    expect(PlanCalc.sum(plan.items)).toEqual([400_000, 400_000])
  })

  it('일정 · 할부 회차 내역은 안드로이드와 같은 id 와 내용', () => {
    const e = Recur.entryOf(netflix, '2026-12-17')
    expect(e).toMatchObject({ id: 'sch_n_20261217', note: '넷플릭스', amount: 17_000, category: '문화', date: '2026-12-17', account: '미지정' })
    const p = Recur.partEntry(laptop, 1)
    expect(p).toMatchObject({ id: 'ins_l_1', note: '노트북 (1/12)', amount: 199_174, date: '2026-10-10', account: '카드' })
  })
})

describe('BudgetCalc 지난 달 (0.59.0, 안드로이드 pastMonthsAverage 와 같은 값)', () => {
  it('내역 없는 달은 빼고, 정기지출이 만든 내역은 빼고, 천 원 · 백 원 단위 평균', () => {
    const all = [ent('a', Kind.EXPENSE, 400_000, '식비', '2026-11-10'), ent('b', Kind.EXPENSE, 33_000, '식비 › 점심식대', '2026-11-11'), ent('c', Kind.EXPENSE, 9_000, '교통', '2026-10-02'),
      ent('d', Kind.EXPENSE, 300_000, '식비', '2026-09-05'), ent('77', Kind.EXPENSE, 99_000, '식비', '2026-08-05'), ent('e', Kind.EXPENSE, 50_000, '식비', '2026-12-03')]
    const key = (m: { y: number; m: number }) => `${m.y}-${String(m.m).padStart(2, '0')}`
    const h = BudgetCalc.history(m => all.filter(e => e.date.startsWith(key(m))), new Set(['77']), '식비', { y: 2026, m: 12 })
    expect(h).toEqual([[{ y: 2026, m: 11 }, 433_000], [{ y: 2026, m: 10 }, 0], [{ y: 2026, m: 9 }, 300_000], [{ y: 2026, m: 8 }, 0]])
    expect(BudgetCalc.average(h)).toBe(183_000)
    expect(BudgetCalc.average([[{ y: 2026, m: 1 }, 8_450]])).toBe(8_500)
    expect(BudgetCalc.average([])).toBe(0)
    // 전체 예산: 정기지출 내역 · 다른 분류까지 그 달 지출 전부
    expect(BudgetCalc.historyAll(m => all.filter(e => e.date.startsWith(key(m))), { y: 2026, m: 12 }))
      .toEqual([[{ y: 2026, m: 11 }, 433_000], [{ y: 2026, m: 10 }, 9_000], [{ y: 2026, m: 9 }, 300_000], [{ y: 2026, m: 8 }, 99_000]])
  })
})

describe('BudgetCalc', () => {
  const e = (category: string, amount: number, date: string, kind: number = Kind.EXPENSE) => ent('', kind, amount, category, date)
  it('하위 분류 포함, 이름만 비슷한 분류는 빠짐', () => {
    const list = [e('식비 › 점심식대', 9_500, '2026-11-03'), e('식비', 20_000, '2026-11-04'), e('식비대', 1_000, '2026-11-04'), e('급여', 100, '2026-11-01', Kind.INCOME)]
    expect(BudgetCalc.spent(list, '식비')).toBe(29_500)
  })
  it('예산 없는 분류는 큰 분류로 묶어 쓴 돈 많은 순', () => {
    const list = [e('식비 › 점심식대', 9_500, '2026-11-03'), e('쇼핑', 52_000, '2026-11-04'), e('쇼핑 › 옷', 1_000, '2026-11-05'),
      e('문화/여가', 27_000, '2026-11-04'), e('급여', 100, '2026-11-01', Kind.INCOME), e('', 5_000, '2026-11-02')]
    expect(BudgetCalc.unbudgeted(list, new Set(['식비']))).toEqual([['쇼핑', 53_000], ['문화/여가', 27_000]])
  })
})

// 0.52.0 정기지출 누구 것 (안드로이드 ScheduleDocs owner 와 같은 칸)
import { scheduleFromDoc, scheduleToDoc } from '../src/recur'
import { Ownership } from '../src/model'
describe('정기지출 누구 것', () => {
  it('문서 ↔ 값, 옛 문서는 가족 공통, 만든 내역은 그 사람이 쓴 것', () => {
    const s = scheduleFromDoc('w1', { name: '아내 보험료', amount: 89000, freq: 'monthly', anchor: 25, startDate: '2026-01-25', owner: 'W' }, '2026-12-15')
    expect(s.owner).toBe('W')
    expect(scheduleToDoc(s, '2026-12-15').owner).toBe('W')
    expect(scheduleFromDoc('o1', { name: '관리비', amount: 180000, freq: 'monthly', anchor: 10 }, '2026-12-15').owner).toBe('')
    expect(Recur.entryOf(s, '2026-12-25').createdBy).toBe('W')
    expect(Recur.entryOf({ ...s, owner: '' }, '2026-12-25').createdBy).toBe('')
  })
  it('이름 표시: 가족 공통 · 나간 사람 것은 없음', () => {
    const own = new Ownership('A', new Map([['A', '엄마'], ['W', '아내']]))
    expect([own.scheduleOwner({ owner: 'W' }), own.scheduleOwner({ owner: 'A' }), own.scheduleOwner({ owner: '' }), own.scheduleOwner({ owner: 'X' })]).toEqual(['아내', '엄마', null, null])
  })
})

describe('할부로 안 묶인 회차 내역', () => {
  const e = (id: string, note: string, date: string, amount = 104_400): Entry => ({ ...blankEntry(date), id, kind: Kind.EXPENSE, amount, category: '건강 › 영양제', note, account: '생활 신용카드' })
  it('회차 표시 읽기', () => {
    expect(partOfNote('유산균 4개월치(2/2)')).toEqual(['유산균 4개월치', 2, 2])
    expect(partOfNote('노트북 (3/12)')).toEqual(['노트북', 3, 12])
    expect(partOfNote('(1/2)')).toBeNull()
    expect(partOfNote('반반 (3/2)')).toBeNull()
    expect(partOfNote('점심')).toBeNull()
  })
  it('유산균 1/2 · 2/2 → 한 묶음, 시작일 · 끝 · 합계. 이미 묶였거나 끝났으면 안 나옴', () => {
    const entries = [e('a', '유산균 4개월치(1/2)', '2026-11-27'), e('b', '유산균 4개월치(2/2)', '2026-12-27'), e('c', '예전 TV (3/3)', '2026-10-05', 100_000)]
    const r: RecurData = { schedules: [], runs: [], installments: [], parts: [] }
    const g = looseInstallments(entries, r, '2026-12-16')
    expect(g).toHaveLength(1)
    expect(g[0]).toMatchObject({ name: '유산균 4개월치', months: 2, start: '2026-11-27', last: '2026-12-27', total: 208_800 })
    expect(g[0].found.map(x => x.n)).toEqual([1, 2])
    // 2/2 만 남아 있어도 시작일을 거꾸로 셈
    expect(looseInstallments([entries[1]], r, '2026-12-16')[0]).toMatchObject({ start: '2026-11-27', total: 208_800 })
    // 이미 할부 회차에 이어져 있으면 안 나옴
    const linked: RecurData = { ...r, parts: [{ installment: 'x', number: 2, entry: 'b', date: '2026-12-27' }] }
    expect(looseInstallments([entries[1]], linked, '2026-12-16')).toHaveLength(0)
  })
})

import { upcomingRows, PlanItem } from '../src/recur'
import { byMember } from '../src/insights'
describe('홈 지출 예정 줄 (0.56.0)', () => {
  const pi = (date: string, title: string, amount = 48_900): PlanItem => ({ date, title, sub: '', amount, kind: Kind.EXPENSE, approx: true, status: 'LATER', daysLeft: 0 })
  const en = (id: string, date: string, amount: number): Entry => ({ ...blankEntry(date), id, kind: Kind.EXPENSE, amount, note: '유산균(2/2)' })
  it('이번 달 일정 · 미리 적은 내역을 날짜 순, 남는 칸에 다음 달', () => {
    const r = upcomingRows([pi('2026-12-14', '정수기')], [en('a', '2026-12-21', 7_000)], [pi('2027-01-14', '정수기'), pi('2027-01-20', '보험')], 4)
    expect(r.rows.map(x => x.next === 'head' ? 'H' : x.entry ? 'E:' + x.entry.id : x.item!.title + (x.next ? '·다음' : ''))).toEqual(['정수기', 'E:a', 'H', '보험·다음'])
    expect(r.more).toBe(0)
  })
  it('이번 달이 칸보다 많으면 다음 달은 없고 more 로 셈', () => {
    const now = ['01', '03', '05', '07', '09'].map((d, i) => pi(`2026-12-${d}`, 'n' + i))
    const r = upcomingRows(now, [], [pi('2027-01-02', 'x')], 4)
    expect(r.rows).toHaveLength(4); expect(r.more).toBe(1); expect(r.rows.some(x => x.next)).toBe(false)
  })
})
describe('누가 썼나요 (0.56.0)', () => {
  it('사람별 합계 · 모르는 사람은 한 묶음 · 수입 빼고 · 많은 순', () => {
    const x = (by: string, amount: number, kind: number = Kind.EXPENSE): Entry => ({ ...blankEntry('2026-12-02'), kind, amount, createdBy: by })
    const rows = byMember([x('A', 10_000), x('B', 30_000), x('A', 5_000), x('', 2_000), x('Z', 1_000), x('A', 90_000, Kind.INCOME)], ['A', 'B'])
    expect(rows).toEqual([{ uid: 'B', amount: 30_000 }, { uid: 'A', amount: 15_000 }, { uid: '', amount: 3_000 }])
  })
})

describe('정기·할부 탭 (0.66.0)', () => {
  const water = sch({ id: 'w', name: '수도요금', amount: 30_000, anchor: 5, startDate: '2026-11-05', mode: Mode.CONFIRM, account: '생활비통장' })
  const save = sch({ id: 'v', name: '적금', kind: Kind.TRANSFER, amount: 500_000, anchor: 1, startDate: '2026-11-01', account: '생활비통장', toAccount: '저축' })
  const bill = sch({ id: 'b', name: '관리비', amount: 180_000, anchor: 31, startDate: '2026-11-30', mode: Mode.CONFIRM, account: '생활 신용카드' })
  const runs: Run[] = [
    { schedule: 'w', date: '2027-01-05', state: 'done', entry: 'e1' },
    { schedule: 'v', date: '2027-01-01', state: 'done', entry: 'e2' },
    { schedule: 'b', date: '2026-12-31', state: 'pending', entry: '' },
  ]
  const r: RecurData = { schedules: [water, save, bill], runs, installments: [], parts: [] }
  const entries = [ent('e1', Kind.EXPENSE, 28_400, '', '2027-01-05'), ent('e2', Kind.TRANSFER, 500_000, '', '2027-01-01')]
  const p = PlanCalc.plan(r, '2027-01-01', '2027-01-31', '2027-01-06', entries)
  it('합계는 지출만, 이체는 따로', () => {
    expect(p.total).toBe(28_400 + 180_000)
    expect(p.paid).toBe(28_400)
    expect(p.transfer).toBe(500_000)
    expect(p.approx).toBe(true)
  })
  it('입력한 회차는 실제 금액, 약 없음', () => {
    const w = p.items.find(i => i.title === '수도요금')!
    expect([w.amount, w.approx]).toEqual([28_400, false])
  })
  it('지난달 확인 안 한 것은 따로 표시', () => {
    const late = p.items.filter(i => i.overdue)
    expect(late.map(i => i.date)).toEqual(['2026-12-31'])
  })
  it('줄 딱지와 아래 글', () => {
    const by = (t: string, overdue = false) => planLine(p.items.find(i => i.title === t && !!i.overdue === overdue)!)
    expect(by('수도요금')).toEqual({ label: '완료', sub: '완료 · 생활비통장' })
    expect(by('적금').sub).toBe('완료 · 생활비통장 → 저축')
    expect(by('관리비')).toEqual({ label: 'D-25', sub: 'D-25 · 생활 신용카드' })
    expect(by('관리비', true).label).toBe('확인 필요')
  })
})
