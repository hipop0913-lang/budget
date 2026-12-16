// 가계부 탭 (안드로이드 ui/home/HomeScreen · CalendarPane · WeekView · MonthNotes)
import { recurOf } from './budget'
import { waitingExpenses } from './dash'
import { InboxBanner } from './inbox'
import { PlanCalc } from './recur'
import { useMemo, useState } from 'preact/hooks'
import {
  Entry, HighDays, Kind, Stats, WEEKDAYS, YM, addDays, addMonths, daysBetween, expenseAmount, inRange, incomeAmount, leafOf, numFmt,
  periodEnd, periodOf, periodStart, pointsOf, rootOf, shortWon, summary, todaySeoul, toneIndex, weekStartOf, weekday, ymKey,
} from './model'
import { Author, Badge, Icon, Sheet, amountClass, authorsOf, useStore } from './parts'
import { setPrefs, usePrefs } from './prefs'
import { endSelect, selectAll, toggleMany, toggleSelect, useLongPress, useSelection } from './selection'
import { deleteNote, saveNote } from './store'
import { goToday, moveMonth, openMonth, select, setTab, useView } from './view'

export const monthLabel = (m: YM, today: string) => (m.y === +today.slice(0, 4) ? `${m.m}월` : `${m.y}년 ${m.m}월`)

/** 분류 이름 → 아이콘 (지출/수입 따로) */
export function useIcons() {
  const s = useStore()
  return useMemo(() => {
    const m = new Map<string, string>()
    for (const c of s.categories) if (!c.name.includes(' › ')) m.set((c.income ? '1:' : '0:') + c.name, c.icon)
    return (e: { kind: number; category: string }) => m.get((e.kind === Kind.INCOME ? '1:' : '0:') + rootOf(e.category)) ?? ''
  }, [s.categories])
}

export function useAssetNames() {
  const s = useStore()
  return useMemo(() => {
    const m = new Map(s.assets.map(a => [a.name, a.bankName ? `(${a.bankName}) ${a.name}` : a.name]))
    return (n: string) => m.get(n) ?? n
  }, [s.assets])
}

export function MonthHeader({ label, unit, showToday, todayText = '오늘', onSearch }: { label: string; unit: '달' | '해'; showToday: boolean; todayText?: string; onSearch?: () => void }) {
  const step = unit === '해' ? 12 : 1
  return (
    <div class="hdr">
      <button class="round" aria-label={`이전 ${unit}`} onClick={() => moveMonth(-step)}><Icon name="left" size={20} /></button>
      <h1>{label}</h1>
      <button class="round" aria-label={`다음 ${unit}`} onClick={() => moveMonth(step)}><Icon name="right" size={20} /></button>
      <div class="grow" />
      {showToday && <button class="pill-btn" onClick={goToday}>{todayText}</button>}
      {onSearch && <button class="icon-btn bg" aria-label="내역 찾기" onClick={onSearch}><Icon name="search" /></button>}
    </div>
  )
}

