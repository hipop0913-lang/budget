// 더보기 · 설정 · 가족 · 찾기 (안드로이드 ui/more/MoreScreen · SettingPages · ui/search/SearchScreen)
import { useMemo, useState } from 'preact/hooks'
import { AssetPicker, CategoryPicker } from './editor'
import { EntryRow, useAssetNames, useIcons } from './home'
import { Entry, Kind, YM, inRange, numFmt, periodEnd, periodOf, periodStart, todaySeoul, ymKey } from './model'
import { Avatar, Choice, ConfirmSheet, Icon, IconName, Segmented, Sheet, TopBar, authorsOf, colorOf, toast, useStore } from './parts'
import { Prefs, setPrefs, usePrefs } from './prefs'
import { PERIOD_LABELS, SearchPeriod, SearchQuery, emptyQuery, isActive, remember, search } from './search'
import { leave, rename, signOut } from './store'

export const VERSION = '0.43.2'

const Back = TopBar

function Line({ icon, tone, title, status, onClick }: { icon: IconName; tone: number | null; title: string; status?: string; onClick: () => void }) {
  return (
    <button class="line" onClick={onClick}>
      <span class="ib" style={{ background: tone === null ? 'var(--card2)' : `var(--t${tone}b)`, color: tone === null ? 'var(--sub)' : `var(--t${tone}f)` }}><Icon name={icon} size={18} /></span>
      <span class="tt">{title}</span>
      {status && <span class="st">{status}</span>}
      <span class="mut"><Icon name="right" size={16} /></span>
    </button>
  )
}

export type MorePage = 'family' | 'settings' | 'budget' | 'recur' | 'categories' | 'assets' | 'sms'

export function MoreScreen({ open }: { open: (p: MorePage) => void }) {
  const s = useStore()
  const members = s.household?.members ?? []
  const ms = s.monthStart
  const month = periodOf(todaySeoul(), ms)
  const budget = s.budgets.find(b => b.month === ymKey(month) && b.category === '')?.amount ?? 0
  const spent = inRange(s.entries, periodStart(month, ms), periodEnd(month, ms)).reduce((a, e) => a + (e.kind === Kind.TRANSFER ? e.fee : e.kind === Kind.INCOME ? 0 : e.amount), 0)
  return (
    <div class="page">
      <h1 class="title">더보기</h1>
      <button class="card fam" onClick={() => open('family')}>
        {members.length ? (
          <span style={{ position: 'relative', width: 36 + (Math.min(3, members.length) - 1) * 24, height: 36, flex: 'none' }}>
            {members.slice(0, 3).map((m, i) => <span key={m.uid} style={{ position: 'absolute', left: i * 24 }}><Avatar letter={[...m.name][0] ?? '?'} color={colorOf(members, m.uid)} size={36} ring={i > 0} /></span>)}
          </span>
        ) : <span class="ib" style={{ width: 36, height: 36, borderRadius: 12, background: 'var(--pri-soft)', color: 'var(--pri-ink)', display: 'grid', placeItems: 'center' }}><Icon name="book" size={20} /></span>}
        <div class="grow" style={{ paddingLeft: 12, textAlign: 'left' }}>
          <div class="ell" style={{ fontSize: 16, fontWeight: 800 }}>{s.household?.name || '가족 가계부'}</div>
          <div class="sub ell" style={{ fontSize: 13, marginTop: 2 }}>{members.length}명 · {s.pending > 0 ? `올릴 것 ${s.pending}건` : '최신 상태'}</div>
        </div>
        <span class="mut"><Icon name="right" size={16} /></span>
      </button>
      <div style={{ height: 12 }} />
      <div class="card grp">
        <Line icon="pie" tone={0} title="예산" status={budget > 0 ? `${Math.trunc((spent * 100) / budget)}% 사용` : '정하지 않음'} onClick={() => open('budget')} />
        <Line icon="repeat" tone={3} title="정기·할부" onClick={() => open('recur')} />
        <Line icon="tag" tone={1} title="분류 관리" onClick={() => open('categories')} />
        <Line icon="card" tone={5} title="자산 관리" onClick={() => open('assets')} />
        <SmsLine onClick={() => open('sms')} />
      </div>
      <div style={{ height: 12 }} />
      <div class="card grp"><Line icon="gear" tone={null} title="설정" status="화면 · 계정" onClick={() => open('settings')} /></div>
      <div class="ver">moa. 웹 {VERSION} · 글꼴 Pretendard (SIL OFL)</div>
    </div>
  )
}

