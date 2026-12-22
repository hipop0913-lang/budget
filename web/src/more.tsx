// 더보기 · 설정 · 가족 · 찾기 (안드로이드 ui/more/MoreScreen · SettingPages · ui/search/SearchScreen)
import { useMemo, useState } from 'preact/hooks'
import { AssetPicker, CategoryPicker } from './editor'
import { EntryRow, useAssetNames, useIcons } from './home'
import { Entry, Kind, YM, addMonths, daysBetween, inRange, numFmt, periodEnd, periodOf, periodStart, todaySeoul, ymKey } from './model'
import { Avatar, Choice, ConfirmSheet, Icon, IconName, NumberPad, Segmented, Sheet, Toggle, TopBar, authorsOf, colorOf, toast, useStore } from './parts'
import { Prefs, setPrefs, usePrefs } from './prefs'
import { PERIOD_LABELS, SearchPeriod, SearchQuery, emptyQuery, isActive, remember, search } from './search'
import { deleteFamily, deleteInvite, leave, makeInvite, myInvite, reason, removeMember, rename, saveLedgerConfig, showCode, signOut } from './store'

export const VERSION = '0.63.1'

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

/** 더보기: 홈 위 톱니에서 여는 화면 (안드로이드와 같이 하단 탭에서 뺌) */
export function MoreScreen({ open, onBack }: { open: (p: MorePage) => void; onBack: () => void }) {
  const s = useStore()
  const members = s.household?.members ?? []
  const ms = s.monthStart
  const month = periodOf(todaySeoul(), ms)
  const budget = s.budgets.find(b => b.month === ymKey(month) && b.category === '')?.amount ?? 0
  const running = s.schedules.filter(x => x.enabled).length + s.installments.filter(i => !i.closed).length
  const spent = inRange(s.entries, periodStart(month, ms), todaySeoul()).reduce((a, e) => a + (e.kind === Kind.TRANSFER ? e.fee : e.kind === Kind.INCOME ? 0 : e.amount), 0)
  return (
    <div class="page">
      <Back title="더보기" onBack={onBack} />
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
        <Line icon="repeat" tone={3} title="정기·할부" status={running > 0 ? `${running}개` : undefined} onClick={() => open('recur')} />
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

const dayLabel = (ms: number) => { const d = new Date(ms); return `${d.getMonth() + 1}월 ${d.getDate()}일` }
const josa = (w: string, a: string, b: string) => { const c = w.charCodeAt(w.length - 1); return w + (c >= 0xac00 && c <= 0xd7a3 && (c - 0xac00) % 28 > 0 ? a : b) }

/** 가족 (안드로이드 FamilyScreen InFamily): 이름 · 구성원 · (관리자) 초대 코드 · 내 계정 · 나가기/삭제 */
export function FamilyPage({ onBack }: { onBack: () => void }) {
  const s = useStore()
  const [confirm, setConfirm] = useState<'' | 'leave' | 'delete'>('')
  const [editing, setEditing] = useState(false)
  const [member, setMember] = useState<string | null>(null)
  const [kick, setKick] = useState<string | null>(null)
  const [inv, setInv] = useState(myInvite)
  const [busy, setBusy] = useState(false)
  const members = s.household?.members ?? []
  const owner = s.household?.ownerUid === s.user?.uid
  const since = members.map(m => m.joinedAt).filter(t => t > 0).sort((a, b) => a - b)[0]
  const run = async (what: string, f: () => Promise<unknown>, after?: () => void) => {
    setBusy(true)
    try { await f(); after?.() } catch (e) { toast(`${what} 못했어요. ${reason(e)}`) } finally { setBusy(false) }
  }
  const m = members.find(x => x.uid === member)
  const k = members.find(x => x.uid === kick)
  const hours = inv ? Math.max(1, Math.ceil((inv.expiresAt - Date.now()) / 3600_000)) : 0
  return (
    <div class="page">
      <Back title="가족 가계부" onBack={onBack} />
      <div class="row fam-head">
        <div class="grow"><div class="nm">{s.household?.name}</div><div class="sub" style={{ fontSize: 14, marginTop: 2 }}>{members.length}명{since ? ` · ${dayLabel(since)}부터` : ''}</div></div>
        <button class="sub" style={{ fontSize: 14, fontWeight: 700, padding: 10, borderRadius: 10 }} aria-label="이름 바꾸기" onClick={() => setEditing(true)}>편집</button>
      </div>
      <div class="card fam-list">
        {members.map(x => {
          const mine = x.uid === s.user?.uid
          const tap = owner && !mine
          return (
            <button key={x.uid} class="fam-m" disabled={!tap} onClick={() => setMember(x.uid)}>
              <Avatar letter={[...x.name][0] ?? '?'} color={colorOf(members, x.uid)} size={40} />
              <span class="grow"><b>{x.name}{mine && <span class="mut" style={{ fontWeight: 500 }}> 나</span>}</b>
                <small class="sub">{mine ? s.user?.email : x.joinedAt > 0 ? `${dayLabel(x.joinedAt)}부터` : ''}</small></span>
              {x.role === 'owner' && <span class="tag pri">관리자</span>}
              {tap && <span class="mut"><Icon name="more" size={18} /></span>}
            </button>
          )
        })}
      </div>
      {owner && (
        <div class="card fam-inv">
          {!inv ? <>
            <b>가족 초대하기</b>
            <button class="sbtn" style={{ width: '100%', marginTop: 14 }} disabled={busy} onClick={() => run('코드를 만들지', makeInvite, () => setInv(myInvite()))}>초대 코드 만들기</button>
          </> : <>
            <div class="row"><b class="grow">초대 코드</b><span class="sub" style={{ fontSize: 13 }}>{hours}시간 남음</span></div>
            <div class="code">{showCode(inv.code)}</div>
            <div class="row" style={{ gap: 8, marginTop: 14 }}>
              <button class="sbtn gray grow" onClick={() => { navigator.clipboard?.writeText(showCode(inv.code)).then(() => toast('코드를 복사했어요'), () => {}) }}>복사</button>
              <button class="sbtn grow" onClick={() => {
                const text = `moa. 가족 가계부 '${s.household?.name}' 초대 코드예요\n${showCode(inv.code)}\n\nmoa. › 더보기 › 가족 가계부 › 초대받았어요 에서 넣어 주세요. 24시간 동안 쓸 수 있어요.`
                if (navigator.share) navigator.share({ text }).catch(() => {}); else navigator.clipboard?.writeText(text).then(() => toast('초대 글을 복사했어요'), () => {})
              }}>보내기</button>
              <button class="sbtn gray" style={{ width: 48, flex: 'none' }} aria-label="초대 코드 지우기" disabled={busy} onClick={() => run('코드를 지우지', deleteInvite, () => setInv(null))}><Icon name="close" size={18} /></button>
            </div>
          </>}
        </div>
      )}
      <div class="sect">내 계정</div>
      <div class="card grp">
        <div class="line" style={{ height: 'auto', padding: '12px 16px' }}><div class="grow"><div style={{ fontWeight: 700 }}>{s.user?.name}</div><div class="sub small">{s.user?.email}</div></div></div>
        <button class="line" onClick={() => signOut()}><span class="tt" style={{ marginLeft: 0 }}>로그아웃</span></button>
      </div>
      <div class="card grp" style={{ marginTop: 12 }}>
        {owner ? <button class="line" onClick={() => setConfirm('delete')}><span class="tt" style={{ marginLeft: 0, color: 'var(--pri-ink)' }}>가족 가계부 삭제</span></button>
          : <button class="line" onClick={() => setConfirm('leave')}><span class="tt" style={{ marginLeft: 0 }}>가족 가계부 나가기</span><span class="mut"><Icon name="right" size={16} /></span></button>}
      </div>
      {editing && <RenameSheet owner={owner} onClose={() => setEditing(false)} />}
      {m && (
        <Sheet onClose={() => setMember(null)}>
          <div class="row" style={{ gap: 14 }}>
            <Avatar letter={[...m.name][0] ?? '?'} color={colorOf(members, m.uid)} size={52} />
            <div><div style={{ fontSize: 20, fontWeight: 800 }}>{m.name}</div>{m.joinedAt > 0 && <div class="sub" style={{ fontSize: 14 }}>{dayLabel(m.joinedAt)}부터 함께</div>}</div>
          </div>
          <button class="fam-kick" onClick={() => { setKick(m.uid); setMember(null) }}>내보내기</button>
          <div class="sub" style={{ fontSize: 13 }}>내보내도 {josa(m.name, '이', '가')} 쓴 내역은 그대로 남아요.</div>
        </Sheet>
      )}
      {k && <ConfirmSheet title={`${josa(k.name, '을', '를')} 내보낼까요?`} text={`${k.name} 폰에서는 더 이상 같이 바뀌지 않아요. 다시 들어오려면 새 초대 코드가 필요해요.`} confirm="내보내기"
        onClose={() => setKick(null)} onConfirm={() => run('내보내지', () => removeMember(k.uid), () => setKick(null))} />}
      {confirm === 'leave' && <ConfirmSheet title="가족 가계부에서 나갈까요?" text="다시 들어오려면 새 초대 코드가 필요해요." confirm="나가기"
        onClose={() => setConfirm('')} onConfirm={() => { setConfirm(''); leave().then(onBack).catch(() => {}) }} />}
      {confirm === 'delete' && <ConfirmSheet title={`'${josa(s.household?.name ?? '', "'을", "'를")} 삭제할까요?`.replace("''", "'")} text="가족 모두의 연결이 끊겨요. 각자 폰에 있는 자료는 그대로 남아요. 되돌릴 수 없어요." confirm="삭제"
        onClose={() => setConfirm('')} onConfirm={() => { setConfirm(''); run('삭제하지', deleteFamily, onBack) }} />}
    </div>
  )
}

const THEME_LABELS: Record<Prefs['theme'], string> = { light: '라이트', dark: '다크', system: '휴대폰 설정' }

/** 설정: 한 줄씩 들어가서 고르기 (안드로이드 SettingsScreen 과 같은 순서 · 말). 잠금 · 알림 · 백업은 휴대폰 앱에만 */
export function SettingsPage({ onBack, onIntro }: { onBack: () => void; onIntro: () => void }) {
  const p = usePrefs()
  const s = useStore()
  const [page, setPage] = useState<'' | 'theme' | 'week' | 'assets' | 'month'>('')
  if (page === 'theme') return (
    <div class="page">
      <Back title="테마" onBack={() => setPage('')} />
      <div style={{ padding: '0 16px' }}>
        {(['light', 'dark', 'system'] as const).map(t => <Choice key={t} title={THEME_LABELS[t]} on={p.theme === t} onClick={() => setPrefs({ theme: t })} />)}
      </div>
      <p class="setnote">{p.theme === 'light' ? '휴대폰이 다크 모드여도 밝은 화면으로 보여요.' : p.theme === 'dark' ? '휴대폰 설정과 상관없이 어두운 화면으로 보여요.' : '휴대폰이 다크 모드로 바뀌면 moa.도 같이 어두워져요.'}</p>
    </div>
  )
  if (page === 'week') return (
    <div class="page">
      <Back title="한 주 시작" onBack={() => setPage('')} />
      <div style={{ padding: '0 16px' }}>
        <Choice title="일요일" desc="달력 · 주간 보기가 일요일부터" on={p.weekStart === 0} onClick={() => saveLedgerConfig({ weekStart: 0 })} />
        <Choice title="월요일" desc="달력 · 주간 보기가 월요일부터" on={p.weekStart === 1} onClick={() => saveLedgerConfig({ weekStart: 1 })} />
      </div>
    </div>
  )
  if (page === 'assets') return (
    <div class="page">
      <Back title="자산 화면" onBack={() => setPage('')} />
      <div style={{ padding: '0 16px' }}>
        <Choice title="목록형" desc="한 목록으로 한눈에" on={p.assetView === 'list'} onClick={() => setPrefs({ assetView: 'list' })} />
        <Choice title="카드 넘기기" desc="카드를 넘기며 크게" on={p.assetView === 'cards'} onClick={() => setPrefs({ assetView: 'cards' })} />
      </div>
    </div>
  )
  if (page === 'month') return <MonthStartPage current={s.monthStart} onBack={() => setPage('')} />
  return (
    <div class="page">
      <Back title="설정" onBack={onBack} />
      <div class="sect" style={{ marginTop: 8 }}>화면</div>
      <div class="card grp">
        <Line icon="moon" tone={null} title="테마" status={THEME_LABELS[p.theme]} onClick={() => setPage('theme')} />
        <Line icon="home" tone={null} title="앱을 열면 먼저" status={p.startTab === 'calendar' ? '달력' : '홈'} onClick={() => setPrefs({ startTab: p.startTab === 'calendar' ? 'home' : 'calendar' })} />
        <Line icon="rows" tone={null} title="자산 화면" status={p.assetView === 'cards' ? '카드 넘기기' : '목록형'} onClick={() => setPage('assets')} />
        <Line icon="calendar" tone={null} title="한 달 시작일" status={`${s.monthStart}일`} onClick={() => setPage('month')} />
        <Line icon="calendar" tone={null} title="한 주 시작" status={p.weekStart === 1 ? '월요일' : '일요일'} onClick={() => setPage('week')} />
      </div>
      <div class="sect">거래 알림</div>
      <div class="card grp">
        {/* 0.61.0 시안 ①: 끄면 정기지출과 맞는 알림도 알림함에서 눌러야 저장 */}
        <button class="line sw" role="switch" aria-checked={p.recurAutoLink} aria-label="정기지출 자동 연결" onClick={() => setPrefs({ recurAutoLink: !p.recurAutoLink })}>
          <span class="ib" style={{ background: 'var(--card2)', color: 'var(--sub)' }}><Icon name="repeat" size={18} /></span>
          <span class="tt2"><b>정기지출 자동 연결</b><small>이름과 금액이 맞는 알림은 묻지 않고 정기지출로 저장</small></span>
          <Toggle on={p.recurAutoLink} />
        </button>
      </div>
      <div class="sect">앱</div>
      <div class="card grp">
        <Line icon="phone" tone={null} title="홈 화면에 추가하는 법" onClick={onIntro} />
      </div>
      <div class="sect">앱 정보</div>
      <div class="card grp">
        <div class="line"><span class="ib" style={{ background: 'var(--card2)', color: 'var(--sub)' }}><Icon name="info" size={18} /></span><span class="tt">버전</span><span class="st">웹 {VERSION}</span></div>
      </div>
      <p class="setnote">테마 · 앱을 열면 먼저 · 자산 화면 · 정기지출 자동 연결은 이 기기에만, 한 달 시작일 · 한 주 시작은 가족 모두 같이 바뀌어요.</p>
    </div>
  )
}

/** 한 달 시작일: 위에 지금 한 달 기간, 아래 날짜 (안드로이드 MonthStartPage) */
function MonthStartPage({ current, onBack }: { current: number; onBack: () => void }) {
  const today = todaySeoul()
  const m = periodOf(today, current)
  const start = periodStart(m, current), end = periodEnd(m, current)
  const next = addMonths(m, 1)
  const md = (d: string) => `${+d.slice(5, 7)}월 ${+d.slice(8, 10)}일`
  const total = daysBetween(start, end) + 1, passed = daysBetween(start, today) + 1
  return (
    <div class="page">
      <Back title="한 달 시작일" onBack={onBack} />
      <div class="card ms-now">
        <div class="sub" style={{ fontSize: 13 }}>지금 한 달</div>
        <div class="b" style={{ fontSize: 22, fontWeight: 800, marginTop: 4 }}>{md(start)} ~ {md(end)}</div>
        <div class="mtrack" style={{ marginTop: 14 }}><div style={{ width: `${Math.min(100, Math.max(0, (passed * 100) / total))}%` }} /></div>
        <div class="row sub" style={{ fontSize: 12, marginTop: 6 }}><span class="grow">오늘 {md(today)} · {passed}일째</span><span>{total - passed}일 남음</span></div>
        <div class="mut" style={{ fontSize: 12, marginTop: 10 }}>다음 한 달은 {md(periodStart(next, current))} ~ {md(periodEnd(next, current))}</div>
      </div>
      <div class="card ms-grid" role="radiogroup" aria-label="한 달 시작일">
        {Array.from({ length: 31 }, (_, i) => i + 1).map(d => (
          <button key={d} role="radio" aria-checked={d === current} class={d === current ? 'on' : ''} onClick={() => saveLedgerConfig({ monthStart: d })}>{d}</button>
        ))}
      </div>
      <p class="setnote">월급날 등 한 달을 시작할 날을 고르세요. 29~31일로 정하면 그 날이 없는 달은 말일부터 시작해요.</p>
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
      <p class="sub small" style={{ margin: '4px 22px 12px' }}>아이폰은 은행·카드 알림을 앱이 읽을 수 없어요. 대신 카드·은행 문자가 오면 단축어가 금액·가게·카드를 읽어 '확인할 거래 알림'에 모아 둬요. 붙여넣어도 돼요. 문자 원문은 서버에 올리지 않고 이 기기에만 30일 둬요.</p>
      <div class="card grp">
        <Line icon="inbox" tone={0} title="확인할 거래 알림" status={s.inbox.length ? `${s.inbox.length}건` : '없음'} onClick={onInbox} />
        <Line icon="bell" tone={4} title="문자 오면 모아 두기" status="단축어" onClick={onGuide} />
        <Line icon="copy" tone={2} title="문자 붙여넣기" onClick={onPaste} />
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
      <div class="favs srch-filters" style={{ padding: '4px 16px', marginTop: 0, gap: 8 }}>
        {chip(PERIOD_LABELS[q.period], q.period !== 'all', () => setSheet('period'))}
        {chip(q.category ? q.category.replace(' › ', ' · ') : '분류', !!q.category, () => setSheet('category'))}
        {chip(q.account ? names(q.account) : '자산', !!q.account, () => setSheet('account'))}
        {chip(amountLabel, q.minAmount > 0 || q.maxAmount > 0, () => setSheet('amount'))}
        {chip('지출만', q.kind === Kind.EXPENSE, () => setQ({ ...q, kind: q.kind === Kind.EXPENSE ? -1 : Kind.EXPENSE }), false)}
        {chip('수입만', q.kind === Kind.INCOME, () => setQ({ ...q, kind: q.kind === Kind.INCOME ? -1 : Kind.INCOME }), false)}
      </div>
      {!result ? <>
        {recent.length > 0 && (
          <div class="card srch-card">
            <div class="row"><b class="grow" style={{ fontSize: 14, fontWeight: 800 }}>최근 찾은 것</b><button class="mut" style={{ fontSize: 13, padding: '4px 6px' }} onClick={() => { setRecent([]); saveRecent([]) }}>지우기</button></div>
            <div class="srch-recent">
              {recent.map(t => (
                <span key={t} class="rc">
                  <button class="t" onClick={() => setQ({ ...q, text: t })}>{t}</button>
                  <button class="x" aria-label={`${t} 지우기`} onClick={() => { const r = recent.filter(x => x !== t); setRecent(r); saveRecent(r) }}><Icon name="close" size={14} /></button>
                </span>
              ))}
            </div>
          </div>
        )}
        <div class="card srch-card">
          <b style={{ fontSize: 14, fontWeight: 800 }}>이렇게 찾아보세요</b>
          {([['스타벅스', '내용 · 지출처 · 메모 · 분류 · 자산 이름'], ['5600', '금액 (반점 없이)'], ['10000~50000', '금액 범위'], ['#회의', '태그 · 메모']] as const).map(([ex, what]) => (
            <button key={ex} class="srch-ex" onClick={() => setQ({ ...q, text: ex })}><b>{ex}</b><span class="sub">{what}</span></button>
          ))}
        </div>
      </> : <>
        <div class="card" style={{ margin: '6px 16px 0', padding: 16 }}>
          <div class="row"><span class="sub grow" style={{ fontSize: 14 }}>찾은 내역 {numFmt(result.hits.length)}건</span>
            {result.hits.length > 0 && <b style={{ fontSize: 20, fontWeight: 800, color: result.income - result.expense > 0 ? 'var(--inc)' : result.income - result.expense < 0 ? 'var(--pri)' : 'var(--ink)' }}>{signed(result.income - result.expense)}원</b>}
          </div>
          {result.months >= 2 && result.topMonth ? (
            <div class="sub" style={{ fontSize: 13, marginTop: 4 }}>월 평균 {numFmt(Math.trunc((result.expense > 0 ? result.expense : result.income) / result.months))}원 · {result.expense > 0 ? '최대 지출 월' : '최대 수입 월'} {result.topMonth.m}월 ({numFmt(result.topMonthAmount)}원)</div>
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

/** 금액으로 좁히기 (안드로이드 AmountRangeDialog): 이상 · 이하 칸 + 숫자판, 거꾸로 넣으면 바꿔서 */
function AmountRange({ min, max, onClose, onSave }: { min: number; max: number; onClose: () => void; onSave: (lo: number, hi: number) => void }) {
  const [lo, setLo] = useState(min > 0 ? String(min) : '')
  const [hi, setHi] = useState(max > 0 ? String(max) : '')
  const [editHi, setEditHi] = useState(false)
  const tile = (h: boolean, label: string) => {
    const v = h ? hi : lo
    return (
      <button class={`amt-tile ${editHi === h ? 'on' : ''}`} aria-label={`${label} ${v || '0'}원`} onClick={() => setEditHi(h)}>
        <span class="sub">{label}</span><b class={v ? '' : 'mut'}>{numFmt(Number(v) || 0)}원</b>
      </button>
    )
  }
  return (
    <Sheet title="금액으로 좁히기" text="한 칸만 써도 돼요" onClose={onClose}>
      <div class="row" style={{ gap: 8, marginTop: 14 }}>{tile(false, '이상')}{tile(true, '이하')}</div>
      {(min > 0 || max > 0) && <button class="sub" style={{ marginTop: 10, padding: 6, fontSize: 13, fontWeight: 700 }} onClick={() => onSave(0, 0)}>범위 풀기</button>}
      <div style={{ height: 12 }} />
      <NumberPad accent="var(--pri)" ops={false} doneLabel="적용" onKey={k => {
        const cur = editHi ? hi : lo
        const next = k === 'C' ? '' : k === '⌫' ? cur.slice(0, -1) : (cur + k).replace(/^0+/, '').slice(0, 12)
        if (editHi) setHi(next); else setLo(next)
      }} onDone={() => { const x = Number(lo) || 0, y = Number(hi) || 0; if (x > 0 && y > 0 && x > y) onSave(y, x); else onSave(x, y) }} />
    </Sheet>
  )
}