export function HomeScreen({ onEdit, onSearch, onBudget, onInbox }: { onEdit: (e: Entry) => void; onSearch: () => void; onBudget: () => void; onInbox: () => void }) {
  const s = useStore()
  const v = useView()
  const today = todaySeoul()
  const ms = s.monthStart
  const month = v.month
  const yearly = v.tab === 2
  const from = yearly ? periodStart({ y: month.y, m: 1 }, ms) : periodStart(month, ms)
  const to = yearly ? periodEnd({ y: month.y, m: 12 }, ms) : periodEnd(month, ms)
  const list = useMemo(() => inRange(s.entries, from, to), [s.entries, from, to])
  const sum = summary(list)
  const budget = yearly ? 0 : s.budgets.find(b => b.month === ymKey(month) && b.category === '')?.amount ?? 0
  const current = !yearly && ymKey(periodOf(today, ms)) === ymKey(month)
  const daysLeft = current ? daysBetween(today, to) + 1 : 0
  const iconOf = useIcons()
  // 가족 가계부: 내가 쓴 줄엔 동그라미 없이, 다른 사람이 쓴 줄에만 (0.45.0 시안 4-①)
  const me = s.user?.uid ?? ''
  const authors = useMemo(() => { const m = authorsOf(s.household?.members ?? []); m.delete(me); return m }, [s.household, me])
  // 이번 달이면 위 요약은 오늘까지, 오늘 뒤 날짜(할부·예약)는 '다가올 내역'으로 따로 (0.45.0 시안 2-②)
  const upcoming = current ? list.filter(e => e.date > today) : []
  const heroSum = upcoming.length ? summary(list.filter(e => e.date <= today)) : sum
  // 홈 '쓸 수 있는 돈'과 같은 숫자가 되게 아직 내역이 안 된 정기 · 할부 지출도 미리 뺌 (0.46.0)
  const r = useMemo(() => recurOf(s), [s.schedules, s.runs, s.installments, s.parts])
  const planned = useMemo(() => (yearly ? 0 : waitingExpenses(PlanCalc.plan(r, from, to, today).items, from, to, current).reduce((a, i) => a + i.amount, 0)), [r, from, to, today, current, yearly])
  const label = yearly ? `${month.y}년` : monthLabel(month, today)
  const header = <MonthHeader label={label} unit={yearly ? '해' : '달'} showToday={ymKey(month) !== ymKey(periodOf(today, ms))} onSearch={onSearch} />
  const tabs = <TabPills items={['목록', '달력', '월별', '결산']} selected={v.tab} onSelect={setTab} />
  const sel = useSelection()
  const visible = v.tab === 0 ? list : v.tab === 1 ? list.filter(e => e.date === v.selected) : []
  const selHead = sel.size > 0 && (
    <div class="selhead">
      <div class="r">
        <button class="icon-btn" aria-label="선택 끝내기" onClick={endSelect}><Icon name="close" /></button>
        <span class="tt">{sel.size}건 선택</span>
        <button class="all" onClick={() => selectAll(visible.map(e => e.id))}>전체 선택</button>
      </div>
    </div>
  )
  const pending = s.pending > 0 && <div class="notice">아직 안 올라간 게 {s.pending}건 있어요 · 인터넷이 연결되면 올라가요</div>

  return (
    <div class="page">
      {selHead || <>{header}{tabs}</>}
      {v.tab === 1 ? (
        <>
          {pending}
          {sel.size === 0 && <InboxBanner onOpen={onInbox} />}
          <CalendarPane month={month} selected={v.selected} periodEntries={list} budget={budget} expense={heroSum.expense} ahead={sum.expense - heroSum.expense} iconOf={iconOf} authors={authors} onEdit={onEdit} />
        </>
      ) : (
        <>
          <SummaryHero expense={heroSum.expense} income={heroSum.income} label={yearly ? `${month.y}년 지출` : current ? '이번 달 지출' : `${month.m}월 지출`}
            budgetLabel={current ? '이번 달 쓸 수 있는 돈' : `${month.m}월 예산`} budget={budget} daysLeft={daysLeft}
            upcoming={upcoming.reduce((a, e) => a + expenseAmount(e), 0)} planned={planned} onBudget={onBudget} />
          <InboxBanner onOpen={onInbox} />
          {pending}
          {!s.loaded ? <div class="empty card"><div class="t">가계부를 받는 중…</div></div>
            : v.tab === 0 ? <DayList list={list} iconOf={iconOf} authors={authors} onEdit={onEdit} today={current ? today : ''} />
            : v.tab === 2 ? <YearList year={month.y} />
            : <><Settlement list={list} expense={sum.expense} /><MonthNotes month={month} /></>}
        </>
      )}
    </div>
  )
}

function TabPills({ items, selected, onSelect }: { items: string[]; selected: number; onSelect: (i: number) => void }) {
  return (
    <div class="tabs" role="tablist">
      {items.map((t, i) => <button key={t} role="tab" aria-selected={i === selected} class={i === selected ? 'on' : ''} onClick={() => onSelect(i)}>{t}</button>)}
    </div>
  )
}

/**
 * 요약. 예산이 있으면 남은 돈을 크게 (0.45.0 시안 1-③): "11만원 남았어요", 막대, 쓴 돈 · 하루에 쓸 수 있는 돈.
 * 남은 돈 = 홈 '쓸 수 있는 돈': 예산 − 오늘까지 쓴 돈 − 다가올 내역(오늘 뒤 날짜) − 아직 내역이 안 된 정기 · 할부 (0.46.0). 예산이 없으면 지출을 크게, 수입과 차이는 문장으로.
 */
