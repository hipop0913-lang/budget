import { describe, expect, it } from 'vitest'
import { clock, parse, parsePasted, splitMessages } from '../src/parser'

// 안드로이드 NotificationTest 와 같은 문장 · 같은 기대값
const at = Date.UTC(2026, 11, 3, 3, 45) // 2026-12-03 12:45 서울
const p = (title: string, body: string) => parse(title, body, at)

describe('문자 읽기 (안드로이드와 같은 결과)', () => {
  it('카드 승인', () => {
    const r = p('KB국민카드', '[KB국민체크] 12,800원 승인\n홍*동\n12/03 12:41\n스타벅스 강남점\n누적 1,203,400원')!
    expect(r).toEqual({ kind: 'expense', amount: 12800, party: '스타벅스 강남점', date: '2026-12-03', time: '12:41', dateFromText: true })
  })
  it('입금은 잔액을 빼고', () => {
    const r = p('NH농협', '입금 3,200,000원 12/01 09:02\n입금자 (주)회사급여\n잔액 4,655,837원')!
    expect([r.kind, r.amount, r.party, r.date]).toEqual(['income', 3200000, '(주)회사급여', '2026-12-01'])
  })
  it('오전/오후 시각', () => {
    expect(clock('오후 2:05 결제')).toBe('14:05')
    expect(clock('오전 12:30')).toBe('00:30')
    expect(clock('12/02 13:20 승인')).toBe('13:20')
    expect(clock('9:07 AM')).toBe('09:07')
  })
  it('취소 · 이체 · 카드대금 · 무시', () => {
    expect(p('현대카드', '[현대카드] 54,320원 승인취소 이마트 성수점')!.kind).toBe('cancel')
    expect(p('토스', '300,000원 이체 완료 · 받는 분 홍길동')!.kind).toBe('transfer')
    expect(p('농협', '카드대금 출금 412,300원')!.kind).toBe('card_bill')
    expect(p('은행', '인증번호 [123456]을 입력해주세요')).toBeNull()
    expect(p('카드', '[결제 거절] 잔액 부족 12,000원')).toBeNull()
    expect(p('광고', '이번 주 특가 소식')).toBeNull()
    expect(p('카드', '결제 예정 금액 안내 30,000원')!.kind).toBe('unknown')
  })
  it('붙여넣은 문자', () => {
    const r = parsePasted('[Web발신]\n신한카드(1234)승인 김*수 9,500원(일시불)12/03 12:10 김밥천국', at)!
    expect([r.amount, r.kind]).toEqual([9500, 'expense'])
  })
  it('시안의 문자', () => {
    const r = parsePasted('[Web발신]\n신한카드(1234)승인\n김*곡 12,000원 일시불\n12/04 12:31 스타벅스강남점\n누적1,284,500원', at)!
    expect(r).toMatchObject({ kind: 'expense', amount: 12000, party: '스타벅스강남점', date: '2026-12-04', time: '12:31' })
  })
  it('1월에 받은 12월 문자는 작년', () => {
    const jan = Date.UTC(2027, 0, 2, 3)
    expect(parsePasted('12/31 23:10 승인 8,000원 편의점', jan)!.date).toBe('2026-12-31')
  })
  it('여러 문자 나누기', () => {
    const text = '신한카드(1234)승인 12,000원 12/04 12:31 스타벅스강남점\nKB국민체크(5678) 54,320원 12/03 19:41 이마트성수\n[농협] 12/03 09:12 출금 182,000원 관리비'
    expect(splitMessages(text, at)).toHaveLength(3)
    expect(splitMessages('[Web발신]\n신한카드 승인\n9,500원\n12/03\n\n[Web발신]\n국민 승인 1,000원 12/02', at)).toHaveLength(2)
  })
})
