// 통계 탭 (안드로이드 ui/stats/StatsScreen: 한 장 요약)
import { useMemo, useState } from 'preact/hooks'
import { MonthHeader, monthLabel } from './home'
import { Entry, Kind, Stats, YM, addMonths, expenseAmount, inRange, leafOf, numFmt, periodEnd, periodOf, periodStart, pointsOf, todaySeoul, ymKey } from './model'
import { recurOf } from './budget'
import { Badge, Icon, Sheet, Tag, useStore } from './parts'
import { setPrefs, usePrefs } from './prefs'
import { PlanCalc } from './recur'
import { showMonth, useView } from './view'

const SERIES = ['var(--s0)', 'var(--s1)', 'var(--s2)', 'var(--s3)', 'var(--s4)']
const short = (v: number) => (v >= 100_000_000 ? `${(Math.round(v / 10_000_000) / 10).toString()}억` : v >= 10_000 ? `${Math.trunc(v / 10_000)}만` : numFmt(v))

export function StatsScreen({ onEdit, onRecur }: { onEdit: (e: Entry) => void; onRecur: () => void }) {
  const s = useStore()
  const v = useView()
  const month = v.month
  const ms = s.monthStart
  const today = todaySeoul()
  const range = (m: YM) => inRange(s.entries, periodStart(m, ms), periodEnd(m, ms))
  const now = useMemo(() => range(month), [s.entries, month, ms])
  const before = useMemo(() => range(addMonths(month, -1)), [s.entries, month, ms])
  const rows = Stats.byRoot(now)
  const prevRows = new Map(Stats.byRoot(before))
  const total = rows.reduce((a, r) => a + r[1], 0)
  const prevTotal = [...prevRows.values()].reduce((a, b) => a + b, 0)
  const icons = new Map(s.categories.filter(c => !c.income && !c.name.includes(' › ')).map(c => [c.name, c.icon]))
  const [open, setOpen] = useState<string | null>(null)
  const top = Stats.topWithOther(rows)
  const colorOf = (i: number, name: string) => (name === Stats.OTHER && i === top.length - 1 && rows.length > top.length ? 'var(--s-other)' : SERIES[i] ?? 'var(--s-other)')
  const current = ymKey(month) === ymKey(periodOf(today, ms))
  const d = total - prevTotal
  const compare = prevTotal === 0 ? '지난달 기록 없음' : d > 0 ? `지난달보다 ${numFmt(d)}원 더 씀` : d < 0 ? `지난달보다 ${numFmt(-d)}원 덜 씀` : '지난달과 같음'
  const saved = now.reduce((a, e) => a + pointsOf(e), 0)
  const amount = numFmt(total)
  const pctTop = Stats.percents(top.map(r => r[1]))
  const months = [5, 4, 3, 2, 1, 0].map(i => addMonths(month, -i))
  const sums = months.map(m => range(m).reduce((a, e) => a + expenseAmount(e), 0))
  const maxSum = Math.max(1, ...sums)

  return (
    <div class="page">
      <MonthHeader label={monthLabel(month, today)} unit="달" showToday={!current} todayText="이번 달" />
      <div class="card sc" style={{ marginTop: 12 }}>
        <div class="sub" style={{ fontSize: 13 }}>{current ? '이번 달 지출' : `${month.m}월 지출`}</div>
        <div class="big"><span class={`n ${amount.length > 11 ? 's' : ''}`}>{amount}</span><span class="u">원</span></div>
        {(prevTotal > 0 || total > 0) && <div class="sub" style={{ fontSize: 13, marginTop: 4 }}>{compare}</div>}
        {saved > 0 && <div class="sub" style={{ fontSize: 13, marginTop: 2 }}>포인트 · 할인으로 {numFmt(saved)}원 아꼈어요</div>}
        {total === 0 ? <div class="mut" style={{ fontSize: 13, marginTop: 10 }}>이 달에는 지출이 없어요</div> : <>
          <div class="share" role="img" aria-label={'분류 비율 ' + top.map((r, i) => `${r[0]} ${pctTop[i]}%`).join(', ')}>
            {top.map(([n, val], i) => <div key={n} style={{ flex: Math.max(val / total, 0.004), background: colorOf(i, n) }} />)}
          </div>
          <div class="legend2">
            {top.map(([n], i) => <span key={n}><i style={{ background: colorOf(i, n) }} />{n} <b style={{ color: 'var(--ink)', fontWeight: 800 }}>{pctTop[i]}%</b></span>)}
          </div>
        </>}
      </div>
      {rows.length > 0 && (
        <div class="card sc" style={{ paddingBottom: 8, paddingTop: 14 }}>
          <h3>분류별</h3>
          {rows.map(([name, val], i) => {
            const pct = Stats.percents(rows.map(r => r[1]))[i]
            const ch = Stats.change(val, prevRows.get(name) ?? 0)
            const chText = ch === null ? '지난달 없음' : ch > 0 ? `지난달 +${ch}%` : `지난달 ${ch}%`
            return (
              <button key={name} class="mrow" onClick={() => setOpen(name)} aria-label={`${name} ${numFmt(val)}원, ${pct}%, ${chText}, 눌러서 자세히`}>
                <Badge category={name} icon={icons.get(name) ?? ''} kind={name === Stats.FEE ? Kind.TRANSFER : Kind.EXPENSE} size={38} />
                <div class="grow">
                  <div class="row"><b class="grow ell" style={{ fontSize: 15, fontWeight: 700 }}>{name}</b><b style={{ fontSize: 15, fontWeight: 800 }}>{numFmt(val)}원</b></div>
                  <div class="row" style={{ marginTop: 6, gap: 8 }}>
                    <div class="mtrack"><div style={{ width: `${Math.min(100, Math.max(2, (val * 100) / rows[0][1]))}%` }} /></div>
                    <span class="sub" style={{ fontSize: 11, whiteSpace: 'nowrap' }}>{pct}% · {chText}</span>
                  </div>
                </div>
              </button>
            )
          })}
        </div>
      )}
      <FixedCard month={month} onRecur={onRecur} />
      <div class="card sc">
        <h3>최근 6달</h3>
        <div class="bars">
          {months.map((m, i) => {
            const on = ymKey(m) === ymKey(month)
            return (
              <button key={ymKey(m)} onClick={() => showMonth(m)} aria-label={`${m.m}월 ${numFmt(sums[i])}원${on ? ', 보고 있는 달' : ''}`}>
                {on && <span style={{ fontSize: 11, fontWeight: 800, paddingBottom: 4, whiteSpace: 'nowrap' }}>{short(sums[i])}</span>}
                <span class="bb" style={{ height: Math.max(2, (140 * sums[i]) / maxSum), opacity: on ? 1 : 0.35 }} />
              </button>
            )
          })}
        </div>
        <div class="blbl">{months.map(m => <span key={ymKey(m)} class={ymKey(m) === ymKey(month) ? 'on' : ''}>{m.m}월</span>)}</div>
        <div class="mut" style={{ fontSize: 11, marginTop: 8 }}>막대를 누르면 그 달 통계로 바뀌어요</div>
      </div>
      {open && <CategorySheet root={open} icon={icons.get(open) ?? ''} now={now} before={before} onClose={() => setOpen(null)} onEdit={e => { setOpen(null); onEdit(e) }} />}
    </div>
  )
}