function SummaryHero({ expense, income, label, budgetLabel, budget, daysLeft, upcoming, planned, onBudget }: {
  expense: number; income: number; label: string; budgetLabel: string; budget: number; daysLeft: number; upcoming: number; planned: number; onBudget: () => void
}) {
  const used = expense + upcoming + planned
  const pct = budget > 0 ? Math.trunc((used * 100) / budget) : 0
  const left = budget - used
  const gap = income - expense
  const gapText = gap < 0 && income > 0 ? `수입보다 ${numFmt(-gap)}원 더 씀` : gap > 0 ? `${numFmt(gap)}원 남음` : ''
  const perDay = budget > 0 && left > 0 && daysLeft > 0 ? `하루 ${shortWon(Math.trunc(left / daysLeft))}원씩 · ${daysLeft}일` : ''
  const ahead = budget > 0 ? (upcoming + planned > 0 ? `지출 예정 ${numFmt(upcoming + planned)}원도 빼고 셌어요` : '') : upcoming > 0 ? `다가올 내역 ${numFmt(upcoming)}원은 따로 세요` : ''
  const amount = numFmt(expense)
  if (budget > 0) return (
    <button class="hero" onClick={onBudget}>
      <div class="lbl">{budgetLabel}</div>
      <div class={`big left ${left < 0 ? 'over' : ''}`}><span class="n">{shortWon(Math.abs(left))}원</span><span class="u">{left < 0 ? ' 넘었어요' : ' 남았어요'}</span></div>
      <div class="meter"><div style={{ width: `${Math.min(100, Math.max(0, pct))}%` }} /></div>
      <div class="foot"><span class="grow">쓴 돈 <b class="exp">{amount}원</b></span><span>{perDay}</span></div>
      {ahead && <div class="soon">{ahead}</div>}
    </button>
  )
  return (
    <div class="hero">
      <div class="lbl">{label}</div>
      <div class="big"><span class={`n ${amount.length > 11 ? 's' : ''}`}>{amount}</span><span class="u">원</span></div>
      <div class="hline">수입 <b class="inc">{numFmt(income)}원</b>{gapText && <> · <b style={{ color: 'var(--ink)' }}>{gapText}</b></>}</div>
      {ahead && <div class="soon">{ahead}</div>}
    </div>
  )
}

/** 내역 한 줄. selectable 이면 길게 눌러 고르기 시작, 고르는 중엔 누르면 고름 */
export function EntryRow({ e, icon, author, onEdit, selectable, showTime }: { e: Entry; icon: string; author?: Author; onEdit: (e: Entry) => void; selectable?: boolean; showTime?: boolean }) {
  const names = useAssetNames()
  const sel = useSelection()
  const lp = useLongPress(() => { if (selectable) toggleSelect(e.id) })
  const selecting = selectable && sel.size > 0
  const on = selecting && sel.has(e.id)
  const title = e.note || e.counterparty || (e.kind === Kind.TRANSFER ? '이체' : leafOf(e.category) || rootOf(e.category))
  const meta = e.kind === Kind.TRANSFER ? `${names(e.account)} → ${names(e.toAccount)}` + (e.fee > 0 ? ` · 수수료 ${numFmt(e.fee)}` : '')
    : (e.category || '미분류') + (pointsOf(e) > 0 ? ` · 포인트 ${numFmt(pointsOf(e))}` : '')
  return (
    <button class={`erow ${on ? 'sel' : ''}`} {...(selectable ? lp.handlers : {})}
      onClick={() => { if (lp.fired.current) { lp.fired.current = false; return } if (selecting) toggleSelect(e.id); else onEdit(e) }}
      aria-pressed={selecting ? on : undefined} aria-label={`${title} ${numFmt(e.amount)}원, ${selecting ? (on ? '선택됨' : '선택') : '수정'}`}>
      {selecting && <span class="ck" aria-hidden="true">{on ? '✓' : ''}</span>}
      <Badge category={e.category} icon={icon} kind={e.kind} size={32} author={author} />
      <div class="grow">
        <div class="t ell">{title}</div>
        <div class="m ell">{showTime && e.time && `${e.time.slice(0, 5)} · `}{meta}{e.memo && ` · ${e.memo}`}</div>
      </div>
      <div class={`a ${amountClass(e)}`}>{numFmt(e.amount)}</div>
    </button>
  )
}

const byTime = (a: Entry, b: Entry) => (b.time > a.time ? 1 : b.time < a.time ? -1 : b.createdAt - a.createdAt)

/** 날짜 "12.7." 먹색 굵게 + 요일 (일 코랄 · 토 파랑 · 나머지 회색). 목록 · 오늘 카드 · 달력 같은 표기 */
function DateText({ date }: { date: string }) {
  const wd = weekday(date)
  return <>{+date.slice(5, 7)}.{+date.slice(8, 10)}.&nbsp;<span class={wd === 0 ? 'sun' : wd === 6 ? 'sat' : 'wd'}>{WEEKDAYS[wd]}</span></>
}
const dayTotal = (l: Entry[]): [number, number] => [l.reduce((a, e) => a + expenseAmount(e), 0), l.reduce((a, e) => a + incomeAmount(e), 0)]

