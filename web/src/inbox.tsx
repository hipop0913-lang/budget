// 확인할 거래 알림 (안드로이드 알림함과 같은 흐름): 단축어가 담은 문자 → 바로 저장 · 고쳐서 저장 · 제외
// 서버에는 읽은 값(금액 · 거래처 · 날짜 · 시각 · 종류)만 본인 계정에 둠. 원문은 이 기기에만 30일 (originals.ts, 0.63.0)
// 0.48.0: 처리한 알림은 지우지 않고 '처리 완료 · 제외' 탭으로 (저장 취소 · 되돌리기), 같은 거래 확인 · 취소 문자 원거래 찾기
import { useEffect, useMemo, useState } from 'preact/hooks'
import { EditorProps } from './editor'
import { Entry, Kind, SEP, assetLabel, numFmt, oneSpace, todaySeoul, addDays } from './model'
import { label } from './parser'
import { Badge, ConfirmSheet, Icon, Sheet, TopBar, toast, useStore } from './parts'
import { InboxItem, clearInboxHistory, deleteEntry, ignoreInbox, mergeRecurring, restoreInbox, saveEntry, savedInbox, unsaveInbox } from './store'
import { RecurMatch, describeMatch, forMe, matchWhy, recurMatch } from './recur'
import { getOriginal, maskNumbers, untilLabel } from './originals'
import { Dup, Suggestion, applyCancel, cancelCandidates, duplicateOf, sameInInbox, suggestInbox } from './suggest'

type Open = (p: Omit<EditorProps, 'onClose'>) => void

/** 앱과 같은 표시: 오후 2:02 · 어제 오후 2:02 · 12월 7일 오후 2:02 */
export function whenLabel(ms: number, now = Date.now()): string {
  const d = todaySeoul(ms), today = todaySeoul(now)
  const p = new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Seoul', hour: 'numeric', minute: '2-digit', hour12: false }).formatToParts(ms)
  const h = +(p.find(x => x.type === 'hour')?.value ?? 0) % 24, m = p.find(x => x.type === 'minute')?.value ?? '00'
  const hm = `${h < 12 ? '오전' : '오후'} ${h % 12 || 12}:${m}`
  return d === today ? hm : d === addDays(today, -1) ? `어제 ${hm}` : `${+d.slice(5, 7)}월 ${+d.slice(8)}일 ${hm}`
}

const kindTone = (k: number) => (k === Kind.INCOME ? 'inc' : k === Kind.TRANSFER ? 'trn' : 'exp')
const entryTitle = (e: Entry) => e.note || e.counterparty || e.category || '내역'

/** 하나씩 처리: 저장하면 알림은 '처리 완료'로 */
export function useInboxActions(open: Open) {
  const s = useStore()
  return {
    quick(it: InboxItem, g: Suggestion) { const id = saveEntry(g.entry); savedInbox(it.id, id); toast(`${g.entry.counterparty || '내역'} ${numFmt(g.entry.amount)}원을 저장했어요`) },
    edit(it: InboxItem, g: Suggestion, as?: number) {
      const e: Entry = as === undefined || as === g.entry.kind ? g.entry : { ...g.entry, kind: as, category: '', counterparty: it.party }
      open({ start: e, fromSms: { reason: as === Kind.EXPENSE ? '송금을 지출로 넣어요. 분류를 골라 주세요' : g.reason, note: as === Kind.EXPENSE ? '' : g.note, onSaved: x => savedInbox(it.id, x.id) } })
    },
    suggest: (it: InboxItem) => suggestInbox(it, s.entries, s.categories, s.assets),
  }
}

/** 홈 위쪽: 확인할 거래 알림 N건 (0건이면 안 보임) */
export function InboxBanner({ onOpen }: { onOpen: () => void }) {
  const s = useStore()
  if (!s.inbox.length) return null
  return (
    <button class="card ibx-banner" aria-label={`확인할 거래 알림 ${s.inbox.length}건, 눌러서 확인`} onClick={onOpen}>
      <span class="ic"><Icon name="bell" size={20} /></span>
      <span class="t">확인할 거래 알림</span>
      <span class="n">{s.inbox.length}건</span>
      <Icon name="right" size={18} color="var(--sub)" />
    </button>
  )
}

