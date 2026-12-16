// 0.40.0 정기지출 ↔ 문자 합치기 (시안 ①). 안드로이드 RecurMatchTest 와 같은 장면
import { describe, expect, it } from 'vitest'
import { Entry, Kind, blankEntry } from '../src/model'
import { Freq, Mode, RecurData, Run, Schedule, cleanName, describeMatch, entryCandidates, matchWhy, entryLinks, forMe, freeEntries, learnName, mergedEntry, occurrenceCandidates, occurrenceMatch, recurMatch } from '../src/recur'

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
    expect([kt.schedule.name, kt.strong, kt.auto]).toEqual(['통신요금', true, false]) // 0.54.0: 금액이 ±10% 넘게 달라 묻기만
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
    // 0.53.0: 건너뛴 회차도 회차 창에서 직접 고르면 연결
    expect(occurrenceMatch(rent, '2026-12-25', [{ schedule: 's3', date: '2026-12-25', state: 'skipped', entry: '' }], [], '2026-12-30')!.state).toBe('WAITING')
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

  // 0.53.0 이미 적은 내역 ↔ 정기지출 회차 (안드로이드 RecurMatchTest 와 같은 장면)
  const water = sch({ id: 'wt', name: '정수기 구독료', amount: 48900, anchor: 10, startDate: '2026-01-10', mode: Mode.CONFIRM })
  const ent = (id: string, p: Partial<Entry>): Entry => ({ ...blankEntry('2026-12-10'), id, kind: Kind.EXPENSE, ...p })
  const lg = ent('e1', { amount: 48900, note: 'LG전자구독료', category: '주거/통신 › 가전구독' })
  const rd = (r: Run[] = [], parts: { installment: string; number: number; entry: string; date: string }[] = []): RecurData => ({ schedules: [water, netflix], runs: r, installments: [], parts })
  const links = (entries: Entry[], r: Run[] = [], members = new Set<string>(), skip = new Set<string>(), schedules = [water]) =>
    entryLinks({ ...rd(r), schedules }, entries, '2026-12-16', members, skip)

  it('이미 적은 내역: 금액이 똑같고 하루 안이면 확인 전 회차와 알아서 연결', () => {
    expect(links([lg]).map(l => [l.schedule.id, l.date, l.entry.id, l.prev])).toEqual([['wt', '2026-12-10', 'e1', null]])
    const pending: Run = { schedule: 'wt', date: '2026-12-10', state: 'pending', entry: '' }
    expect(links([lg], [pending])[0].prev).toEqual(pending)
    expect(links([{ ...lg, date: '2026-12-11' }])).toHaveLength(1)
    expect(links([{ ...lg, date: '2026-12-12' }])).toHaveLength(0) // 이틀 차이는 이름이 맞아야
    expect(links([{ ...lg, amount: 49000 }])).toHaveLength(0)
  })
  it('이미 적은 내역: 건너뛴 · 입력된 회차, 되돌린 내역, 다른 회차 · 할부에 묶인 내역은 안 묶음', () => {
    expect(links([lg], [{ schedule: 'wt', date: '2026-12-10', state: 'skipped', entry: '' }])).toHaveLength(0)
    expect(links([lg], [{ schedule: 'wt', date: '2026-12-10', state: 'done', entry: 'x' }])).toHaveLength(0)
    expect(links([lg], [], new Set(), new Set(['e1']))).toHaveLength(0)
    expect(links([lg], [{ schedule: 's1', date: '2026-11-10', state: 'done', entry: 'e1' }])).toHaveLength(0)
    expect(freeEntries([lg, ent('sch_s1_20261210', { amount: 1 }), ent('ins_i_1', { amount: 1 }), ent('e4', { amount: 5, kind: Kind.TRANSFER }), ent('p', { amount: 3 })],
      rd([], [{ installment: 'i', number: 1, entry: 'p', date: '2026-12-01' }])).map(e => e.id)).toEqual(['e1'])
  })
  it('이미 적은 내역: 이름이 맞으면 금액이 달라도 5일 안 · 이름 먼저 · 한 건은 한 회차에만', () => {
    const named = ent('e2', { amount: 52000, note: '정수기 렌탈', counterparty: 'LG전자', date: '2026-12-13' })
    expect(links([named])).toHaveLength(0) // 이름이 안 맞음 (거래처를 아직 모름)
    const learned = { ...water, counterparty: 'LG전자' }
    expect(links([named], [], new Set(), new Set(), [learned]).map(l => l.entry.id)).toEqual(['e2'])
    expect(links([{ ...lg, note: '가전 구독' }, named], [], new Set(), new Set(), [learned]).map(l => l.entry.id)).toEqual(['e2'])
    // 같은 금액 두 정기지출: 한 내역은 하나에만
    const twin = { ...water, id: 'wt2', name: '공기청정기' }
    expect(links([lg], [], new Set(), new Set(), [water, twin])).toHaveLength(1)
  })
  it('이미 적은 내역: 다른 구성원 것은 그 사람이 쓴 내역만', () => {
    const wife = { ...water, owner: 'W' }
    const members = new Set(['A', 'W'])
    expect(links([{ ...lg, createdBy: 'A' }], [], members, new Set(), [wife])).toHaveLength(0)
    expect(links([{ ...lg, createdBy: 'W' }], [], members, new Set(), [wife])).toHaveLength(1)
    expect(links([{ ...lg, createdBy: 'A' }], [], new Set(['A']), new Set(), [wife])).toHaveLength(1) // 나간 사람 것은 공통
  })
  it('회차 창: 이미 적은 내역 후보', () => {
    const list = entryCandidates(water, '2026-12-10', freeEntries([lg, ent('e3', { amount: 30000, note: '마트' }), ent('e6', { amount: 47000, note: '통닭' }), ent('e5', { amount: 50000, note: '정수기 구독료 12월', date: '2026-12-15' })], rd()))
    expect(list.map(x => [x.item.id, x.why])).toEqual([['e5', '이름이 맞아요 · 1,100원 차이 · 5일 늦게'], ['e1', '금액이 같아요 · 같은 날']])
  })

  // 0.54.0 흔한 말 빼기 · 이름만 맞으면 묻기만 · 이유 한 줄 (안드로이드 RecurMatchTest 와 같은 장면)
  it('가게 이름에서 결제 방식 · 카드사 · 은행 · 번호를 뺌', () => {
    expect(cleanName('SKT(자동납부)(0000089123)')).toBe('SKT')
    expect(cleanName('SKT(자동납부)(0000089')).toBe('SKT')
    expect(cleanName('한국전력(자동납부)')).toBe('한국전력')
    expect(cleanName('우리카드 자동납부')).toBe('')
    expect(cleanName('KB국민카드 CMS출금')).toBe('')
    expect(cleanName('LG전자구독료')).toBe('LG전자구독료')
    expect(cleanName('NETFLIX.COM')).toBe('NETFLIX.COM')
  })
  it('흔한 말로 기억된 알림 이름은 이름으로 안 봄 · 다음 연결 때 새 이름으로 바꿈', () => {
    const elec = sch({ id: 'el', name: '전기세', amount: 65160, anchor: 15, startDate: '2026-01-15', counterparty: '자동납부' })
    const r = { schedules: [elec], runs: [], installments: [], parts: [] }
    expect(recurMatch('expense', 95470, 'SKT(자동납부)(0000089', '2026-12-14', r, [], '2026-12-16')).toBeNull()
    expect(learnName(elec, '한국전력(자동납부)')).toBe('한국전력')
    expect(learnName({ ...elec, counterparty: '한국전력' }, '한전')).toBeNull()
    const kepco = { ...elec, counterparty: '한국전력' }
    const m = recurMatch('expense', 95470, '한국전력(자동납부)', '2026-12-14', { ...r, schedules: [kepco] }, [], '2026-12-16')!
    expect([m.schedule.id, m.strong, m.auto]).toEqual(['el', true, false]) // 이름은 맞지만 금액이 ±10% 넘게 달라 묻기만
    expect(recurMatch('expense', 66000, '한국전력(자동납부)', '2026-12-14', { ...r, schedules: [kepco] }, [], '2026-12-16')!.auto).toBe(true)
    expect(matchWhy(m, 95470, '한국전력(자동납부)', '2026-12-14')).toBe('이름이 맞아요(한국전력) · 30,310원 차이 · 1일 먼저')
  })
})