function DayHead({ date, total, high, ids, count }: { date: string; total?: [number, number]; high?: boolean; ids?: string[]; count?: number }) {
  const sel = useSelection()
  const Tag = sel.size > 0 && ids ? 'button' : 'div'
  return (
    <Tag class={`dhead ${count !== undefined ? 'lg' : ''}`} style={Tag === 'button' ? { width: '100%', textAlign: 'left' } : undefined} onClick={Tag === 'button' ? () => toggleMany(ids!) : undefined}
      aria-label={Tag === 'button' ? `${+date.slice(5, 7)}월 ${+date.slice(8, 10)}일 내역 전부 고르기` : undefined}>
      <DateText date={date} />
      {count !== undefined && <span class="wd">&nbsp;· {count}건</span>}
      {date === todaySeoul() && <span class="tdy">&nbsp;· 오늘</span>}
      {high && <span class="high">많이 씀</span>}
      {total && <>
        <span class="grow" />
        {total[0] > 0 && <span class="exp">{numFmt(total[0])}{count !== undefined && '원'}</span>}
        {total[1] > 0 && <span class="inc" style={{ marginLeft: 8 }}>{numFmt(total[1])}{count !== undefined && '원'}</span>}
      </>}
    </Tag>
  )
}

function groupByDay(list: Entry[]): [string, Entry[]][] {
  const m = new Map<string, Entry[]>()
  for (const e of list) { const l = m.get(e.date); if (l) l.push(e); else m.set(e.date, [e]) }
  return [...m].sort((a, b) => (a[0] < b[0] ? 1 : -1)).map(([d, l]) => [d, l.sort(byTime)])
}

function DayList({ list, iconOf, authors, onEdit, today }: { list: Entry[]; iconOf: (e: Entry) => string; authors: Map<string, Author>; onEdit: (e: Entry) => void; today: string }) {
  const all = groupByDay(list)
  // 이번 달이면 오늘은 맨 위 카드로 따로 (0.42.0 시안 ②), 나머지 날은 한 장 안에
  const todayList = today ? all.find(([d]) => d === today)?.[1] ?? [] : []
  const groups = today ? all.filter(([d]) => d < today) : all
  const ahead = today ? all.filter(([d]) => d > today).reverse() : []
  return <>
    {today && <TodayCard date={today} list={todayList} iconOf={iconOf} authors={authors} onEdit={onEdit} />}
    {ahead.length > 0 && <section class="soon-wrap" aria-label="다가올 내역">
      <div class="soon-lbl">다가올 내역</div>
      <div class="card days soon">
        {ahead.map(([d, l], i) => {
          const [exp, inc] = dayTotal(l)
          return <div key={d}>
            {i > 0 && <div class="dsep" />}
            <div class="dhead lg"><DateText date={d} /><span class="dday">D-{daysBetween(today, d)}</span><span class="grow" />
              {exp > 0 && <span class="exp">{numFmt(exp)}원</span>}{inc > 0 && <span class="inc" style={{ marginLeft: 8 }}>{numFmt(inc)}원</span>}</div>
            {l.map(e => <EntryRow key={e.id} e={e} icon={iconOf(e)} author={authors.get(e.createdBy)} onEdit={onEdit} selectable />)}
          </div>
        })}
      </div>
    </section>}
    {!today && !groups.length && <div class="empty card"><div class="h">아직 기록이 없어요</div><div class="t">아래 + 버튼으로 첫 내역을 남겨보세요.</div></div>}
    {groups.length > 0 && <div class="card days">
      {groups.map(([d, l], i) => (
        <div key={d}>
          {i > 0 && <div class="dsep" />}
          <DayHead date={d} ids={l.map(e => e.id)} total={dayTotal(l)} count={l.length} />
          {l.map(e => <EntryRow key={e.id} e={e} icon={iconOf(e)} author={authors.get(e.createdBy)} onEdit={onEdit} selectable />)}
        </div>
      ))}
    </div>}
  </>
}

