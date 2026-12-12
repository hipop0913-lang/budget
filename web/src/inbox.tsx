// 확인할 거래 알림 (안드로이드 알림함과 같은 흐름): 단축어가 담은 문자 → 바로 저장 · 고쳐서 저장 · 제외
import { Original } from './original'
import { useEffect, useMemo, useState } from 'preact/hooks'
import { EditorProps } from './editor'
import { Entry, Kind, SEP, assetLabel, numFmt, todaySeoul, addDays } from './model'
import { label } from './parser'
import { Badge, Icon, TopBar, toast, useStore } from './parts'
import { InboxItem, linkRecurringInbox, removeInbox, restoreInbox, saveEntry } from './store'
import { Suggestion, duplicate, suggestInbox } from './suggest'
import { recurringCandidates, recurringEntry, RecurringInboxMatch } from './recurring-inbox'

type Open = (p: Omit<EditorProps, 'onClose'>) => void

/** 오늘 14:02 · 어제 09:10 · 12.7 18:30 */
export function whenLabel(ms: number, now = Date.now()): string {
  const d = todaySeoul(ms), today = todaySeoul(now)
  const hm = new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Seoul', hour: '2-digit', minute: '2-digit', hour12: false }).format(ms)
  const day = d === today ? '오늘' : d === addDays(today, -1) ? '어제' : `${+d.slice(5, 7)}.${+d.slice(8)}`
  return `${day} ${hm}`
}

const kindTone = (k: number) => (k === Kind.INCOME ? 'inc' : k === Kind.TRANSFER ? 'trn' : 'exp')

