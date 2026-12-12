import { describe, expect, it } from 'vitest'
import { SHORTCUT_MASK, clock, maskSms, parse, parsePasted, shortcutTime, splitMessages } from '../src/parser'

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

describe('웹에서 더한 거래처 찾기 (단축어로 받는 한 줄 문자)', () => {
  const party = (b: string) => parsePasted(b, at)!.party
  it('금액·시각 바로 뒤의 이름', () => {
    expect(party('[Web발신] 신한카드(1234)승인 12,000원(일시불)12/03 22:15 스타벅스')).toBe('스타벅스')
    expect(party('신한카드(1234)승인 김*수 9,500원(일시불)12/03 12:10 김밥천국')).toBe('김밥천국')
    expect(party('삼성카드 승인 홍*동 33,000원 일시불 12/03 13:10 쿠팡 누적 512,000원')).toBe('쿠팡')
  })
  it('끝에 붙은 승인·사용은 뺌, 카드 이름 줄은 거래처가 아님', () => {
    expect(party('[Web발신]\nKB국민체크(5678)\n김*곡님\n12/03 19:41\n6,500원 이마트성수 사용')).toBe('이마트성수')
    expect(party('[Web발신]\n[KB국민카드]홍*동님\n12/03 14:02\n15,000원 일시불\n올리브영 승인')).toBe('올리브영')
  })
})

// 은행마다 다른 입금 문자 모양 (안드로이드 NotificationTest.depositSenders 와 같은 문장)
const DEPOSITS: [string, string, string, string, number][] = [
  ['', '[KB]12/09 14:05\n123456**789\n홍길동\n입금\n500,000\n잔액1,234,567', 'income', '홍길동', 500000],
  ['', '[신한은행] 12/09 14:05 입금 500,000원 홍길동 잔액 1,234,567원', 'income', '홍길동', 500000],
  ['', '[Web발신]\n신한12/09 14:05\n110-***-123456\n입금 500,000\n잔액 1,234,567\n 홍길동', 'income', '홍길동', 500000],
  ['', '농협 입금500,000원 12/09 14:05 352-****-1234-56 홍길동 잔액1,234,567원', 'income', '홍길동', 500000],
  ['', '하나,12/09,14:05 123-******-12345 입금500,000원 홍길동 잔액1,234,567원', 'income', '홍길동', 500000],
  ['', '[우리은행] 입금 500,000원 12/09 14:05 1002-***-123456 홍길동 잔액 1,234,567원', 'income', '홍길동', 500000],
  ['', '[IBK] 12/09 14:05 입금 500,000원 홍길동 잔액1,234,567원 123-******-01-011', 'income', '홍길동', 500000],
  ['입금 500,000원', '홍길동 → 내 입출금통장(1234)', 'income', '홍길동', 500000],
  ['출금 30,000원', '내 입출금통장(1234) → 홍길동', 'expense', '홍길동', 30000],
  ['토스', '홍길동님이 500,000원을 보냈어요', 'income', '홍길동', 500000],
  ['토스', '김철수님에게 30,000원을 보냈어요', 'transfer', '김철수', 30000],
  ['', '[신한은행] 12/25 09:00 입금 3,200,000원 (주)회사급여 잔액 4,000,000원', 'income', '(주)회사급여', 3200000],
]
describe('입금 보낸 사람 (수입처)', () => {
  it.each(DEPOSITS)('%s %s', (title, body, kind, party, amount) => {
    const r = title ? parse(title, body, at) : parsePasted(body, at)
    expect([r?.kind, r?.amount, r?.party]).toEqual([kind, amount, party])
  })
})

