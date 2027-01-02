// 정기·할부 (안드로이드 ui/recur/RecurScreen · ScheduleEditor · InstallmentDetail)
import { useMemo, useState } from 'preact/hooks'
import { recurOf } from './budget'
import { AssetPicker, CategoryPicker, DayPicker } from './editor'
import { useAssetNames, useIcons } from './home'
import { Entry, Kind, WEEKDAYS, YM, addMonths, numFmt, periodEnd, periodOf, periodStart, rootOf, todaySeoul, weekday } from './model'
import { Badge, ConfirmSheet, Icon, Segmented, Sheet, Tag, Toggle, TopBar, Tone, toast, useOwnership, useStore } from './parts'
import { Freq, Installment, LooseInstallment, Mode, PlanCalc, PlanItem, PlanStatus, Recur, Schedule, historyAverage, looseInstallments, planLine, scheduleHistory } from './recur'
import { OccurrenceSheet } from './occur'
import { bindInstallment, deleteInstallment, deleteSchedule, payOffInstallment, saveSchedule, skipRun, stopInstallment } from './store'

const won = (v: number) => `${numFmt(v)}원`
const md = (d: string) => `${+d.slice(5, 7)}월 ${+d.slice(8)}일`

export function RecurPage({ onBack, onSchedule, onInstallment, onConfirm, onOccurrence, onNewEntry }: {
  onBack: () => void; onSchedule: (s: Schedule | null) => void; onInstallment: (i: Installment) => void
  onConfirm: (s: Schedule, date: string) => void; onOccurrence: (s: Schedule, date: string) => void; onNewEntry: () => void
}) {
  const s = useStore()
  const own = useOwnership()
  const today = todaySeoul()
  const [month, setMonth] = useState<YM>(() => periodOf(today, s.monthStart))
  const [tab, setTab] = useState(0) // 0 전체 · 1 정기 · 2 할부
  const [adding, setAdding] = useState(false)
  const [showEnded, setShowEnded] = useState(false)
  const [showAll, setShowAll] = useState(false) // 정기·반복 · 할부 전체 목록 (0.66.0: 접어 둠)
  const icons = useIcons()
  const r = useMemo(() => recurOf(s), [s.schedules, s.runs, s.installments, s.parts])
  const from = periodStart(month, s.monthStart), to = periodEnd(month, s.monthStart)
  const plan = useMemo(() => PlanCalc.plan(r, from, to, today, s.entries), [r, from, to, today, s.entries])
  const active = r.installments.filter(i => !PlanCalc.finished(i, r))
  const loose = useMemo(() => looseInstallments(s.entries, r, today), [s.entries, r, today])
  const ended = r.installments.filter(i => PlanCalc.finished(i, r))
  const shown = tab === 1 ? plan.items.filter(i => i.schedule) : tab === 2 ? plan.items.filter(i => i.installment) : plan.items
  const iconOf = (kind: number, category: string) => icons({ kind, category })
  const cur = shown.filter(i => !i.overdue)
  const late = shown.filter(i => i.overdue)
  const [total, paid] = tab === 1 ? PlanCalc.sum(cur) : [plan.total, plan.paid]
  const approx = tab === 1 ? PlanCalc.approx(cur) : plan.approx
  const moved = tab === 1 ? PlanCalc.transfer(cur) : plan.transfer
  const ya = approx ? '약 ' : ''
  const row = (p: PlanItem) => <PlanRow key={`${p.schedule?.id}-${p.installment?.id}-${p.part}-${p.date}`} p={p} icon={iconOf(p.kind, p.schedule?.category ?? p.installment?.category ?? '')}
    onClick={() => (p.schedule ? onOccurrence(p.schedule, p.date) : p.installment && onInstallment(p.installment))}
    onConfirm={() => p.schedule && onConfirm(p.schedule, p.date)} onSkip={() => p.schedule && skipRun(p.schedule, p.date)} />
  const listCount = r.schedules.length + (tab === 0 ? r.installments.length : 0)

  return (
    <div class="page">
      <TopBar title="정기·할부" onBack={onBack} right={<button class="addpill" aria-label="정기·할부 추가" onClick={() => setAdding(true)}><Icon name="plus" size={16} /><span>추가</span></button>} />
      <div class="tabs3" role="tablist">
        {['전체', `정기 ${r.schedules.length}`, `할부 ${active.length}`].map((l, k) => (
          <button key={k} role="tab" aria-selected={tab === k} class={tab === k ? 'on' : ''} onClick={() => setTab(k)}>{l}</button>
        ))}
      </div>

      {tab !== 2 && (
        <div class="card box first">
          <div class="row">
            <span class="k grow">{tab === 1 ? `${month.m}월 정기지출` : `${month.m}월 납부 예정액`}</span>
            <button class="icon-btn" style={{ width: 32, height: 32, color: 'var(--sub)' }} aria-label="이전 달" onClick={() => setMonth(addMonths(month, -1))}><Icon name="left" size={16} /></button>
            <button class="icon-btn" style={{ width: 32, height: 32, color: 'var(--sub)' }} aria-label="다음 달" onClick={() => setMonth(addMonths(month, 1))}><Icon name="right" size={16} /></button>
          </div>
          <div class="big2 rtotal">{ya}{won(total)}</div>
          <div class="sub rpaid">낸 돈 {numFmt(paid)} · 남은 {ya}{numFmt(total - paid)}</div>
          {total > 0 && <div class="sbar" style={{ height: 10, marginTop: 12 }} aria-label={`낸 돈 ${won(paid)}, 남은 돈 ${ya}${won(total - paid)}`}>
            <div style={{ width: `${Math.min(100, (paid * 100) / total)}%`, background: 'var(--inc)', borderRadius: 5 }} />
          </div>}
          {moved > 0 && <div class="sub rmoved">저축·이체 {won(moved)}은 따로</div>}
        </div>
      )}
      {tab === 2 && <InstallmentSummary month={month} active={active} />}
      {tab !== 1 && loose.length > 0 && <LooseCard list={loose} />}

      {tab !== 2 && <>
        {late.length > 0 && <><div class="sec">지난달 확인 안 한 것</div>{late.map(row)}</>}
        <div class="sec">이번 달 일정</div>
        {cur.length === 0 && <div class="secnote">이 달에는 일정이 없어요</div>}
        {cur.map(row)}
      </>}
      {tab !== 2 && listCount > 0 && (
        <button class="rfold" aria-expanded={showAll} onClick={() => setShowAll(!showAll)}>
          <b class="grow">{tab === 0 && r.installments.length ? `정기·반복 ${r.schedules.length}개 · 할부 ${r.installments.length}건` : `정기·반복 전체 ${r.schedules.length}개`}</b>
          <span>{showAll ? '접기' : '펼치기'}</span><Icon name={showAll ? 'up' : 'down'} size={14} />
        </button>
      )}
      {tab !== 2 && showAll && r.schedules.length > 0 && <>
        <div class="sec">정기·반복 {r.schedules.length}개</div>
        {r.schedules.map(x => <ListRow key={x.id} icon={iconOf(x.kind, x.category)} root={rootOf(x.category)} kind={x.kind} title={x.name + (x.enabled ? '' : ' (멈춤)')}
          sub={`${own.scheduleOwner(x) ? own.scheduleOwner(x) + ' · ' : ''}${Recur.label(x.freq, x.anchor)} · ${x.mode === Mode.AUTO ? '자동 입력' : '확인하고 입력'}`} amount={(x.mode === Mode.CONFIRM ? '약 ' : '') + numFmt(x.amount)} onClick={() => onSchedule(x)} />)}
      </>}
      {tab === 2 && <>
        <div class="sec">진행 중</div>
        {active.length === 0 && <div class="secnote">진행 중인 할부가 없어요</div>}
        {active.map(i => <InstallmentRow key={i.id} i={i} month={month} icon={iconOf(Kind.EXPENSE, i.category)} onClick={() => onInstallment(i)} />)}
        {ended.length > 0 && <>
          <button class="row" style={{ width: 'calc(100% - 12px)', margin: '8px 6px 0', padding: '10px 16px 6px' }} onClick={() => setShowEnded(!showEnded)}>
            <b class="grow sub" style={{ fontSize: 13, textAlign: 'left' }}>끝난 할부</b><span class="sub" style={{ fontSize: 13 }}>{ended.length}개 {showEnded ? '접기' : '보기'}</span>
          </button>
          {showEnded && ended.map(i => <InstallmentRow key={i.id} i={i} month={month} icon={iconOf(Kind.EXPENSE, i.category)} onClick={() => onInstallment(i)} />)}
        </>}
      </>}
      {tab === 0 && showAll && r.installments.length > 0 && <>
        <div class="sec">할부 {r.installments.length}건</div>
        {r.installments.map(i => <InstallmentRow key={i.id} i={i} month={month} icon={iconOf(Kind.EXPENSE, i.category)} onClick={() => onInstallment(i)} />)}
      </>}

      {adding && (
        <Sheet title="무엇을 추가할까요?" onClose={() => setAdding(false)}>
          <div style={{ height: 8 }} />
          {([['정기지출 · 반복 내역', '통신비 · 구독료 · 적금 · 용돈처럼 돌아오는 것', () => onSchedule(null)],
            ['할부', '내역 추가에서 카드 지출을 넣고 "할부"에서 개월 수를 골라요', onNewEntry]] as const).map(([t, d, go]) => (
            <button key={t} class="addrow" onClick={() => { setAdding(false); go() }}>
              <div class="grow"><div class="h">{t}</div><div class="d">{d}</div></div>
              <span class="mut"><Icon name="right" size={16} /></span>
            </button>
          ))}
        </Sheet>
      )}
    </div>
  )
}