function CategorySheet({ root, icon, now, before, onClose, onEdit }: { root: string; icon: string; now: Entry[]; before: Entry[]; onClose: () => void; onEdit: (e: Entry) => void }) {
  const subs = Stats.bySub(now, root)
  const total = subs.reduce((a, r) => a + r[1], 0)
  const prev = new Map(Stats.byRoot(before)).get(root) ?? 0
  const ch = Stats.change(total, prev)
  const list = now.filter(e => expenseAmount(e) > 0 && Stats.rootOf(e) === root).sort((a, b) => (a.date === b.date ? b.createdAt - a.createdAt : a.date < b.date ? 1 : -1))
  const pct = Stats.percents(subs.map(r => r[1]))
  return (
    <Sheet onClose={onClose}>
      <div class="row" style={{ gap: 12 }}>
        <Badge category={root} icon={icon} kind={root === Stats.FEE ? Kind.TRANSFER : Kind.EXPENSE} size={44} />
        <div class="grow">
          <div style={{ fontSize: 18, fontWeight: 800 }}>{root}</div>
          <div class="sub" style={{ fontSize: 12 }}>{ch === null ? '지난달엔 없었어요' : ch >= 0 ? `지난달 ${numFmt(prev)}원보다 ${ch}% 늘었어요` : `지난달 ${numFmt(prev)}원보다 ${-ch}% 줄었어요`}</div>
        </div>
        <b style={{ fontSize: 18, fontWeight: 900 }}>{numFmt(total)}원</b>
      </div>
      {subs.length > 1 && <>
        <div class="sub" style={{ fontSize: 12, fontWeight: 700, padding: '16px 0 4px' }}>하위 분류</div>
        {subs.map(([n, val], i) => (
          <div key={n} style={{ padding: '6px 0' }}>
            <div class="row"><span class="grow" style={{ fontSize: 14, fontWeight: 600 }}>{n}</span><span class="sub" style={{ fontSize: 13 }}>{numFmt(val)}원 · {pct[i]}%</span></div>
            <div class="mtrack" style={{ height: 6, marginTop: 5 }}><div style={{ width: `${Math.min(100, Math.max(2, (val * 100) / subs[0][1]))}%` }} /></div>
          </div>
        ))}
      </>}
      <div class="sub" style={{ fontSize: 12, fontWeight: 700, padding: '16px 0 4px' }}>내역 {list.length}건</div>
      {list.map(e => (
        <button key={e.id} class="mrow" style={{ padding: '10px 2px' }} onClick={() => onEdit(e)}>
          <span class="sub" style={{ width: 48, fontSize: 13, flex: 'none' }}>{+e.date.slice(5, 7)}.{+e.date.slice(8)}</span>
          <div class="grow" style={{ textAlign: 'left' }}>
            <div class="ell" style={{ fontSize: 15, fontWeight: 600 }}>{e.note || e.counterparty || leafOf(e.category) || (e.kind === Kind.TRANSFER ? '이체 수수료' : root)}</div>
            {leafOf(e.category) && <div class="sub" style={{ fontSize: 12 }}>{leafOf(e.category)}</div>}
          </div>
          <b class="exp" style={{ fontSize: 15, fontWeight: 800 }}>-{numFmt(expenseAmount(e))}</b>
        </button>
      ))}
    </Sheet>
  )
}

