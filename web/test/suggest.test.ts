import { describe, expect, it } from 'vitest'
import { Asset, Category, Entry, blankEntry } from '../src/model'
import { parse } from '../src/parser'
import { assetByIssuer, assetByLast4, duplicate, inboxValues, suggest, suggestInbox } from '../src/suggest'
import { whenLabel } from '../src/inbox'

const at = Date.UTC(2026, 11, 3, 3, 45)
const cat = (name: string, income = false): Category => ({ id: name, income, name, icon: '', archived: false, position: 0 })
const asset = (name: string, last4 = ''): Asset => ({ id: name, name, groupName: '', kind: '', bankName: '', last4, hidden: false, archived: false, position: 0, openingBalance: 0, memo: '', color: 0, border: 0, payDay: 0, payAccount: '', owner: '' })
const cats = [cat('간식,음료'), cat('급여', true)]
const assets = [asset('체크카드'), asset('월급통장'), asset('미지정'), asset('생활 신용카드', '1234')]
const past: Entry[] = [{ ...blankEntry('2026-11-20'), id: 'p1', amount: 5000, category: '간식,음료', account: '체크카드', counterparty: '스타벅스 강남점' }]

describe('추천 (안드로이드 Suggest 와 같은 규칙)', () => {
  it('지난번 같은 거래처 → 같은 분류 · 자산', () => {
    const body = '[KB] 12,800원 승인\n스타벅스 강남점'
    const s = suggest(parse('KB', body, at)!, body, past, cats, assets)
    expect(s.quick).toBe(true)
    expect([s.entry.category, s.entry.account, s.entry.amount]).toEqual(['간식,음료', '체크카드', 12800])
  })
  it('급여 입금은 말로 짐작', () => {
    const body = '입금 3,200,000원\n입금자 (주)회사급여'
    expect(suggest(parse('NH농협', body, at)!, body, past, cats, assets).entry.category).toBe('급여')
  })
  it('취소는 바로 저장하지 않음', () => {
    const body = '54,320원 승인취소 이마트'
    expect(suggest(parse('현대카드', body, at)!, body, past, cats, assets).quick).toBe(false)
  })
  it('카드 끝 4자리 → 그 카드', () => {
    const body = '신한카드(1234)승인 김*수 9,500원(일시불)12/03 12:10 김밥천국'
    expect(assetByLast4(body, assets)?.name).toBe('생활 신용카드')
    expect(assetByLast4('KB국민카드1234승인\n홍*동님\n8,800원 일시불', assets)?.name).toBe('생활 신용카드')
    expect(assetByLast4('국민카드(5678) 승인', assets)).toBeUndefined()
    expect(assetByLast4('잔액 12345원', assets)).toBeUndefined()
  })
  it('끝자리가 없으면 글의 카드사와 같은 카드가 하나뿐일 때 그 카드 (0.63.0)', () => {
    const mk = (name: string, bankName: string, kind: string): Asset => ({ ...asset(name), bankName, kind })
    const list = [mk('우리 카드', '우리', 'card'), mk('우리 통장', '우리', 'bank'), mk('현대 A', '현대', 'card'), mk('현대 B', '현대', 'card'), mk('국민 통장', '국민', 'bank')]
    expect(assetByIssuer('[Web발신]\n우리카드(1*2*)승인\n홍*동\n12,800원 일시불\n12/21 13:05 예시마트', list)?.name).toBe('우리 카드')
    expect(assetByIssuer('현대 네이버 승인\n홍*동\n12,800원 일시불', list)).toBeUndefined() // 현대 카드가 둘
    expect(assetByIssuer('[KB]12/21 13:05\n123-***-456\n입금\n50,000\n예시상사', list)?.name).toBe('국민 통장')
    expect(assetByIssuer('신한카드 승인 9,500원 예시분식', list)).toBeUndefined() // 신한 자산 없음
    expect(assetByIssuer('우리카드 승인 12,800원 현대백화점', list)).toBeUndefined() // 카드사가 둘로 읽힘
    // 맞는 게 없고 지난 기록도 없으면 최근 쓴 자산 대신 미지정
    const body = '[Web발신]\n신한카드 승인 9,500원\n처음가게'
    expect(suggest(parse('', body, at)!, body, past, cats, list).entry.account).toBe('미지정')
    const u = '[Web발신]\n우리카드(1*2*)승인\n홍*동\n12,800원 일시불\n12/21 13:05 처음가게'
    const v = inboxValues(parse('', u, at)!, u, list)
    expect(v.account).toBe('우리 카드')
    expect(suggestInbox(v, past, cats, list).entry.account).toBe('우리 카드')
  })
  it('카드사가 겹치면 다른 구성원 것은 빼고 고름 (0.63.1, 예시: 아내 삼성 · 농협 · 현대 카드 + 농협 통장, 남편 현대 · 농협 카드)', () => {
    const mk = (name: string, bankName: string, kind: string, owner: string): Asset => ({ ...asset(name), bankName, kind, owner })
    const list = [mk('아내 삼성', '삼성', 'card', 'w'), mk('아내 농협카드', '농협', 'card', 'w'), mk('아내 현대', '현대', 'card', ''), mk('농협 통장', '농협', 'bank', 'w'),
      mk('남편 현대', '현대', 'card', 'h'), mk('남편 농협카드', '농협', 'card', 'h'), mk('생활비 통장', '국민', 'bank', '')]
    const pick = (b: string, me = 'w') => inboxValues(parse('', b, at)!, b, list, me).account
    expect(pick('[Web발신]\n삼성0*4*승인 홍*동\n12,800원 일시불\n12/22 13:05 예시마트\n누적412,300원')).toBe('아내 삼성')
    expect(pick('[Web발신]\nNH카드3*4*승인\n홍*동\n8,900원 일시불\n12/22 14:10 예시분식\n총누적 98,000원')).toBe('아내 농협카드')
    expect(pick('[Web발신]\n현대카드 ZERO 승인\n홍*동\n6,500원 일시불\n12/22 15:00 예시카페\n누적 52,000원')).toBe('아내 현대')
    expect(pick('현대 네이버 승인\n홍*동\n6,500원 일시불\n12/22 15:00 예시카페')).toBe('아내 현대')
    expect(pick('[Web발신]\n농협 출금 30,000원\n12/22 16:20 123-****-5678\n예시상사\n잔액 812,000원')).toBe('농협 통장')
    expect(pick('[Web발신]\nNH카드3*4*승인\n홍*동\n8,900원 일시불\n12/22 14:10 예시분식', 'h')).toBe('남편 농협카드')
    expect(pick('[Web발신]\nNH카드3*4*승인\n홍*동\n8,900원 일시불\n12/22 14:10 예시분식', '')).toBe('') // 누구인지 모르면 고르지 않음
  })
  it('탐나는전 알림 → 이름에 탐나는전이 든 자산 (0.63.2)', () => {
    const list = [{ ...asset('탐나는전'), kind: 'cash' }, { ...asset('제주 통장'), kind: 'bank', bankName: '농협' }]
    const b = '[탐나는전] 예시카페 4,000원 결제 되었습니다.'
    const p = parse('', b, at)!
    expect([p.kind, p.amount, p.party]).toEqual(['expense', 4000, '예시카페'])
    expect(inboxValues(p, b, list, 'w').account).toBe('탐나는전')
    expect(assetByIssuer(b, [list[1]], 'w')).toBeUndefined()
  })
  it('같은 날짜(±1일)·금액은 중복 의심', () => {
    const body = '[KB] 12,800원 승인\n스타벅스 강남점'
    const s = suggest(parse('KB', body, at)!, body, past, cats, assets)
    const dupe = { ...past[0], amount: 12800, date: '2026-12-02' }
    expect(duplicate(s.entry, [dupe])).toBe(dupe)
    expect(duplicate(s.entry, [{ ...dupe, date: '2026-11-30' }])).toBeUndefined()
  })
})

