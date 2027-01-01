// 0.64.2 켜 둔 채 해가 바뀌어도 '오늘'이 새 날짜로 가는지. 안드로이드 TodayTest 와 같은 장면
import { afterEach, describe, expect, it, vi } from 'vitest'
import { getView, goToday, moveMonth, rollDay } from '../src/view'

const at = (d: string) => Date.parse(`${d}T00:00:30+09:00`)

describe('오늘', () => {
  afterEach(() => { vi.useRealTimers() })
  it('12월 31일에서 1월 1일로 넘어가면 오늘 버튼은 새해 1월로', () => {
    vi.useFakeTimers(); vi.setSystemTime(at('2026-12-31'))
    goToday()
    expect(getView().month).toEqual({ y: 2026, m: 12 })
    vi.setSystemTime(at('2027-01-01'))
    goToday()
    expect(getView().month).toEqual({ y: 2027, m: 1 })
    expect(getView().selected).toBe('2027-01-01')
  })
  it('자정이 지나면 어제를 보던 화면만 오늘로 옮김', () => {
    vi.useFakeTimers(); vi.setSystemTime(at('2026-12-31'))
    goToday()
    rollDay(at('2027-01-01'))
    expect(getView()).toMatchObject({ month: { y: 2027, m: 1 }, selected: '2027-01-01', day: '2027-01-01' })
    vi.setSystemTime(at('2027-01-01'))
    moveMonth(-2)
    rollDay(at('2027-01-02'))
    expect(getView().month).toEqual({ y: 2026, m: 11 })
    vi.setSystemTime(at('2027-01-02'))
    moveMonth(2)
    expect(getView().selected).toBe('2027-01-02')
  })
})
