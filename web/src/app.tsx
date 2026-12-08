import { useEffect, useState } from 'preact/hooks'
import { AssetsScreen } from './assets'
import { Editor, EditorProps } from './editor'
import { HomeScreen } from './home'
import { Entry, Kind, blankEntry, defaultEntryDate, todaySeoul } from './model'
import { FamilyPage, MorePage, MoreScreen, SearchPage, SettingsPage, SmsPage, SoonSheet } from './more'
import { Guide, Intro, Join, Login, NotConfigured, Paste } from './other'
import { parsePasted } from './parser'
import { Nav, ToastHost, useStore } from './parts'
import { getPrefs } from './prefs'
import { StatsScreen } from './stats'
import { suggest } from './suggest'
import { getView, goToday } from './view'

/** 탭 위에 겹쳐 여는 화면 (뒤로 가기 · 밀기로 닫힘) */
type Route =
  | { name: 'edit'; props: Omit<EditorProps, 'onClose'> }
  | { name: 'paste' } | { name: 'guide' } | { name: 'intro' } | { name: 'search' }
  | { name: 'family' } | { name: 'settings' } | { name: 'sms' }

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
const SOON: Partial<Record<MorePage, string>> = { budget: '예산', recur: '정기·할부', categories: '분류 관리', assets: '자산 관리' }

export function App() {
  const s = useStore()
  const [tab, setTab] = useState(0)
  const [stack, setStack] = useState<Route[]>([])
  const [soon, setSoon] = useState('')
  const [introSeen, setIntroSeen] = useState(() => standalone() || kv.get('chagok.intro') === '1')
  // 로그인하러 다녀와도 문자를 잃지 않게 세션에 잠깐 둠 (원문은 서버에 안 보냄)
  const [sms, setSms] = useState<string | null>(() => { const t = takeSmsFromUrl(); if (t) kv.sset(SMS_KEY, t); return t ?? kv.sget(SMS_KEY) })

  const push = (r: Route) => { history.pushState({ depth: stack.length + 1 }, ''); setStack(st => [...st, r]) }
  const back = () => { if (history.state?.depth) history.back(); else setStack(st => st.slice(0, -1)) }
  useEffect(() => {
    const f = () => { const d = (history.state?.depth as number | undefined) ?? 0; setStack(st => st.slice(0, d)) }
    addEventListener('popstate', f)
    return () => removeEventListener('popstate', f)
  }, [])
  useEffect(() => { goToday() }, [s.monthStart])
  useEffect(() => { const f = () => { const t = takeSmsFromUrl(); if (t) { kv.sset(SMS_KEY, t); setSms(t) } }; addEventListener('hashchange', f); return () => removeEventListener('hashchange', f) }, [])

  // 가족 가계부를 받은 뒤 문자 → 채운 입력 화면
  useEffect(() => {
    if (!sms || !s.hid || !s.loaded) return
    kv.sset(SMS_KEY, null); setSms(null)
    const p = parsePasted(sms, Date.now())
    if (!p) { push({ name: 'edit', props: { start: newEntry(), fromSms: { reason: '', note: '거래 문자를 찾지 못했어요. 직접 적어 주세요' } } }); return }
    const g = suggest(p, sms, s.entries, s.categories, s.assets)
    push({ name: 'edit', props: { start: g.entry, fromSms: { reason: g.reason, note: g.note } } })
  }, [sms, s.hid, s.loaded])

  /** 새 내역: 날짜는 달력에서 고른 날 > 오늘 적은 마지막 날짜 > 오늘, 자산은 최근 지출 자산 */
  function newEntry(): Entry {
    const v = getView(), p = getPrefs(), today = todaySeoul()
    const e = blankEntry(defaultEntryDate(today, v.tab === 1 ? v.selected : null, p.lastEntryDate, p.lastEntrySavedOn))
    e.account = s.entries.find(x => x.kind === Kind.EXPENSE)?.account ?? '미지정'
    return e
  }
  const edit = (e: Entry) => push({ name: 'edit', props: { start: e } })

  if (!s.configured && !s.loading) return <NotConfigured />
  const top = stack[stack.length - 1]
  if (top?.name === 'intro' || !introSeen) return <Intro onDone={() => { kv.set('chagok.intro', '1'); setIntroSeen(true); if (top?.name === 'intro') back() }} />
  if (s.loading) return <div class="center sub">여는 중…</div>
  if (!s.user) return <Login />
  if (s.hid === undefined) return <div class="center sub">{s.error || '가족 가계부를 찾는 중…'}</div>
  if (s.hid === null) return <Join />

  let body
  switch (top?.name) {
    case 'edit': body = <Editor key={top.props.start.id || 'new' + stack.length} {...top.props} onClose={back} />; break
    case 'paste': body = <Paste onBack={back} />; break
    case 'guide': body = <Guide onBack={back} />; break
    case 'search': body = <SearchPage onBack={back} onEdit={edit} />; break
    case 'family': body = <FamilyPage onBack={back} />; break
    case 'settings': body = <SettingsPage onBack={back} onIntro={() => push({ name: 'intro' })} />; break
    case 'sms': body = <SmsPage onBack={back} onGuide={() => push({ name: 'guide' })} onPaste={() => push({ name: 'paste' })} />; break
    default: body = <>
      {tab === 0 && <HomeScreen onEdit={edit} onSearch={() => push({ name: 'search' })} onBudget={() => setSoon('예산')} />}
      {tab === 1 && <StatsScreen onEdit={edit} />}
      {tab === 2 && <AssetsScreen />}
      {tab === 3 && <MoreScreen open={p => (SOON[p] ? setSoon(SOON[p]!) : push({ name: p as 'family' | 'settings' | 'sms' }))} />}
      <Nav active={tab} onSelect={i => { setTab(i); scrollTo(0, 0) }} onAdd={() => push({ name: 'edit', props: { start: newEntry() } })} />
    </>
  }
  return (
    <div class="app">
      {body}
      {soon && <SoonSheet title={soon} onClose={() => setSoon('')} />}
      <ToastHost />
    </div>
  )
}
