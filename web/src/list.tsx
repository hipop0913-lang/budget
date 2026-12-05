import { useMemo } from 'preact/hooks'
import { Entry, Kind, WEEKDAYS, YM, addMonths, daysBetween, expenseAmount, incomeAmount, numFmt, periodEnd, periodOf, periodStart, titleOf, todaySeoul, weekday, ymKey } from './model'
import { Avatar, Badge, IconLeft, IconPlus, IconRight, amountClass, authorsOf, colorOf, useStore } from './parts'

export function ListScreen({ month, setMonth, onOpen, onNew, onPaste, onSettings }: {
  month: YM; setMonth: (m: YM) => void; onOpen: (e: Entry) => void; onNew: () => void; onPaste: () => void; onSettings: () => void
}) {
  const s = useStore()
  const today = todaySeoul()
  const from = periodStart(month, s.monthStart), to = periodEnd(month, s.monthStart)
  const list = useMemo(() => s.entries.filter(e => e.date >= from && e.date <= to), [s.entries, from, to])
  const expense = list.reduce((a, e) => a + expenseAmount(e), 0)
  const income = list.reduce((a, e) => a + incomeAmount(e), 0)
  const budget = s.budgets.find(b => b.month === ymKey(month) && b.category === '')?.amount ?? 0
  const current = ymKey(periodOf(today, s.monthStart)) === ymKey(month)
  const daysLeft = current ? daysBetween(today, to) + 1 : 0
  const perDay = budget > 0 && current && budget > expense ? Math.floor((budget - expense) / daysLeft / 100) * 100 : 0
  const authors = useMemo(() => authorsOf(s.household?.members ?? []), [s.household])
  const icons = useMemo(() => new Map(s.categories.map(c => [c.name, c.icon])), [s.categories])
  const thisYear = +today.slice(0, 4)
  const members = s.household?.members ?? []

  const days: [string, Entry[]][] = []
  for (const e of list) {
    const last = days[days.length - 1]
    if (last && last[0] === e.date) last[1].push(e); else days.push([e.date, [e]])
  }

  return (
    <div class="screen">
      <div class="top">
        <button class="icon-btn" aria-label="이전 달" onClick={() => setMonth(addMonths(month, -1))}><IconLeft /></button>
        <h1>{month.y !== thisYear ? `${month.y}년 ` : ''}{month.m}월</h1>
        <button class="icon-btn" aria-label="다음 달" onClick={() => setMonth(addMonths(month, 1))}><IconRight /></button>
        <div class="grow" />
        <button class="pill" onClick={onSettings} aria-label="설정">
          <span class="avatars">{members.slice(0, 3).map(m => <Avatar key={m.uid} letter={[...m.name][0] ?? '?'} color={colorOf(members, m.uid)} size={24} />)}</span>
          {s.household?.name ?? '가족'}
        </button>
      </div>
      <div class="summary">
        <div><div class="lbl">지출</div><div class="val exp">{numFmt(expense)}</div></div>
        {income > 0 && <div><div class="lbl">수입</div><div class="val inc">{numFmt(income)}</div></div>}
        <div class="grow" />
        {budget > 0 && (
          <div style={{ textAlign: 'right', fontSize: 12 }} class="sub">
            예산 <b style={{ color: 'var(--ink)' }}>{Math.round((expense * 100) / budget)}%</b>
            {perDay > 0 && <> · 하루 {numFmt(perDay)}원</>}
            {budget < expense && <> · {numFmt(expense - budget)}원 넘음</>}
          </div>
        )}
      </div>
      {budget > 0 && <div class="bar"><div style={{ width: `${Math.min(100, (expense * 100) / budget)}%` }} /></div>}
      {s.pending > 0 && <div class="notice">아직 안 올라간 게 {s.pending}건 있어요 · 인터넷이 연결되면 올라가요</div>}
      {!s.loaded ? <div class="empty">가계부를 받는 중…</div> : days.length === 0 ? (
        <div class="card empty">이 달에 적은 내역이 없어요</div>
      ) : (
        <div class="card list">
          {days.map(([date, items]) => {
            const wd = weekday(date)
            return [
              <div class="day" key={date}>
                {+date.slice(5, 7)}.{+date.slice(8, 10)}{' '}
                <span class={wd === 0 ? 'sun' : wd === 6 ? 'sat' : 'wd'}>{WEEKDAYS[wd]}</span>
                {date === today && <span class="wd"> · 오늘</span>}
              </div>,
              ...items.map(e => (
                <button class="item" key={e.id} onClick={() => onOpen(e)} aria-label={`${titleOf(e)} ${numFmt(e.amount)}원, 고치기`}>
                  <Badge category={e.category} icon={icons.get(e.category.split(' › ')[0]) ?? ''} kind={e.kind} author={authors.get(e.createdBy)} />
                  <div class="grow">
                    <div class="t ell">{titleOf(e)}</div>
                    <div class="m ell">
                      {e.kind === Kind.TRANSFER ? `${e.account} → ${e.toAccount}` : e.category || '미분류'}
                      {e.memo && ` · ${e.memo}`}
                    </div>
                  </div>
                  <div class={`amt ${amountClass(e)}`}>{numFmt(e.amount)}</div>
                </button>
              )),
            ]
          })}
        </div>
      )}
      <button class="fab2" onClick={onPaste}>문자 붙여넣기</button>
      <button class="fab" onClick={onNew} aria-label="내역 추가"><IconPlus /></button>
    </div>
  )
}
