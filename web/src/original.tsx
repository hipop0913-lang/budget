import { useEffect, useState } from 'preact/hooks'
import { Sheet } from './parts'
import { label, Parsed } from './parser'
import { numFmt } from './model'
import { hideNumbers } from './message'
import { InboxItem, readOriginal } from './store'

type Source = { item: InboxItem } | { text: string; item: Parsed }
export function Original({ source, onClose }: { source: Source; onClose: () => void }) {
  const [body, setBody] = useState('text' in source ? source.text : '')
  const [error, setError] = useState(false)
  const [show, setShow] = useState(false)
  const item = source.item
  useEffect(() => {
    let active = true
    if (!('text' in source)) readOriginal(source.item).then(t => { if (active) setBody(t) }).catch(() => { if (active) setError(true) })
    const hide = () => { if (document.hidden) onClose() }
    document.addEventListener('visibilitychange', hide)
    return () => { active = false; document.removeEventListener('visibilitychange', hide) }
  }, [])
  const masked = hideNumbers(body)
  const received = 'receivedAt' in item && item.receivedAt
    ? new Date(item.receivedAt).toLocaleString('ko-KR', { timeZone: 'Asia/Seoul', month: 'long', day: 'numeric', hour: 'numeric', minute: '2-digit' }) : ''
  return <Sheet title="알림 원문" onClose={onClose}>
    <div class="msg-head">
      <span class="msg-tag">{'text' in source ? '붙여넣기' : '문자'}</span>
      {received && <span>받은 시각 {received}</span>}
      {masked !== body && <button class="msg-action" aria-pressed={show} onClick={() => setShow(!show)}>{show ? '번호 가리기' : '가린 번호 보기'}</button>}
    </div>
    <div class="msg-body">{error ? '원문을 열지 못했어요. 연결을 확인하고 다시 열어 주세요.' : !body ? '불러오는 중…' : show ? body : masked}</div>
    <p class="small sub">읽은 값 · {[label(item.kind), item.amount ? numFmt(item.amount) + '원' : '', item.date + ' ' + item.time, hideNumbers(item.party)].filter(Boolean).join(' · ')}</p>
    {!('text' in source) && <p class="small sub">단축어가 보내기 전에 지운 내용은 표시되지 않아요.</p>}
  </Sheet>
}