/** 고정지출: 정기 일정에 넣은 지출만 (안드로이드 StatsScreen FixedCard) */
function FixedCard({ month, onRecur }: { month: YM; onRecur: () => void }) {
  const s = useStore()
  const p = usePrefs()
  const today = todaySeoul()
  const r = useMemo(() => recurOf(s), [s.schedules, s.runs, s.installments, s.parts])
  const f = useMemo(() => PlanCalc.fixed(r, s.entries, periodStart(month, s.monthStart), periodEnd(month, s.monthStart), today), [r, s.entries, month, s.monthStart, today])
  if (!r.schedules.some(x => x.kind === Kind.EXPENSE)) return null
  const open = p.statsFixedOpen
  return (
    <div class="card sc" style={{ paddingTop: 14, paddingBottom: open ? 8 : 14 }}>
      <button class="row" style={{ width: '100%', textAlign: 'left' }} aria-expanded={open} onClick={() => setPrefs({ statsFixedOpen: !open })}>
        <div class="grow">
          <h3 style={{ margin: 0 }}>고정지출</h3>
          <div class="sub" style={{ fontSize: 12, marginTop: 2 }}>완료 {numFmt(f.done)} · 예정 {numFmt(f.planned)}</div>
        </div>
        <b style={{ fontSize: 17, fontWeight: 800, marginRight: 6 }}>{numFmt(f.total)}원</b>
        <span class="mut">{open ? '︿' : '﹀'}</span>
      </button>
      {open && <>
        {f.items.length === 0 && <div class="mut" style={{ fontSize: 13, padding: '10px 0' }}>이 달에는 고정지출이 없어요</div>}
        {f.items.map(x => (
          <div key={x.schedule.id + x.date} class="row" style={{ padding: '9px 0', gap: 10 }}>
            <span class="sub" style={{ width: 34, fontSize: 13, flex: 'none' }}>{+x.date.slice(8)}일</span>
            <div class="grow" style={{ minWidth: 0 }}><div class="ell" style={{ fontSize: 14.5, fontWeight: 700 }}>{x.name}</div><div class="sub ell" style={{ fontSize: 12 }}>{x.category}</div></div>
            <b style={{ fontSize: 14.5, fontWeight: 800, marginRight: 8 }}>{x.approx ? '약 ' : ''}{numFmt(x.amount)}</b>
            <Tag text={x.state === 'DONE' ? '완료' : x.state === 'CONFIRM' ? '확인 필요' : '예정'} tone={x.state === 'DONE' ? 'inc' : x.state === 'CONFIRM' ? 'pri' : 'gray'} />
          </div>
        ))}
        <button class="row" style={{ width: '100%', padding: '10px 0 6px', color: 'var(--pri-ink)', fontSize: 13, fontWeight: 700 }} onClick={onRecur}>
          <span class="grow" style={{ textAlign: 'left' }}>정기·할부에서 관리</span><Icon name="right" size={14} />
        </button>
      </>}
    </div>
  )
}
