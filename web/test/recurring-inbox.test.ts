import { describe, expect, it } from 'vitest'
import { recurringCandidates, recurringEntry } from '../src/recurring-inbox'
import { scheduleFromDoc } from '../src/recur'
import type { InboxItem } from '../src/store'

const alert: InboxItem = {
  id: 'a', kind: 'expense', amount: 48900, party: '정수기 업체', date: '2026-12-11', time: '09:32',
  dateFromText: true, account: '', salary: false, receivedAt: 0, hid: 'family',
}
const today = '2026-12-11'
const schedule = scheduleFromDoc('water', {
  name: '정수기 구독료', amount: 48900, account: '우리카드', counterparty: '정수기업체',
  category: '생활비', anchor: 12, startDate: '2026-10-12', mode: 'confirm',
}, today)

describe('거래 알림의 정기지출 연결', () => {
  it('실제 결제일을 보존하고 예정 회차 ID를 사용한다', () => {
    const [match] = recurringCandidates(alert, [schedule], today)
    expect(match.reason).toBe('금액 일치 · 거래처 일치')
    expect(recurringEntry(alert, match)).toMatchObject({
      id: 'sch_water_20261212', date: alert.date, time: alert.time, counterparty: alert.party, amount: alert.amount,
    })
  })

  it('결제수단이 다르거나 문자에서 거래일을 읽지 못하면 추천하지 않는다', () => {
    expect(recurringCandidates({ ...alert, account: '국민카드' }, [schedule], today)).toEqual([])
    expect(recurringCandidates({ ...alert, dateFromText: false }, [schedule], today)).toEqual([])
    expect(recurringCandidates({ ...alert, kind: 'cancel' }, [schedule], today)).toEqual([])
    expect(recurringCandidates(alert, [{ ...schedule, anchor: 15 }], today)).toEqual([])
  })

  it('같은 결제수단을 근거로 쓰고, 후보가 여러 개면 모두 반환한다', () => {
    const matches = recurringCandidates({ ...alert, party: '다른 상호', account: schedule.account },
      [schedule, { ...schedule, id: 'two' }], today)
    expect(matches.map(m => m.reason)).toEqual(['금액 일치 · 결제수단 일치', '금액 일치 · 결제수단 일치'])
  })
})