function InstallmentSummary({ month, active }: { month: YM; active: Installment[] }) {
  const s = useStore()
  const r = recurOf(s)
  const left = active.reduce((a, i) => a + PlanCalc.remaining(i, r), 0)
  const key = `${month.y}-${String(month.m).padStart(2, '0')}`
  let thisMonth = 0
  for (const i of active) for (let n = 1; n <= i.months; n++) if (Recur.partDate(i.startDate, n).slice(0, 7) === key) thisMonth += Recur.partAmount(i.total, i.months, n)
  const end = active.map(i => PlanCalc.lastDate(i)).sort().pop()
  return (
    <div class="card box first" aria-label={`남은 할부 ${won(left)}, ${month.m}월 납부 예정액 ${won(thisMonth)}` + (end ? `, ${end.slice(0, 4)}년 ${+end.slice(5, 7)}월에 끝나요` : '')}>
      <div class="k">남은 할부</div>
      <div class="big2" style={{ marginTop: 2 }}>{won(left)}</div>
      <div class="kv2">
        <div><div class="k">{month.m}월 납부 예정액</div><div class="v">{won(thisMonth)}</div></div>
        <div><div class="k">끝나는 달</div><div class="v">{end ? `${end.slice(0, 4)}년 ${+end.slice(5, 7)}월` : '-'}</div></div>
      </div>
    </div>
  )
}