// 카드사마다 다른 승인 문자 모양 (안드로이드 NotificationTest.expenseMerchants 와 같은 문장)
const EXPENSES: [string, string, string, string, number][] = [
  ['', '[Web발신]\n신한카드(1234)승인 홍*동 12,000원(일시불)12/09 12:31 스타벅스강남점 누적1,234,560원', 'expense', '스타벅스강남점', 12000],
  ['', '[Web발신]\n신한체크승인 홍*동 8,500원 12/09 12:31 (주)이마트성수점 잔액123,000원', 'expense', '(주)이마트성수점', 8500],
  ['', '[Web발신]\n삼성1234승인 홍*동\n12,000원 일시불\n12/09 12:31 스타벅스\n누적1,234,560원', 'expense', '스타벅스', 12000],
  ['', '[Web발신]\n현대카드 ZERO 승인\n홍*동\n12,000원 일시불\n12/09 12:31\n스타벅스강남\n누적1,234,560원', 'expense', '스타벅스강남', 12000],
  ['', '[Web발신]\n롯데카드 승인 12,000원 일시불 12/09 12:31 스타벅스강남점 홍*동', 'expense', '스타벅스강남점', 12000],
  ['', '[Web발신]\n하나(1234)홍*동님 12,000원 일시불 승인 12/09 12:31 스타벅스', 'expense', '스타벅스', 12000],
  ['', '[Web발신]\nNH카드1*2*승인\n홍*동\n12,000원 일시불\n12/09 12:31\n스타벅스', 'expense', '스타벅스', 12000],
  ['', '[Web발신]\n신한카드(1234)승인 홍*동 360,000원(03개월)12/09 12:31 하이마트 누적1,234,560원', 'expense', '하이마트', 360000],
  ['', '[Web발신]\n신한카드(1234)승인 홍*동 USD 12.50 12/09 12:31 AMAZON', 'unknown', 'AMAZON', 0],
  ['카카오페이', '12,000원 결제 완료\n스타벅스', 'expense', '스타벅스', 12000],
  ['네이버페이', '결제 12,000원 | 스타벅스 강남점', 'expense', '스타벅스 강남점', 12000],
  ['', '[KB]12/09 12:31\n123456**789\n스타벅스\n체크카드출금\n12,000\n잔액1,234,567', 'expense', '스타벅스', 12000],
  ['', '[신한은행] 12/09 출금 55,000원 KT통신요금 잔액 1,000,000원', 'expense', 'KT통신요금', 55000],
  ['결제', '[탐나는전] 카페오르덴 4,000원 결제 되었습니다. 12/10 17:54 잔액 128,664원', 'expense', '카페오르덴', 4000],
  ['결제', '[탐나는전] 씨유(CU) 제주외도중앙점 2,700원 결제 되었습니다. 12/10 18:15 잔액 105,214원', 'expense', '씨유(CU) 제주외도중앙점', 2700],
  ['', '[Web발신]\n[탐나는전] 카페오르덴 4,000원 결제 되었습니다. 12/10 17:54 잔액 128,664원', 'expense', '카페오르덴', 4000],
]
describe('승인 문자 지출처', () => {
  it.each(EXPENSES)('%s %s', (title, body, kind, party, amount) => {
    const r = title ? parse(title, body, at) : parsePasted(body, at)
    expect([r?.kind, r?.amount, r?.party]).toEqual([kind, amount, party])
  })
})

// 공개 양식의 필드 배치만 재현했다. 이름, 계좌 힌트, 날짜, 금액은 테스트용이다.
const FORMAT_CASES = [
  ['KB국민은행 금액 앞형', '[KB]12/09 16:40 123456****4321 김예시 1000000 입금 잔액 50,000 1644-9999', 'income', 1000000, '김예시', '16:40'],
  ['KB국민은행 전자금융', '[Web발신]\n[KB]12/09 16:40\n123456**432\n김예시\n전자금융입금\n48000\n잔액 170,000원', 'income', 48000, '김예시', '16:40'],
  ['우리은행 별표 계좌', '[Web발신]\n우리 12/09 16:40\n*456789\n입금 48100원\n한예시', 'income', 48100, '한예시', '16:40'],
  ['신한은행 CMS 출금', '[신한은행]12/09 16:40 110-***-123456 CMS출금 48200 KT통신요금 잔액1,234,567원', 'expense', 48200, 'KT통신요금', '16:40'],
  ['IBK 기업은행 날짜와 이름 줄', '[Web발신]\n2026/12/09 16:40\n입금 48300\n잔액\n1,234,567원\n이예시\n123***1234567\n기업', 'income', 48300, '이예시', '16:40'],
  ['하나은행 출금액 라벨', '[Web발신]\n하나,12/09,16:40\n123-******-12345\n출금액:48400\n아파트관리비\n잔액1,234,567원', 'expense', 48400, '아파트관리비', '16:40'],
  ['NH농협 영문 수입처', '농협 입금48500원\n12/09 16:40 123-****-1234-12 ALEX SAMPLE 잔액10,000원', 'income', 48500, 'ALEX SAMPLE', '16:40'],
  ['SC제일은행 금액 앞형', '[SC제일은행] 12/09 16:40 123456***432 입금업체 48,600 입금 잔액 81,000원', 'income', 48600, '입금업체', '16:40'],
  ['BC카드 가맹점 우선', '[Web발신]\n예시마트\n12,800원 승인\n김*시 BC1234\n일시불 12/09 16:40\n누적 사용액 99,000원', 'expense', 12800, '예시마트', '16:40'],
  ['우리카드 카드 이용', '[우리카드] 국내 이용\n김*시 13400원\n(일시불) 예시분식\n12/09 16:40\n이용한도 900,000원', 'expense', 13400, '예시분식', '16:40'],
  ['현대카드 가맹점 라벨', '[현대카드] 승인\n결제 26,500원\n이용가맹점명: 예시주유소\n12/09 16:40\n누적 이용액 390,000원', 'expense', 26500, '예시주유소', '16:40'],
  ['카드 취소', '[롯데카드] 승인취소\n22,000원\n가맹점: 예시서점\n12/09 16:40', 'cancel', 22000, '예시서점', '16:40'],
] as const

