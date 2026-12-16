// 정기지출 회차 창 (0.51.0): 홈의 '다가오는 정기지출' 줄을 누르면. 안드로이드 OccurrenceSheet 와 같은 구성
// 맞을 만한 알림과 연결 · 이대로 입력 · 금액 고치기(입력 화면) · 이번 달 건너뛰기
// 0.53.0: 정기·할부 일정 줄에서도 열림. 이미 적은 내역과 연결 · 입력된 회차는 연결 풀기 · 건너뛴 회차는 건너뛰기 취소
import { useMemo } from 'preact/hooks'
import { WEEKDAYS, daysBetween, numFmt, titleOf, todaySeoul, weekday } from './model'
import { Freq, Recur, Schedule, entryCandidates, freeEntries, occurrenceCandidates } from './recur'
import { Sheet, toast, useOwnership, useStore } from './parts'
import { confirmRun, linkEntry, linkOccurrence, skipRun, unlinkRun, unskipRun } from './store'
import { whenLabel } from './inbox'

export function OccurrenceSheet({ s, date, onEdit, onClose }: { s: Schedule; date: string; onEdit: () => void; onClose: () => void }) {
  const st = useStore()
  const cands = useMemo(() => occurrenceCandidates(s, date, st.inbox.filter(i => i.kind !== 'cancel')), [st.inbox, s, date])
  const run = st.runs.find(r => r.schedule === s.id && r.date === date)
  const linked = run?.state === 'done' ? st.entries.find(e => e.id === run.entry) : undefined
  const written = useMemo(() => entryCandidates(s, date, freeEntries(st.entries, st)), [st.entries, st.runs, st.parts, s, date])
  const d = daysBetween(todaySeoul(), date)
  const when = d < 0 ? `${-d}일 지남` : d === 0 ? '오늘' : `D-${d}`
  const who = useOwnership().scheduleOwner(s)
  const sub = [`${+date.slice(5, 7)}월 ${+date.slice(8)}일 (${when})`, `${numFmt(s.amount)}원`, s.account && s.account !== '미지정' ? s.account : '', who ?? '',
    run?.state === 'done' ? '입력됨' : run?.state === 'skipped' ? '건너뜀' : ''].filter(Boolean).join(' · ')
  const done = (t: string) => { onClose(); toast(t) }
  return (
    <Sheet title={s.name} text={sub} onClose={onClose}>
      {run?.state === 'done' ? <>
        <div class="oc-lbl">연결된 내역</div>
        {linked ? (
          <div class="oc-cand">
            <div class="grow">
              <div class="hd"><span class="pill">내역</span><span class="when">{shortDay(linked.date)}</span></div>
              <div class="t ell">{titleOf(linked)} · {numFmt(linked.amount)}원</div>
            </div>
            <button class="oc-link gray" aria-label="이 내역과 연결 풀기" onClick={() => { unlinkRun(s, date, linked.id); done('연결을 풀었어요') }}>연결 풀기</button>
          </div>
        ) : <>
          <div class="oc-none">연결된 내역을 찾지 못했어요</div>
          <button class="textbtn" onClick={() => { unlinkRun(s, date, ''); done('확인 대기로 바꿨어요') }}>다시 확인 대기로</button>
        </>}
      </> : <>
      {written.length > 0 && <div class="oc-lbl">이미 적은 내역</div>}
      {written.slice(0, 3).map(({ item, why }) => (
        <div key={item.id} class="oc-cand">
          <div class="grow">
            <div class="hd"><span class="pill">내역</span><span class="when">{shortDay(item.date)}</span></div>
            <div class="t ell">{titleOf(item)} · {numFmt(item.amount)}원</div>
            <div class="why">{why}</div>
          </div>
          <button class="oc-link" aria-label="이 내역과 연결" onClick={() => { linkEntry(s, date, item); done('이미 적은 내역과 연결했어요') }}>연결</button>
        </div>
      ))}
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
      {run?.state === 'skipped'
        ? <button class="textbtn" onClick={() => { unskipRun(s, date); done('건너뛰기를 취소했어요') }}>건너뛰기 취소</button>
        : <button class="textbtn" onClick={() => { skipRun(s, date); done('이번에는 건너뛰어요') }}>{s.freq === Freq.MONTHLY ? '이번 달 건너뛰기' : '이번 회차 건너뛰기'}</button>}
      </>}
    </Sheet>
  )
}

/** 12.10. 목 */
const shortDay = (d: string) => `${+d.slice(5, 7)}.${+d.slice(8)}. ${WEEKDAYS[weekday(d)]}`