/** 목록 맨 위 오늘 카드: 오늘 합계 · 내역마다 시각. 오늘 내역이 없어도 보임 */
function TodayCard({ date, list, iconOf, authors, onEdit }: { date: string; list: Entry[]; iconOf: (e: Entry) => string; authors: Map<string, Author>; onEdit: (e: Entry) => void }) {
  const sel = useSelection()
  const exp = list.reduce((a, e) => a + expenseAmount(e), 0), inc = list.reduce((a, e) => a + incomeAmount(e), 0)
  const Tag = sel.size > 0 && list.length ? 'button' : 'div'
  return (
    <section class="card today" aria-label="오늘 내역">
      <Tag class="thead" onClick={Tag === 'button' ? () => toggleMany(list.map(e => e.id)) : undefined}>
        <b>오늘</b><span class="d"><DateText date={date} />{list.length > 0 && <span class="wd">&nbsp;· {list.length}건</span>}</span>
        <span class="grow" />
        {list.length > 0 && (exp > 0 || inc === 0) && <span class={`sum ${exp > 0 ? 'exp' : ''}`}>{numFmt(exp)}원</span>}
        {inc > 0 && <span class={`sum inc ${exp > 0 ? 'small' : ''}`}>{numFmt(inc)}원</span>}
      </Tag>
      {!list.length && <div class="none">오늘은 아직 없어요</div>}
      {list.map(e => <EntryRow key={e.id} e={e} icon={iconOf(e)} author={authors.get(e.createdBy)} onEdit={onEdit} selectable showTime />)}
    </section>
  )
}

// ───── 달력 탭 ─────

function CalendarPane({ month, selected, periodEntries, budget, expense, ahead, iconOf, authors, onEdit }: {
  month: YM; selected: string; periodEntries: Entry[]; budget: number; expense: number; ahead: number; iconOf: (e: Entry) => string; authors: Map<string, Author>; onEdit: (e: Entry) => void
}) {
  const s = useStore()
  const p = usePrefs()
  const ms = s.monthStart
  const weekMode = p.calendarView === 'week'
  const [onlyHigh, setOnlyHigh] = useState<string>('') // 켠 달
  const high0 = onlyHigh === ymKey(month)
  const today = todaySeoul()
  const start = periodStart(month, ms), end = periodEnd(month, ms)
  const limit = HighDays.threshold(expense, budget, start, end, today)
  const high = useMemo(() => HighDays.of(periodEntries, limit), [periodEntries, limit])
  const byDay = useMemo(() => {
    const m = new Map<string, Entry[]>()
    for (const e of s.entries) { const l = m.get(e.date); if (l) l.push(e); else m.set(e.date, [e]) }
    return m
  }, [s.entries])
  const gridStart = weekStartOf(start, p.weekStart)
  const weeks = Math.floor(daysBetween(gridStart, end) / 7) + 1
  const ws = weekStartOf(selected, p.weekStart)
  const days = weekMode ? [selected]
    : high0 ? [...high.keys()].sort().reverse()
    : [selected, ...[6, 5, 4, 3, 2, 1, 0].map(i => addDays(ws, i)).filter(d => d !== selected && (byDay.get(d)?.length ?? 0) > 0)]
  const shown = days.filter(d => (d === selected && !high0) || (byDay.get(d)?.length ?? 0) > 0)

  return (
    <>
      <div class="calbar">
        <span class="sub">쓴 돈&nbsp;</span>
        <b class="exp" style={{ fontWeight: 800 }}>{numFmt(expense)}</b>
        <span class="grow calahead">{ahead > 0 && `예정 ${numFmt(ahead)}`}</span>
        {!weekMode && high.size > 0 && (
          <button class={`hichip ${high0 ? 'on' : ''}`} role="switch" aria-checked={high0} aria-label={`많이 쓴 날 ${high.size}일만 보기`}
            onClick={() => setOnlyHigh(high0 ? '' : ymKey(month))}><i />많이 쓴 날 {high.size}</button>
        )}
        <div class="mode">
          {([['month', '달력'], ['week', '주간']] as const).map(([k, l]) => (
            <button key={k} class={p.calendarView === k ? 'on' : ''} aria-label={`${l} 보기`} onClick={() => { setPrefs({ calendarView: k }); setOnlyHigh('') }}>{l}</button>
          ))}
        </div>
      </div>
      {weekMode ? <WeekCard selected={selected} /> : (
        <div class="card cal">
          <div class="wk">{Array.from({ length: 7 }, (_, i) => { const d = (p.weekStart + i) % 7; return <div key={i} class="wn" style={{ color: d === 0 ? 'var(--sunday)' : d === 6 ? 'var(--saturday)' : undefined }}>{WEEKDAYS[d]}</div> })}</div>
          {Array.from({ length: weeks }, (_, w) => (
            <div class="wk" key={w}>
              {Array.from({ length: 7 }, (_, i) => {
                const day = addDays(gridStart, w * 7 + i)
                if (day < start || day > end) return <div key={i} />
                const items = byDay.get(day) ?? []
                const exp = items.reduce((a, e) => a + expenseAmount(e), 0), inc = items.reduce((a, e) => a + incomeAmount(e), 0)
                const hi = high.has(day), sel = day === selected, dow = weekday(day)
                return (
                  <button key={i} class="cell" onClick={() => select(day)}
                    aria-label={`${+day.slice(5, 7)}월 ${+day.slice(8)}일` + (exp > 0 ? ` 지출 ${numFmt(exp)}원` : '') + (inc > 0 ? ` 수입 ${numFmt(inc)}원` : '') + (hi ? ', 많이 쓴 날' : '')}>
                    <span class={`c ${sel ? 'sel' : hi ? 'hi' : day === today ? 'td' : ''}`}
                      style={!sel && !hi ? { color: dow === 0 ? 'var(--sunday)' : dow === 6 ? 'var(--saturday)' : undefined } : undefined}>{+day.slice(8)}</span>
                    {exp > 0 ? <span class={`v ${hi ? 'hi' : ''}`}>{shortWon(exp)}</span> : inc > 0 ? <span class="v in">{shortWon(inc)}</span> : null}
                  </button>
                )
              })}
            </div>
          ))}
          {high.size > 0 && <div class="legend">동그라미 = {budget > 0 ? `하루 예산(${shortWon(limit)})` : `하루 평균의 1.5배(${shortWon(limit)})`}보다 많이 쓴 날</div>}
        </div>
      )}
      <div style={{ height: 10 }} />
      {high0 && <div class="sub" style={{ fontSize: 12, fontWeight: 700, padding: '0 22px 6px' }}>많이 쓴 날 {high.size}일 · 기준 {numFmt(limit)}원</div>}
      {shown.map((d, i) => {
        const l = (byDay.get(d) ?? []).slice().sort(byTime)
        if (!l.length) return (
          <div key={d} class="card nodata" style={{ marginTop: i > 0 ? 10 : 0 }}>
            <div style={{ fontSize: 12, fontWeight: 700 }}>{+d.slice(5, 7)}.{+d.slice(8)} {WEEKDAYS[weekday(d)]}{d === today && ' · 오늘'}</div>
            <div class="sub" style={{ fontSize: 13, marginTop: 4 }}>이 날은 기록이 없어요</div>
          </div>
        )
        const prevEmpty = i === 0 || (byDay.get(shown[i - 1])?.length ?? 0) === 0
        const last = i === shown.length - 1
        return (
          <div key={d} style={{ margin: `${i > 0 && prevEmpty ? 10 : 0}px 16px 0`, background: 'var(--card)', borderRadius: `${prevEmpty ? 22 : 0}px ${prevEmpty ? 22 : 0}px ${last ? 22 : 0}px ${last ? 22 : 0}px`, padding: `${prevEmpty ? 6 : 0}px 0 ${last ? 6 : 0}px` }}>
            {!prevEmpty && <div class="dsep" />}
            <DayHead date={d} total={[l.reduce((a, e) => a + expenseAmount(e), 0), l.reduce((a, e) => a + incomeAmount(e), 0)]} high={high.has(d)} ids={l.map(e => e.id)} />
            {l.map(e => <EntryRow key={e.id} e={e} icon={iconOf(e)} author={authors.get(e.createdBy)} onEdit={onEdit} selectable />)}
          </div>
        )
      })}
      <MonthNotes month={month} />
    </>
  )
}