/** 이름 바꾸기 (안드로이드 FamilyScreen 편집): 관리자는 가족 이름도 */
function RenameSheet({ owner, onClose }: { owner: boolean; onClose: () => void }) {
  const s = useStore()
  const [fam, setFam] = useState(s.household?.name ?? '')
  const [mine, setMine] = useState(s.household?.members.find(m => m.uid === s.user?.uid)?.name ?? '')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const field = (label: string, value: string, set: (v: string) => void) => (
    <div style={{ marginTop: 16 }}>
      <div class="sub" style={{ fontSize: 13, marginBottom: 6 }}>{label}</div>
      <div class="underline"><input value={value} aria-label={label} maxLength={20} onInput={e => { set((e.target as HTMLInputElement).value); setError('') }} /></div>
    </div>
  )
  return (
    <Sheet title="이름 바꾸기" onClose={onClose}>
      {owner && field('가족 이름', fam, setFam)}
      {field('가족에게 보일 내 이름', mine, setMine)}
      {error && <div class="errline" style={{ padding: '10px 0 0' }} role="alert">{error}</div>}
      <div class="btns">
        <button class="sbtn gray" onClick={onClose}>취소</button>
        <button class="sbtn" disabled={busy || !mine.trim() || (owner && !fam.trim())} onClick={async () => {
          setBusy(true)
          const e = await rename(owner ? fam : null, mine)
          setBusy(false)
          if (e) setError(e); else { toast('이름을 바꿨어요'); onClose() }
        }}>저장</button>
      </div>
    </Sheet>
  )
}

/** 가족: 구성원 · 내 계정 · 나가기 */
export function FamilyPage({ onBack }: { onBack: () => void }) {
  const s = useStore()
  const [confirm, setConfirm] = useState(false)
  const [editing, setEditing] = useState(false)
  const members = s.household?.members ?? []
  const owner = s.household?.ownerUid === s.user?.uid
  return (
    <div class="page">
      <Back title="가족 가계부" onBack={onBack} />
      <div class="card" style={{ margin: '6px 16px 0', padding: '16px 18px' }}>
        <div class="row">
          <div class="grow">
            <div class="b" style={{ fontSize: 20 }}>{s.household?.name}</div>
            <div class="sub small">{members.length}명 · 휴대폰 moa.와 같은 가계부예요</div>
          </div>
          <button class="sub" style={{ fontSize: 14, fontWeight: 700, padding: 10, borderRadius: 10 }} aria-label="이름 바꾸기" onClick={() => setEditing(true)}>편집</button>
        </div>
        <div style={{ marginTop: 12 }}>
          {members.map(m => (
            <div class="row" key={m.uid} style={{ gap: 10, padding: '7px 0' }}>
              <Avatar letter={[...m.name][0] ?? '?'} color={colorOf(members, m.uid)} size={34} />
              <div class="b grow">{m.name}{m.uid === s.user?.uid && <span class="mut" style={{ fontWeight: 500 }}> 나</span>}</div>
              {m.role === 'owner' && <span class="small" style={{ color: 'var(--pri-ink)', fontWeight: 800 }}>관리자</span>}
            </div>
          ))}
        </div>
      </div>
      <div class="sect">내 계정</div>
      <div class="card grp">
        <div class="line" style={{ height: 'auto', padding: '12px 16px' }}><div class="grow"><div style={{ fontWeight: 700 }}>{s.user?.name}</div><div class="sub small">{s.user?.email}</div></div></div>
        <button class="line" onClick={() => signOut()}><span class="tt" style={{ marginLeft: 0 }}>로그아웃</span></button>
        {!owner && <button class="line" onClick={() => setConfirm(true)}><span class="tt" style={{ marginLeft: 0, color: 'var(--pri-ink)' }}>가족 가계부 나가기</span></button>}
      </div>
      {owner && <p class="sub small" style={{ margin: '12px 22px' }}>초대 · 구성원 관리는 휴대폰 moa.에서 해요.</p>}
      {editing && <RenameSheet owner={owner} onClose={() => setEditing(false)} />}
      {confirm && <ConfirmSheet title="가족 가계부에서 나갈까요?" text="다시 들어오려면 새 초대 코드가 필요해요." confirm="나가기"
        onClose={() => setConfirm(false)} onConfirm={() => { setConfirm(false); leave().then(onBack).catch(() => {}) }} />}
    </div>
  )
}