export function InboxPage({ onBack, onEdit, onGuide }: { onBack: () => void; onEdit: Open; onGuide: () => void }) {
  const s = useStore()
  const act = useInboxActions(onEdit)
  const [tab, setTab] = useState(0)
  const [undo, setUndo] = useState<InboxItem | null>(null)
  const [dup, setDup] = useState<{ it: InboxItem; e: Entry; d: Dup } | null>(null)
  const [cancelFor, setCancelFor] = useState<InboxItem | null>(null)
  const [askClear, setAskClear] = useState(false)
  const [orig, setOrig] = useState<string | null>(null)
  useEffect(() => { if (!undo) return; const t = setTimeout(() => setUndo(null), 6000); return () => clearTimeout(t) }, [undo])
  const icons = useMemo(() => new Map(s.categories.map(c => [`${c.income ? 1 : 0}:${c.name}`, c.icon])), [s.categories])
  const same = useMemo(() => sameInInbox(s.inbox), [s.inbox])
  // 내 알림과 비교할 정기지출: 가족 공통 · 내 것 (다른 구성원 것은 뺌)
  const mine = useMemo(() => { const ms = new Set((s.household?.members ?? []).map(m => m.uid)); return s.schedules.filter(x => forMe(x, s.user?.uid ?? '', ms)) }, [s.schedules, s.household, s.user])
  const rows = useMemo(() => s.inbox.map(it => {
    const g = act.suggest(it)
    const rm = it.kind === 'cancel' ? undefined : recurMatch(it.kind, it.amount, it.party, it.date, { schedules: mine, runs: s.runs, installments: [], parts: [] }, s.entries, todaySeoul())
    return { it, g, rm, dupe: g.entry.amount > 0 && !rm ? duplicateOf(g.entry, s.entries) : undefined }
  }), [s.inbox, s.entries, s.categories, s.assets, mine, s.runs])
  // 일괄 저장: 확실하고 다른 알림 · 기존 내역과 겹치지 않는 것, 그리고 정기지출과 확실히 같은 것(합침)
  const quick = rows.filter(r => !same.has(r.it.id) && r.it.kind !== 'cancel' && (r.rm ? r.rm.strong : r.g.quick && !r.dupe))
  const merge = (it: InboxItem, m: RecurMatch, e: Entry) => { mergeRecurring(m, e, it.id, it.party); toast(`정기지출 '${m.schedule.name}'에 합쳤어요`) }
  const quickSave = (it: InboxItem, g: Suggestion) => { const d = duplicateOf(g.entry, s.entries); if (d) setDup({ it, e: g.entry, d }); else act.quick(it, g) }
  const saveAll = () => {
    quick.forEach(r => { if (r.rm) mergeRecurring(r.rm, r.g.entry, r.it.id, r.it.party); else savedInbox(r.it.id, saveEntry(r.g.entry)) })
    const left = rows.length - quick.length
    toast(`${quick.length}건 저장했어요${left > 0 ? ` · 확인이 필요한 ${left}건은 남겨뒀어요` : ''}`)
  }
  const tabs = [`확인 대기 ${s.inbox.length}`, '처리 완료 · 제외']

  return (
    <div class="screen ibx-page">
      <TopBar title="확인할 거래 알림" onBack={onBack} />
      <div class="ibx-tabs" role="tablist">
        {tabs.map((t, i) => <button key={t} role="tab" aria-selected={tab === i} class={tab === i ? 'on' : ''} onClick={() => setTab(i)}>{t}</button>)}
      </div>
      {tab === 0 ? <>
        {rows.length === 0 ? (
          <div class="card empty" style={{ margin: '10px 0 0' }}>
            <div class="h">확인할 거래 알림이 없어요</div>
            <div class="t">카드·은행 문자가 오면 단축어가 여기에 모아 둬요.</div>
            <button class="btn ghost" style={{ marginTop: 16, background: 'var(--card2)' }} onClick={onGuide}>단축어 만들기</button>
          </div>
        ) : rows.map(({ it, g, rm }) => {
          const e = g.entry
          const root = e.category.split(SEP)[0]
          const tone = kindTone(e.kind)
          const sign = e.kind === Kind.INCOME ? '+' : e.kind === Kind.TRANSFER ? '' : '-'
          const asset = s.assets.find(a => a.name === e.account)
          const sameAs = same.get(it.id)
          const sure = g.quick && !sameAs
          return (
            <div class="card ibx" key={it.id}>
              <div class="hd"><span class="pill">문자</span><span class="when">{whenLabel(it.receivedAt)}</span>
                {getOriginal(it.id) && <button class="orig" aria-label="알림 원문 보기" onClick={() => setOrig(it.id)}>원문 ›</button>}</div>
              <div class="row">
                <Badge category={root} icon={icons.get(`${e.kind === Kind.INCOME ? 1 : 0}:${root}`) ?? ''} kind={e.kind} size={42} />
                <div class="grow">
                  <div class="t ell">{oneSpace(it.party) || label(it.kind)}</div>
                  <div class={`m ell ${!e.category && e.kind !== Kind.TRANSFER ? 'mut' : ''}`}>
                    {e.category || (e.kind === Kind.TRANSFER ? '이체' : '분류 고르기')} · {assetLabel(asset, e.account)} · {+e.date.slice(5, 7)}.{+e.date.slice(8)}{e.time && ` ${e.time}`}
                  </div>
                </div>
                <div class={`amt ${tone}`}><b>{it.amount > 0 ? `${sign}${numFmt(it.amount)}` : '금액 ?'}</b><small>{label(it.kind)}</small></div>
              </div>
              {sameAs && <div class="hint warn">ⓘ 앞의 문자와 같은 거래로 보여요 (같은 금액 · 3분 안) · 하나만 저장하세요</div>}
              {rm && <div class="ibx-recur"><span aria-hidden="true">🔁</span><div><b>정기지출 '{rm.schedule.name}'와 같아요</b><small>{describeMatch(rm, it.amount)}</small><small class="why">{matchWhy(rm, it.amount, it.party, it.date)}</small></div></div>}
              {g.note ? <div class="hint warn">ⓘ {g.note}</div> : g.reason ? <div class="hint">✨ 추천 근거: {g.reason}</div> : null}
              <div class="acts">
                {it.kind === 'cancel' ? <>
                  <button class="solid" style={{ flex: 1.4 }} onClick={() => setCancelFor(it)}>원거래 찾기</button>
                </> : it.kind === 'transfer' ? <>
                  <button class="solid" style={{ flex: 1.1 }} onClick={() => act.edit(it, g, Kind.EXPENSE)}>지출로 저장</button>
                  <button style={{ flex: 1.1 }} onClick={() => act.edit(it, g)}>이체로 저장</button>
                </> : rm ? <>
                  <button class={`solid ${tone}`} style={{ flex: 1.4 }} onClick={() => merge(it, rm, g.entry)}>합치기</button>
                  <button style={{ flex: 1.2 }} onClick={() => (g.quick ? act.quick(it, g) : act.edit(it, g))}>별도 입력</button>
                </> : <>
                  {sure && <button class={`solid ${tone}`} style={{ flex: 1.4 }} onClick={() => quickSave(it, g)}>바로 저장</button>}
                  <button class={sure ? '' : 'solid'} style={{ flex: 1.2 }} onClick={() => act.edit(it, g)}>고쳐서 저장</button>
                </>}
                <button class="off" style={{ flex: 0.7 }} onClick={() => { ignoreInbox(it.id); setUndo(it) }}>제외</button>
              </div>
            </div>
          )
        })}
        {quick.length > 0 && <button class="btn" style={{ marginTop: 14 }} onClick={saveAll}>확실한 내역만 일괄 저장 ({quick.length}건)</button>}
      </> : <>
        {s.inboxDone.length === 0 ? <div class="card empty" style={{ margin: '10px 0 0' }}><div class="h">처리한 알림이 없어요</div></div>
          : s.inboxDone.map(it => <HistoryRow key={it.id} it={it} onOriginal={() => setOrig(it.id)} />)}
        {s.inboxDone.length > 0 && <button class="ibx-clear" onClick={() => setAskClear(true)}>처리 내역 비우기</button>}
      </>}
      {undo && (
        <div class="undobar" role="status" style={{ bottom: 'calc(env(safe-area-inset-bottom) + 20px)' }}>
          <span>알림 1건을 제외했어요</span>
          <button onClick={() => { restoreInbox(undo); setUndo(null) }}>되돌리기</button>
        </div>
      )}
      {dup && (
        <Sheet onClose={() => setDup(null)}>
          <div class="ibx-dup">
            <div class="warnbox"><span aria-hidden="true">⚠</span><div><b>{dup.d.strong ? '같은 거래로 보이는 내역이 있어요' : '비슷한 내역이 있어요'}</b><small>{dup.d.why}</small></div></div>
            <EntryLine e={dup.d.entry} icons={icons} />
            <div class="acts">
              <button onClick={() => { savedInbox(dup.it.id, dup.d.entry.id); setDup(null); toast('기존 내역과 연결했어요') }}>기존 내역과 연결</button>
              <button class="solid" onClick={() => { savedInbox(dup.it.id, saveEntry(dup.e)); setDup(null); toast('별도 거래로 저장했어요') }}>별도 거래로 저장</button>
            </div>
          </div>
        </Sheet>
      )}
      {orig && <OriginalSheet id={orig} onClose={() => setOrig(null)} />}
      {cancelFor && <CancelSheet it={cancelFor} icons={icons} onClose={() => setCancelFor(null)} />}
      {askClear && <ConfirmSheet title="처리 내역을 비울까요?" text="저장하거나 제외한 알림 목록을 지워요. 가계부 내역과 확인 대기 알림은 그대로예요." confirm="비우기"
        onConfirm={() => { clearInboxHistory(); setAskClear(false) }} onClose={() => setAskClear(false)} />}
    </div>
  )
}