/** 주간 보기: 한 주 막대 · 합계 · 지난주와 비교 */
function WeekCard({ selected }: { selected: string }) {
  const s = useStore()
  const p = usePrefs()
  const today = todaySeoul()
  const start = weekStartOf(selected, p.weekStart)
  const end = addDays(start, 6)
  const days = Array.from({ length: 7 }, (_, i) => {
    const d = addDays(start, i)
    const l = s.entries.filter(e => e.date === d)
    return { d, exp: l.reduce((a, e) => a + expenseAmount(e), 0), inc: l.reduce((a, e) => a + incomeAmount(e), 0) }
  })
  const lastExp = inRange(s.entries, addDays(start, -7), addDays(start, -1)).reduce((a, e) => a + expenseAmount(e), 0)
  const exp = days.reduce((a, x) => a + x.exp, 0), inc = days.reduce((a, x) => a + x.inc, 0)
  const max = Math.max(...days.map(x => x.exp))
  const n = today < start ? 0 : today > end ? 7 : daysBetween(start, today) + 1
  const avg = n ? Math.trunc(exp / n) : 0
  const mid = addDays(start, 3)
  const compare = lastExp === 0 && exp === 0 ? '지난주도 지출 없음' : lastExp === 0 ? '지난주는 지출 없음' : exp === lastExp ? '지난주와 같아요'
    : exp < lastExp ? `지난주보다 ${numFmt(lastExp - exp)}원 덜 썼어요` : `지난주보다 ${numFmt(exp - lastExp)}원 더 썼어요`
  return (
    <div class="card weekc">
      <div class="row">
        <button class="round" style={{ color: 'var(--ink)' }} aria-label="지난주" onClick={() => select(addDays(selected, -7))}><Icon name="left" size={19} /></button>
        <div class="grow" style={{ textAlign: 'center' }}>
          <div style={{ fontSize: 16, fontWeight: 800 }}>{+mid.slice(5, 7)}월 {Math.floor((+mid.slice(8) - 1) / 7) + 1}주</div>
          <div class="mut" style={{ fontSize: 11 }}>{+start.slice(5, 7)}.{+start.slice(8)} ~ {+end.slice(5, 7)}.{+end.slice(8)}</div>
        </div>
        <button class="round" style={{ color: 'var(--ink)' }} aria-label="다음 주" onClick={() => select(addDays(selected, 7))}><Icon name="right" size={19} /></button>
      </div>
      <div class="row" style={{ padding: '10px 12px 0', alignItems: 'flex-end' }}>
        <div class="grow"><div class="sub" style={{ fontSize: 12 }}>이번 주 지출</div><div class="exp" style={{ fontSize: 22, fontWeight: 800 }}>{numFmt(exp)}원</div></div>
        <div style={{ textAlign: 'right', fontSize: 12 }}>
          {inc > 0 && <div class="inc b">수입 {numFmt(inc)}</div>}
          {avg > 0 && <div class="sub">하루 평균 {numFmt(avg)}</div>}
        </div>
      </div>
      <div style={{ fontSize: 13, fontWeight: 700, padding: '6px 12px 12px', color: lastExp === 0 ? 'var(--sub)' : exp <= lastExp ? 'var(--inc)' : 'var(--pri)' }}>{compare}</div>
      <div style={{ height: 1, background: 'var(--line)', margin: '0 10px' }} />
      <div class="wbars">
        {days.map(x => {
          const on = x.d === selected, dow = weekday(x.d)
          const h = x.exp > 0 ? Math.max(4, (76 * x.exp) / max) : 3
          return (
            <button key={x.d} class={`wbar ${on ? 'on' : ''}`} onClick={() => select(x.d)} aria-label={`${+x.d.slice(5, 7)}월 ${+x.d.slice(8)}일 ${x.exp > 0 ? `지출 ${numFmt(x.exp)}원` : '지출 없음'}`}>
              <span class="v">{x.exp > 0 ? shortWon(x.exp) : ''}</span>
              <span class="bx"><div style={{ height: h, background: x.exp === 0 ? 'var(--line)' : on ? 'var(--pri)' : 'color-mix(in srgb, var(--pri) 38%, transparent)' }} /></span>
              <span style={{ fontSize: 12, fontWeight: 700, marginTop: 6, color: dow === 0 ? 'var(--sunday)' : dow === 6 ? 'var(--saturday)' : 'var(--sub)' }}>{WEEKDAYS[dow]}</span>
              <span class="d">{+x.d.slice(8)}</span>
              <span class="td" style={{ background: x.d === today ? 'var(--pri)' : 'transparent' }} />
            </button>
          )
        })}
      </div>
    </div>
  )
}

