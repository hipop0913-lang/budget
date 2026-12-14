// 0.40.0 정기지출 ↔ 문자 합치기 (시안 ①). 안드로이드 RecurMatchTest 와 같은 장면
import { describe, expect, it } from 'vitest'
import { Entry, Kind, blankEntry } from '../src/model'
import { Freq, Mode, RecurData, Run, Schedule, describeMatch, mergedEntry, recurMatch } from '../src/recur'

const today = '2026-12-10'
const sch = (p: Partial<Schedule>): Schedule => ({ id: '', name: '', kind: Kind.EXPENSE, amount: 0, category: '', account: '미지정', toAccount: '', note: '', counterparty: '',
  fee: 0, freq: Freq.MONTHLY, anchor: 1, startDate: '2026-01-01', mode: Mode.AUTO, enabled: true, position: 0, ...p })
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
  it('±10% · 앞뒤 3일', () => {
    const m = find(58320, '2026-12-11', 'KT 통신요금')!
    expect([m.schedule.name, m.state, m.date, m.strong]).toEqual(['통신요금', 'EARLY', '2026-12-12', true])
    expect(find(63000, '2026-12-12')).toBeNull()
    expect(find(17000, '2026-12-14', '', 'expense', [], [])).toBeNull()
    expect(find(17000, '2026-12-13', '', 'expense', [], [])).not.toBeNull()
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
})