/** 하나씩 처리: 저장하면 알림을 지움 */
export function useInboxActions(open: Open) {
  const s = useStore()
  const done = (it: InboxItem) => removeInbox(it.id)
  return {
    quick(it: InboxItem, g: Suggestion) { saveEntry(g.entry); done(it); toast(`${g.entry.counterparty || '내역'} ${numFmt(g.entry.amount)}원을 저장했어요`) },
    edit(it: InboxItem, g: Suggestion, as?: number) {
      const e: Entry = as === undefined || as === g.entry.kind ? g.entry : { ...g.entry, kind: as, category: '', counterparty: it.party }
      open({ start: e, fromSms: { reason: as === Kind.EXPENSE ? '송금을 지출로 넣어요. 분류를 골라 주세요' : g.reason, note: as === Kind.EXPENSE ? '' : g.note, onSaved: () => done(it) } })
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
  const [undo, setUndo] = useState<InboxItem | null>(null)
  const [sourceId, setSourceId] = useState('')
  const source = s.inbox.find(x => x.id === sourceId)
  const [linking, setLinking] = useState('')
  useEffect(() => { if (!undo) return; const t = setTimeout(() => setUndo(null), 6000); return () => clearTimeout(t) }, [undo])
  const icons = useMemo(() => new Map(s.categories.map(c => [`${c.income ? 1 : 0}:${c.name}`, c.icon])), [s.categories])
  const rows = useMemo(() => s.inbox.map(it => {
    const g = act.suggest(it)
    const dupe = g.entry.amount > 0 ? duplicate(g.entry, s.entries) : undefined
    const candidates = recurringCandidates(it, s.schedules, todaySeoul())
    const candidate = candidates.length === 1 ? candidates[0] : undefined
    const match = candidate && !dupe && !s.entries.some(e => e.id === recurringEntry(it, candidate).id) &&
      !s.runs.some(r => r.schedule === candidate.schedule.id && r.date === candidate.due && r.state !== 'pending')
      ? candidate : undefined
    return { it, g, dupe, match, hasCandidates: candidates.length > 0 }
  }), [s.inbox, s.entries, s.categories, s.assets, s.schedules, s.runs])
  const quick = rows.filter(r => r.g.quick && !r.dupe && !r.hasCandidates)

  async function link(it: InboxItem, match: RecurringInboxMatch) {
    if (linking) return
    setLinking(it.id)
    try {
      const saved = await linkRecurringInbox(it, match)
      toast(saved ? '지출을 저장하고 정기지출을 완료했어요' : '연결할 수 없어요. 알림과 정기지출 상태를 확인해 주세요')
    } catch {
      toast('연결을 저장하지 못했어요. 인터넷 연결을 확인하고 다시 시도해 주세요')
    } finally {
      setLinking('')
    }
  }

  return (
    <div class="screen ibx-page">
      <TopBar title="확인할 거래 알림" onBack={onBack} />
      <p class="sub small" style={{ margin: '2px 8px 12px' }}>단축어로 받은 카드·은행 문자예요. 원문은 내 계정에서만 볼 수 있고 저장하거나 제외하면 사라져요.</p>
      {quick.length > 0 && <>
        <button class="btn" onClick={() => { quick.forEach(r => { saveEntry(r.g.entry); removeInbox(r.it.id) }); toast(`${quick.length}건을 저장했어요`) }}>
          확실한 내역만 한 번에 저장 ({quick.length}건)
        </button>
        {rows.length > quick.length && <p class="sub small" style={{ margin: '8px 8px 0' }}>확인이 필요한 {rows.length - quick.length}건은 남겨요.</p>}
      </>}
      {rows.length === 0 ? (
        <div class="card empty" style={{ margin: '10px 0 0' }}>
          <div class="h">확인할 거래 알림이 없어요</div>
          <div class="t">카드·은행 문자가 오면 단축어가 여기에 모아 둬요.</div>
          <button class="btn ghost" style={{ marginTop: 16, background: 'var(--card2)' }} onClick={onGuide}>단축어 만들기</button>
        </div>
      ) : rows.map(({ it, g, dupe, match, hasCandidates }) => {
        const e = g.entry
        const root = e.category.split(SEP)[0]
        const tone = kindTone(e.kind)
        const sign = e.kind === Kind.INCOME ? '+' : e.kind === Kind.TRANSFER ? '' : '-'
        const asset = s.assets.find(a => a.name === e.account)
        const sure = g.quick && !dupe && !hasCandidates
        const assignee = match && s.household?.members.find(m => m.uid === s.scheduleAssignees.get(match.schedule.id))?.name
        return (
          <div class="card ibx" key={it.id}>
            <div class="hd"><span class="pill">문자</span><span class="when">{whenLabel(it.receivedAt)}</span>
              {it.sealed && <button class="msg-action" onClick={() => setSourceId(it.id)}>원문 <Icon name="right" size={14} /></button>}
            </div>
            <div class="row">
              <Badge category={root} icon={icons.get(`${e.kind === Kind.INCOME ? 1 : 0}:${root}`) ?? ''} kind={e.kind} size={42} />
              <div class="grow">
                <div class="t ell">{it.party || label(it.kind)}</div>
                <div class={`m ell ${!e.category && e.kind !== Kind.TRANSFER ? 'mut' : ''}`}>
                  {e.category || (e.kind === Kind.TRANSFER ? '이체' : '분류 고르기')} · {assetLabel(asset, e.account)} · {+e.date.slice(5, 7)}.{+e.date.slice(8)}{e.time && ` ${e.time}`}
                </div>
              </div>
              <div class={`amt ${tone}`}><b>{it.amount > 0 ? `${sign}${numFmt(it.amount)}` : '금액 ?'}</b><small>{label(it.kind)}</small></div>
            </div>
            {dupe && <div class="hint warn">ⓘ 같은 금액 내역이 이미 있어요 · {+dupe.date.slice(5, 7)}.{+dupe.date.slice(8)} {dupe.counterparty || dupe.note || dupe.category || ''}</div>}
            {g.note ? <div class="hint warn">ⓘ {g.note}</div> : g.reason ? <div class="hint">추천 근거: {g.reason}</div> : null}
            {match ? <div class="ibx-recur">
              <span class="sub small">연결할 정기지출</span>
              <div class="ibx-recur-title"><strong>{match.schedule.name}</strong>{assignee && <span class="pill">{assignee} 담당</span>}</div>
              <span class="sub small">{+match.due.slice(5, 7)}월 {+match.due.slice(8)}일 예정 · {numFmt(match.schedule.amount)}원</span>
              <span class="sub small">{match.reason}</span>
              <button class="btn" disabled={!!linking} onClick={() => void link(it, match)}>{linking === it.id ? '연결 중…' : '연결하고 저장'}</button>
            </div> : hasCandidates && <div class="hint">정기지출 후보 또는 기존 내역을 확인해 주세요</div>}
            <div class="acts">
              {it.kind === 'transfer' ? <>
                <button class="solid" style={{ flex: 1.1 }} onClick={() => act.edit(it, g, Kind.EXPENSE)}>지출로 저장</button>
                <button style={{ flex: 1.1 }} onClick={() => act.edit(it, g)}>이체로 저장</button>
              </> : <>
                {sure && <button class={`solid ${tone}`} style={{ flex: 1.4 }} onClick={() => act.quick(it, g)}>바로 저장</button>}
                <button class={sure || match ? '' : 'solid'} style={{ flex: 1.2 }} disabled={linking === it.id} onClick={() => act.edit(it, g)}>{match ? '별도 내역으로 저장' : '고쳐서 저장'}</button>
              </>}
              <button class="off" style={{ flex: 0.7 }} disabled={linking === it.id} onClick={() => { removeInbox(it.id); setUndo(it) }}>제외</button>
            </div>
          </div>
        )
      })}
      {source && <Original key={source.id} source={{ item: source }} onClose={() => setSourceId('')} />}
      {undo && (
        <div class="undobar" role="status" style={{ bottom: 'calc(env(safe-area-inset-bottom) + 20px)' }}>
          <span>알림 1건을 제외했어요</span>
          <button onClick={() => { restoreInbox(undo); setUndo(null) }}>되돌리기</button>
        </div>
      )}
    </div>
  )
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
          <button class="btn" onClick={onWrite}>직접 적기</button>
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
        <div class="h">{c.status === 'same' ? '이미 담아 둔 문자예요' : '확인할 거래 알림에 담았어요'}</div>
        <div class="what">
          <b>{item.amount > 0 ? `${numFmt(item.amount)}원` : '금액 ?'}</b>
          <span>{item.party || label(item.kind)}</span>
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