// ───── 월별 · 결산 · 메모 ─────

function YearList({ year }: { year: number }) {
  const s = useStore()
  const ms = s.monthStart
  // 처음 기록한 달 전 · 아직 안 온 달은 0원 줄을 쭉 늘어놓지 않음 (기록이 있으면 보임, 0.55.2)
  const first = s.entries.reduce((a, e) => (e.date < a ? e.date : a), '9999-12-31')
  const today = todaySeoul()
  const nowEnd = periodEnd(periodOf(today, ms), ms)
  const rows = Array.from({ length: 12 }, (_, i) => 12 - i).map(m => {
    const ym = { y: year, m }
    const st = periodStart(ym, ms), en = periodEnd(ym, ms)
    const all = inRange(s.entries, st, en)
    // 이번 달은 오늘까지 쓴 돈만 (앞날짜로 미리 적은 건 지출 예정, 홈 · 목록과 같은 숫자, 0.56.0)
    const list = st <= today && today <= en ? all.filter(e => e.date <= today) : all
    return { m, ym, st, en, list, show: all.length > 0 || (en >= first && st <= nowEnd) }
  }).filter(x => x.show)
  if (!rows.length) return <div class="card empty">{year}년에는 기록이 없어요</div>
  return (
    <div class="card year">
      {rows.map(({ m, ym, st, en, list }) => {
        const x = summary(list)
        return (
          <button key={m} class="yrow" onClick={() => openMonth(ym)}>
            <div style={{ width: 72 }}>
              <div style={{ fontSize: 16, fontWeight: 800 }}>{m}월</div>
              <div class="mut" style={{ fontSize: 11 }}>{+st.slice(5, 7)}.{+st.slice(8)}~{+en.slice(5, 7)}.{+en.slice(8)}</div>
            </div>
            <div class="r inc">{numFmt(x.income)}</div>
            <div class="r">
              <div class="exp">{numFmt(x.expense)}</div>
              <div style={{ fontSize: 11, fontWeight: 400, color: x.balance > 0 ? 'var(--inc)' : x.balance < 0 ? 'var(--pri)' : 'var(--mut)' }}>{numFmt(Math.abs(x.balance))}</div>
            </div>
          </button>
        )
      })}
    </div>
  )
}

