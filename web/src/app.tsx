import { useEffect, useState } from 'preact/hooks'
import { AssetsScreen } from './assets'
import { BudgetPage } from './budget'
import { Editor, EditorProps } from './editor'
import { Dashboard } from './dash'
import { HomeScreen } from './home'
import { Collected, CollectedScreen, InboxPage } from './inbox'
import { Asset, Entry, Kind, blankEntry, defaultEntryDate, josa, leafOf, numFmt, rootOf, titleOf, todaySeoul } from './model'
import { AssetEditorPage, AssetManagerPage, CategoryManagerPage } from './manage'
import { FamilyPage, MoreScreen, SearchPage, SettingsPage, SmsPage } from './more'
import { Guide, Intro, Join, Login, NotConfigured, Paste } from './other'
import { looksLikeTxn, maskSms, parsePasted, shortcutTime } from './parser'
import { Icon, Nav, Sheet, ToastHost, toast, useStore } from './parts'
import { getPrefs, usePrefs } from './prefs'
import { MergePlan, Recur, Schedule, mergePlan } from './recur'
import { InstallmentPage, RecurPage, ScheduleEditorPage } from './recurpage'
import { endSelect, useSelection } from './selection'
import { Splash, wantSplash } from './splash'
import { StatsScreen } from './stats'
import { OccurrenceSheet } from './occur'
import { addInbox, autoLinkEntries, autoLinkInbox, undoEntryLinks, confirmRun, copyToToday, reassignEntries, restoreEntries, deleteEntries, firstTimeDrop, removeDrop, mergeEntries, undoMerge } from './store'
import { inboxValues } from './suggest'
import { getView, goToday, rollDay, setTab as setListTab } from './view'

/** 탭 위에 겹쳐 여는 화면 (뒤로 가기 · 밀기로 닫힘) */
type Route =
  | { name: 'edit'; props: Omit<EditorProps, 'onClose'> }
  | { name: 'paste' } | { name: 'guide' } | { name: 'intro' } | { name: 'search' }
  | { name: 'family' } | { name: 'settings' } | { name: 'sms' } | { name: 'inbox' }
  | { name: 'budget' } | { name: 'more' } | { name: 'recur' } | { name: 'categories' } | { name: 'assets' }
  | { name: 'schedule'; schedule: Schedule | null } | { name: 'installment'; id: string } | { name: 'asset'; asset: Asset | null }

const SMS_KEY = 'chagok.sms'
const kv = {
  get: (k: string) => { try { return localStorage.getItem(k) } catch { return null } },
  set: (k: string, v: string) => { try { localStorage.setItem(k, v) } catch { /* 저장 못 해도 괜찮음 */ } },
  sget: (k: string) => { try { return sessionStorage.getItem(k) } catch { return null } },
  sset: (k: string, v: string | null) => { try { if (v === null) sessionStorage.removeItem(k); else sessionStorage.setItem(k, v) } catch { /* */ } },
}

/** 단축어가 연 주소: …/add#sms=<문자>. # 뒤는 서버로 가지 않음. 읽은 뒤 주소에서 지움 */
function takeSmsFromUrl(): string | null {
  const h = location.hash
  if (!h.startsWith('#sms=')) return null
  let text = h.slice(5)
  try { text = decodeURIComponent(text.replace(/\+/g, ' ')) } catch { /* 이미 풀린 글 */ }
  history.replaceState(null, '', '/')
  return text
}

const standalone = () => (navigator as unknown as { standalone?: boolean }).standalone === true || matchMedia('(display-mode: standalone)').matches

/** 맨 바깥: 앱을 열 때 "장부 저금통" 시작 화면을 한 번 덮어 보여 줌 (로그인 · 초대 화면 위에도) */
export function App() {
  // 주소의 #sms= 를 지우기 전에 정해야 함 (단축어로 열면 건너뜀). 부모가 먼저 그려지므로 Main 보다 먼저 정해짐
  const [splash, setSplash] = useState(wantSplash)
  return <>
    <Main />
    {splash && <Splash onDone={() => setSplash(false)} />}
  </>
}