const THEME_LABELS: Record<Prefs['theme'], string> = { light: '라이트', dark: '다크', system: '휴대폰 설정' }

/** 설정: 한 줄씩 들어가서 고르기 (안드로이드 0.26 설정과 같은 방식) */
export function SettingsPage({ onBack, onIntro }: { onBack: () => void; onIntro: () => void }) {
  const p = usePrefs()
  const [page, setPage] = useState<'' | 'theme' | 'week' | 'assets'>('')
  if (page === 'theme') return (
    <div class="page">
      <Back title="테마" onBack={() => setPage('')} />
      <div style={{ padding: '0 16px' }}>
        {(['light', 'dark', 'system'] as const).map(t => (
          <Choice key={t} title={THEME_LABELS[t]} desc={t === 'system' ? '아이폰 · 휴대폰의 밝기 설정을 따라가요' : undefined} on={p.theme === t} onClick={() => setPrefs({ theme: t })} />
        ))}
      </div>
    </div>
  )
  if (page === 'week') return (
    <div class="page">
      <Back title="한 주 시작" onBack={() => setPage('')} />
      <div style={{ padding: '0 16px' }}>
        <Choice title="일요일" desc="달력 · 주간 보기가 일요일부터" on={p.weekStart === 0} onClick={() => setPrefs({ weekStart: 0 })} />
        <Choice title="월요일" desc="달력 · 주간 보기가 월요일부터" on={p.weekStart === 1} onClick={() => setPrefs({ weekStart: 1 })} />
      </div>
    </div>
  )
  if (page === 'assets') return (
    <div class="page">
      <Back title="자산 화면" onBack={() => setPage('')} />
      <div style={{ padding: '0 16px' }}>
        <Choice title="목록형" desc="그룹별로 한 줄씩" on={p.assetView === 'list'} onClick={() => setPrefs({ assetView: 'list' })} />
        <Choice title="카드 넘기기" desc="카드는 실물처럼 옆으로 넘겨 보기" on={p.assetView === 'cards'} onClick={() => setPrefs({ assetView: 'cards' })} />
      </div>
    </div>
  )
  return (
    <div class="page">
      <Back title="설정" onBack={onBack} />
      <div class="sect" style={{ marginTop: 8 }}>화면</div>
      <div class="card grp">
        <Line icon="moon" tone={null} title="테마" status={THEME_LABELS[p.theme]} onClick={() => setPage('theme')} />
        <Line icon="calendar" tone={null} title="한 주 시작" status={p.weekStart === 1 ? '월요일' : '일요일'} onClick={() => setPage('week')} />
        <Line icon="wallet" tone={null} title="자산 화면" status={p.assetView === 'cards' ? '카드 넘기기' : '목록형'} onClick={() => setPage('assets')} />
      </div>
      <div class="sect">앱</div>
      <div class="card grp">
        <Line icon="copy" tone={null} title="홈에 문자·카톡 붙여넣기 표시" status={p.pasteButton ? '켬' : '끔'} onClick={() => setPrefs({ pasteButton: !p.pasteButton })} />
        <Line icon="phone" tone={null} title="홈 화면에 추가하는 법" onClick={onIntro} />
      </div>
      <p class="sub small" style={{ margin: '12px 22px' }}>화면 설정은 이 기기에만 저장돼요. 가계부 내용은 가족 모두와 같이 써요.</p>
    </div>
  )
}

function SmsLine({ onClick }: { onClick: () => void }) {
  const n = useStore().inbox.length
  return <Line icon="inbox" tone={4} title="문자로 넣기" status={n ? `확인할 거래 알림 ${n}건` : '단축어 · 붙여넣기'} onClick={onClick} />
}

