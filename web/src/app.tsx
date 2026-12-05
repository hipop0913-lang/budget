import { useEffect, useState } from 'preact/hooks'
import { Editor, EditorProps } from './editor'
import { ListScreen } from './list'
import { Entry, YM, blankEntry, periodOf, todaySeoul } from './model'
import { Guide, Intro, Join, Login, NotConfigured, Paste, Settings } from './other'
import { parsePasted } from './parser'
import { useStore } from './parts'
import { suggest } from './suggest'

type Route =
  | { name: 'list' }
  | { name: 'edit'; props: Omit<EditorProps, 'onClose'> }
  | { name: 'paste'; from?: 'settings' } | { name: 'settings' } | { name: 'guide' } | { name: 'intro' }

const SMS_KEY = 'chagok.sms'
const store = {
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

export function App() {
  const s = useStore()
  const [route, setRouteRaw] = useState<Route>({ name: 'list' })
  const [month, setMonth] = useState<YM>(() => periodOf(todaySeoul(), 1))
  const [introSeen, setIntroSeen] = useState(() => standalone() || store.get('chagok.intro') === '1')
  // 로그인하러 다녀와도 문자를 잃지 않게 세션에 잠깐 둠 (원문은 서버에 안 보냄)
  const [sms, setSms] = useState<string | null>(() => { const t = takeSmsFromUrl(); if (t) store.sset(SMS_KEY, t); return t ?? store.sget(SMS_KEY) })

  // 뒤로 가기(밀기)로 목록으로
  const setRoute = (r: Route) => { if (r.name !== 'list' && route.name === 'list') history.pushState({ r: r.name }, ''); setRouteRaw(r) }
  const back = () => { if (history.state?.r) history.back(); else setRouteRaw({ name: 'list' }) }
  useEffect(() => { const f = () => setRouteRaw({ name: 'list' }); addEventListener('popstate', f); return () => removeEventListener('popstate', f) }, [])
  useEffect(() => { setMonth(periodOf(todaySeoul(), s.monthStart)) }, [s.monthStart])
  useEffect(() => { const f = () => { const t = takeSmsFromUrl(); if (t) { store.sset(SMS_KEY, t); setSms(t) } }; addEventListener('hashchange', f); return () => removeEventListener('hashchange', f) }, [])

  // 가족 가계부를 받은 뒤 문자 → 채운 입력 화면
  useEffect(() => {
    if (!sms || !s.hid || !s.loaded) return
    store.sset(SMS_KEY, null); setSms(null)
    const p = parsePasted(sms, Date.now())
    if (!p) { setRoute({ name: 'edit', props: { start: blankEntry(todaySeoul()), fromSms: { reason: '', note: '거래 문자를 찾지 못했어요. 직접 적어 주세요' } } }); return }
    const g = suggest(p, sms, s.entries, s.categories, s.assets)
    setRoute({ name: 'edit', props: { start: g.entry, fromSms: { reason: g.reason, note: g.note } } })
  }, [sms, s.hid, s.loaded])

  if (!s.configured && !s.loading) return <NotConfigured />
  if (route.name === 'intro' || !introSeen) return <Intro onDone={() => { store.set('chagok.intro', '1'); setIntroSeen(true); if (route.name === 'intro') setRouteRaw({ name: 'settings' }) }} />
  if (s.loading) return <div class="center sub">여는 중…</div>
  if (!s.user) return <Login />
  if (s.hid === undefined) return <div class="center sub">{s.error || '가족 가계부를 찾는 중…'}</div>
  if (s.hid === null) return <Join />

  switch (route.name) {
    case 'edit': return <Editor key={route.props.start.id || 'new'} {...route.props} onClose={back} />
    case 'paste': return <Paste onBack={route.from ? () => setRouteRaw({ name: 'settings' }) : back} />
    case 'guide': return <Guide onBack={() => setRouteRaw({ name: 'settings' })} />
    case 'settings': return <Settings onBack={back} onGuide={() => setRouteRaw({ name: 'guide' })} onPaste={() => setRouteRaw({ name: 'paste', from: 'settings' })} onIntro={() => setRouteRaw({ name: 'intro' })} />
    default: return (
      <ListScreen month={month} setMonth={setMonth}
        onOpen={(e: Entry) => setRoute({ name: 'edit', props: { start: e } })}
        onNew={() => setRoute({ name: 'edit', props: { start: blankEntry(todaySeoul()) } })}
        onPaste={() => setRoute({ name: 'paste' })} onSettings={() => setRoute({ name: 'settings' })} />
    )
  }
}