function Main() {
  const s = useStore()
  const [tab, setTab] = useState(() => (getPrefs().startTab === 'calendar' ? 1 : 0))
  const [stack, setStack] = useState<Route[]>([])
  const sel = useSelection()
  const [undo, setUndo] = useState<Entry[] | null>(null)
  const [collected, setCollected] = useState<Collected | null>(null)
  // 홈의 정기지출 줄을 누르면 여는 회차 창 (0.51.0)
  const [occur, setOccur] = useState<{ s: Schedule; date: string } | null>(null)
  const [introSeen, setIntroSeen] = useState(() => standalone() || kv.get('chagok.intro') === '1')
  // 로그인하러 다녀와도 문자를 잃지 않게 세션에 잠깐 둠 (원문은 서버에 안 보냄)
  const [sms, setSms] = useState<string | null>(() => { const t = takeSmsFromUrl(); if (t) kv.sset(SMS_KEY, t); return t ?? kv.sget(SMS_KEY) })

  const push = (r: Route) => { endSelect(); history.pushState({ depth: stack.length + 1 }, ''); setStack(st => [...st, r]) }
  const back = () => { if (history.state?.depth) history.back(); else setStack(st => st.slice(0, -1)) }
  useEffect(() => {
    const f = () => { const d = (history.state?.depth as number | undefined) ?? 0; setStack(st => st.slice(0, d)) }
    addEventListener('popstate', f)
    return () => removeEventListener('popstate', f)
  }, [])
  useEffect(() => { goToday() }, [s.monthStart])
  // 켜 둔 채 자정을 넘기거나 다음 날 다시 열면 화면 날짜를 오늘로
  useEffect(() => {
    let timer = 0
    const arm = () => { clearTimeout(timer); timer = window.setTimeout(() => { rollDay(); arm() }, 86400000 - ((Date.now() + 9 * 3600000) % 86400000) + 1000) }
    const wake = () => { if (document.visibilityState === 'visible') { rollDay(); arm() } }
    arm()
    document.addEventListener('visibilitychange', wake); addEventListener('focus', wake); addEventListener('pageshow', wake)
    return () => { clearTimeout(timer); document.removeEventListener('visibilitychange', wake); removeEventListener('focus', wake); removeEventListener('pageshow', wake) }
  }, [])
  useEffect(() => { const f = () => { const t = takeSmsFromUrl(); if (t) { kv.sset(SMS_KEY, t); setSms(t) } }; addEventListener('hashchange', f); return () => removeEventListener('hashchange', f) }, [])

  // 가족 가계부를 받은 뒤 문자 → 읽은 값만 '확인할 거래 알림'에 담음 (바로 입력하지 않고 모아 뒀다가 홈 화면 앱에서 확인)
  useEffect(() => {
    if (!sms || !s.hid || !s.loaded) return
    kv.sset(SMS_KEY, null); setSms(null)
    const p = parsePasted(sms, Date.now())
    if (!p || (p.amount <= 0 && p.kind === 'unknown')) { setCollected({ status: 'none' }); return }
    const v = inboxValues(p, sms, s.assets, s.user?.uid)
    setCollected({ status: 'later', item: v })
    addInbox(v, maskSms(sms)).then(status => setCollected(c => (c && c.status !== 'none' ? { status, item: v } : c)))
  }, [sms, s.hid, s.loaded])

  // 단축어가 사파리 없이 우편함에 넣은 문자 → 폰에서 읽어 '확인할 거래 알림'에 담고 우편함에서 지움 (원문은 남기지 않음)
  useEffect(() => {
    if (!s.drops.length || !s.hid || !s.loaded) return
    for (const d of s.drops) {
      const text = maskSms(d.text)
      const p = parsePasted(text, shortcutTime(d.at, Date.now()))
      // 대화 글은 거르고, 같은 글(카톡 닫을 때 다시 온 클립보드)은 한 번만
      if (p && !(p.amount <= 0 && p.kind === 'unknown') && looksLikeTxn(text) && firstTimeDrop(text)) addInbox(inboxValues(p, text, s.assets, s.user?.uid), text).catch(() => {})
      removeDrop(d.id)
    }
  }, [s.drops, s.hid, s.loaded])

  // 설정 '정기지출 자동 연결' (0.61.0): 다시 켜면 그때 한 번 더 살핌
  const autoOn = usePrefs().recurAutoLink
  // 확실한 정기지출 알림은 알아서 연결 (0.51.0): 이름이 맞거나 금액이 똑같고 하루 안. 처리 완료에서 되돌릴 수 있음
  useEffect(() => {
    const t = setTimeout(() => {
      const done = autoLinkInbox()
      if (done.length) toast(done.length === 1 ? `'${done[0].schedule.name}' 정기지출을 알림과 연결했어요` : `정기지출 ${done.length}건을 알림과 연결했어요`)
    }, 400)
    return () => clearTimeout(t)
  }, [s.inbox, s.schedules, s.runs, s.entries, s.loaded, s.recurLoaded, s.hid, autoOn])

  // 이미 적은 내역도 정기지출 회차와 알아서 연결 (0.53.0, 시안 ①): 금액이 똑같고 하루 안이거나 이름이 맞는 것. 토스트에서 되돌리기
  useEffect(() => {
    const t = setTimeout(() => {
      const links = autoLinkEntries()
      if (!links.length) return
      const one = links[0]
      toast(links.length === 1 ? `'${titleOf(one.entry)}' 내역을 ${josa(one.schedule.name, '으로', '로')} 연결했어요` : `내역 ${links.length}건을 정기지출과 연결했어요`,
        { label: '되돌리기', run: () => { undoEntryLinks(links); toast('연결을 되돌렸어요') } })
    }, 700)
    return () => clearTimeout(t)
  }, [s.schedules, s.runs, s.entries, s.parts, s.loaded, s.recurLoaded, s.hid, autoOn])

  /** 새 내역: 날짜는 달력에서 고른 날 > 오늘 적은 마지막 날짜 > 오늘, 자산은 최근 지출 자산 */
  function newEntry(): Entry {
    const v = getView(), p = getPrefs(), today = todaySeoul()
    const e = blankEntry(defaultEntryDate(today, tab === 1 && v.tab === 1 ? v.selected : null, p.lastEntryDate, p.lastEntrySavedOn))
    e.account = s.entries.find(x => x.kind === Kind.EXPENSE)?.account ?? '미지정'
    return e
  }
  const edit = (e: Entry) => push({ name: 'edit', props: { start: e } })
  /** 확인하고 입력: 정기 일정으로 채운 입력 화면, 저장하면 그 날 일정을 끝낸 것으로 */
  const confirm = (sc: Schedule, date: string) => push({ name: 'edit', props: { start: Recur.entryOf(sc, date), draft: { title: '정기 내역 저장', onSaved: e => confirmRun(sc, date, e) } } })
  useEffect(() => { if (!undo) return; const t = setTimeout(() => setUndo(null), 6000); return () => clearTimeout(t) }, [undo])
  useEffect(() => { const f = (e: KeyboardEvent) => { if (e.key === 'Escape') endSelect() }; addEventListener('keydown', f); return () => removeEventListener('keydown', f) }, [])

  if (!s.configured && !s.loading) return <NotConfigured />
  const top = stack[stack.length - 1]
  if (top?.name === 'intro' || !introSeen) return <Intro onDone={() => { kv.set('chagok.intro', '1'); setIntroSeen(true); if (top?.name === 'intro') back() }} />
  if (s.loading) return <div class="center sub">여는 중…</div>
  if (!s.user) return <Login />
  if (s.hid === undefined) return <div class="center sub">{s.error || '가족 가계부를 찾는 중…'}</div>
  if (s.hid === null) return <Join />

  if (collected) return (
    <div class="app">
      <CollectedScreen c={collected} onHome={() => setCollected(null)} onInbox={() => { setCollected(null); push({ name: 'inbox' }) }}
        onWrite={() => { setCollected(null); push({ name: 'edit', props: { start: newEntry() } }) }} />
      <ToastHost />
    </div>
  )

  let body
  switch (top?.name) {
    case 'edit': body = <Editor key={top.props.start.id || 'new' + stack.length} {...top.props} onClose={back} />; break
    case 'more': body = <MoreScreen open={p => push({ name: p })} onBack={back} />; break
    case 'paste': body = <Paste onBack={back} />; break
    case 'guide': body = <Guide onBack={back} />; break
    case 'search': body = <SearchPage onBack={back} onEdit={edit} />; break
    case 'family': body = <FamilyPage onBack={back} />; break
    case 'settings': body = <SettingsPage onBack={back} onIntro={() => push({ name: 'intro' })} />; break
    case 'budget': body = <BudgetPage onBack={back} onRecur={() => push({ name: 'recur' })} />; break
    case 'recur': body = <RecurPage onBack={back} onSchedule={sc => push({ name: 'schedule', schedule: sc })} onInstallment={i => push({ name: 'installment', id: i.id })}
      onConfirm={confirm} onOccurrence={(sc, d) => setOccur({ s: sc, date: d })} onNewEntry={() => push({ name: 'edit', props: { start: newEntry() } })} />; break
    case 'schedule': body = <ScheduleEditorPage key={top.schedule?.id ?? 'new'} original={top.schedule} onClose={back} onEdit={edit} onConfirm={confirm} />; break
    case 'installment': body = <InstallmentPage id={top.id} onClose={back} onEdit={edit} />; break
    case 'categories': body = <CategoryManagerPage onClose={back} />; break
    case 'assets': body = <AssetManagerPage onClose={back} onEdit={a => push({ name: 'asset', asset: a })} />; break
    case 'asset': body = <AssetEditorPage key={top.asset?.id ?? 'new'} original={top.asset} onClose={back} />; break
    case 'inbox': body = <InboxPage onBack={back} onEdit={p => push({ name: 'edit', props: p })} onGuide={() => push({ name: 'guide' })} />; break
    case 'sms': body = <SmsPage onBack={back} onGuide={() => push({ name: 'guide' })} onPaste={() => push({ name: 'paste' })} onInbox={() => push({ name: 'inbox' })} />; break
    default: body = <>
      {tab === 0 && <Dashboard onSearch={() => push({ name: 'search' })} onInbox={() => push({ name: 'inbox' })} onMore={() => push({ name: 'more' })}
        onBudget={() => push({ name: 'budget' })} onRecur={() => push({ name: 'recur' })} onOccurrence={p => { if (p.schedule) setOccur({ s: p.schedule, date: p.date }); else push({ name: 'recur' }) }} onAll={() => { setListTab(0); setTab(1); scrollTo(0, 0) }} onEdit={edit} />}
      {tab === 1 && <HomeScreen onEdit={edit} onSearch={() => push({ name: 'search' })} onBudget={() => push({ name: 'budget' })} onInbox={() => push({ name: 'inbox' })} />}
      {tab === 2 && <StatsScreen onEdit={edit} onRecur={() => push({ name: 'recur' })} />}
      {tab === 3 && <AssetsScreen onEditAsset={a => push({ name: 'asset', asset: a })} />}
      {tab === 1 && sel.size > 0 ? <SelectionBar onDone={list => setUndo(list)} />
        : <Nav active={tab} onSelect={i => { endSelect(); setTab(i); scrollTo(0, 0) }} onAdd={() => push({ name: 'edit', props: { start: newEntry() } })} />}
      {undo && !sel.size && (
        <div class="undobar" role="status">
          <span>{undo.length}건을 삭제했어요</span>
          <button aria-label="삭제 되돌리기" onClick={() => { restoreEntries(undo); setUndo(null) }}>되돌리기</button>
        </div>
      )}
    </>
  }
  return (
    <div class="app">
      {body}
      {occur && <OccurrenceSheet s={occur.s} date={occur.date} onClose={() => setOccur(null)} onEdit={() => { const o = occur; setOccur(null); confirm(o.s, o.date) }} />}
      <ToastHost />
    </div>
  )
}

