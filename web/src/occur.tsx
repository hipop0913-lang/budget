// 정기지출 회차 창 (0.51.0): 홈의 '다가오는 정기지출' 줄을 누르면. 안드로이드 OccurrenceSheet 와 같은 구성
// 맞을 만한 알림과 연결 · 이대로 입력 · 금액 고치기(입력 화면) · 이번 달 건너뛰기
import { useMemo } from 'preact/hooks'
import { daysBetween, numFmt, todaySeoul } from './model'
import { Freq, Recur, Schedule, occurrenceCandidates } from './recur'
import { Sheet, toast, useOwnership, useStore } from './parts'
import { confirmRun, linkOccurrence, skipRun } from './store'
import { whenLabel } from './inbox'

export function OccurrenceSheet({ s, date, onEdit, onClose }: { s: Schedule; date: string; onEdit: () => void; onClose: () => void }) {
  const st = useStore()
  const cands = useMemo(() => occurrenceCandidates(s, date, st.inbox.filter(i => i.kind !== 'cancel')), [st.inbox, s, date])
  const d = daysBetween(todaySeoul(), date)
  const when = d < 0 ? `${-d}일 지남` : d === 0 ? '오늘' : `D-${d}`
  const who = useOwnership().scheduleOwner(s)
  const sub = [`${+date.slice(5, 7)}월 ${+date.slice(8)}일 (${when})`, `${numFmt(s.amount)}원`, s.account && s.account !== '미지정' ? s.account : '', who ?? ''].filter(Boolean).join(' · ')
  const done = (t: string) => { onClose(); toast(t) }
  return (
    <Sheet title={s.name} text={sub} onClose={onClose}>
      <div class="oc-lbl">맞을 만한 알림</div>
      {!cands.length && <div class="oc-none">앞뒤 7일 안에 맞을 만한 알림이 없어요</div>}
      {cands.slice(0, 4).map(({ item, why }) => (
        <div key={item.id} class="oc-cand">
          <div class="grow">
            <div class="hd"><span class="pill">문자</span><span class="when">{whenLabel(item.receivedAt)}</span></div>
            <div class="t ell">{item.party || '알림'} · {numFmt(item.amount)}원</div>
            <div class="why">{why}</div>
          </div>
          <button class="oc-link" aria-label="이 알림과 연결" onClick={() => done(linkOccurrence(item, s, date) ? '알림과 연결했어요' : '이미 처리한 회차예요')}>연결</button>
        </div>
      ))}
      <div class="btns">
        <button class="sbtn gray" onClick={onEdit}>금액 고치기</button>
        <button class="sbtn" onClick={() => { confirmRun(s, date, Recur.entryOf(s, date)); done(`${numFmt(s.amount)}원을 입력했어요`) }}>이대로 입력</button>
      </div>
      <button class="textbtn" onClick={() => { skipRun(s, date); done('이번에는 건너뛰어요') }}>{s.freq === Freq.MONTHLY ? '이번 달 건너뛰기' : '이번 회차 건너뛰기'}</button>
    </Sheet>
  )
}