describe('카드사·은행 추가 문자 양식', () => {
  it.each(FORMAT_CASES)('%s', (_name, body, kind, amount, party, time) => {
    const expected = { kind, amount, party, date: '2026-12-09', time, dateFromText: true }
    expect(parsePasted(body, at)).toEqual(expected)
    expect(parsePasted(maskSms(body), at)).toEqual(expected)
  })

  it('잔액과 거래 예정은 확정 지출로 읽지 않는다', () => {
    expect(parsePasted('[우리은행]\n거래내역\n출금 알림\n잔액\n98,200원', at)).toMatchObject({ kind: 'unknown', amount: 0 })
    expect(parsePasted('[롯데카드]12/09출금예정450000원', at)?.kind).toBe('unknown')
    expect(parsePasted('[KB] 송금 요청 32,000원', at)).toBeNull()
    expect(parsePasted('[Web발신] (광고) 카드 결제 23,000원 할인 이벤트', at)).toBeNull()
    expect(parsePasted('승인 7,800원 / 승인 15,000원', at)).toMatchObject({ kind: 'unknown', amount: 0 })
  })
})

describe('단축어가 가려서 보낸 문자 (0.40.0)', () => {
  const pick = (r: ReturnType<typeof parsePasted>) => r && [r.kind, r.amount, r.party, r.date, r.time, r.dateFromText]
  it.each([...EXPENSES, ...DEPOSITS])('가려도 읽는 값은 같음: %s %s', (_t, body) => {
    expect(pick(parsePasted(maskSms(body), at))).toEqual(pick(parsePasted(body, at)))
  })
  it('잔액 · 누적 · 계좌번호 · 가린 이름은 지우고 카드 끝자리는 남김', () => {
    const m = maskSms('[Web발신]\n신한카드(1234)승인 홍*동 12,000원(일시불)12/09 12:31 스타벅스강남점 누적1,234,560원')
    expect(m).not.toMatch(/1,234,560|홍\*동/)
    expect(m).toContain('(1234)')
    expect(maskSms('[KB]12/09 12:31\n123456**789\n스타벅스\n체크카드출금\n12,000\n잔액1,234,567')).not.toMatch(/123456|1,234,567/)
    expect(maskSms('[탐나는전] 카페오르덴 4,000원 결제 되었습니다. 12/10 17:54 잔액 128,664원')).toBe('[탐나는전] 카페오르덴 4,000원 결제 되었습니다. 12/10 17:54 ')
    expect(maskSms('농협 입금500,000원 12/09 14:05 352-****-1234-56 홍길동 잔액1,234,567원')).toBe('농협 입금500,000원 12/09 14:05  홍길동 ')
  })
  it('가리는 식은 iOS 에서도 쓰는 문법만 (뒤를 보는 식 · 이름 붙인 묶음 없음)', () => {
    expect(SHORTCUT_MASK).not.toMatch(/\(\?<|\(\?=|\(\?!|\\p/)
    expect(() => new RegExp(SHORTCUT_MASK, 'u')).not.toThrow()
  })
  it('단축어가 보낸 시각', () => {
    const want = Date.UTC(2026, 11, 10, 8, 54) // 17:54 서울
    expect(shortcutTime('2026-12-10T17:54:00+09:00', 0)).toBe(want)
    expect(shortcutTime('2026년 12월 10일 오후 5:54', 0)).toBe(want)
    expect(shortcutTime('2026. 12. 10. 오후 5:54', 0)).toBe(want)
    expect(shortcutTime('2026년 12월 10일 오전 12:05', 0)).toBe(Date.UTC(2026, 11, 9, 15, 5))
    expect(shortcutTime('Dec 10, 2026', 7)).toBe(7)
    expect(shortcutTime(undefined, 7)).toBe(7)
  })
})