/** 고른 내역: 합계 · 오늘로 복사 · 삭제 (안드로이드 SelectionBar) */
function SelectionBar({ onDone }: { onDone: (deleted: Entry[]) => void }) {
  const s = useStore()
  const sel = useSelection()
  const list = s.entries.filter(e => sel.has(e.id))
  const sum = list.reduce((a, e) => a + (e.kind === Kind.INCOME ? e.amount : e.kind === Kind.EXPENSE ? -e.amount : -e.fee), 0)
  // 쓴 사람 한꺼번에 바꾸기: 가족을 만든 사람만 · 구성원 2명 이상 (0.56.0)
  const members = s.household?.members ?? []
  const me = s.user?.uid ?? ''
  const canReassign = !!me && s.household?.ownerUid === me && members.length >= 2
  const [who, setWho] = useState(false)
  // 고르는 동안 목록 끝이 막대에 가리지 않게 아래 여백을 늘림
  useEffect(() => { document.body.classList.add('selecting'); return () => document.body.classList.remove('selecting') }, [])
  // 합치기 (0.64.0): 고른 내역을 하나로, 되돌리기 가능
  const [plan, setPlan] = useState<MergePlan | null>(null)
  const askMerge = () => { const p = mergePlan(list, s); if (typeof p === 'string') toast(p); else setPlan(p) }
  const doMerge = (p: MergePlan) => {
    mergeEntries(p); setPlan(null); endSelect()
    toast(`${p.rest.length + 1}건을 하나로 합쳤어요`, { label: '되돌리기', run: () => undoMerge(p) })
  }
  const people = [...members].sort((a, b) => Number(a.uid !== me) - Number(b.uid !== me))
  const pick = (uid: string, name: string) => {
    const before = reassignEntries(list, uid)
    endSelect()
    if (!before.length) { toast(`모두 이미 ${name} 내역이에요`); return }
    toast(`${before.length}건을 ${name} 내역으로 바꿨어요`, { label: '되돌리기', run: () => restoreEntries(before) })
  }
  return (
<>
    <div class="selbar" role="toolbar" aria-label="고른 내역">
      <div class="r1"><b>{list.length}건 선택</b><span>합계</span><strong style={{ color: sum > 0 ? 'var(--inc)' : 'var(--ink)' }}>{sum > 0 ? '+' : sum < 0 ? '-' : ''}{numFmt(Math.abs(sum))}원</strong></div>
      {canReassign && who && (
        <div class="own-chips sel-who" role="group" aria-label="작성자 고르기">
          {people.map(m => <button key={m.uid} disabled={!list.length} onClick={() => pick(m.uid, m.name || '이름 없음')}>{(m.name || '이름 없음') + (m.uid === me ? ' (나)' : '')}</button>)}
        </div>
      )}
      <div class="r2">
        {canReassign && <button class={`who ${who ? 'on' : ''}`} aria-expanded={who} disabled={!list.length} onClick={() => setWho(!who)}>작성자</button>}
        <button class="cp" aria-label="오늘 날짜로 복사" disabled={!list.length} onClick={() => { const n = copyToToday(list); endSelect(); toast(`${n}건을 오늘 날짜로 복사했어요`) }}><Icon name="copy" size={18} />오늘로 복사</button>
        <button class="mg" aria-label="고른 내역 하나로 합치기" disabled={list.length < 2} onClick={askMerge}>합치기</button>
        <button class="dl" disabled={!list.length} onClick={() => { deleteEntries(list); endSelect(); onDone(list) }}><Icon name="trash" size={18} />삭제 {list.length}건</button>
      </div>
    </div>
      {plan && (
        <Sheet title={`${plan.rest.length + 1}건을 하나로 합칠까요?`} onClose={() => setPlan(null)}>
          <div class="merge-sum">
            <div><span>금액</span><b>{numFmt(plan.merged.amount)}원</b></div>
            <div><span>날짜</span><b>{+plan.base.date.slice(5, 7)}월 {+plan.base.date.slice(8)}일</b></div>
            <div><span>분류</span><b class="ell">{plan.base.kind === Kind.TRANSFER ? '이체' : leafOf(plan.base.category) || rootOf(plan.base.category) || '미분류'}</b></div>
            <div><span>{plan.base.kind === Kind.TRANSFER ? '보낸 자산' : '결제수단'}</span><b class="ell">{plan.base.account}</b></div>
            {plan.merged.memo && <div><span>메모</span><b class="ell">{plan.merged.memo}</b></div>}
          </div>
          {plan.left > 0 && <p class="sub small" style={{ margin: '10px 4px 0' }}>정기지출 · 할부 내역 {plan.left}건은 빼고 합쳐요.</p>}
          <div class="btns">
            <button class="sbtn gray" onClick={() => setPlan(null)}>취소</button>
            <button class="sbtn" onClick={() => doMerge(plan)}>합치기</button>
          </div>
        </Sheet>
      )}
    </>
  )
}