function EntryLine({ e, icons, right }: { e: Entry; icons: Map<string, string>; right?: string }) {
  const s = useStore()
  const root = e.category.split(SEP)[0]
  return (
    <div class="ibx-eline">
      <Badge category={root} icon={icons.get(`${e.kind === Kind.INCOME ? 1 : 0}:${root}`) ?? ''} kind={e.kind} size={36} />
      <div class="grow"><b class="ell">{entryTitle(e)}</b><small class="ell">{right ? `${e.date} · ${assetLabel(s.assets.find(a => a.name === e.account), e.account)}` : `${e.category || '미분류'} · ${e.date}`}</small></div>
      <div class="r"><b class={e.kind === Kind.INCOME ? 'inc' : 'exp'}>{numFmt(e.amount)}</b>{right && <small>{right}</small>}</div>
    </div>
  )
}

/** 처리 완료 · 제외 한 줄: 저장 취소 · 되돌리기 */
function HistoryRow({ it, onOriginal }: { it: InboxItem; onOriginal: () => void }) {
  const saved = it.status === 'saved'
  const badge = !saved ? '제외함' : it.cancelApplied || it.kind === 'cancel' ? '취소 반영' : it.merged ? '정기지출' : '저장됨'
  const canUnsave = saved && !it.cancelApplied && !it.merged && it.kind !== 'cancel' && !!it.entryId
  const canUnmerge = saved && it.merged && !!it.entryId
  return (
    <div class="card ibx-h">
      <div class="grow">
        <div class="hd"><span class="pill">문자</span><span class="when">{whenLabel(it.receivedAt)}</span>
          {getOriginal(it.id) && <button class="orig" aria-label="알림 원문 보기" onClick={onOriginal}>원문 ›</button>}</div>
        <div class="t ell">{oneSpace(it.party) || label(it.kind)}{it.amount > 0 ? ` · ${numFmt(it.amount)}원` : ''}</div>
      </div>
      <span class={`st ${saved ? 'on' : ''}`}>{badge}</span>
      {canUnsave && <button aria-label="저장한 내역 지우고 다시 확인 대기로" onClick={() => { unsaveInbox(it); toast('저장한 내역을 지우고 확인 대기로 돌렸어요') }}>저장 취소</button>}
      {canUnmerge && <button aria-label="정기지출 연결 되돌리기" onClick={() => { unsaveInbox(it); toast('연결을 풀고 확인 대기로 돌렸어요') }}>되돌리기</button>}
      {!saved && <button aria-label="다시 확인 대기로" onClick={() => restoreInbox(it)}>되돌리기</button>}
    </div>
  )
}