function Settlement({ list, expense }: { list: Entry[]; expense: number }) {
  const s = useStore()
  const rows = Stats.byRoot(list)
  const icons = new Map(s.categories.filter(c => !c.income && !c.name.includes(' › ')).map(c => [c.name, c.icon]))
  if (!rows.length) return <div class="empty card"><div class="h">지출이 없어요</div><div class="t">이 기간에는 지출 기록이 없어요.</div></div>
  return (
    <div class="card settle">
      <div class="sub" style={{ fontSize: 13, fontWeight: 700, padding: '6px 0' }}>분류별 지출</div>
      {rows.map(([root, v]) => {
        const pct = expense > 0 ? Math.trunc((v * 100) / expense) : 0
        const t = toneIndex(root, 0)
        return (
          <div class="srow" key={root}>
            <Badge category={root} icon={icons.get(root) ?? ''} kind={root === Stats.FEE ? 2 : 0} />
            <div class="grow" style={{ paddingLeft: 12 }}>
              <div class="row"><b style={{ fontSize: 15, fontWeight: 700 }}>{root}</b><span class="sub" style={{ fontSize: 13 }}>&nbsp;{pct}%</span><span class="grow" /><b class="exp" style={{ fontSize: 15, fontWeight: 700 }}>{numFmt(v)}</b></div>
              <div class="meter" style={{ marginTop: 7 }}><div style={{ width: `${Math.min(100, Math.max(1, pct))}%`, background: t < 0 ? 'var(--transfer)' : `var(--t${t}f)` }} /></div>
            </div>
          </div>
        )
      })}
    </div>
  )
}

export function MonthNotes({ month }: { month: YM }) {
  const s = useStore()
  const key = ymKey(month)
  const list = s.notes.filter(n => n.month === key)
  const [editing, setEditing] = useState<{ id: string; body: string } | null>(null)
  return (
    <div class="card notes">
      <div class="row">
        <Icon name="note" size={18} />
        <b class="grow" style={{ fontSize: 15, fontWeight: 800, paddingLeft: 6 }}>{month.m}월 메모</b>
        <button class="txtbtn" aria-label={`${month.m}월 메모 쓰기`} onClick={() => setEditing({ id: '', body: '' })}>＋ 쓰기</button>
      </div>
      {!list.length && <div class="sub" style={{ fontSize: 13, padding: '2px 8px 8px 0' }}>이번 달 다짐 · 할 일 · 카드 혜택을 적어 두세요</div>}
      {list.map(n => <button key={n.id} class="n" onClick={() => setEditing({ id: n.id, body: n.body })}>{n.body}</button>)}
      {editing && (
        <Sheet title={editing.id ? `${month.m}월 메모` : `${month.m}월 메모 쓰기`} onClose={() => setEditing(null)}>
          <textarea class="field" style={{ minHeight: 140, marginTop: 14 }} maxLength={1000} placeholder="예) 자동차 보험 갱신 12/10, 견적 받아두기" aria-label="메모 내용"
            value={editing.body} onInput={e => setEditing({ ...editing, body: (e.target as HTMLTextAreaElement).value })} />
          <div class="btns" style={{ marginTop: 14 }}>
            {editing.id && <button class="sbtn gray" style={{ flex: 'none', padding: '0 18px' }} onClick={() => { deleteNote(editing.id); setEditing(null) }}>삭제</button>}
            <button class="sbtn" disabled={!editing.body.trim()} onClick={() => { saveNote(key, editing.id, editing.body); setEditing(null) }}>저장</button>
          </div>
        </Sheet>
      )}
    </div>
  )
}

/** 예: 이번 달 · 2026년 11월 (통계 머리 등) */
export const periodName = (m: YM, today: string, ms: number) => (ymKey(m) === ymKey(periodOf(today, ms)) ? '이번 달' : `${m.m}월`)
export { addMonths }