function InstallmentRow({ i, month, icon, onClick }: { i: Installment; month: YM; icon: string; onClick: () => void }) {
  const s = useStore()
  const r = recurOf(s)
  const today = todaySeoul()
  const done = PlanCalc.doneCount(i, r)
  const finished = PlanCalc.finished(i, r)
  const key = `${month.y}-${String(month.m).padStart(2, '0')}`
  let partNow: number | null = null
  for (let n = 1; n <= i.months; n++) if (Recur.partDate(i.startDate, n).slice(0, 7) === key) { partNow = n; break }
  const n = partNow ?? PlanCalc.nextPart(i, r) ?? i.months
  const date = Recur.partDate(i.startDate, n)
  const made = PlanCalc.paid(i, r, n, today)
  const left = PlanCalc.remaining(i, r)
  const dl = Math.round((Date.parse(date) - Date.parse(today)) / 864e5)
  const [label, tone]: [string, Tone] = finished ? [i.closed ? '멈춤' : '끝', 'mut'] : made ? ['✓ 자동 입력됨', 'ok'] : partNow === null ? ['이번 달 없음', 'mut']
    : date === today ? ['오늘', 'pri'] : dl >= 1 && dl <= 7 ? [`${dl}일 남음`, 'gray'] : ['예정', 'gray']
  return (
    <button class="prow" onClick={onClick} aria-label={`${i.name} 할부 ${i.months}개월 중 ${done}회, 남은 ${won(left)}, ${label}`}>
      <div class="r" style={{ alignItems: 'flex-start' }}>
        <div class="d" style={{ paddingTop: 2 }}><b style={{ color: finished ? 'var(--mut)' : undefined }}>{+date.slice(8)}</b><span>일</span></div>
        <Badge category={rootOf(i.category)} icon={icon} kind={Kind.EXPENSE} size={38} />
        <div class="grow" style={{ minWidth: 0 }}>
          <div class="t ell" style={{ color: finished ? 'var(--mut)' : undefined }}>{i.name} 할부</div>
          <div class="m ell">{i.months}개월 중 {n}회차{i.account && i.account !== '미지정' ? ` · ${i.account}` : ''}</div>
          <div class="ibar"><div style={{ width: `${Math.min(100, (done * 100) / i.months)}%`, background: finished ? 'var(--mut)' : undefined }} /></div>
          <div class="mut" style={{ fontSize: 11.5, marginTop: 4 }}>{finished ? `${numFmt(i.total)}원 · ${i.months}개월 끝` : `남은 ${numFmt(left)}원 · ${i.months - done}회`}</div>
        </div>
        <div class="rt">
          <div class="a" style={{ color: finished ? 'var(--mut)' : 'var(--pri)' }}>-{numFmt(Recur.partAmount(i.total, i.months, n))}</div>
          <Tag text={label} tone={tone} />
        </div>
      </div>
    </button>
  )
}

function ListRow({ icon, root, kind, title, sub, amount, onClick }: { icon: string; root: string; kind: number; title: string; sub: string; amount: string; onClick: () => void }) {
  return (
    <button class="prow" style={{ padding: '11px 14px' }} onClick={onClick}>
      <div class="r" style={{ gap: 12 }}>
        <Badge category={root} icon={icon} kind={kind} size={36} />
        <div class="grow" style={{ minWidth: 0 }}><div class="t ell">{title}</div>{sub && <div class="m ell">{sub}</div>}</div>
        {amount && <b style={{ fontSize: 14, fontWeight: 800, color: kind === Kind.INCOME ? 'var(--inc)' : 'var(--ink)' }}>{amount}</b>}
      </div>
    </button>
  )
}

