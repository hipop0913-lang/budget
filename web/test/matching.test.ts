import { describe, expect, it } from 'vitest'
import { Entry, Kind, blankEntry } from '../src/model'
import { applyCancel, cancelCandidates, cancelMarker, duplicateOf, sameInInbox } from '../src/suggest'
import { whenLabel } from '../src/inbox'

const E = (p: Partial<Entry>): Entry => ({ ...blankEntry('2026-12-10'), kind: Kind.EXPENSE, ...p })

describe('안드로이드 Matching 과 같은 규칙', () => {
  it('같은 거래: 거래처 · 시각이 맞으면 확실', () => {
    const d = duplicateOf(E({ amount: 5600, counterparty: '스타벅스', time: '14:02' }), [E({ id: 'a', amount: 5600, counterparty: '스타벅스 강남', time: '14:05' })])
    expect(d?.strong).toBe(true)
    expect(d?.why).toBe('금액 · 날짜 · 거래처 · 시각 같아요')
  })
  it('같은 거래: 금액 · 날짜만 같으면 비슷한 내역', () => {
    const d = duplicateOf(E({ amount: 5600 }), [E({ id: 'a', amount: 5600, date: '2026-12-11' })])
    expect(d?.strong).toBe(false)
    expect(d?.why).toBe('금액 · 날짜만 같아요')
    expect(duplicateOf(E({ amount: 5600 }), [E({ id: 'a', amount: 5600, date: '2026-12-13' })])).toBeUndefined()
  })
  it('알림끼리: 같은 금액 · 날짜 · 3분 안이면 뒤에 온 것을 표시', () => {
    const a = { id: 'a', kind: 'expense', amount: 9000, date: '2026-12-10', receivedAt: 1000 }
    const b = { ...a, id: 'b', receivedAt: 1000 + 120000 }
    const c = { ...a, id: 'c', receivedAt: 1000 + 600000 }
    const m = sameInInbox([c, b, a])
    expect(m.get('b')?.id).toBe('a')
    expect(m.has('a')).toBe(false)
    expect(m.has('c')).toBe(false)
  })
  it('취소: 원거래 후보와 반영', () => {
    const list = cancelCandidates({ amount: 3000, party: '쿠팡', date: '2026-12-10', account: '' },
      [E({ id: 'x', amount: 2000 }), E({ id: 'y', amount: 5000, date: '2026-12-01' }), E({ id: 'z', amount: 8000, counterparty: '쿠팡', date: '2026-11-20' }), E({ id: 'f', amount: 9000, date: '2026-12-11' })])
    expect(list.map(e => e.id)).toEqual(['z', 'y'])
    const r = applyCancel(E({ amount: 8000 }), 3000, '2026-12-10')
    expect(r.type === 'reduce' && r.updated.amount).toBe(5000)
    expect(r.type === 'reduce' && r.updated.remark).toBe(cancelMarker(3000, '2026-12-10'))
    expect(cancelMarker(3000, '2026-12-10')).toBe('[취소 3,000원 12/10]')
    expect(applyCancel(E({ amount: 3000 }), 3000, '2026-12-10').type).toBe('remove')
    expect(applyCancel(E({ amount: 2000 }), 3000, '2026-12-10').type).toBe('tooMuch')
    expect(applyCancel(E({ amount: 8000, remark: '[취소 3,000원 12/10]' }), 3000, '2026-12-10').type).toBe('already')
  })
  it('알림 시각은 앱처럼 오전 · 오후', () => {
    const now = Date.parse('2026-12-14T12:00:00+09:00')
    expect(whenLabel(Date.parse('2026-12-14T14:02:00+09:00'), now)).toBe('오후 2:02')
    expect(whenLabel(Date.parse('2026-12-13T00:05:00+09:00'), now)).toBe('어제 오전 12:05')
    expect(whenLabel(Date.parse('2026-12-07T09:30:00+09:00'), now)).toBe('12월 7일 오전 9:30')
  })
})
