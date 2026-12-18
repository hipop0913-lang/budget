// 통계 탭 (안드로이드 ui/stats/StatsScreen: 한 장 요약)
import { useMemo, useState } from 'preact/hooks'
import { MonthHeader, monthLabel, useIcons } from './home'
import { CompareRow, byMember, compare, pctLabel, rowIsNew, rowPct } from './insights'
import { Entry, Kind, Stats, YM, addMonths, expenseAmount, inRange, leafOf, numFmt, periodEnd, periodOf, periodStart, pointsOf, rootOf, rowNote, rowTitle, todaySeoul, ymKey } from './model'
import { recurOf } from './budget'
import { Badge, Icon, Sheet, Tag, authorsOf, useStore } from './parts'
import { setPrefs, usePrefs } from './prefs'
import { PlanCalc } from './recur'
import { showMonth, useView } from './view'

const SERIES = ['var(--s0)', 'var(--s1)', 'var(--s2)', 'var(--s3)', 'var(--s4)']
const short = (v: number) => (v >= 100_000_000 ? `${(Math.round(v / 10_000_000) / 10).toString()}억` : v >= 10_000 ? `${Math.trunc(v / 10_000)}만` : numFmt(v))

export function StatsScreen({ onEdit, onRecur }: { onEdit: (e: Entry) => void; onRecur: () => void }) {
  const s = useStore()
  const v = useView()
  const p = usePrefs()
  const month = v.month
  const ms = s.monthStart
  const today = todaySeoul()
  // 이번 달은 오늘까지 쓴 돈만 셈. 앞날짜로 미리 적은 건 '예정'으로 따로 (홈 · 달력과 같은 숫자, 0.56.0)
  const nowEnd = periodEnd(periodOf(today, ms), ms)
  const entries = useMemo(() => s.entries.filter(e => !(e.date > today && e.date <= nowEnd)), [s.entries, today, nowEnd])
  const ahead = useMemo(() => s.entries.filter(e => e.date > today && e.date <= nowEnd).reduce((a, e) => a + expenseAmount(e), 0), [s.entries, today, nowEnd])
  const range = (m: YM) => inRange(entries, periodStart(m, ms), periodEnd(m, ms))
  const now = useMemo(() => range(month), [entries, month, ms])
  const before = useMemo(() => range(addMonths(month, -1)), [entries, month, ms])
  const rows = Stats.byRoot(now)
  const total = rows.reduce((a, r) => a + r[1], 0)
  const icons = new Map(s.categories.filter(c => !c.income && !c.name.includes(' › ')).map(c => [c.name, c.icon]))
  const [open, setOpen] = useState<string | null>(null)
  const [who, setWho] = useState<string | null>(null) // 사람별 내역 창 (uid, '' = 그 외)
  const top = Stats.topWithOther(rows)
  const colorOf = (i: number, name: string) => (name === Stats.OTHER && i === top.length - 1 && rows.length > top.length ? 'var(--s-other)' : SERIES[i] ?? 'var(--s-other)')
  const current = ymKey(month) === ymKey(periodOf(today, ms))
  const sameDay = p.statsSameDay
  // 지금 달 vs 이전 완료 달 평균 (안드로이드 Insights.compare). 기본은 달 전체, '같은 날짜까지'는 월 중간 비교
  const cmp = useMemo(() => compare(entries, month, m => [periodStart(m, ms), periodEnd(m, ms)], e => Stats.rootOf(e), today, sameDay),
    [entries, ymKey(month), ms, today, sameDay])
  const saved = now.reduce((a, e) => a + pointsOf(e), 0)
  const pctTop = Stats.percents(top.map(r => r[1]))
  const months = [5, 4, 3, 2, 1, 0].map(i => addMonths(month, -i))
  const sums = months.map(m => range(m).reduce((a, e) => a + expenseAmount(e), 0))
  const maxSum = Math.max(1, ...sums)
  const diff = cmp.now - cmp.avg
  const pct = cmp.avg > 0 ? (diff * 100) / cmp.avg : null
  const tone = diff > 0 ? 'var(--pri)' : diff < 0 ? 'var(--save)' : 'var(--sub)'
  const scale = Math.max(1, ...cmp.rows.map(r => Math.max(r.now, r.avg)))

  return (
    <div class="page">
      <h1 class="title st-title">소비 분석</h1>
      <MonthHeader label={monthLabel(month, today)} unit="달" showToday={!current} todayText="이번 달" />
      <div class="card sc">
        <div class="st-mode" role="tablist">
          {([[false, '달 전체 비교'], [true, current ? '오늘 날짜까지 비교' : '같은 날짜까지 비교']] as const).map(([val, label]) => (
            <button key={label} role="tab" aria-selected={val === sameDay} class={val === sameDay ? 'on' : ''} onClick={() => setPrefs({ statsSameDay: val })}>{label}</button>
          ))}
        </div>
        <div class="st-two">
          <div><div class="l">{current ? '이번 달 지출' : `${month.m}월 지출`}</div><div class="v">{numFmt(cmp.now)}원</div>{current && ahead > 0 && <div class="st-ahead">예정 {numFmt(ahead)}원 제외</div>}</div>
          <i />
          <div><div class="l">{cmp.months > 0 ? `이전 ${cmp.months}개월 평균` : '이전 평균'}</div><div class={`v ${cmp.months > 0 ? '' : 'none'}`}>{cmp.months > 0 ? `${numFmt(cmp.avg)}원` : '기록 없음'}</div></div>
        </div>
        {cmp.months > 0 ? <>
          <div class="st-diff" style={{ color: tone }}>{diff > 0 ? '↗ ' : diff < 0 ? '↘ ' : ''}{pctLabel(pct, cmp.now > 0 && cmp.avg === 0)}  ({diff > 0 ? '+' : diff < 0 ? '-' : ''}{numFmt(Math.abs(diff))}원)</div>
          <div class="st-basis">{cmp.used.length ? `${cmp.used[0].m}월~${cmp.used[cmp.used.length - 1].m}월 ` : ''}{cmp.sameDays !== null ? `각 달 ${cmp.sameDays}일째까지` : '달 전체'} 기준 · 기록 시작 전 달 제외 평균</div>
        </> : <div class="sub" style={{ fontSize: 13, marginTop: 10 }}>비교할 지난 기록이 없어요</div>}
        {saved > 0 && <div class="sub" style={{ fontSize: 12, marginTop: 6 }}>포인트 · 할인으로 {numFmt(saved)}원 아꼈어요</div>}
        {total > 0 && <>
          <div class="share" role="img" aria-label={'분류 비율 ' + top.map((r, i) => `${r[0]} ${pctTop[i]}%`).join(', ')}>
            {top.map(([n, val], i) => <div key={n} style={{ flex: Math.max(val / total, 0.004), background: colorOf(i, n) }} />)}
          </div>
          <div class="legend2">
            {top.map(([n], i) => <span key={n}><i style={{ background: colorOf(i, n) }} />{n} <b style={{ color: 'var(--ink)', fontWeight: 800 }}>{pctTop[i]}%</b></span>)}
          </div>
        </>}
      </div>
      <MemberCard now={now} onOpen={setWho} />
      {cmp.rows.length > 0 && (
        <div class="card sc" style={{ paddingBottom: 8, paddingTop: 14, paddingRight: 12 }}>
          <div class="row">
            <h3 class="grow">분류별 지출 비교</h3>
            <span class="st-lg"><i style={{ background: 'var(--pri)' }} />이번 달</span>
            <span class="st-lg"><i style={{ background: 'var(--compare)' }} />{cmp.months > 0 ? `${cmp.months}개월 평균` : '평균'}</span>
          </div>
          {cmp.rows.map(r => <CompareLine key={r.name} r={r} icon={icons.get(r.name) ?? ''} scale={scale} hasAvg={cmp.months > 0} onClick={() => setOpen(r.name)} />)}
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
      </div>
      {who !== null && <MemberSheet uid={who} now={now} onClose={() => setWho(null)} onEdit={e => { setWho(null); onEdit(e) }} />}
      {open && <CategorySheet root={open} icon={icons.get(open) ?? ''} now={now} before={before} onClose={() => setOpen(null)} onEdit={e => { setOpen(null); onEdit(e) }} />}
    </div>
  )
}

/** 분류 한 줄: 아이콘 · 이름 | 지금 막대 + 금액 / 평균 막대 + 금액 | 증감 (+는 코랄, -는 녹색, 늘 부호) */
function CompareLine({ r, icon, scale, hasAvg, onClick }: { r: CompareRow; icon: string; scale: number; hasAvg: boolean; onClick: () => void }) {
  const diff = r.now - r.avg
  const isNew = rowIsNew(r)
  const label = hasAvg ? pctLabel(rowPct(r), isNew) : '비교 없음'
  const tone = !hasAvg ? 'var(--sub)' : isNew || diff > 0 ? 'var(--pri)' : diff < 0 ? 'var(--save)' : 'var(--sub)'
  const arrow = !hasAvg || isNew ? '' : diff > 0 ? ' ↑' : diff < 0 ? ' ↓' : ''
  const diffText = !hasAvg ? '' : diff > 0 ? `, 평균보다 ${numFmt(diff)}원 많음` : diff < 0 ? `, 평균보다 ${numFmt(-diff)}원 적음` : ', 평균과 같음'
  const bar = (val: number, color: string, ink: string) => (
    <div class="st-bar">
      <div class="tr">{val > 0 && <div style={{ width: `${Math.min(100, Math.max(3, (val * 100) / scale))}%`, background: color }} />}</div>
      <span style={{ color: ink }}>{numFmt(val)}</span>
    </div>
  )
  return (
    <button class="mrow st-row" onClick={onClick} aria-label={`${r.name} 이번 달 ${numFmt(r.now)}원` + (hasAvg ? `, 평균 ${numFmt(r.avg)}원, ${label}` : '') + diffText + ', 눌러서 자세히'}>
      <Badge category={r.name} icon={icon} kind={r.name === Stats.FEE ? Kind.TRANSFER : Kind.EXPENSE} size={34} />
      <span class="nm">{r.name}</span>
      <div class="grow">{bar(r.now, 'var(--pri)', 'var(--ink)')}{hasAvg && bar(r.avg, 'var(--compare)', 'var(--sub)')}</div>
      <span class="pc" style={{ color: tone, background: tone === 'var(--sub)' ? 'var(--card2)' : `color-mix(in srgb, ${tone} 16%, transparent)` }}>{label}{arrow}</span>
    </button>
  )
}

/** 누가 썼나요 (0.56.0): 이번 달 사람별 지출 막대 한 줄 + 사람마다 한 줄. 가족이 두 명 이상일 때만. 줄을 누르면 그 사람 내역 */
function MemberCard({ now, onOpen }: { now: Entry[]; onOpen: (uid: string) => void }) {
  const s = useStore()
  const members = s.household?.members ?? []
  const authors = authorsOf(members)
  if (authors.size < 2) return null
  const rows = byMember(now, members.map(m => m.uid))
  const total = rows.reduce((a, r) => a + r.amount, 0)
  if (total <= 0) return null
  const pct = Stats.percents(rows.map(r => r.amount))
  const me = s.user?.uid ?? ''
  const nameOf = (uid: string) => (uid ? (authors.get(uid)?.name || '이름 없음') + (uid === me ? ' (나)' : '') : '그 외')
  const colorOf = (uid: string) => authors.get(uid)?.color ?? 'var(--s-other)'
  return (
    <div class="card sc st-who">
      <h3>구성원별 지출</h3>
      <div class="share" role="img" aria-label={'사람별 지출 ' + rows.map((r, i) => `${nameOf(r.uid)} ${pct[i]}%`).join(', ')}>
        {rows.map(r => <div key={r.uid} style={{ flex: Math.max(r.amount / total, 0.004), background: colorOf(r.uid) }} />)}
      </div>
      {rows.map((r, i) => (
        <button key={r.uid} class="mrow" onClick={() => onOpen(r.uid)} aria-label={`${nameOf(r.uid)} ${numFmt(r.amount)}원, ${pct[i]}%, 눌러서 내역 보기`}>
          <span class="av" style={{ background: colorOf(r.uid) }}>{r.uid ? authors.get(r.uid)?.letter : '?'}</span>
          <span class="grow nm">{nameOf(r.uid)} <span class="sub">· {pct[i]}%</span></span>
          <b>{numFmt(r.amount)}원</b>
        </button>
      ))}
    </div>
  )
}

function MemberSheet({ uid, now, onClose, onEdit }: { uid: string; now: Entry[]; onClose: () => void; onEdit: (e: Entry) => void }) {
  const s = useStore()
  const members = s.household?.members ?? []
  const known = new Set(members.map(m => m.uid))
  const name = uid ? (members.find(m => m.uid === uid)?.name || '이름 없음') : '그 외'
  const list = now.filter(e => expenseAmount(e) > 0 && (uid ? e.createdBy === uid : !known.has(e.createdBy)))
    .sort((a, b) => (a.date === b.date ? b.createdAt - a.createdAt : a.date < b.date ? 1 : -1))
  const total = list.reduce((a, e) => a + expenseAmount(e), 0)
  return (
    <Sheet onClose={onClose}>
      <div class="row" style={{ gap: 12 }}>
        <div class="grow" style={{ fontSize: 18, fontWeight: 800 }}>{name}</div>
        <b style={{ fontSize: 18, fontWeight: 900 }}>{numFmt(total)}원</b>
      </div>
      <div class="sub" style={{ fontSize: 12, fontWeight: 700, padding: '16px 0 4px' }}>내역 {list.length}건</div>
      {list.map(e => (
        <button key={e.id} class="mrow" style={{ padding: '10px 2px' }} onClick={() => onEdit(e)}>
          <span class="sub" style={{ width: 48, fontSize: 13, flex: 'none' }}>{+e.date.slice(5, 7)}.{+e.date.slice(8)}</span>
          <div class="grow" style={{ textAlign: 'left' }}>
            <div class="ell" style={{ fontSize: 15, fontWeight: 600 }}>{rowTitle(e, leafOf(e.category) || (e.kind === Kind.TRANSFER ? '이체 수수료' : rootOf(e.category) || '내역'))}</div>
            {e.category && <div class="sub" style={{ fontSize: 12 }}>{e.category}</div>}
          </div>
          <span class="aw">{rowNote(e) && <span class="anote ell">{rowNote(e)}</span>}<b class="exp" style={{ fontSize: 15, fontWeight: 800 }}>-{numFmt(expenseAmount(e))}</b></span>
        </button>
      ))}
    </Sheet>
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
            <div class="ell" style={{ fontSize: 15, fontWeight: 600 }}>{rowTitle(e, leafOf(e.category) || (e.kind === Kind.TRANSFER ? '이체 수수료' : root))}</div>
            {leafOf(e.category) && <div class="sub" style={{ fontSize: 12 }}>{leafOf(e.category)}</div>}
          </div>
          <span class="aw">{rowNote(e) && <span class="anote ell">{rowNote(e)}</span>}<b class="exp" style={{ fontSize: 15, fontWeight: 800 }}>-{numFmt(expenseAmount(e))}</b></span>
        </button>
      ))}
    </Sheet>
  )
}

