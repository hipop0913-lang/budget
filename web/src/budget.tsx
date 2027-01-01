// 예산 (안드로이드 ui/budget/BudgetScreen.kt, 0.23.0 시안 ①: 전체 예산 → 정기지출 → 분류별 예산)
import { useEffect, useMemo, useState } from 'preact/hooks'
import { CategoryPicker } from './editor'
import { useIcons } from './home'
import { Kind, SEP, YM, addMonths, expenseAmount, inRange, numFmt, periodEnd, periodStart, rootOf, todaySeoul, ymKey } from './model'
import { AmountSheet, Badge, ConfirmSheet, Icon, TopBar, useStore } from './parts'
import { BudgetCalc, PlanCalc, RecurData, fixedSub, upcomingSplit } from './recur'
import { waitingExpenses } from './dash'
import { budgetInfo } from './insights'
import { copyBudgets, deleteBudget, saveBudget } from './store'
import { getView } from './view'

export const recurOf = (s: { schedules: RecurData['schedules']; runs: RecurData['runs']; installments: RecurData['installments']; parts: RecurData['parts'] }): RecurData =>
  ({ schedules: s.schedules, runs: s.runs, installments: s.installments, parts: s.parts })

export function BudgetPage({ onBack, onRecur }: { onBack: () => void; onRecur: () => void }) {
  const s = useStore()
  const ms = s.monthStart
  const [ym, setYm] = useState<YM>(() => getView().month)
  const [editing, setEditing] = useState<string | null>(null) // 분류 ("" = 전체)
  const [picking, setPicking] = useState(false)
  const [askCopy, setAskCopy] = useState(false)
  const icons = useIcons()
  const month = ymKey(ym), prev = addMonths(ym, -1)
  const from = periodStart(ym, ms), to = periodEnd(ym, ms)
  const r = useMemo(() => recurOf(s), [s.schedules, s.runs, s.installments, s.parts])
  // 이번 달은 오늘까지 쓴 돈만. 앞날짜로 미리 적은 건 '예정'으로 따로 (홈 '남은 예산'과 같은 숫자, 0.56.0)
  const today = todaySeoul()
  const all = useMemo(() => inRange(s.entries, from, to), [s.entries, from, to])
  const current = from <= today && today <= to
  const entries = useMemo(() => (current ? all.filter(e => e.date <= today) : all), [all, current, today])
  // 예정 지출 (0.65.0): 홈 '남은 예산'과 같은 돈 = 아직 내역이 안 된 정기 · 할부 회차(이번 · 다음 달) + 오늘 뒤로 미리 적은 내역
  const future = from > today
  const waiting = useMemo(() => waitingExpenses(PlanCalc.plan(r, from, to, today).items, from, to, current || future), [r, from, to, today, current, future])
  const up = useMemo(() => upcomingSplit(waiting, current ? all.filter(e => e.date > today) : [], r), [waiting, all, current, today, r])
  const [open, setOpen] = useState(false)
  useEffect(() => setOpen(false), [month])
  const fixed = useMemo(() => PlanCalc.fixed(r, s.entries, from, to, todaySeoul()), [r, s.entries, from, to])
  // 정기지출이 만든 내역은 분류별 예산에서 뺌 (위 정기지출 칸에 따로 나오니 두 번 세지 않게)
  const fixedIds = useMemo(() => new Set(s.runs.filter(x => x.state === 'done' && x.entry).map(x => x.entry)), [s.runs])
  const loose = useMemo(() => entries.filter(e => !fixedIds.has(e.id)), [entries, fixedIds])
  const spentAll = entries.reduce((a, e) => a + expenseAmount(e), 0)
  const budgets = s.budgets.filter(b => b.month === month)
  const whole = budgets.find(b => b.category === '')?.amount ?? 0
  const byCategory = budgets.filter(b => b.category !== '')
  const prevHas = s.budgets.some(b => b.month === ymKey(prev))
  const rootOrder = new Map(s.categories.filter(c => !c.income && !c.name.includes(SEP)).map(c => [c.name, c.position]))
  const rows = byCategory.map(b => [b, BudgetCalc.spent(loose, b.category)] as const)
    .sort((a, b) => (rootOrder.get(rootOf(a[0].category)) ?? 1e9) - (rootOrder.get(rootOf(b[0].category)) ?? 1e9) || (a[0].category < b[0].category ? -1 : 1))
  const free = BudgetCalc.unbudgeted(loose, new Set(byCategory.map(b => b.category)))
  const iconOf = (name: string) => icons({ kind: Kind.EXPENSE, category: name })

  const b = budgetInfo(spentAll, whole, 0, up.total, up.approx, from, to, today)
  const left = b.usable ?? 0
  const approx = up.approx ? '약 ' : ''
  const label = left >= 0 ? '남은 예산' : up.total > 0 ? '예산 초과 예상' : '예산 초과'
  const base = Math.max(whole, spentAll + up.total, 1)
  const spentW = (spentAll * 100) / base, aheadW = Math.min(100 - spentW, (up.total * 100) / base)
  const doneN = fixed.items.filter(it => it.state === 'DONE').length
  const fixedApprox = fixed.items.some(it => it.approx && it.state !== 'DONE')
  const shown = open || fixed.items.length <= 3 ? fixed.items : fixed.items.filter(it => it.state !== 'DONE').slice(0, 3)
  const hidden = fixed.items.length - shown.length

  return (
    <div class="page">
      <TopBar title="예산" onBack={onBack} right={prevHas && (
        <button class="minibtn" style={{ background: 'transparent', fontSize: 14, height: 38, marginRight: 4 }}
          onClick={() => (budgets.length === 0 ? copyBudgets(ymKey(prev), month) : setAskCopy(true))}>지난달 예산 복사</button>
      )} />
      <div class="row" style={{ justifyContent: 'center', paddingBottom: 4 }}>
        <button class="icon-btn" style={{ width: 36, height: 36, color: 'var(--sub)' }} aria-label="이전 달" onClick={() => setYm(prev)}><Icon name="left" size={18} /></button>
        <b style={{ fontSize: 16, fontWeight: 800, padding: '0 6px' }}>{ym.y}년 {ym.m}월</b>
        <button class="icon-btn" style={{ width: 36, height: 36, color: 'var(--sub)' }} aria-label="다음 달" onClick={() => setYm(addMonths(ym, 1))}><Icon name="right" size={18} /></button>
      </div>

      {/* 전체 예산 (0.65.0): 남은 예산(예정 지출까지 뺀 금액, 홈과 같은 숫자) + 막대 + 쓴 돈 / 예정 지출(정기지출 · 할부) */}
      <button class="card box first bsum" style={{ display: 'block', width: 'calc(100% - 32px)', textAlign: 'left', padding: 18 }} onClick={() => setEditing('')}
        aria-label={whole > 0 ? `${label} ${numFmt(Math.abs(left))}원, ${ym.m}월 예산 ${numFmt(whole)}원, 쓴 돈 ${numFmt(spentAll)}원${up.total > 0 ? `, 예정 지출 ${approx}${numFmt(up.total)}원` : ''}, 눌러서 바꾸기` : '전체 예산 정하기'}>
        {whole <= 0 ? <>
          <div class="k">{ym.m}월 예산</div>
          <div style={{ fontSize: 22, fontWeight: 800, marginTop: 4 }}>아직 정하지 않았어요</div>
          <div style={{ color: 'var(--pri-ink)', fontSize: 13, fontWeight: 700, marginTop: 6 }}>
            {byCategory.length ? `분류 예산을 더하면 ${numFmt(byCategory.reduce((a, b) => a + b.amount, 0))}원 · 눌러서 전체 예산 정하기` : '예산 설정'}
          </div>
          {spentAll > 0 && <div class="sub" style={{ fontSize: 13, marginTop: 4 }}>{ym.m}월 지출 {numFmt(spentAll)}원</div>}
        </> : <>
          <div class="row" style={{ alignItems: 'flex-start' }}>
            <div class="grow">
              <div class="k">{label}</div>
              <div class="big3" style={{ color: left >= 0 ? 'var(--ink)' : 'var(--pri)' }}>{numFmt(Math.abs(left))}원</div>
              <div class="sub" style={{ fontSize: 13, marginTop: 2 }}>{ym.m}월 예산 {numFmt(whole)}원</div>
            </div>
            {current && left >= 0 && (
              <div class="bday"><div class="l">하루 권장</div><div class="v" style={{ color: (b.perDay ?? 0) > 0 ? 'var(--save)' : 'var(--sub)' }}>{numFmt(b.perDay ?? 0)}원</div></div>
            )}
          </div>
          <div class="sbar">
            {spentW > 0 && <div style={{ width: `${Math.max(2, spentW)}%`, background: 'var(--pri)' }} />}
            {aheadW > 0 && <div class="hat" style={{ width: `${Math.max(2, aheadW)}%` }} />}
          </div>
          <div class="blines">
            <div class="bl"><i style={{ background: 'var(--pri)' }} /><span class="grow">쓴 돈</span><b>{numFmt(spentAll)}원</b></div>
            {up.total > 0 && <>
              <div class="bl"><i class="hat" /><span class="grow">예정 지출</span><b>{approx}{numFmt(up.total)}원</b></div>
              {up.fixed > 0 && <div class="bl sub2"><span class="grow">정기지출 {up.fixedCount}건</span><span>{approx}{numFmt(up.fixed)}원</span></div>}
              {up.installment > 0 && <div class="bl sub2"><span class="grow">할부 {up.installmentCount}건</span><span>{numFmt(up.installment)}원</span></div>}
              {up.other > 0 && <div class="bl sub2"><span class="grow">미리 적은 내역 {up.otherCount}건</span><span>{numFmt(up.other)}원</span></div>}
            </>}
          </div>
          {current && b.daysLeft !== null && <div class="mut" style={{ fontSize: 12, textAlign: 'right', marginTop: 4 }}>{b.daysLeft}일 남음</div>}
        </>}
      </button>

      {/* 정기지출 (0.65.0): 낸 건수 막대 + 아직 안 낸 것 3건, 나머지는 접기 */}
      <div class="card" style={{ margin: '10px 16px 0', padding: '6px 0 8px' }}>
        <button class="row" style={{ width: '100%', padding: '10px 12px 6px 16px' }} onClick={onRecur} aria-label={`정기지출 ${ym.m}월 ${fixedApprox ? '약 ' : ''}${numFmt(fixed.total)}원, 정기 일정 관리`}>
          <b class="grow" style={{ fontSize: 15, fontWeight: 800, textAlign: 'left' }}>정기지출</b>
          {fixed.items.length > 0 && <span class="sub" style={{ fontSize: 13 }}>{fixedApprox ? '약 ' : ''}{numFmt(fixed.total)}원</span>}
          <span class="mut" style={{ marginLeft: 2 }}><Icon name="right" size={14} /></span>
        </button>
        {fixed.items.length === 0
          ? <div class="sub" style={{ fontSize: 13, lineHeight: 1.45, padding: '2px 16px 8px' }}>정기지출이 없어요</div>
          : <>
            <div class="fprog">
              <div class="t"><div style={{ width: `${(doneN * 100) / fixed.items.length}%` }} /></div>
              <div class="l">{doneN} / {fixed.items.length}건 냄 · {fixed.planned > 0 ? `남은 ${fixedApprox ? '약 ' : ''}${numFmt(fixed.planned)}원` : '모두 냄'}</div>
            </div>
            {shown.map(it => {
              const tone = it.state === 'DONE' ? ['var(--inc-soft)', 'var(--inc-ink)'] : it.state === 'CONFIRM' ? ['var(--pri-soft)', 'var(--pri-ink)'] : ['var(--card2)', 'var(--mut)']
              return (
                <div key={it.schedule.id + it.date} class="brow" style={{ padding: '8px 16px' }}>
                  <span class="dbox" style={{ background: tone[0], color: tone[1] }}>{it.state === 'DONE' ? '✓' : +it.date.slice(8)}</span>
                  <div class="grow">
                    <div class="n ell">{it.name}</div>
                    <div class="s ell" style={{ color: it.state === 'CONFIRM' ? 'var(--pri-ink)' : undefined }}>{fixedSub(it.state, it.date, it.schedule.account, today)}</div>
                  </div>
                  <b style={{ fontSize: 15, fontWeight: 800, color: it.state === 'DONE' ? 'var(--ink)' : 'var(--sub)' }}>{numFmt(it.amount)}원</b>
                </div>
              )
            })}
            {(hidden > 0 || (open && fixed.items.length > 3)) && (
              <button class="fmore" aria-expanded={open} onClick={() => setOpen(!open)}>{open ? '접기' : shown.length === 0 ? `${hidden}건 보기` : `${hidden}건 더 보기`}</button>
            )}
          </>}
      </div>

      {/* 분류별 예산 */}
      <div class="card" style={{ margin: '10px 16px 0', padding: '16px 0 8px' }}>
        <div class="row" style={{ padding: '0 16px' }}>
          <b class="grow" style={{ fontSize: 15, fontWeight: 800 }}>분류별 예산</b>
          <button class="minibtn" aria-label="분류 예산 추가" onClick={() => setPicking(true)}>+ 추가</button>
        </div>
        {rows.length === 0 && free.length === 0 && <div class="sub" style={{ fontSize: 13, lineHeight: 1.45, padding: '8px 16px' }}>분류별 예산이 없어요</div>}
        {rows.map(([b, spent]) => {
          const l = b.amount - spent
          return (
            <button key={b.category} class="brow" onClick={() => setEditing(b.category)}
              aria-label={`${b.category} 예산 ${numFmt(b.amount)}원 중 ${numFmt(spent)}원` + (l < 0 ? `, ${numFmt(-l)}원 초과` : `, ${numFmt(l)}원 남음`)}>
              <Badge category={rootOf(b.category)} icon={iconOf(b.category)} kind={Kind.EXPENSE} size={40} />
              <div class="grow">
                <div class="row" style={{ alignItems: 'flex-end' }}>
                  <span class="n grow ell">{b.category.replaceAll(SEP, ' · ')}</span>
                  <span style={{ fontSize: 14 }}><b style={{ fontWeight: 800, color: l < 0 ? 'var(--pri-ink)' : 'var(--ink)' }}>{numFmt(spent)}</b><span class="mut"> / {numFmt(b.amount)}원</span></span>
                </div>
                <div class="mtrack" style={{ height: 7, marginTop: 8, flex: 'none' }}><div style={{ width: `${Math.min(100, b.amount > 0 ? (spent * 100) / b.amount : 0)}%` }} /></div>
                {l < 0 && <div style={{ color: 'var(--pri-ink)', fontSize: 12, fontWeight: 800, marginTop: 5 }}>{numFmt(-l)}원 초과</div>}
              </div>
            </button>
          )
        })}
        {free.map(([root, spent]) => (
          <div key={root} class="brow">
            <Badge category={root} icon={iconOf(root)} kind={Kind.EXPENSE} size={40} />
            <div class="grow"><div class="n ell">{root}</div><div class="s">예산 없음</div></div>
            <b style={{ fontSize: 15, fontWeight: 800 }}>{numFmt(spent)}원</b>
            <button class="minibtn" aria-label={`${root} 예산 정하기`} onClick={() => setEditing(root)}>예산 정하기</button>
          </div>
        ))}
      </div>

      {picking && <CategoryPicker list={s.categories.filter(c => !c.income && !c.archived)} kind={Kind.EXPENSE} onClose={() => setPicking(false)} onPick={c => { setPicking(false); setEditing(c) }} />}
      {editing !== null && (() => {
        const cur = budgets.find(b => b.category === editing)?.amount ?? 0
        // 지난 6개월 평균 한 줄 + 펼치면 달마다 가로 막대 (분류 0.59.0 시안 ②, 전체 예산 0.59.1)
        const monthOf = (m: YM) => inRange(s.entries, periodStart(m, ms), periodEnd(m, ms))
        const past = editing === '' ? BudgetCalc.historyAll(monthOf, ym) : BudgetCalc.history(monthOf, fixedIds, editing, ym)
        const now: [YM, number] | null = from <= today ? [ym, editing === '' ? spentAll : BudgetCalc.spent(loose, editing)] : null
        const todayDay = from <= today && today <= to ? Number(today.slice(8, 10)) : 0
        return (
          <AmountSheet title={editing === '' ? `${ym.m}월 전체 예산` : `${ym.m}월 ${editing} 예산`}
            hint={`${ym.m}월 지출 ${numFmt(editing === '' ? spentAll : BudgetCalc.spent(loose, editing))}원`} initial={cur}
            onSave={v => { saveBudget(month, editing, v); setEditing(null) }} onClose={() => setEditing(null)}
            extra={cur > 0 ? { label: '예산 없애기', onClick: () => { deleteBudget(month, editing); setEditing(null) } } : undefined}
            below={past.length ? v => <PastMonths past={past} now={now} todayDay={todayDay} value={v} /> : undefined} />
        )
      })()}
      {askCopy && <ConfirmSheet title="지난달 예산으로 바꿀까요?" text={`${ym.m}월에 정한 예산은 ${prev.m}월 예산과 같게 바뀌어요.`} confirm="바꾸기"
        onConfirm={() => { copyBudgets(ymKey(prev), month); setAskCopy(false) }} onClose={() => setAskCopy(false)} />}
    </div>
  )
}