/** 취소 문자: 원래 내역을 골라 그만큼 빼거나(부분 취소) 지움(전액 취소) */
function CancelSheet({ it, icons, onClose }: { it: InboxItem; icons: Map<string, string>; onClose: () => void }) {
  const s = useStore()
  const list = useMemo(() => cancelCandidates(it, s.entries), [it, s.entries])
  const [again, setAgain] = useState<Entry | null>(null)
  const apply = (e: Entry, force: boolean) => {
    const r = applyCancel(e, it.amount, it.date, force)
    if (r.type === 'already') { setAgain(e); return }
    if (r.type === 'tooMuch') { toast(`취소 금액이 남은 금액(${numFmt(r.remaining)}원)보다 커요`); return }
    if (r.type === 'remove') { deleteEntry(e.id); toast('전액 취소라 원래 내역을 지웠어요') }
    else { saveEntry(r.updated); toast(`원래 내역을 ${numFmt(r.updated.amount)}원으로 줄였어요`) }
    savedInbox(it.id, e.id, { cancelApplied: true })
    onClose()
  }
  return <>
    <Sheet title="원거래 찾기" onClose={onClose}>
      <div class="ibx-cancel">
        <div class="sub">취소 {numFmt(it.amount)}원 · {it.date}{it.party ? ` · ${it.party}` : ''}</div>
        <div class="mut">고른 내역에서 취소 금액만큼 빼요. 금액이 같으면 전액 취소라 그 내역을 지워요.</div>
        {list.length === 0 ? <div class="sub" style={{ padding: '12px 0' }}>90일 안에 맞는 지출이 없어요</div>
          : <div class="list">{list.map(e => (
            <button key={e.id} onClick={() => apply(e, false)}>
              <EntryLine e={e} icons={icons} right={e.amount === it.amount ? '전액 취소' : `→ ${numFmt(e.amount - it.amount)}`} />
            </button>
          ))}</div>}
      </div>
    </Sheet>
    {again && <ConfirmSheet title="이미 반영된 취소일 수 있어요" text={`이 내역에 같은 날 같은 금액(${numFmt(it.amount)}원) 취소가 이미 반영돼 있어요. 같은 문자를 두 번 받았다면 제외하세요.`}
      confirm="그래도 반영" onConfirm={() => { const e = again; setAgain(null); apply(e, true) }} onClose={() => setAgain(null)} />}
  </>
}