describe('확인할 거래 알림 (원문 없이 읽은 값만)', () => {
  it('담을 값에 원문이 없고, 카드 끝자리는 자산 이름으로', () => {
    const body = '신한카드(1234)승인 김*수 9,500원(일시불)12/03 12:10 김밥천국'
    const v = inboxValues(parse('', body, at)!, body, assets)
    expect(v).toMatchObject({ kind: 'expense', amount: 9500, account: '생활 신용카드', salary: false })
    expect(JSON.stringify(v)).not.toContain('1234')
    expect(JSON.stringify(v)).not.toContain('김*수')
  })
  it('담아 둔 값으로 같은 추천 (분류 · 카드 · 급여)', () => {
    const body = '[KB] 12,800원 승인\n스타벅스 강남점'
    const v = inboxValues(parse('', body, at)!, body, assets)
    const g = suggestInbox(v, past, cats, assets)
    expect([g.quick, g.entry.category, g.entry.account]).toEqual([true, '간식,음료', '체크카드'])
    const card = suggestInbox({ ...v, account: '생활 신용카드' }, past, cats, assets)
    expect(card.entry.account).toBe('생활 신용카드')
    const pay = '입금 3,200,000원\n입금자 (주)회사급여'
    expect(suggestInbox(inboxValues(parse('', pay, at)!, pay, assets), past, cats, assets).entry.category).toBe('급여')
  })
  it('받은 시각 표시', () => {
    const now = Date.UTC(2026, 11, 9, 5, 0) // 서울 14:00
    expect(whenLabel(Date.UTC(2026, 11, 9, 3, 5), now)).toBe('오후 12:05')
    expect(whenLabel(Date.UTC(2026, 11, 8, 3, 5), now)).toBe('어제 오후 12:05')
    expect(whenLabel(Date.UTC(2026, 11, 6, 9, 30), now)).toBe('12월 6일 오후 6:30')
  })
})

describe('알림 원문 가리기 (0.63.0, 안드로이드 Matching.mask 와 같은 규칙)', async () => {
  const { maskNumbers } = await import('../src/originals')
  it('긴 번호 · 이미 가린 번호는 ••••, 금액 · 날짜 · 시각은 그대로', () => {
    expect(maskNumbers('입금 50,000원 계좌 110-123-456789 12/21 13:05')).toBe('입금 50,000원 계좌 •••• 12/21 13:05')
    expect(maskNumbers('카드 1234-56**-****-7890 승인')).toBe('카드 1234-•••• 승인')
    expect(maskNumbers('누적 1,284,500원 2026-12-21')).toBe('누적 1,284,500원 2026-12-21')
    expect(maskNumbers('우리카드(1*2*)승인 홍*동')).toBe('우리카드(1*2*)승인 홍*동')
  })
})
