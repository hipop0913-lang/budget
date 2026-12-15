// 0.40.0 정기지출 ↔ 문자 합치기 (시안 ①). 안드로이드 RecurMatchTest 와 같은 장면
import { describe, expect, it } from 'vitest'
import { Entry, Kind, blankEntry } from '../src/model'
import { Freq, Mode, RecurData, Run, Schedule, describeMatch, forMe, learnName, mergedEntry, occurrenceCandidates, occurrenceMatch, recurMatch } from '../src/recur'

const today = '2026-12-10'
const sch = (p: Partial<Schedule>): Schedule => ({ id: '', name: '', kind: Kind.EXPENSE, amount: 0, category: '', account: '미지정', toAccount: '', note: '', counterparty: '',
  fee: 0, freq: Freq.MONTHLY, anchor: 1, startDate: '2026-01-01', mode: Mode.AUTO, enabled: true, position: 0, owner: '', ...p })
const netflix = sch({ id: 's1', name: '넷플릭스', amount: 17000, category: '문화/여가 › 구독', account: '현대카드', anchor: 10, startDate: '2026-01-10' })
const phone = sch({ id: 's2', name: '통신요금', amount: 57000, category: '고정지출 › 통신료', account: '생활비통장', counterparty: 'KT', anchor: 12, startDate: '2026-01-12', mode: Mode.CONFIRM })
const posted: Entry = { ...blankEntry('2026-12-10'), id: 'sch_s1_20261210', kind: Kind.EXPENSE, amount: 17000, category: '문화/여가 › 구독', note: '넷플릭스', account: '현대카드' }
const runs: Run[] = [{ schedule: 's1', date: '2026-12-10', state: 'done', entry: 'sch_s1_20261210' }]
const find = (amount: number, date: string, party = '', kind = 'expense', entries: Entry[] = [posted], r: Run[] = runs) =>
  recurMatch(kind, amount, party, date, { schedules: [netflix, phone], runs: r, installments: [], parts: [] } as RecurData, entries, today)

