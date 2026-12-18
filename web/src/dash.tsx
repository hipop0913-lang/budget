// 홈 대시보드 (안드로이드 ui/home/Dashboard.kt 와 같은 구성 · 같은 계산)
// 위에서부터: 로고 · 찾기 · 알림 · 더보기 → 달 고르기 → 지출 요약 → 확인할 알림(있을 때만) → 지출 예정(정기·할부) → 최근 내역
import { useMemo, useState } from 'preact/hooks'
import { recurOf } from './budget'
import { useAssetNames, useIcons } from './home'
import { InboxBanner } from './inbox'
import { BudgetInfo, Compare, budgetInfo, compare, pctLabel } from './insights'
import { Entry, Kind, YM, addDays, daysBetween, expenseAmount, inRange, numFmt, periodEnd, periodOf, periodStart, rootOf, rowNote, rowTitle, todaySeoul, ymKey } from './model'
import { Badge, Icon, IconName, Sheet, useOwnership, useStore } from './parts'
import { PlanCalc, PlanItem, PlanStatus, upcomingRows } from './recur'
import { setPrefs, usePrefs } from './prefs'
import { moveMonth, showMonth, useView } from './view'

/** 아직 내역이 안 된 일정 (예정 지출로 셈). 입력됨 · 건너뜀은 빠짐 */
export const WAITING: PlanStatus[] = ['TODAY', 'SOON', 'LATER', 'CONFIRM']

/** 이번 기간 아직 내역이 안 된 정기 · 할부 지출 (지금 · 다음 기간만). 홈 지출 카드와 달력 탭 요약이 같이 씀 */
export function waitingExpenses(items: PlanItem[], start: string, end: string, active: boolean): PlanItem[] {
  return active ? items.filter(i => WAITING.includes(i.status) && i.kind === Kind.EXPENSE && !i.written && i.date >= start && i.date <= end) : []
}

/** moa. 글자 로고 (안드로이드 MoaLogo 와 같은 그림) */
export function Logo({ height = 17 }: { height?: number }) {
  return (
    <svg class="logo-word" width={height * 4.08} height={height} viewBox="0 0 408 100" role="img" aria-label="moa.">
      <g transform="translate(13 0)">
        <path d="M0 87V35A22 22 0 0 1 44 35V87M44 35A22 22 0 0 1 88 35V87M136 50A37 37 0 1 1 210 50A37 37 0 1 1 136 50ZM258 50A37 37 0 1 1 332 50A37 37 0 1 1 258 50ZM332 13V87"
          fill="none" stroke="var(--ink)" stroke-width="26" stroke-linecap="round" stroke-linejoin="round" />
        <path d="M365 85A15 15 0 1 1 395 85A15 15 0 1 1 365 85Z" fill="var(--pri)" />
      </g>
    </svg>
  )
}