/** 문자로 넣기: 확인할 거래 알림 · 단축어 안내 · 붙여넣기 */
export function SmsPage({ onBack, onGuide, onPaste, onInbox }: { onBack: () => void; onGuide: () => void; onPaste: () => void; onInbox: () => void }) {
  const s = useStore()
  return (
    <div class="page">
      <Back title="문자로 넣기" onBack={onBack} />
      <p class="sub small" style={{ margin: '4px 22px 12px' }}>아이폰은 은행·카드 알림을 앱이 읽을 수 없어요. 대신 카드·은행 문자가 오면 단축어가 금액·가게·카드를 읽어 '확인할 거래 알림'에 모아 둬요. 카톡 알림은 복사해서 붙여넣어 주세요. 단축어로 받은 원문은 처리할 때까지 내 계정에 암호화해 둬요.</p>
      <div class="card grp">
        <Line icon="inbox" tone={0} title="확인할 거래 알림" status={s.inbox.length ? `${s.inbox.length}건` : '없음'} onClick={onInbox} />
        <Line icon="bell" tone={4} title="문자 오면 모아 두기" status="단축어" onClick={onGuide} />
        <Line icon="copy" tone={2} title="문자·카톡 붙여넣기" onClick={onPaste} />
      </div>
    </div>
  )
}

// ───── 찾기 ─────
let lastQuery: SearchQuery = emptyQuery // 내역을 고치고 돌아와도 그대로
const RECENT = 'chagok.recent'
const loadRecent = (): string[] => { try { return JSON.parse(localStorage.getItem(RECENT) ?? '[]') as string[] } catch { return [] } }
const saveRecent = (r: string[]) => { try { localStorage.setItem(RECENT, JSON.stringify(r)) } catch { /* */ } }