const STATUS: Record<PlanStatus, [string, Tone]> = {
  AUTO_DONE: ['✓ 자동 입력됨', 'ok'], DONE: ['✓ 입력됨', 'ok'], CONFIRM: ['확인 필요', 'pri'], SKIPPED: ['건너뜀', 'mut'], TODAY: ['오늘', 'pri'], SOON: ['', 'gray'], LATER: ['예정', 'gray'],
}

function PlanRow({ p, icon, onClick, onConfirm, onSkip }: { p: PlanItem; icon: string; onClick: () => void; onConfirm: () => void; onSkip: () => void }) {
  const [, tone] = STATUS[p.status]
  const own = useOwnership()
  const who = p.schedule ? own.scheduleOwner(p.schedule) : null
  const line = planLine(p)
  const label = (p.status === 'AUTO_DONE' || p.status === 'DONE' ? '✓ ' : '') + line.label
  const color = p.status === 'SKIPPED' ? 'var(--mut)' : p.kind === Kind.INCOME ? 'var(--inc)' : p.kind === Kind.TRANSFER ? 'var(--transfer)' : 'var(--pri)'
  const done = p.status === 'AUTO_DONE' || p.status === 'DONE' || p.status === 'SKIPPED'
  const ask = p.status === 'CONFIRM' || (p.status === 'TODAY' && p.schedule?.mode === Mode.CONFIRM)
  const root = rootOf(p.schedule?.category ?? p.installment?.category ?? '')
  return (
    <div class={`prow ${done ? 'done' : ''}`}>
      <button class="r" style={{ width: '100%', textAlign: 'left' }} onClick={onClick} aria-label={`${p.overdue ? md(p.date) : `${+p.date.slice(8)}일`} ${p.title} ${won(p.amount)}, ${line.label}`}>
        {p.overdue ? <div class="d late"><b>{+p.date.slice(5, 7)}/{+p.date.slice(8)}</b></div> : <div class="d"><b>{+p.date.slice(8)}</b><span>일</span></div>}
        <Badge category={root} icon={icon} kind={p.kind} size={38} />
        <div class="grow" style={{ minWidth: 0 }}><div class="t ell">{p.title}</div><div class="m ell">{who ? `${who} · ` : ''}{line.sub}</div></div>
        <div class="rt">
          <div class="a" style={{ color }}>{(p.kind === Kind.INCOME ? '+' : p.kind === Kind.TRANSFER ? '' : '-') + numFmt(p.amount)}</div>
          <Tag text={label} tone={tone} />
        </div>
      </button>
      {ask && (
        <div class="acts">
          <button class="go" aria-label={`${p.title} 금액 확인하고 입력`} onClick={onConfirm}>금액 확인하고 입력</button>
          <button class="skip" aria-label={`${p.title} 이번 회차 건너뛰기`} onClick={onSkip}>이번 회차 건너뛰기</button>
        </div>
      )}
    </div>
  )
}

// ───── 정기지출 · 반복 추가 · 수정 ─────

const FREQS = [Freq.DAILY, Freq.WEEKLY, Freq.MONTHLY, Freq.YEARLY]
const anchorFor = (f: string, d: string) => {
  const w = weekday(d)
  return f === Freq.WEEKLY ? (w === 0 ? 7 : w) : f === Freq.YEARLY ? +d.slice(5, 7) * 100 + +d.slice(8) : f === Freq.MONTHLY ? +d.slice(8) : 1
}
const longDate = (d: string) => `${d.slice(0, 4)}년 ${+d.slice(5, 7)}월 ${+d.slice(8)}일 (${WEEKDAYS[weekday(d)]})`