export function Dashboard({ onSearch, onInbox, onMore, onBudget, onRecur, onOccurrence, onAll, onEdit }: {
  onSearch: () => void; onInbox: () => void; onMore: () => void; onBudget: () => void; onRecur: () => void; onOccurrence: (p: PlanItem) => void; onAll: () => void; onEdit: (e: Entry) => void
}) {
  const s = useStore()
  const v = useView()
  const p = usePrefs()
  const today = todaySeoul()
  const ms = s.monthStart
  const month = v.month
  const start = periodStart(month, ms), end = periodEnd(month, ms)
  const current = ymKey(periodOf(today, ms)) === ymKey(month)
  const future = start > today
  const [picking, setPicking] = useState(false)
  const r = useMemo(() => recurOf(s), [s.schedules, s.runs, s.installments, s.parts])
  const period = useMemo(() => inRange(s.entries, start, end), [s.entries, start, end])
  // 이번 달 지출 = 오늘까지 쓴 돈. 오늘 뒤 날짜 내역(미리 적은 할부 등)은 '지출 예정'으로 (달력 탭 '쓴 돈'과 같게, 0.55.2)
  const later = current ? period.filter(e => e.date > today) : []
  const spent = period.reduce((a, e) => a + expenseAmount(e), 0) - later.reduce((a, e) => a + expenseAmount(e), 0)
  const plan = useMemo(() => PlanCalc.plan(r, start, end, today), [r, start, end, today])
  // 예정 지출: 지금 · 다음 기간만. 이체 · 수입 일정은 소비가 아니라 뺌
  const waiting = waitingExpenses(plan.items, start, end, current || future)
  const budgets = s.budgets.filter(b => b.month === ymKey(month))
  const b = budgetInfo(spent, budgets.find(x => x.category === '')?.amount ?? 0, budgets.filter(x => x.category !== '').reduce((a, x) => a + x.amount, 0),
    waiting.reduce((a, i) => a + i.amount, 0) + later.reduce((a, e) => a + expenseAmount(e), 0), waiting.some(i => i.approx), start, end, today)
  const cmp = useMemo(() => compare(s.entries, month, m => [periodStart(m, ms), periodEnd(m, ms)], e => rootOf(e.category), today, false),
    [s.entries, ymKey(month), ms, today])
  // 지출 예정(정기·할부): 오늘부터 40일 안, 가까운 3건. 날짜가 지났는데 입력 안 한 것은 '미확인'
  const ahead = useMemo(() => PlanCalc.plan(r, today, addDays(today, 40), today).items.filter(i => WAITING.includes(i.status) && i.kind !== Kind.INCOME), [r, today])
  const unconfirmed = ahead.filter(i => i.status === 'CONFIRM' && i.date < today).length
  // 이번 달 지출 예정 = 위 카드 '지출 예정'과 같은 돈: 아직 내역이 안 된 정기 · 할부 + 앞날짜로 미리 적은 내역 (0.56.0)
  const nowStart = periodStart(periodOf(today, ms), ms), nowEnd = periodEnd(periodOf(today, ms), ms)
  const nowWaiting = useMemo(() => waitingExpenses(PlanCalc.plan(r, nowStart, nowEnd, today).items, nowStart, nowEnd, true), [r, nowStart, nowEnd, today])
  const nowLater = useMemo(() => inRange(s.entries, addDays(today, 1), nowEnd).filter(e => expenseAmount(e) > 0), [s.entries, today, nowEnd])
  const soon = upcomingRows(nowWaiting, nowLater, ahead.filter(i => i.date > nowEnd && i.kind === Kind.EXPENSE && !i.written), 4)
  const soonSum = nowWaiting.reduce((a, i) => a + i.amount, 0) + nowLater.reduce((a, e) => a + expenseAmount(e), 0)
  const soonApprox = nowWaiting.some(i => i.approx)
  const nextLabel = `${periodOf(addDays(nowEnd, 1), ms).m}월`
  const recent = period.filter(e => e.date <= today).slice(0, 5)
  const iconOf = useIcons()

  return (
    <div class="page dash">
      <div class="dtop">
        <h1 class="lg"><Logo /></h1>
        <span class="grow" />
        <button class="icon-btn" aria-label="내역 찾기" onClick={onSearch}><Icon name="search" /></button>
        <button class="icon-btn dot-host" aria-label={s.inbox.length ? `확인할 거래 알림 ${s.inbox.length}건` : '확인할 거래 알림'} onClick={onInbox}>
          <Icon name="bell" />{s.inbox.length > 0 && <span class="dot" />}
        </button>
        <button class="icon-btn" aria-label="더보기 (가족 · 설정 · 백업)" onClick={onMore}><Icon name="gear" /></button>
      </div>
      <div class="dmonth">
        <button class="round" aria-label="이전 달" onClick={() => moveMonth(-1)}><Icon name="left" size={20} /></button>
        <button class="m" aria-label={`${month.y}년 ${month.m}월, 눌러서 달 고르기`} onClick={() => setPicking(true)}>
          <b>{month.y}년 {month.m}월</b><span class="sub"> ▾</span>{!current && <span class="mut dm-when">{future ? '다음 달' : '지난 달'}</span>}
        </button>
        <button class="round" aria-label="다음 달" onClick={() => moveMonth(1)}><Icon name="right" size={20} /></button>
      </div>
      <SpendCard b={b} cmp={cmp} current={current} future={future} month={month} onBudget={onBudget} open={p.homeSpendOpen}
        onToggle={() => setPrefs({ homeSpendOpen: !p.homeSpendOpen })} />
      <InboxBanner onOpen={onInbox} />
      <Section title="지출 예정" icon="calendar" onMore={onRecur} badge={unconfirmed > 0 ? `미확인 ${unconfirmed}` : ''}
        total={soonSum > 0 ? `이번 달 ${soonApprox ? '약 ' : ''}${numFmt(soonSum)}원` : ''}>
        {!soon.rows.length && <div class="dempty">예정된 정기지출 · 할부가 없어요</div>}
        {soon.rows.map(x => x.next === 'head' ? <div key="next" class="dnext">{nextLabel}</div>
          : x.entry ? <LaterRow key={x.entry.id} e={x.entry} today={today} onClick={() => onEdit(x.entry!)} />
          : <UpcomingRow key={x.item!.date + x.item!.title + x.item!.sub} p={x.item!} today={today} dim={x.next === 'row'} onClick={() => onOccurrence(x.item!)} />)}
        {soon.more > 0 && <button class="dmore" onClick={onRecur}>이번 달 {soon.more}건 더 있어요</button>}
      </Section>
      <Section title="최근 내역" icon="rows" onMore={onAll}>
        {!recent.length && <div class="dempty">{future ? '아직 오지 않은 달이에요' : '이 달에는 기록이 없어요. 아래 + 로 남겨 보세요'}</div>}
        {recent.map(e => <RecentRow key={e.id} e={e} icon={iconOf(e)} onClick={() => onEdit(e)} />)}
      </Section>
      {picking && <MonthPicker month={month} onPick={m => { showMonth(m); setPicking(false) }} onClose={() => setPicking(false)} />}
    </div>
  )
}