export function SearchPage({ onBack, onEdit }: { onBack: () => void; onEdit: (e: Entry) => void }) {
  const s = useStore()
  const [q, setQ0] = useState(lastQuery)
  const setQ = (n: SearchQuery) => { lastQuery = n; setQ0(n) }
  const [recent, setRecent] = useState(loadRecent)
  const [sheet, setSheet] = useState<'' | 'period' | 'category' | 'account' | 'amount'>('')
  const [catIncome, setCatIncome] = useState(q.categoryIncome)
  const names = useAssetNames()
  const iconOf = useIcons()
  const authors = useMemo(() => authorsOf(s.household?.members ?? []), [s.household])
  const today = todaySeoul()
  const result = useMemo(() => (isActive(q) ? search(s.entries, q, today, s.monthStart, names) : null), [s.entries, q, s.monthStart, names])
  const keep = () => { if (q.text.trim()) { const r = remember(recent, q.text); setRecent(r); saveRecent(r) } }
  const byMonth = useMemo(() => {
    const m = new Map<string, { m: YM; hits: Entry[] }>()
    for (const h of result?.hits ?? []) { const p = periodOf(h.entry.date, s.monthStart); const k = ymKey(p); const x = m.get(k) ?? { m: p, hits: [] }; x.hits.push(h.entry); m.set(k, x) }
    return [...m.values()]
  }, [result])
  const chip = (label: string, on: boolean, onClick: () => void, menu = true) => (
    <button class="chip" style={{ background: on ? 'var(--pri)' : 'var(--card)', color: on ? 'var(--on-pri)' : 'var(--ink)', fontWeight: 700, flex: 'none', height: 38 }} onClick={onClick}>
      {label}{menu && <span style={{ fontSize: 11, color: on ? 'var(--on-pri)' : 'var(--sub)' }}> ▾</span>}
    </button>
  )
  const short = (v: number) => (v >= 10000 && v % 1000 === 0 ? `${v / 10000}만` : numFmt(v))
  const amountLabel = q.minAmount > 0 && q.maxAmount > 0 ? `${short(q.minAmount)}~${short(q.maxAmount)}` : q.minAmount > 0 ? `${short(q.minAmount)} 이상` : q.maxAmount > 0 ? `${short(q.maxAmount)} 이하` : '금액'
  const signed = (v: number) => (v > 0 ? '+' : v < 0 ? '-' : '') + numFmt(Math.abs(v))

  return (
    <div class="page" style={{ paddingBottom: 24 }}>
      <div class="row" style={{ padding: '6px 16px 6px 6px' }}>
        <button class="icon-btn" aria-label="뒤로" onClick={onBack}><Icon name="left" /></button>
        <label class="row grow" style={{ height: 48, borderRadius: 24, background: 'var(--card)', padding: '0 6px 0 14px', gap: 10 }}>
          <span class="sub"><Icon name="search" size={20} /></span>
          <input class="grow" style={{ border: 0, outline: 0, background: 'none', fontSize: 16, fontWeight: 600 }} autoFocus={!isActive(q)} enterkeyhint="search"
            placeholder="내용 · 지출처 · 메모 · 금액" aria-label="찾을 말" value={q.text} onInput={e => setQ({ ...q, text: (e.target as HTMLInputElement).value })}
            onKeyDown={e => { if (e.key === 'Enter') { keep(); (e.target as HTMLInputElement).blur() } }} />
          {q.text && <button class="icon-btn" style={{ width: 36, height: 36, color: 'var(--mut)' }} aria-label="지우기" onClick={() => setQ({ ...q, text: '' })}><Icon name="close" size={18} /></button>}
        </label>
      </div>
      <div class="favs" style={{ padding: '4px 16px', marginTop: 0, gap: 8 }}>
        {chip(PERIOD_LABELS[q.period], q.period !== 'all', () => setSheet('period'))}
        {chip(q.category ? q.category.replace(' › ', ' · ') : '분류', !!q.category, () => setSheet('category'))}
        {chip(q.account ? names(q.account) : '자산', !!q.account, () => setSheet('account'))}
        {chip(amountLabel, q.minAmount > 0 || q.maxAmount > 0, () => setSheet('amount'))}
        {chip('지출만', q.kind === Kind.EXPENSE, () => setQ({ ...q, kind: q.kind === Kind.EXPENSE ? -1 : Kind.EXPENSE }), false)}
        {chip('수입만', q.kind === Kind.INCOME, () => setQ({ ...q, kind: q.kind === Kind.INCOME ? -1 : Kind.INCOME }), false)}
      </div>
      {!result ? (
        recent.length > 0 && (
          <div style={{ padding: '12px 22px' }}>
            <div class="row"><b class="grow sub" style={{ fontSize: 13 }}>최근 찾은 말</b><button class="sub" style={{ fontSize: 13 }} onClick={() => { setRecent([]); saveRecent([]) }}>모두 지우기</button></div>
            <div class="chips" style={{ marginTop: 10 }}>{recent.map(t => <button key={t} class="chip" style={{ background: 'var(--card)' }} onClick={() => setQ({ ...q, text: t })}>{t}</button>)}</div>
          </div>
        )
      ) : <>
        <div class="card" style={{ margin: '6px 16px 0', padding: 16 }}>
          <div class="row"><span class="sub grow" style={{ fontSize: 14 }}>찾은 내역 {numFmt(result.hits.length)}건</span>
            {result.hits.length > 0 && <b style={{ fontSize: 20, fontWeight: 800, color: result.income - result.expense > 0 ? 'var(--inc)' : result.income - result.expense < 0 ? 'var(--pri)' : 'var(--ink)' }}>{signed(result.income - result.expense)}원</b>}
          </div>
          {result.months >= 2 && result.topMonth ? (
            <div class="sub" style={{ fontSize: 13, marginTop: 4 }}>월 평균 {numFmt(Math.trunc((result.expense > 0 ? result.expense : result.income) / result.months))}원 · {result.expense > 0 ? '가장 많이 쓴 달' : '가장 많이 들어온 달'} {result.topMonth.m}월 ({numFmt(result.topMonthAmount)}원)</div>
          ) : result.income > 0 && result.expense > 0 && <div class="sub" style={{ fontSize: 13, marginTop: 4 }}>지출 {numFmt(result.expense)}원 · 수입 {numFmt(result.income)}원</div>}
        </div>
        {!result.hits.length && <div class="card empty"><div class="h">찾은 내역이 없어요</div><div class="t">다른 말로 찾거나 위의 칩을 풀어보세요.</div></div>}
        {byMonth.map(({ m, hits }) => (
          <div key={ymKey(m)} class="card" style={{ margin: '10px 16px 0', padding: '12px 0 4px' }}>
            <div class="row" style={{ padding: '0 16px 4px' }}>
              <b class="grow" style={{ fontSize: 14, fontWeight: 800 }}>{m.y === +today.slice(0, 4) ? `${m.m}월` : `${m.y}년 ${m.m}월`}</b>
              <span class="sub" style={{ fontSize: 12 }}>{hits.length}건 · {signed(hits.reduce((a, e) => a + (e.kind === Kind.INCOME ? e.amount : 0) - (e.kind === Kind.TRANSFER ? e.fee : e.kind === Kind.INCOME ? 0 : e.amount), 0))}</span>
            </div>
            {hits.map(e => <EntryRow key={e.id} e={e} icon={iconOf(e)} author={authors.get(e.createdBy)} onEdit={x => { keep(); onEdit(x) }} />)}
          </div>
        ))}
      </>}
      {sheet === 'period' && (
        <Sheet title="기간" onClose={() => setSheet('')}>
          {(Object.keys(PERIOD_LABELS) as SearchPeriod[]).map(p => <Choice key={p} title={PERIOD_LABELS[p]} on={q.period === p} onClick={() => { setQ({ ...q, period: p }); setSheet('') }} />)}
        </Sheet>
      )}
      {sheet === 'category' && (
        <CategoryPicker list={s.categories.filter(c => c.income === catIncome && !c.archived)} kind={catIncome ? Kind.INCOME : Kind.EXPENSE}
          onClose={() => setSheet('')} onPick={c => { setQ({ ...q, category: c, categoryIncome: catIncome }); setSheet('') }}
          top={<div style={{ marginBottom: 12 }}><Segmented items={['지출 분류', '수입 분류']} selected={catIncome ? 1 : 0} onSelect={i => setCatIncome(i === 1)} /></div>}
          footer={q.category && <button class="sub" style={{ marginTop: 12, padding: '8px 4px', fontSize: 14 }} onClick={() => { setQ({ ...q, category: '' }); setSheet('') }}>분류 상관없이 찾기</button>} />
      )}
      {sheet === 'account' && (
        <AssetPicker all others current={q.account} onClose={() => setSheet('')} onPick={n => { setQ({ ...q, account: n }); setSheet('') }}
          footer={q.account && <button class="sub" style={{ marginTop: 12, padding: '8px 4px', fontSize: 14 }} onClick={() => { setQ({ ...q, account: '' }); setSheet('') }}>자산 상관없이 찾기</button>} />
      )}
      {sheet === 'amount' && <AmountRange min={q.minAmount} max={q.maxAmount} onClose={() => setSheet('')} onSave={(lo, hi) => { setQ({ ...q, minAmount: lo, maxAmount: hi }); setSheet('') }} />}
    </div>
  )
}