export function ScheduleEditorPage({ original, onClose, onEdit, onConfirm }: { original: Schedule | null; onClose: () => void; onEdit?: (e: Entry) => void; onConfirm?: (s: Schedule, date: string) => void }) {
  const s = useStore()
  const today = todaySeoul()
  const icons = useIcons()
  const names = useAssetNames()
  const [name, setName] = useState(original?.name ?? '')
  const [kind, setKind] = useState(original?.kind ?? Kind.EXPENSE)
  const [amount, setAmount] = useState(original ? String(original.amount) : '')
  const [category, setCategory] = useState(original?.category ?? '')
  const [account, setAccount] = useState(original?.account ?? '미지정')
  const [toAccount, setToAccount] = useState(original?.toAccount ?? '')
  const [freq, setFreq] = useState<string>(original?.freq ?? Freq.MONTHLY)
  const [start, setStart] = useState(original?.startDate ?? today)
  const [anchor, setAnchor] = useState(original?.anchor ?? +today.slice(8))
  const [mode, setMode] = useState<string>(original?.mode ?? Mode.AUTO)
  const [enabled, setEnabled] = useState(original?.enabled ?? true)
  // 누구 것 (0.52.0): 가족 공통 또는 구성원 한 사람 (보험료처럼 각자 내는 것)
  const own = useOwnership()
  const [owner, setOwner] = useState(original?.owner ?? '')
  const [picker, setPicker] = useState<'' | 'category' | 'account' | 'to' | 'start'>('')
  const [error, setError] = useState('')
  const [askDelete, setAskDelete] = useState(false)
  // 알림 이름 (0.54.0): 알림 문자의 가게 이름. 처음 연결할 때 기억한 것을 보고 고치거나 지울 수 있게
  const [party, setParty] = useState(original?.counterparty ?? '')

  function save() {
    const a = Number(amount || '0')
    if (!name.trim()) { setError('이름을 입력해주세요'); return }
    if (a <= 0) { setError('금액을 입력해주세요'); return }
    if (kind !== Kind.TRANSFER && !category) { setError('분류를 골라주세요'); return }
    if (kind === Kind.TRANSFER && (!toAccount || toAccount === account)) { setError('입금 자산을 출금과 다르게 골라주세요'); return }
    const base: Schedule = original ?? { id: '', name: '', kind: Kind.EXPENSE, amount: 0, category: '', account: '미지정', toAccount: '', note: '', counterparty: '', fee: 0, freq, anchor, startDate: start, mode, enabled: true, position: 0, owner: '' }
    saveSchedule({ ...base, name: name.trim(), kind, amount: a, category: kind === Kind.TRANSFER ? '' : category, account, toAccount: kind === Kind.TRANSFER ? toAccount : '',
      note: name.trim(), counterparty: party.trim(), freq, anchor, startDate: start, mode, enabled, owner: own.inFamily ? owner : base.owner }, !original)
    onClose()
  }
  const next = Recur.firstOnOrAfter(!original || start > today ? start : today, freq, anchor)

  return (
    <div class="page" style={{ paddingBottom: 0 }}>
      <TopBar title={original ? '정기지출 · 반복 수정' : '정기지출 · 반복 추가'} onBack={onClose}
        right={original && <button class="icon-btn" style={{ color: 'var(--sub)' }} aria-label="일정 삭제" onClick={() => setAskDelete(true)}><Icon name="trash" /></button>} />
      <div style={{ padding: '4px 16px 0' }}>
        <Segmented items={['지출', '수입', '이체']} selected={kind} colors={['var(--pri)', 'var(--inc)', 'var(--transfer)']} onSelect={k => { setKind(k); setCategory('') }} />
      </div>
      <div class="card namecard">
        <Badge category={rootOf(category)} icon={icons({ kind, category })} kind={kind} size={44} />
        <input value={name} aria-label="일정 이름" placeholder="이름 (예: 통신비 · 넷플릭스 · 적금)" maxLength={30} onInput={e => { setName((e.target as HTMLInputElement).value); setError('') }} />
      </div>
      <div class="card fcard">
        <label class="frow"><span class="l">금액</span>
          <input inputMode="numeric" aria-label="금액" placeholder="0" value={amount ? Number(amount).toLocaleString('ko-KR') : ''} style={{ fontSize: 18, fontWeight: 800 }}
            onInput={e => { const v = (e.target as HTMLInputElement).value.replace(/\D/g, '').replace(/^0+/, '').slice(0, 12); setAmount(v); setError(''); (e.target as HTMLInputElement).value = v ? Number(v).toLocaleString('ko-KR') : '' }} />
          <span class="sub">원</span>
        </label>
        {kind !== Kind.TRANSFER && <button class="frow" aria-label="분류" onClick={() => setPicker('category')}><span class="l">분류</span><span class={`v ${category ? '' : 'mut'}`}>{category || '분류 고르기'}</span><span class="mut"><Icon name="right" size={16} /></span></button>}
        <button class="frow" aria-label={kind === Kind.TRANSFER ? '출금' : '자산'} onClick={() => setPicker('account')}><span class="l">{kind === Kind.TRANSFER ? '출금' : '자산'}</span><span class="v">{names(account)}</span><span class="mut"><Icon name="right" size={16} /></span></button>
        {kind === Kind.TRANSFER && <button class="frow" aria-label="입금" onClick={() => setPicker('to')}><span class="l">입금</span><span class={`v ${toAccount ? '' : 'mut'}`}>{toAccount ? names(toAccount) : '입금 자산 고르기'}</span><span class="mut"><Icon name="right" size={16} /></span></button>}
        <label class="frow"><span class="l">알림 이름</span>
          <input aria-label="알림 이름" placeholder="문자에 찍히는 가게 이름" maxLength={30} value={party} onInput={e => setParty((e.target as HTMLInputElement).value)} />
          {party && <button class="mut" aria-label="알림 이름 지우기" onClick={e => { e.preventDefault(); setParty('') }}><Icon name="close" size={16} /></button>}
        </label>
      </div>
      {own.inFamily && <OwnerChips owner={owner} onPick={setOwner} />}
      <div class="card box">
        <div class="k" style={{ fontWeight: 700 }}>반복</div>
        <div class="freqs" role="radiogroup">
          {['매일', '매주', '매월', '매년'].map((l, i) => (
            <button key={l} role="radio" aria-checked={FREQS[i] === freq} class={FREQS[i] === freq ? 'on' : ''} onClick={() => { setFreq(FREQS[i]); setAnchor(anchorFor(FREQS[i], start)) }}>{l}</button>
          ))}
        </div>
        {freq === Freq.MONTHLY && <>
          <div class="sub" style={{ fontSize: 12, margin: '14px 0 0' }}>매월 며칠</div>
          <div class="mdays">
            {Array.from({ length: 31 }, (_, i) => i + 1).map(d => (
              <button key={d} class={d === anchor ? 'on' : ''} aria-label={d === 31 ? '말일' : `${d}일`} aria-pressed={d === anchor} onClick={() => setAnchor(d)} style={{ fontSize: d === 31 ? 12 : 14 }}>{d === 31 ? '말일' : d}</button>
            ))}
          </div>
        </>}
        {freq === Freq.WEEKLY && (
          <div class="wdays">
            {['월', '화', '수', '목', '금', '토', '일'].map((d, i) => <button key={d} class={anchor === i + 1 ? 'on' : ''} aria-pressed={anchor === i + 1} onClick={() => setAnchor(i + 1)}>{d}</button>)}
          </div>
        )}
        <button class="row" style={{ width: '100%', marginTop: 12, padding: '8px 0' }} onClick={() => setPicker('start')}>
          <span class="sub" style={{ width: 80, fontSize: 13, textAlign: 'left' }}>{freq === Freq.YEARLY ? '날짜 · 시작' : '시작'}</span>
          <span class="grow" style={{ fontSize: 15, fontWeight: 600, textAlign: 'left' }}>{longDate(start)}</span>
          <span class="mut"><Icon name="right" size={16} /></span>
        </button>
        <div style={{ color: 'var(--pri-ink)', fontSize: 12, fontWeight: 700 }}>다음 날짜 · {+next.slice(5, 7)}월 {+next.slice(8)}일 ({WEEKDAYS[weekday(next)]}) · {Recur.label(freq, anchor)}</div>
      </div>
      <div class="card box">
        <div class="k" style={{ fontWeight: 700, marginBottom: 4 }}>그날이 오면</div>
        {([[Mode.AUTO, '자동으로 입력', '그날 가계부에 바로 들어가요 (넷플릭스처럼 금액이 같을 때)'],
          [Mode.CONFIRM, '확인하고 입력', '정기·할부에 "확인 필요"로 알려주고 금액을 고쳐서 입력 (관리비처럼 금액이 바뀔 때)']] as const).map(([m, t, d]) => (
          <button key={m} class="choice" style={{ background: 'transparent', padding: '8px 0', boxShadow: 'none', textAlign: 'left' }} role="radio" aria-checked={mode === m} onClick={() => setMode(m)}>
            <span class="o" style={mode === m ? { background: 'var(--pri)', boxShadow: 'none' } : undefined}>{mode === m && <i style={{ width: 8, height: 8, borderRadius: 4, background: 'var(--card)' }} />}</span>
            <span><div class="h" style={{ fontSize: 14 }}>{t}</div><div class="d">{d}</div></span>
          </button>
        ))}
      </div>
      {original && <PastRuns s={original} onEdit={onEdit} onConfirm={onConfirm} />}
      {original && (
        <button class="card box row" style={{ width: 'calc(100% - 32px)', textAlign: 'left' }} role="switch" aria-checked={!enabled} onClick={() => setEnabled(!enabled)}>
          <div class="grow"><div style={{ fontSize: 15, fontWeight: 600 }}>잠시 멈추기</div><div class="sub" style={{ fontSize: 12 }}>멈추면 더 들어가지 않아요. 이미 들어간 내역은 그대로예요</div></div>
          <Toggle on={!enabled} />
        </button>
      )}
      {error && <div class="errline" role="alert">{error}</div>}
      <button class="bigbtn" onClick={save}>저장하기</button>

      {picker === 'category' && <CategoryPicker list={s.categories.filter(c => c.income === (kind === Kind.INCOME) && !c.archived)} kind={kind} onClose={() => setPicker('')}
        onPick={c => { setCategory(c); if (!name.trim()) setName(c.split(' › ').pop() ?? c); setPicker(''); setError('') }} />}
      {(picker === 'account' || picker === 'to') && <AssetPicker current={picker === 'to' ? toAccount : account} others onClose={() => setPicker('')}
        onPick={n => { if (picker === 'to') setToAccount(n); else setAccount(n); setPicker('') }} />}
      {picker === 'start' && <DayPicker initial={start} onClose={() => setPicker('')} onPick={d => {
        setStart(d); setAnchor(freq === Freq.MONTHLY && original && anchor >= 1 && anchor <= 31 ? anchor : anchorFor(freq, d)); setPicker('')
      }} />}
      {askDelete && original && <ConfirmSheet title={`${original.name} 일정을 삭제할까요?`} text="앞으로 더 들어가지 않아요. 이미 가계부에 들어간 내역은 그대로예요." confirm="삭제"
        onConfirm={() => { deleteSchedule(original); setAskDelete(false); onClose() }} onClose={() => setAskDelete(false)} />}
    </div>
  )
}