/**
 * 지출 요약 카드 (0.46.0 시안 ①): 큰 지출 · 이전 6개월 평균 대비(늘면 파랑, 줄면 코랄) · 예산 막대
 * → 쓸 수 있는 돈 (남은 예산 − 지출 예정). 누르면 남은 예산 · 지출 예정이 펼쳐짐 (기본 접음, 기기에 기억)
 * → 하루에 쓸 수 있는 돈 (녹색 금액).
 */
function SpendCard({ b, cmp, current, future, month, onBudget, open, onToggle }: {
  b: BudgetInfo; cmp: Compare; current: boolean; future: boolean; month: YM; onBudget: () => void; open: boolean; onToggle: () => void
}) {
  const diff = cmp.now - cmp.avg
  const pct = cmp.avg > 0 ? (diff * 100) / cmp.avg : null
  const head = (
    <div class="sp-head">
      <div class="grow">
        <div class="lbl">{current ? '이번 달 지출' : `${month.m}월 지출`}</div>
        <div class={`sp-amt ${numFmt(b.spent).length > 9 ? "sm" : ""}`}>{numFmt(b.spent)}원</div>
      </div>
      {cmp.months > 0 && !future && (
        <div class="cmp">
          <div class="l">이전 {cmp.months}개월 평균 대비</div>
          <div class="v" style={{ color: diff > 0 ? 'var(--inc)' : diff < 0 ? 'var(--pri)' : 'var(--sub)' }}>
            {pctLabel(pct, cmp.now > 0 && cmp.avg === 0)}{diff > 0 ? ' ↑' : diff < 0 ? ' ↓' : ''}
          </div>
        </div>
      )}
    </div>
  )
  if (b.budget === null) return (
    <div class="card spend" role="button" tabIndex={0} onClick={onBudget}>
      {head}
      <div class="sp-none"><span class="grow sub">예산 없음</span><b>예산 정하기</b></div>
    </div>
  )
  const used = b.usedPct ?? 0
  const left = b.left ?? 0
  const usable = b.usable ?? 0
  const signed = (n: number) => (n < 0 ? '-' : '') + numFmt(Math.abs(n)) + '원'
  return (
    <div class="card spend" role="button" tabIndex={0} onClick={onBudget}>
      {head}
      <div class="sp-sub">{b.fromCategories ? '분류 예산 합계 ' : '월 예산 '}{numFmt(b.budget)}원</div>
      <div class="sp-bar">
        <div class="track"><div style={{ width: used > 0 ? `${Math.min(100, Math.max(2, used))}%` : '0' }} /></div>
        <b style={{ color: used > 100 ? 'var(--pri)' : 'var(--ink)' }}>{used.toFixed(1)}%</b>
      </div>
      <div class="sp-line" />
      {!(current || future) ? (
        <div class="sp-stat big"><span>{left >= 0 ? '남은 예산' : '예산 초과'}</span><b style={{ color: left >= 0 ? 'var(--ink)' : 'var(--pri)' }}>{signed(left)}</b></div>
      ) : <>
        <button class="sp-use" aria-expanded={open} aria-label={`사용 가능 금액 ${numFmt(usable)}원, 남은 예산 · 지출 예정 ${open ? '접기' : '펼치기'}`}
          onClick={e => { e.stopPropagation(); onToggle() }}>
          <b>사용 가능 금액</b><span class="chev">{open ? ' ▴' : ' ▾'}</span><span class="grow" />
          <strong style={{ color: usable < 0 ? 'var(--pri)' : 'var(--ink)' }}>{signed(usable)}</strong>
        </button>
        {open && (
          <div class="sp-more">
            <div class="sp-stat"><span>{left >= 0 ? '남은 예산' : '예산 초과'}</span><b style={{ color: left >= 0 ? 'var(--ink)' : 'var(--pri)' }}>{signed(left)}</b></div>
            <div class="sp-stat"><span>지출 예정</span><b class="sub">{b.upcoming > 0 ? '-' : ''}{b.upcomingApprox ? '약 ' : ''}{numFmt(b.upcoming)}원</b></div>
          </div>
        )}
        {b.perDay !== null && b.daysLeft !== null ? <div class="sp-day">일 <b>{numFmt(b.perDay)}원</b> · {b.daysLeft}일 남음</div>
          : usable < 0 ? <div class="sp-day over">지출 예정까지 더하면 예산을 넘어요</div> : null}
      </>}
    </div>
  )
}