/** 지난 달 지출: 평소엔 "지난 N개월 평균" 한 줄, 누르면 달마다 가로 막대. 맨 위는 고르는 달(평균 제외). 초록 점선 = 지금 입력한 예산 (안드로이드 PastMonths) */
function PastMonths({ past, now, todayDay, value }: { past: [YM, number][]; now: [YM, number] | null; todayDay: number; value: number | null }) {
  const [open, setOpen] = useState(false)
  const avg = BudgetCalc.average(past)
  const goal = Math.max(value ?? 0, 0)
  const max = Math.max(1, goal, now?.[1] ?? 0, ...past.map(r => r[1]))
  const pct = (v: number) => `${Math.min(100, (v / max) * 100).toFixed(1)}%`
  const bar = ([m, v]: [YM, number], cur: boolean) => (
    <div class={`pm-row ${cur ? 'now' : ''}`} aria-label={`${m.m}월 ${numFmt(v)}원${cur ? ', 이번 달' : ''}`}>
      <span class="pm-m">{m.m}월</span>
      <div class="pm-tr"><div class="pm-bg"><i style={{ width: pct(v) }} /></div>{goal > 0 && <b class="pm-goal" style={{ left: pct(goal) }} />}</div>
      <span class="pm-v">{numFmt(v)}</span>
    </div>
  )
  const foot = now ? (todayDay > 0 ? `${now[0].m}월은 ${todayDay}일까지` : `${now[0].m}월은 평균 제외`) : ''
  return (
    <div class={`pm ${open ? 'open' : ''}`}>
      <button class="pm-head" aria-label={`지난 ${past.length}개월 평균 ${numFmt(avg)}원, ${open ? '접기' : '펼치기'}`} onClick={() => setOpen(o => !o)}>
        <span>지난 {past.length}개월 평균</span><b>{numFmt(avg)}원</b><em>{open ? '접기' : '펼치기'}</em><Icon name="right" size={12} />
      </button>
      {open && (
        <div class="pm-list">
          {now && <>{bar(now, todayDay > 0)}<div class="pm-ln" /></>}
          {past.map(r => bar(r, false))}
          {(goal > 0 || foot) && <div class="pm-foot">{goal > 0 && <><i />입력한 예산</>}{goal > 0 && foot ? ' · ' : ''}{foot && <span>{foot}</span>}</div>}
        </div>
      )}
    </div>
  )
}