function AmountRange({ min, max, onClose, onSave }: { min: number; max: number; onClose: () => void; onSave: (lo: number, hi: number) => void }) {
  const [lo, setLo] = useState(min ? numFmt(min) : '')
  const [hi, setHi] = useState(max ? numFmt(max) : '')
  const n = (v: string) => Number(v.replace(/\D/g, '')) || 0
  const fmt = (v: string) => { const d = v.replace(/\D/g, '').slice(0, 12); return d ? numFmt(Number(d)) : '' }
  const bad = n(lo) > 0 && n(hi) > 0 && n(lo) > n(hi)
  return (
    <Sheet title="금액 범위" onClose={onClose}>
      <div class="row" style={{ gap: 8, marginTop: 14 }}>
        <input class="field" inputMode="numeric" placeholder="최소" aria-label="최소 금액" value={lo} onInput={e => setLo(fmt((e.target as HTMLInputElement).value))} />
        <span class="sub">~</span>
        <input class="field" inputMode="numeric" placeholder="최대" aria-label="최대 금액" value={hi} onInput={e => setHi(fmt((e.target as HTMLInputElement).value))} />
      </div>
      {bad && <div class="err">최소가 최대보다 커요</div>}
      <div class="btns">
        <button class="sbtn gray" onClick={() => onSave(0, 0)}>풀기</button>
        <button class="sbtn" disabled={bad} onClick={() => onSave(n(lo), n(hi))}>적용</button>
      </div>
    </Sheet>
  )
}