/** 정기지출 카드 (안드로이드 StatsScreen FixedCard): 머리(이름 · 지난달 비교 · 펴기/접기)와 금액 · 막대는 늘 보이고, 항목 목록만 펴고 접음 */
function FixedCard({ month, onRecur }: { month: YM; onRecur: () => void }) {
  const s = useStore()
  const p = usePrefs()
  const today = todaySeoul()
  const icons = useIcons()
  const r = useMemo(() => recurOf(s), [s.schedules, s.runs, s.installments, s.parts])
  const f = useMemo(() => PlanCalc.fixed(r, s.entries, periodStart(month, s.monthStart), periodEnd(month, s.monthStart), today), [r, s.entries, month, s.monthStart, today])
  const prev = addMonths(month, -1)
  const fb = useMemo(() => PlanCalc.fixed(r, s.entries, periodStart(prev, s.monthStart), periodEnd(prev, s.monthStart), today), [r, s.entries, ymKey(prev), s.monthStart, today])
  const open = p.statsFixedOpen
  const d = f.total - fb.total
  const cmpText = !f.items.length ? '' : fb.total === 0 ? '지난달 없음' : d > 0 ? `지난달보다 ${numFmt(d)}원 많음` : d < 0 ? `지난달보다 ${numFmt(-d)}원 적음` : '지난달과 동일'
  return (
    <div class="card sc st-fixed">
      <button class="hd" aria-expanded={open} onClick={() => setPrefs({ statsFixedOpen: !open })}
        aria-label={`정기지출 ${numFmt(f.total)}원, 완료 ${numFmt(f.done)}원, 예정 ${numFmt(f.planned)}원` + (cmpText ? `, ${cmpText}` : '')}>
        <span class="row">
          <h3 class="grow">정기지출</h3>
          {cmpText && <span class="sub" style={{ fontSize: 12, marginRight: 6 }}>{cmpText}</span>}
          <span class="mut"><Icon name={open ? 'up' : 'down'} size={16} /></span>
        </span>
        {!f.items.length ? <span class="sub" style={{ fontSize: 13, display: 'block', marginTop: 6 }}>정기지출이 없어요</span> : <>
          <span class="row" style={{ marginTop: 6, alignItems: 'flex-end' }}>
            <b style={{ fontSize: 24, fontWeight: 900 }}>{numFmt(f.total)}원</b>
            <span class="sub" style={{ fontSize: 12, marginLeft: 8, paddingBottom: 4 }}>완료 {numFmt(f.done)} · 예정 {numFmt(f.planned)}</span>
          </span>
          <span class="ftrack"><span style={{ width: `${f.total > 0 ? Math.min(100, (f.done * 100) / f.total) : 0}%` }} /></span>
        </>}
      </button>
      {open && <div class="bd">
        {f.items.map(x => (
          <div key={x.schedule.id + x.date} class="fi">
            <span class="dd"><b>{+x.date.slice(8)}</b><small>일</small></span>
            <Badge category={rootOf(x.category)} icon={icons({ kind: Kind.EXPENSE, category: x.category })} kind={Kind.EXPENSE} size={34} />
            <div class="grow" style={{ minWidth: 0 }}><div class="ell" style={{ fontSize: 15, fontWeight: 700 }}>{x.name}</div>{x.category && <div class="mut ell" style={{ fontSize: 12 }}>{x.category}</div>}</div>
            <div style={{ textAlign: 'right' }}>
              <b style={{ fontSize: 15, fontWeight: 800 }}>{x.approx ? '약 ' : ''}{numFmt(x.amount)}</b>
              <div style={{ marginTop: 3 }}><Tag text={x.state === 'DONE' ? '완료' : x.state === 'CONFIRM' ? '확인 필요' : '예정'} tone={x.state === 'DONE' ? 'inc' : x.state === 'CONFIRM' ? 'pri' : 'gray'} /></div>
            </div>
          </div>
        ))}
        <button class="go" onClick={onRecur}>정기 일정 관리 <Icon name="right" size={14} /></button>
      </div>}
    </div>
  )
}
