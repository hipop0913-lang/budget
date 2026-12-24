// 0.64.0 내역 합치기 · 내역 ↔ 정기지출 연결 · 지난 내역. 안드로이드 EntryLinkTest 와 같은 장면
import { describe, expect, it } from 'vitest'
import { Entry, Kind, blankEntry } from '../src/model'
import { Freq, Mode, RecurData, Run, Schedule, historyAverage, linkOf, mergePlan, scheduleHistory, slotsFor } from '../src/recur'

const sch = (p: Partial<Schedule>): Schedule => ({ id: '', name: '', kind: Kind.EXPENSE, amount: 0, category: '', account: '미지정', toAccount: '', note: '', counterparty: '',
  fee: 0, freq: Freq.MONTHLY, anchor: 1, startDate: '2026-01-01', mode: Mode.AUTO, enabled: true, position: 0, owner: '', ...p })
const ent = (p: Partial<Entry>): Entry => ({ ...blankEntry(p.date ?? '2026-12-10'), kind: Kind.EXPENSE, ...p })
const rd = (p: Partial<RecurData>): RecurData => ({ schedules: [], runs: [], installments: [], parts: [], ...p })

const gas = sch({ id: 'g', name: '도시가스', amount: 48000, anchor: 20, startDate: '2026-01-20', counterparty: '서울도시가스' })
const net = sch({ id: 'n', name: '넷플릭스', amount: 17000, anchor: 10, startDate: '2026-01-10' })

describe('내역 합치기', () => {
  const a = ent({ id: 'a', amount: 12000, date: '2026-12-10', time: '12:30', category: '식비 › 외식', account: '삼성카드', note: '점심', memo: '나' })
  const b = ent({ id: 'b', amount: 8500, date: '2026-12-10', time: '12:41', category: '식비 › 카페', account: '현대카드', note: '', counterparty: '카페', memo: '' })
  const c = ent({ id: 'c', amount: 3000, date: '2026-12-09', category: '식비', account: '농협카드', memo: '디저트', fee: 100 })
  it('합계 · 가장 이른 내역이 바탕 · 메모 이어 붙임', () => {
    const p = mergePlan([a, b, c], rd({}))
    if (typeof p === 'string') throw new Error(p)
    expect([p.base.id, p.merged.amount, p.merged.fee, p.merged.category, p.merged.account, p.merged.memo]).toEqual(['c', 23500, 100, '식비', '농협카드', '디저트 / 나'])
    expect(p.rest.map(e => e.id)).toEqual(['a', 'b'])
    expect(p.merged.note).toBe('점심')
  })
  it('종류가 다르면 · 한 건이면 안 됨', () => {
    expect(mergePlan([a, ent({ id: 'i', kind: Kind.INCOME, amount: 1 })], rd({}))).toMatch(/섞여/)
    expect(mergePlan([a], rd({}))).toMatch(/두 건/)
  })
  it('정기지출 · 할부에 묶인 내역은 빼고', () => {
    const runs: Run[] = [{ schedule: 'g', date: '2026-12-20', state: 'done', entry: 'b' }]
    const p = mergePlan([a, b, c], rd({ runs }))
    if (typeof p === 'string') throw new Error(p)
    expect([p.left, p.merged.amount]).toEqual([1, 15000])
    expect(mergePlan([a, b], rd({ runs }))).toMatch(/정기지출/)
    expect(mergePlan([a, ent({ id: 'sch_g_20261220', amount: 1 })], rd({}))).toMatch(/정기지출/)
  })
})

describe('내역 → 정기지출 회차', () => {
  const e = ent({ id: 'e', amount: 48000, date: '2026-12-19', counterparty: '서울도시가스' })
  it('이름이 맞는 회차가 추천', () => {
    const l = slotsFor(e, rd({ schedules: [net, gas] }))
    expect(l[0]).toMatchObject({ date: '2026-12-20', best: true, why: '이름 같음' })
    expect(l[0].schedule.id).toBe('g')
    expect(l.some(x => x.schedule.id === 'n')).toBe(true)
  })
  it('이미 입력된 회차는 빼고, 묶인 내역이면 목록 없음', () => {
    const runs: Run[] = [{ schedule: 'g', date: '2026-12-20', state: 'done', entry: 'x' }]
    expect(slotsFor(e, rd({ schedules: [gas], runs })).map(x => x.date)).toEqual([])
    expect(slotsFor(e, rd({ schedules: [gas], runs: [{ ...runs[0], entry: 'e' }] }))).toEqual([])
    expect(linkOf('e', rd({ schedules: [gas], runs: [{ ...runs[0], entry: 'e' }] }))?.date).toBe('2026-12-20')
  })
  it('맞는 게 없으면 추천 없음 · 다른 종류 · 꺼진 일정 빼기', () => {
    const odd = ent({ id: 'o', amount: 999, date: '2026-12-15' })
    expect(slotsFor(odd, rd({ schedules: [gas] })).every(x => !x.best)).toBe(true)
    expect(slotsFor(ent({ id: 'i', kind: Kind.INCOME, amount: 48000 }), rd({ schedules: [gas] }))).toEqual([])
    expect(slotsFor(e, rd({ schedules: [{ ...gas, enabled: false }] }))).toEqual([])
  })
  it('건너뛴 회차도 고를 수 있음', () => {
    const runs: Run[] = [{ schedule: 'g', date: '2026-12-20', state: 'skipped', entry: '' }]
    expect(slotsFor(e, rd({ schedules: [gas], runs }))[0].date).toBe('2026-12-20')
  })
})

describe('정기지출 지난 내역', () => {
  it('최근 6회 · 묶인 내역 · 건너뜀 · 내역 없음 · 평균', () => {
    const entries = [ent({ id: 'd12', amount: 55300, date: '2026-12-21' }), ent({ id: 'd10', amount: 40700, date: '2026-10-20' })]
    const runs: Run[] = [
      { schedule: 'g', date: '2026-12-20', state: 'done', entry: 'd12' },
      { schedule: 'g', date: '2026-11-20', state: 'skipped', entry: '' },
      { schedule: 'g', date: '2026-10-20', state: 'done', entry: 'd10' },
      { schedule: 'g', date: '2026-09-20', state: 'done', entry: 'gone' },
    ]
    const h = scheduleHistory(gas, rd({ runs }), entries, '2026-12-24')
    expect(h.map(x => `${x.date.slice(5, 7)}:${x.state}`)).toEqual(['12:done', '11:skipped', '10:done', '09:none', '08:none', '07:none'])
    expect(historyAverage(h)).toBe(48000)
    expect(scheduleHistory(gas, rd({}), [], '2026-12-19')[0].date).toBe('2026-11-20')
  })
  it('시작 전 회차는 없음', () => {
    expect(scheduleHistory({ ...gas, startDate: '2026-11-20' }, rd({}), [], '2026-12-24').map(x => x.date)).toEqual(['2026-12-20', '2026-11-20'])
  })
})