describe('정기지출과 같은 문자', () => {
  it('같은 금액 · 같은 날: 이미 적힌 내역에 합침', () => {
    const m = find(17000, '2026-12-10', 'NETFLIX.COM')!
    expect([m.state, m.entry?.id, m.strong]).toEqual(['POSTED', 'sch_s1_20261210', true])
    expect(describeMatch(m, 17000)).toBe('12월 10일 자동으로 적힌 17,000원')
  })
  it('±10% · 앞뒤 5일', () => {
    const m = find(58320, '2026-12-11', 'KT 통신요금')!
    expect([m.schedule.name, m.state, m.date, m.strong]).toEqual(['통신요금', 'EARLY', '2026-12-12', true])
    expect(find(63000, '2026-12-12')).toBeNull()
    expect(find(17000, '2026-12-16', '', 'expense', [], [])).toBeNull()
    expect(find(17000, '2026-12-15', '', 'expense', [], [])).not.toBeNull()
    expect(find(17000, '2026-12-10', '', 'income')).toBeNull()
  })
  it('비슷한 금액에 이름이 안 맞으면 약하게', () => {
    const m = find(16500, '2026-12-10', '편의점')!
    expect(m.strong).toBe(false)
    expect(describeMatch(m, 16500)).toBe('17,000원 → 실제 금액 16,500원으로 고쳐요')
  })
  it('건너뛴 날 · 이미 문자로 확인한 내역은 안 묶음', () => {
    expect(find(17000, '2026-12-10', '', 'expense', [posted], [{ ...runs[0], state: 'skipped', entry: '' }])).toBeNull()
    expect(find(17000, '2026-12-10', '', 'expense', [{ ...posted, time: '12:03' }])).toBeNull()
  })
  it('예정일 전에 온 문자', () => {
    const m = find(17000, '2027-01-08', '', 'expense', [], [])!
    expect([m.state, m.date]).toEqual(['EARLY', '2027-01-10'])
  })
  it('합친 내역', () => {
    const sms: Entry = { ...blankEntry('2026-12-10'), kind: Kind.EXPENSE, amount: 17000, category: '식비', time: '12:03', account: '현대카드 M', counterparty: 'NETFLIX' }
    const a = mergedEntry(find(17000, '2026-12-10')!, sms)
    expect([a.run, a.entry.id, a.entry.time, a.entry.account, a.entry.category]).toEqual([null, 'sch_s1_20261210', '12:03', '현대카드 M', '문화/여가 › 구독'])
    const b = mergedEntry(find(58320, '2026-12-11', 'KT')!, { ...sms, amount: 58320, date: '2026-12-11', time: '09:12', account: '미지정' })
    expect([b.entry.id, b.entry.date, b.entry.amount, b.entry.account, b.entry.category]).toEqual(['sch_s2_20261212', '2026-12-11', 58320, '생활비통장', '고정지출 › 통신료'])
    expect(b.run).toEqual({ schedule: 's2', date: '2026-12-12', state: 'done', entry: 'sch_s2_20261212' })
  })

  // 0.51.0: 자동이체 · 직접 이체, 이름으로 찾기, 알아서 연결
  const rent = sch({ id: 's3', name: '월세', amount: 550000, account: '생활비통장', anchor: 25, startDate: '2026-01-25', mode: Mode.CONFIRM })
  const findR = (amount: number, date: string, party: string, kind = 'transfer', list = [rent]) =>
    recurMatch(kind, amount, party, date, { schedules: list, runs: [], installments: [], parts: [] } as RecurData, [], '2026-12-30')
  it('이체로 읽힌 출금도 지출 정기지출과 비교', () => {
    const m = findR(550000, '2026-12-25', '홍길동')!
    expect([m.schedule.name, m.state, m.strong, m.auto]).toEqual(['월세', 'WAITING', true, true])
    expect(findR(550000, '2026-12-25', '홍길동', 'card_bill')).toBeNull()
  })
  it('이름이 맞으면 금액이 달라도(절반~두 배) 같은 건', () => {
    const kt = findR(82000, '2026-12-12', 'KT통신요금', 'expense', [phone])!
    expect([kt.schedule.name, kt.strong, kt.auto]).toEqual(['통신요금', true, true])
    expect(findR(82000, '2026-12-12', '편의점', 'expense', [phone])).toBeNull()
    expect(findR(120000, '2026-12-12', 'KT', 'expense', [phone])).toBeNull()
  })
  it('알아서 연결은 이름이 맞거나, 금액이 똑같고 하루 안일 때만', () => {
    expect(findR(550000, '2026-12-26', '', 'transfer')!.auto).toBe(true)
    expect(findR(550000, '2026-12-28', '', 'transfer')!.auto).toBe(false)
    expect(findR(540000, '2026-12-25', '', 'transfer')!.auto).toBe(false)
  })
  it('이름이 맞는 정기지출이 먼저', () => {
    const other = sch({ id: 's4', name: '관리비', amount: 550000, anchor: 25, startDate: '2026-01-25' })
    const named = { ...rent, counterparty: '홍길동', amount: 560000 }
    expect(findR(550000, '2026-12-25', '홍길동', 'transfer', [other, named])!.schedule.id).toBe('s3')
  })
  it('문자에 찍힌 이름을 기억: 거래처가 비었을 때만', () => {
    expect(learnName(rent, ' 홍길동 ')).toBe('홍길동')
    expect(learnName(rent, '월세')).toBeNull()
    expect(learnName(phone, '케이티')).toBeNull()
    expect(learnName(rent, '김')).toBeNull()
  })

  it('회차 창: 맞을 만한 알림 (앞뒤 7일, ±30% 또는 이름)', () => {
    const al = (id: string, kind: string, amount: number, party: string, date: string) => ({ id, kind, amount, party, date })
    const list = occurrenceCandidates(rent, '2026-12-25', [
      al('a', 'transfer', 550000, '', '2026-12-24'),
      al('b', 'expense', 380000, '', '2026-12-25'),
      al('c', 'transfer', 300000, '월세', '2026-12-31'),
      al('d', 'income', 550000, '', '2026-12-25'),
      al('e', 'transfer', 550000, '', '2027-01-02'),
      al('f', 'expense', 600000, '', '2026-12-25'),
    ])
    expect(list.map(x => x.item.id)).toEqual(['c', 'a', 'f'])
    expect(list.map(x => x.why)).toEqual(['이름이 맞아요 · 250,000원 차이 · 6일 늦게', '금액이 같아요 · 1일 먼저', '50,000원 차이 · 같은 날'])
  })
  it('회차 창: 연결할 회차', () => {
    expect(occurrenceMatch(rent, '2026-12-25', [], [], '2026-12-30')!.state).toBe('WAITING')
    expect(occurrenceMatch(rent, '2027-01-25', [], [], '2026-12-30')!.state).toBe('EARLY')
    expect(occurrenceMatch(rent, '2026-12-25', [{ schedule: 's3', date: '2026-12-25', state: 'skipped', entry: '' }], [], '2026-12-30')).toBeNull()
    expect(occurrenceMatch(netflix, '2026-12-10', runs, [posted], today)!.state).toBe('POSTED')
    expect(occurrenceMatch(netflix, '2026-12-10', runs, [{ ...posted, time: '12:03' }], today)).toBeNull()
  })

  it('누구 것: 다른 구성원 정기지출은 내 알림과 안 묶음 (0.52.0)', () => {
    const members = new Set(['A', 'W'])
    const wife = sch({ id: 'w1', name: '보험료', amount: 89000, anchor: 25, startDate: '2026-01-25', owner: 'W' })
    const mom = sch({ id: 'a1', name: '보험료', amount: 89000, anchor: 25, startDate: '2026-01-25', owner: 'A' })
    expect([forMe(wife, 'A', members), forMe(mom, 'A', members), forMe(rent, 'A', members)]).toEqual([false, true, true])
    expect(forMe({ ...wife, owner: 'gone' }, 'A', members)).toBe(true) // 나간 사람 것은 공통
    expect(forMe(wife, '', members)).toBe(true)
    const mine = [wife, mom].filter(x => forMe(x, 'A', members))
    expect(recurMatch('expense', 89000, '삼성화재', '2026-12-25', { schedules: mine, runs: [], installments: [], parts: [] }, [], '2026-12-30')!.schedule.id).toBe('a1')
  })
})