// ───── 할부 자세히 ─────

export function InstallmentPage({ id, onClose, onEdit }: { id: string; onClose: () => void; onEdit: (e: Entry) => void }) {
  const s = useStore()
  const icons = useIcons()
  const names = useAssetNames()
  const [ask, setAsk] = useState<'' | 'payoff' | 'delete'>('')
  const i = s.installments.find(x => x.id === id)
  if (!i) return <div class="page"><TopBar title="할부" onBack={onClose} /><div class="secnote">이 할부는 지워졌어요.</div></div>
  const r = recurOf(s)
  const parts = new Map(s.parts.filter(p => p.installment === i.id).map(p => [p.number, p]))
  const done = PlanCalc.doneCount(i, r)
  const remaining = PlanCalc.remaining(i, r)
  const nextNumber = PlanCalc.nextPart(i, r)
  return (
    <div class="page">
      <TopBar title={`${i.name} 할부`} onBack={onClose} right={<button class="icon-btn" style={{ color: 'var(--sub)' }} aria-label="할부 삭제" onClick={() => setAsk('delete')}><Icon name="trash" /></button>} />
      <div class="card box first">
        <div class="row" style={{ gap: 12 }}>
          <Badge category={rootOf(i.category)} icon={icons({ kind: Kind.EXPENSE, category: i.category })} kind={Kind.EXPENSE} size={44} />
          <div>
            <div class="k">{numFmt(i.total)}원 · {i.months}개월 · {names(i.account)}</div>
            <div style={{ fontSize: 22, fontWeight: 900, marginTop: 2 }}>{i.closed ? '끝난 할부' : `남은 ${won(remaining)}`}</div>
          </div>
        </div>
        <div class="row" style={{ marginTop: 12 }}>
          <div class="mtrack" style={{ height: 8 }}><div style={{ width: `${Math.min(100, (done * 100) / i.months)}%` }} /></div>
          <span class="sub" style={{ fontSize: 12, fontWeight: 700, marginLeft: 8 }}>{done}/{i.months}회</span>
        </div>
      </div>
      <div class="sec" style={{ paddingTop: 16 }}>회차</div>
      {Array.from({ length: i.months }, (_, k) => k + 1).map(n => {
        const part = parts.get(n)
        const entry = part?.entry ? s.entries.find(e => e.id === part.entry) : undefined
        const d = Recur.partDate(i.startDate, n)
        const [label, tone]: [string, Tone] = part && d <= todaySeoul() ? ['✓ 입력됨', 'ok'] : part ? ['미리 입력', 'gray'] : i.closed ? ['안 함', 'mut'] : n === nextNumber ? ['다음 차례', 'pri'] : ['예정', 'gray']
        const amt = entry?.amount ?? Recur.partAmount(i.total, i.months, n)
        return (
          <button key={n} class="irow" disabled={!entry} onClick={() => entry && onEdit(entry)} aria-label={`${n}회 ${d.slice(0, 4)}년 ${md(d)} ${won(amt)}, ${label}`}>
            <span class="n">{n}회</span>
            <span class="sub grow" style={{ fontSize: 13 }}>{d.slice(0, 4)}.{+d.slice(5, 7)}.{+d.slice(8)}</span>
            <b style={{ fontSize: 14, marginRight: 10 }}>{numFmt(amt)}</b>
            <Tag text={label} tone={tone} />
          </button>
        )
      })}
      {!i.closed && remaining > 0 && <button class="bigbtn soft" onClick={() => setAsk('payoff')}>남은 {numFmt(remaining)}원 한 번에 정리</button>}

      {ask === 'payoff' && <ConfirmSheet title="남은 금액을 한 번에 정리할까요?" text={`오늘 날짜로 ${won(remaining)} 내역을 하나 넣고, 앞으로 회차는 더 들어가지 않아요.`} confirm="정리하기"
        onConfirm={() => { payOffInstallment(i, remaining); setAsk('') }} onClose={() => setAsk('')} />}
      {ask === 'delete' && (
        <Sheet title={`${i.name} 할부`} onClose={() => setAsk('')}>
          <div style={{ fontSize: 14.5, color: 'var(--sub)', lineHeight: 1.55, marginTop: 10 }}>• 멈추기: 앞으로 회차만 안 들어가요. 입력된 {done}회 내역은 그대로</div>
          <div style={{ fontSize: 14.5, color: 'var(--pri)', lineHeight: 1.55, marginTop: 6 }}>• 내역까지 삭제: 할부와 입력된 회차 내역을 모두 지워요 (되돌릴 수 없음)</div>
          <div class="btns">
            <button class="sbtn gray" onClick={() => setAsk('')}>취소</button>
            <button class="sbtn" onClick={() => { stopInstallment(i); setAsk('') }}>멈추기</button>
          </div>
          <button class="textbtn danger" onClick={() => { deleteInstallment(i); setAsk(''); onClose() }}>내역까지 삭제</button>
        </Sheet>
      )}
    </div>
  )
}

