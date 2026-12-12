import { expect, it } from 'vitest'
import { newMessageKey, openMessage, sealMessage, hideNumbers } from '../src/message'
import { parsePasted, splitMessages } from '../src/parser'

const at = Date.UTC(2026, 11, 12)
const talk = '[카카오페이] [오후 8:12] 결제 완료\n\n■ 결제 금액 : 12,300원\n■ 결제처 : 초록카페\n■ 결제일시 : 2026.12.12 20:09\n잔액 150,000원'
it('알림톡의 결제 정보와 표시 시각을 구별한다', () => {
  expect(parsePasted(talk, at)).toMatchObject({ amount: 12300, party: '초록카페', time: '20:09', date: '2026-12-12', kind: 'expense' })
})
it('알림톡의 빈 줄을 보존하고 다른 발신자와 문자를 분리한다', () => {
  const second = '[카카오뱅크] [오후 9:11] 홍길동님이 3,000원을 보냈어요'
  const third = '[Web발신]\n승인 5,000원 12/12'
  expect(splitMessages([talk, second, third].join('\r\n'), at)).toEqual([talk, second, third])
  expect(parsePasted(second, at)).toMatchObject({ amount: 3000, kind: 'income', party: '홍길동', time: '21:11' })
})
it('인증번호 메시지는 무시한다', () => {
  expect(parsePasted('[카카오페이] [오전 9:10] 결제 인증번호 123456 12,300원', at)).toBeNull()
})
it('원문에서 거래 시각과 원화 금액은 보이고 번호는 가린다', () => {
  expect(hideNumbers('카드(1234) 12/12 20:09\n123-456-123456 12,300원')).toBe('카드(••••) 12/12 20:09\n•••-•••-•••••• 12,300원')
})
it('같은 원문도 서로 다른 암호문으로 저장하고 다른 계정이나 알림으로는 복호화하지 못한다', async () => {
  const key = newMessageKey(), id = 'W/alert'
  const sealed = await sealMessage(key, id, talk)
  expect(sealed).not.toContain('카카오')
  expect(await sealMessage(key, id, talk)).not.toBe(sealed)
  expect(await openMessage(key, id, sealed)).toBe(talk)
  await expect(openMessage(key, 'other/alert', sealed)).rejects.toThrow()
  await expect(openMessage(newMessageKey(), id, sealed)).rejects.toThrow()
})