function Section({ title, icon, onMore, badge = '', total = '', children }: { title: string; icon: IconName; onMore: () => void; badge?: string; total?: string; children: preact.ComponentChildren }) {
  return (
    <section class="card dsec">
      <div class="hd">
        <Icon name={icon} size={20} color="var(--ink)" />
        <h2>{title}</h2>
        {badge && <span class="badge-w">{badge}</span>}
        <span class="grow" />
        <button class="more" aria-label={`${title} 전체 보기`} onClick={onMore}>전체 보기</button>
      </div>
      {total && <div class="dtotal">{total}</div>}
      <div class="bd">{children}</div>
    </section>
  )
}

function LaterRow({ e, today, onClick }: { e: Entry; today: string; onClick: () => void }) {
  const d = daysBetween(today, e.date)
  const title = rowTitle(e, e.category || '내역')
  const note = rowNote(e)
  return (
    <button class="drow" onClick={onClick}>
      <span class="ib"><Icon name="rows" size={20} color="var(--sub)" /></span>
      <span class="grow">
        <span class="t"><span class="ell">{title}</span><span class="chip-g">미리 입력</span></span>
        <span class="m">{+e.date.slice(5, 7)}월 {+e.date.slice(8)}일 (D-{d})</span>
      </span>
      <span class="aw">{note && <span class="anote ell">{note}</span>}<b class="a">{numFmt(expenseAmount(e))}원</b></span>
    </button>
  )
}