/** 누구 것: 가족 공통 · 구성원 (나 먼저). 고른 사람 것이면 그 사람 폰에 온 알림하고만 맞춰 봄 (안드로이드 OwnerChips) */
function OwnerChips({ owner, onPick }: { owner: string; onPick: (uid: string) => void }) {
  const own = useOwnership()
  const people: [string, string][] = [['', '가족 공통'], ...[...own.names.entries()].sort((a, b) => Number(a[0] !== own.me) - Number(b[0] !== own.me))
    .map(([u, n]): [string, string] => [u, (n || '이름 없음') + (u === own.me ? ' (나)' : '')])]
  const current = owner && !own.names.has(owner) ? '' : owner
  return (
    <div class="card box">
      <div class="k" style={{ fontWeight: 700 }}>소유자</div>
      <div class="own-chips" role="radiogroup" aria-label="소유자">
        {people.map(([u, l]) => <button key={u || 'all'} role="radio" aria-checked={u === current} class={u === current ? 'on' : ''} onClick={() => onPick(u)}>{l}</button>)}
      </div>
    </div>
  )
}

/** 할부로 안 묶인 회차 내역 (예: '유산균 4개월치(2/2)'). 묶으면 할부 탭 · 홈 지출 예정에 나옴 */
function LooseCard({ list }: { list: LooseInstallment[] }) {
  return (
    <div class="card box loose" aria-label="할부로 안 묶인 내역">
      <div class="k" style={{ fontWeight: 700 }}>할부로 안 묶인 내역</div>
      {list.map(g => (
        <div class="lrow" key={g.name + g.months + g.account}>
          <div class="grow" style={{ minWidth: 0 }}>
            <div class="t ell">{g.name}</div>
            <div class="sub ell">{g.months}개월 · {g.found.map(x => x.n).join('·')}회차 내역 있음 · {+g.last.slice(5, 7)}월 {+g.last.slice(8, 10)}일 끝</div>
          </div>
          <button class="sbtn soft" onClick={() => { bindInstallment(g); toast(`'${g.name}'을 할부로 묶었어요`) }}>할부로 묶기</button>
        </div>
      ))}
    </div>
  )
}

