import { describe, expect, it } from 'vitest'
import { evaluate, hasOp, press, pretty } from '../src/calc'
import { javaHash, josa, periodEnd, periodOf, periodStart, todaySeoul, toneIndex } from '../src/model'

describe('안드로이드와 같은 계산', () => {
  it('자바 hashCode (분류 색)', () => {
    // jshell 로 구한 값
    expect(javaHash('식비')).toBe(1595143)
    expect(javaHash('생활비')).toBe(49197317)
    expect(javaHash('교통/차량')).toBe(-373850997)
    expect(javaHash('경조사/회비')).toBe(608611150)
    expect(toneIndex('경조사/회비', 0)).toBe(5) // 4 는 수입 몫
    expect(toneIndex('급여', 1)).toBe(4)
  })
  it('한 달 기간 (시작일)', () => {
    expect(periodStart({ y: 2026, m: 12 }, 1)).toBe('2026-12-01')
    expect(periodEnd({ y: 2026, m: 12 }, 25)).toBe('2027-01-24')
    expect(periodOf('2026-12-24', 25)).toEqual({ y: 2026, m: 11 })
    expect(periodOf('2026-12-25', 25)).toEqual({ y: 2026, m: 12 })
    expect(periodStart({ y: 2027, m: 2 }, 31)).toBe('2027-02-28')
  })
  it('서울 오늘', () => { expect(todaySeoul(Date.UTC(2026, 11, 3, 15, 30))).toBe('2026-12-04') })
  it('조사', () => { expect(josa('엄마', '이', '가')).toBe('엄마가'); expect(josa('지훈', '이', '가')).toBe('지훈이') })
})

describe('계산기 소수점 (0.62.0, 안드로이드 CalcTest.decimals 와 같은 값)', () => {
  const type = (...ks: string[]) => ks.reduce((s, k) => press(s, k), '')
  it('예산 × 0.8, 점 한 번, 둘째 자리까지, 원 단위 반올림', () => {
    expect(type('2', '5', '00', '00', '0', '*', '.', '8')).toBe('2500000*0.8')
    expect(evaluate('2500000*0.8')).toBe(2_000_000)
    expect(type('.', '8')).toBe('0.8')
    expect(type('1', '2', '.', '.', '5')).toBe('12.5')
    expect(type('1', '.', '2', '5', '9')).toBe('1.25')
    expect(type('1', '.', '00', '0')).toBe('1.00')
    expect(hasOp('12.5')).toBe(true)
    expect(evaluate('12.5')).toBe(13)
    expect(evaluate('46000/3')).toBe(15_333)
    expect(evaluate('1000*1.25')).toBe(1_250)
    expect(pretty('2500000*0.8')).toBe('2,500,000 × 0.8')
    expect(pretty('1234.')).toBe('1,234.')
    expect(evaluate('1.2.3')).toBe(null)
  })
})