export type Collected =
  | { status: 'saved' | 'same' | 'later'; item: { amount: number; party: string; kind: string } }
  | { status: 'none' }

/** 단축어로 연 사파리 화면: 담았어요 */
export function CollectedScreen({ c, onInbox, onHome, onWrite }: { c: Collected; onInbox: () => void; onHome: () => void; onWrite: () => void }) {
  const s = useStore()
  if (c.status === 'none') return (
    <div class="center collected">
      <div>
        <div class="mark gray"><Icon name="info" size={34} /></div>
        <div class="h">거래 문자를 찾지 못했어요</div>
        <p class="sub">금액이나 승인·입금 같은 말이 없어서 담지 않았어요.<br />거래가 맞다면 직접 적어 주세요.</p>
        <div class="col">
          <button class="btn" onClick={onWrite}>직접 입력</button>
          <button class="btn ghost" onClick={onHome}>가계부 열기</button>
        </div>
      </div>
    </div>
  )
  const { item } = c
  const n = s.inbox.length
  return (
    <div class="center collected">
      <div>
        <div class="mark"><Icon name="check" size={36} color="#fff" /></div>
        <div class="h">{c.status === 'same' ? '이미 담아 둔 문자예요' : '확인할 거래 알림에 추가했어요'}</div>
        <div class="what">
          <b>{item.amount > 0 ? `${numFmt(item.amount)}원` : '금액 ?'}</b>
          <span>{oneSpace(item.party) || label(item.kind)}</span>
        </div>
        <p class="sub">
          {c.status === 'later' ? '인터넷이 연결되면 올라가요. 이 화면은 그대로 두거나 나중에 다시 열어 주세요.'
            : <>이 창은 닫아도 돼요.<br />홈 화면의 moa.에서 {n > 1 ? `모인 ${n}건을 ` : ''}한 번에 확인할 수 있어요.</>}
        </p>
        <div class="col">
          <button class="btn" onClick={onInbox}>지금 확인하기</button>
          <button class="btn ghost" onClick={onHome}>가계부 열기</button>
        </div>
      </div>
    </div>
  )
}

/** 알림 원문 (0.63.0, 시안 ②): 이 기기에만. 카드 · 계좌번호는 가려 두고 눌러야 보임 */
export function OriginalSheet({ id, onClose }: { id: string; onClose: () => void }) {
  const [reveal, setReveal] = useState(false)
  const o = getOriginal(id)
  if (!o) return null
  return (
    <Sheet title="알림 원문" onClose={onClose}>
      <div class="orig-sheet">
        <div class="tt"><span class="when">받은 시각 {whenLabel(o.at)}</span><button onClick={() => setReveal(!reveal)}>{reveal ? '번호 가리기' : '가린 번호 보기'}</button></div>
        <div class="raw">{reveal ? o.text : maskNumbers(o.text)}</div>
        <small>이 기기에만 · {untilLabel(o)}까지</small>
      </div>
    </Sheet>
  )
}