/** 정기지출 '지난 내역' (0.64.0, 시안 ④): 최근 6회 · 회차마다 묶인 내역과 금액 차이, 건너뜀, 내역 없음 → 회차 창. 최근 6회 평균 */
function PastRuns({ s: sc, onEdit, onConfirm }: { s: Schedule; onEdit?: (e: Entry) => void; onConfirm?: (s: Schedule, date: string) => void }) {
  const st = useStore()
  const today = todaySeoul()
  const live = st.schedules.find(x => x.id === sc.id) ?? sc
  const rows = useMemo(() => scheduleHistory(live, st, st.entries, today), [live, st.runs, st.entries, today])
  const avg = historyAverage(rows)
  const [occ, setOcc] = useState('')
  if (!rows.length) return null
  const md = (d: string) => `${+d.slice(5, 7)}월 ${+d.slice(8)}일`
  return <>
    <div class="sec" style={{ paddingTop: 16 }}>지난 내역</div>
    <div class="card past">
      {rows.map(r => {
        const diff = r.entry ? r.entry.amount - live.amount : 0
        return (
          <button key={r.date} class="hrow" onClick={() => (r.entry ? onEdit?.(r.entry) : setOcc(r.date))}
            aria-label={`${md(r.date)} ${r.entry ? `${numFmt(r.entry.amount)}원` : r.state === 'skipped' ? '건너뜀' : '내역 없음, 연결하기'}`}>
            <span class="d">{+r.date.slice(5, 7)}월</span>
            {r.entry ? <>
              <span class="grow ell sub">{md(r.entry.date)}{r.entry.account && r.entry.account !== '미지정' ? ` · ${r.entry.account}` : ''}</span>
              {diff !== 0 && <span class={`df ${diff > 0 ? 'up' : 'dn'}`}>{diff > 0 ? '+' : '−'}{numFmt(Math.abs(diff))}</span>}
              <b>{numFmt(r.entry.amount)}</b>
            </> : r.state === 'skipped'
              ? <span class="grow sub">건너뜀</span>
              : <span class="grow sub">내역 없음 · <span class="lk">연결하기 ›</span></span>}
          </button>
        )
      })}
      {avg > 0 && <div class="pavg"><span>최근 {rows.filter(r => r.entry).length}회 평균</span><b>{numFmt(avg)}원</b></div>}
    </div>
    {occ && <OccurrenceSheet s={live} date={occ} onClose={() => setOcc('')} onEdit={() => { const d = occ; setOcc(''); onConfirm?.(live, d) }} />}
  </>
}
