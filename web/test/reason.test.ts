import { describe, expect, it } from 'vitest'
import { reason } from '../src/store'

describe('초대 코드 실패 까닭', () => {
  it('서버 응답 없음은 연결 안내 + 코드', () => {
    expect(reason({ code: 'timeout' })).toBe('서버에 연결하지 못했어요. 인터넷 연결을 확인해 주세요 (timeout)')
    expect(reason({ code: 'unavailable' })).toContain('(unavailable)')
  })
  it('권한 · 저장소 · 모르는 것', () => {
    expect(reason({ code: 'permission-denied' })).toBe('권한이 없어요 (permission-denied)')
    expect(reason({ code: 'failed-precondition' })).toContain('다른 탭')
    expect(reason(new Error('x'))).toBe('문제가 생겼어요 (unknown)')
  })
})