function UpcomingRow({ p, today, onClick, dim = false }: { p: PlanItem; today: string; onClick: () => void; dim?: boolean }) {
  const d = daysBetween(today, p.date)
  const overdue = p.status === 'CONFIRM' && d < 0
  const dday = overdue ? `${-d}일 지남` : p.status === 'CONFIRM' && d <= 0 ? '확인 필요' : d === 0 ? '오늘' : d > 0 ? `D-${d}` : ''
  const md = `${+p.date.slice(5, 7)}월 ${+p.date.slice(8)}일`
  const own = useOwnership()
  const who = p.schedule ? own.scheduleOwner(p.schedule) : null
  return (
    <button class={`drow ${dim ? 'dim' : ''}`} onClick={onClick}>
      <span class="ib"><Icon name="repeat" size={20} color="var(--sub)" /></span>
      <span class="grow">
        <span class="t"><span class="ell">{p.title}</span>{overdue && <span class="chip-w">미확인</span>}</span>
        <span class="m">{overdue ? `${md} · ${dday}` : `${md} (${dday})`}{who ? ` · ${who}` : ''}</span>
      </span>
      <b class="a">{p.approx ? '약 ' : ''}{numFmt(p.amount)}원</b>
    </button>
  )
}

function RecentRow({ e, icon, onClick }: { e: Entry; icon: string; onClick: () => void }) {
  const names = useAssetNames()
  const color = e.kind === Kind.INCOME ? 'var(--inc)' : e.kind === Kind.TRANSFER ? 'var(--transfer)' : 'var(--ink)'
  const sign = e.kind === Kind.INCOME ? '+' : e.kind === Kind.EXPENSE ? '-' : ''
  const title = rowTitle(e, e.category || (e.kind === Kind.TRANSFER ? '이체' : '내역'))
  const note = rowNote(e)
  const pay = e.kind === Kind.TRANSFER ? `${names(e.account)} → ${names(e.toAccount)}` : names(e.account)
  return (
    <button class="drow" onClick={onClick}>
      <Badge category={e.category} icon={icon} kind={e.kind} size={40} />
      <span class="grow">
        <span class="t"><span class="ell">{title}</span></span>
        <span class="m ell">{[e.category || (e.kind === Kind.TRANSFER ? '이체' : '미분류'), pay, `${+e.date.slice(5, 7)}/${+e.date.slice(8)}`].join(' · ')}</span>
      </span>
      <span class="aw">{note && <span class="anote ell">{note}</span>}<b class="a" style={{ color }}>{sign}{numFmt(e.amount)}원</b></span>
    </button>
  )
}

/** 달 바로 고르기: 해 넘기기 + 12달 */
export function MonthPicker({ month, onPick, onClose }: { month: YM; onPick: (m: YM) => void; onClose: () => void }) {
  const [year, setYear] = useState(month.y)
  return (
    <Sheet onClose={onClose}>
      <div class="mp-year">
        <button class="round" aria-label="이전 해" onClick={() => setYear(year - 1)}><Icon name="left" size={20} /></button>
        <b>{year}년</b>
        <button class="round" aria-label="다음 해" onClick={() => setYear(year + 1)}><Icon name="right" size={20} /></button>
      </div>
      <div class="mp-grid">
        {Array.from({ length: 12 }, (_, i) => i + 1).map(m => {
          const sel = year === month.y && m === month.m
          return <button key={m} class={sel ? 'on' : ''} aria-label={`${year}년 ${m}월${sel ? ', 선택됨' : ''}`} onClick={() => onPick({ y: year, m })}>{m}월</button>
        })}
      </div>
    </Sheet>
  )
}
