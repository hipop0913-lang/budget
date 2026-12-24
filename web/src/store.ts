// Firebase(같은 프로젝트) 연결 · 가족 가계부 읽고 쓰기.
// 문서 형식 · 규칙은 안드로이드 차곡과 같음 (docs/family-sync.md): 쓸 때 updatedBy = 나, 지울 때 deleted: true
import { getPrefs, setPrefs } from './prefs'
import { sameInInbox, suggestInbox } from './suggest'
import { clearOriginals, keepOriginal } from './originals'
import { FirebaseApp, initializeApp } from 'firebase/app'
import {
  Auth, GoogleAuthProvider, browserLocalPersistence, browserPopupRedirectResolver, connectAuthEmulator, getRedirectResult,
  indexedDBLocalPersistence, initializeAuth, onAuthStateChanged, signInWithCredential, signInWithRedirect, signOut as fbSignOut,
} from 'firebase/auth'
import {
  Firestore, Unsubscribe, collection, connectFirestoreEmulator, deleteDoc, deleteField, doc, getDoc, getDocFromServer, initializeFirestore,
  onSnapshot, persistentLocalCache, persistentMultipleTabManager, serverTimestamp, setDoc, updateDoc, writeBatch, Timestamp, getDocs, limit, query,
} from 'firebase/firestore'
import {
  Asset, AssetGroup, Budget, Category, Entry, Favorite, Member, Note, assetFromDoc, categoryFromDoc, entryFromDoc, entryToDoc, favoriteFromDoc,
  favoriteToDoc, groupFromDoc, newUid, noteFromDoc, todaySeoul, SEP, Kind, AssetKind, Ownership,
} from './model'
import {
  Installment, LooseInstallment, MergePlan, Part, Recur, RecurMatch, Run, Schedule, installmentFromDoc, forMe, learnName, occurrenceMatch, entryLinks, EntryLink, recurMatch, mergedEntry, installmentToDoc, partFromDoc, partId, runFromDoc, runId, scheduleFromDoc, scheduleToDoc, Mode,
} from './recur'

export interface User { uid: string; name: string; email: string }
export interface Household { id: string; name: string; ownerUid: string; members: Member[] }
/** 단축어로 받은 문자에서 읽은 값만 (원문은 서버에 안 올림). users/{uid}/inbox/{id} · 본인만 읽고 씀 */
export interface InboxItem {
  id: string
  /** expense · income · transfer · cancel · card_bill · unknown */
  kind: string
  amount: number
  party: string
  date: string
  time: string
  dateFromText: boolean
  /** 문자의 카드 끝자리와 맞은 자산 이름 (없으면 '') */
  account: string
  /** 문자에 '급여'라는 말이 있었는지 */
  salary: boolean
  receivedAt: number
  /** 받을 때 쓰던 가족 가계부 */
  hid: string
  /** 확인 대기 · 저장함 · 제외함 (0.48.0: 처리해도 지우지 않고 '처리 완료 · 제외'에 둠. 예전 문서는 status 가 없어 확인 대기) */
  status: 'pending' | 'saved' | 'ignored'
  /** 저장한 내역 id (기존 내역과 연결했을 때도) */
  entryId: string
  handledAt: number
  /** 정기지출에 합친 알림 (저장 취소 대신 내역에서 직접 고침) */
  merged: boolean
  /** 취소 문자를 원래 내역에 반영함 (되돌릴 수 없음) */
  cancelApplied: boolean
  /** 정기지출 자동 연결을 되돌린 알림: 다시 자동으로 묶지 않음 (0.51.0) */
  noAuto: boolean
}

/** 단축어가 사파리 없이 보낸 문자. drops/{key}/items/{id} */
export interface Drop { id: string; text: string; at: string }
export interface Invite { code: string; hid: string; householdName: string; inviterName: string; memberCount: number; expiresAt: number }

export interface State {
  /** 이 빌드에 Firebase 설정이 있는지 */
  configured: boolean
  /** 로그인 확인 중 */
  loading: boolean
  user: User | null
  /** undefined = 아직 모름, null = 가족 없음 */
  hid: string | null | undefined
  household: Household | null
  entries: Entry[] // 최근 순
  categories: Category[]
  assets: Asset[]
  budgets: Budget[]
  groups: AssetGroup[]
  favorites: Favorite[]
  notes: Note[]
  schedules: Schedule[]
  runs: Run[]
  installments: Installment[]
  parts: Part[]
  /** 확인할 거래 알림 (지금 가족 가계부 것만, 최근 순) */
  inbox: InboxItem[]
  /** 처리 완료 · 제외 (최근 것부터 200건) */
  inboxDone: InboxItem[]
  monthStart: number
  /** 아직 서버에 안 올라간 내역 수 (인터넷 끊김) */
  pending: number
  /** 첫 자료를 받았는지 */
  loaded: boolean
  /** 정기지출 · 회차 기록을 서버에서 한 번 받음 (자동 연결은 그 뒤에만) */
  recurLoaded: boolean
  /** 가족에서 빠졌거나 가족이 없어짐 */
  removed: boolean
  /** 문자 우편함 주소 (undefined = 아직 모름, null = 없음) */
  dropKey: string | null | undefined
  /** 우편함에 들어온 문자 (가린 글 · 단축어의 시각 글). 읽어서 알림에 담고 지움 */
  drops: Drop[]
  error: string
}

const initial: State = {
  configured: false, loading: true, user: null, hid: undefined, household: null, entries: [], categories: [], assets: [], budgets: [],
  groups: [], favorites: [], notes: [], schedules: [], runs: [], installments: [], parts: [], inbox: [], inboxDone: [], monthStart: 1, pending: 0, loaded: false, recurLoaded: false, removed: false, dropKey: undefined, drops: [], error: '',
}

let state: State = initial
const listeners = new Set<() => void>()
export const getState = () => state
export function subscribe(fn: () => void) { listeners.add(fn); return () => { listeners.delete(fn) } }
function set(p: Partial<State>) {
  if ('hid' in p && p.hid !== state.hid) p = { ...p, inbox: inboxOf(p.hid), inboxDone: inboxDoneOf(p.hid) }
  state = { ...state, ...p }
  listeners.forEach(f => f())
}

let app: FirebaseApp | null = null
let auth: Auth | null = null
let db: Firestore | null = null
let unsubs: Unsubscribe[] = []
let inboxUnsub: Unsubscribe | null = null
let dropUnsub: Unsubscribe | null = null
let inboxAll: InboxItem[] = []

const env = import.meta.env
const emulator = env.VITE_USE_EMULATOR === '1'

export function start() {
  const cfg = {
    apiKey: env.VITE_FIREBASE_API_KEY as string | undefined,
    authDomain: (env.VITE_FIREBASE_AUTH_DOMAIN as string | undefined) || location.host,
    projectId: env.VITE_FIREBASE_PROJECT_ID as string | undefined,
    appId: env.VITE_FIREBASE_APP_ID as string | undefined,
  }
  if (!cfg.apiKey || !cfg.projectId) { set({ configured: false, loading: false }); return }
  app = initializeApp(cfg)
  auth = initializeAuth(app, { persistence: [indexedDBLocalPersistence, browserLocalPersistence], popupRedirectResolver: browserPopupRedirectResolver })
  // 홈 화면 앱과 브라우저 탭을 같이 열어도 저장소를 나눠 씀. 연결이 막히는 망에서는 스트리밍 대신 롱 폴링으로 자동 전환
  db = initializeFirestore(app, { localCache: persistentLocalCache({ tabManager: persistentMultipleTabManager() }), experimentalAutoDetectLongPolling: true })
  if (emulator) {
    connectAuthEmulator(auth, `http://${location.hostname}:9099`, { disableWarnings: true })
    connectFirestoreEmulator(db, location.hostname, 8085)
    ;(window as unknown as Record<string, unknown>).__state = () => state
    ;(window as unknown as Record<string, unknown>).__signInForTest = (uid: string, name: string) =>
      signInWithCredential(auth!, GoogleAuthProvider.credential(JSON.stringify({ sub: uid, email: `${uid}@example.com`, name, email_verified: true })))
  }
  set({ configured: true })
  getRedirectResult(auth).catch(e => set({ error: loginError(e) }))
  onAuthStateChanged(auth, u => {
    stopListening()
    inboxUnsub?.(); inboxUnsub = null; inboxAll = []
    dropUnsub?.(); dropUnsub = null
    if (!u) { set({ ...initial, configured: true, loading: false }); return }
    set({ loading: false, user: { uid: u.uid, name: u.displayName ?? '', email: u.email ?? '' }, hid: undefined, error: '' })
    findFamily(u.uid)
    listenInbox(u.uid)
    loadDropKey(u.uid)
  })
}

function loginError(e: unknown): string {
  const code = (e as { code?: string })?.code ?? ''
  if (code.includes('network')) return '인터넷 연결을 확인해 주세요'
  if (code.includes('unauthorized-domain')) return '이 주소에서는 로그인할 수 없어요 (Firebase 콘솔에서 승인된 도메인에 추가 필요)'
  return '로그인하지 못했어요. 다시 해 주세요'
}

export function signIn() {
  if (!auth) return
  signInWithRedirect(auth, new GoogleAuthProvider()).catch(e => set({ error: loginError(e) }))
}

export async function signOut() {
  stopListening()
  clearOriginals()
  inboxUnsub?.(); inboxUnsub = null
  if (auth) await fbSignOut(auth)
}

const metaRef = (uid: string) => doc(db!, 'users', uid, 'meta', 'chagok')
const houseRef = (hid: string) => doc(db!, 'households', hid)

/** users/{uid}/meta/chagok 에서 가족 id 찾기 (없으면 초대 코드 화면) */
async function findFamily(uid: string) {
  try {
    const m = await getDoc(metaRef(uid))
    const hid = m.exists() ? (m.get('householdId') as string | undefined) ?? null : null
    if (state.user?.uid !== uid) return
    set({ hid })
    if (hid) listen(hid)
  } catch {
    // 인터넷이 없고 기기에 저장된 것도 없을 때
    set({ hid: undefined, error: '인터넷 연결을 확인해 주세요' })
  }
}

function stopListening() { unsubs.forEach(u => u()); unsubs = [] }

function listen(hid: string) {
  stopListening()
  // 내역 · 분류 · 자산을 다 받아야 '받음' (처음 열 때 빈 캐시만 보고 판단하지 않게)
  const got = new Set<string>()
  const recurGot = new Set<string>()
  // 정기지출 · 회차 기록을 한 번이라도 받았는지 (캐시여도 됨: 메타데이터만 바뀌면 다시 안 불려서. 합칠 때 쓰는 문서 id 가 정해져 있어 두 번 합쳐도 겹치지 않음)
  const recurReady = (what: string) => { recurGot.add(what); return recurGot.size === 2 }
  const ready = (what: string, q: { empty: boolean; metadata: { fromCache: boolean } }) => {
    if (!q.metadata.fromCache || !q.empty) got.add(what)
    return got.size === 3
  }
  const fail = (e: unknown) => {
    if ((e as { code?: string })?.code === 'permission-denied') { stopListening(); set({ hid: null, household: null, removed: true, entries: [] }) }
  }
  unsubs.push(onSnapshot(houseRef(hid), s => {
    if (!s.exists()) { fail({ code: 'permission-denied' }); return }
    const raw = (s.get('members') ?? {}) as Record<string, Record<string, unknown>>
    const members: Member[] = Object.entries(raw).map(([uid, v]) => ({
      uid, name: (v.name as string) ?? '', role: (v.role as string) ?? 'member',
      joinedAt: (v.joinedAt as { toMillis?: () => number })?.toMillis?.() ?? 0,
    })).sort((a, b) => (a.role === 'owner' ? -1 : b.role === 'owner' ? 1 : a.joinedAt - b.joinedAt))
    if (state.user && !members.some(m => m.uid === state.user!.uid)) { fail({ code: 'permission-denied' }); return }
    set({ household: { id: hid, name: (s.get('name') as string) ?? '', ownerUid: (s.get('ownerUid') as string) ?? '', members } })
  }, fail))
  unsubs.push(onSnapshot(collection(db!, 'households', hid, 'entries'), { includeMetadataChanges: true }, q => {
    const list: Entry[] = []
    let pending = 0
    q.forEach(d => {
      if (d.metadata.hasPendingWrites) pending++
      const data = d.data()
      if (data.deleted === true) return
      list.push(entryFromDoc(d.id, data))
    })
    list.sort((a, b) => (a.date === b.date ? b.createdAt - a.createdAt : a.date < b.date ? 1 : -1))
    set({ entries: list, pending, loaded: ready('entries', q) })
  }, fail))
  unsubs.push(onSnapshot(collection(db!, 'households', hid, 'categories'), { includeMetadataChanges: true }, q => {
    const list: Category[] = []
    q.forEach(d => { if (d.get('deleted') !== true) list.push(categoryFromDoc(d.id, d.data())) })
    list.sort((a, b) => a.position - b.position || a.name.localeCompare(b.name))
    set({ categories: list, loaded: ready('categories', q) })
  }, fail))
  unsubs.push(onSnapshot(collection(db!, 'households', hid, 'assets'), { includeMetadataChanges: true }, q => {
    const list: Asset[] = []
    q.forEach(d => { if (d.get('deleted') !== true) list.push(assetFromDoc(d.id, d.data())) })
    list.sort((a, b) => a.position - b.position)
    set({ assets: list, loaded: ready('assets', q) })
  }, fail))
  unsubs.push(onSnapshot(collection(db!, 'households', hid, 'budgets'), q => {
    const list: Budget[] = []
    q.forEach(d => { if (d.get('deleted') !== true) list.push({ month: d.get('month') ?? '', category: d.get('category') ?? '', amount: d.get('amount') ?? 0 }) })
    set({ budgets: list })
  }, fail))
  unsubs.push(onSnapshot(collection(db!, 'households', hid, 'asset_groups'), q => {
    const list: AssetGroup[] = []
    q.forEach(d => { if (d.get('deleted') !== true) list.push(groupFromDoc(d.id, d.data())) })
    list.sort((a, b) => a.position - b.position)
    set({ groups: list })
  }, fail))
  unsubs.push(onSnapshot(collection(db!, 'households', hid, 'favorites'), q => {
    const list: Favorite[] = []
    q.forEach(d => { if (d.get('deleted') !== true) list.push(favoriteFromDoc(d.id, d.data())) })
    list.sort((a, b) => a.position - b.position)
    set({ favorites: list })
  }, fail))
  unsubs.push(onSnapshot(collection(db!, 'households', hid, 'notes'), q => {
    const list: Note[] = []
    q.forEach(d => { if (d.get('deleted') !== true) list.push(noteFromDoc(d.id, d.data())) })
    set({ notes: list })
  }, fail))
  unsubs.push(onSnapshot(collection(db!, 'households', hid, 'schedules'), q => {
    const list: Schedule[] = []
    const today = todaySeoul()
    q.forEach(d => { if (d.get('deleted') !== true) list.push(scheduleFromDoc(d.id, d.data(), today)) })
    list.sort((a, b) => a.position - b.position || (a.id < b.id ? -1 : 1))
    set({ schedules: list, recurLoaded: recurReady('schedules') })
  }, fail))
  unsubs.push(onSnapshot(collection(db!, 'households', hid, 'schedule_runs'), q => {
    const list: Run[] = []
    q.forEach(d => { if (d.get('deleted') !== true) list.push(runFromDoc(d.id, d.data())) })
    set({ runs: list, recurLoaded: recurReady('runs') })
  }, fail))
  unsubs.push(onSnapshot(collection(db!, 'households', hid, 'installments'), q => {
    const list: Installment[] = []
    q.forEach(d => { if (d.get('deleted') !== true && d.get('startDate')) list.push(installmentFromDoc(d.id, d.data())) })
    list.sort((a, b) => (a.startDate < b.startDate ? -1 : a.startDate > b.startDate ? 1 : 0))
    set({ installments: list })
  }, fail))
  unsubs.push(onSnapshot(collection(db!, 'households', hid, 'installment_parts'), q => {
    const list: Part[] = []
    q.forEach(d => { if (d.get('deleted') !== true) list.push(partFromDoc(d.id, d.data())) })
    set({ parts: list })
  }, fail))
  unsubs.push(onSnapshot(doc(db!, 'households', hid, 'config', 'ledger'), d => {
    const ms = d.get('monthStart')
    if (typeof ms === 'number' && ms >= 1 && ms <= 31) set({ monthStart: ms })
    // 한 주 시작도 가족이 같이 씀 (안드로이드 FamilySync config/ledger)
    const ws = d.get('weekStart')
    if (typeof ws === 'number' && ws >= 0 && ws <= 6 && ws !== getPrefs().weekStart) setPrefs({ weekStart: ws })
  }, fail))
}

// ───── 확인할 거래 알림: 단축어(사파리)에서 담고, 홈 화면 앱에서 확인. 둘은 기기 저장소를 나눠 쓰지 않아 서버를 거침 ─────

const inboxCol = (uid: string) => collection(db!, 'users', uid, 'inbox')
const inboxMine = (hid: string | null | undefined) => inboxAll.filter(x => !x.hid || x.hid === hid)
const inboxOf = (hid: string | null | undefined) => inboxMine(hid).filter(x => x.status === 'pending')
const inboxDoneOf = (hid: string | null | undefined) => inboxMine(hid).filter(x => x.status !== 'pending').sort((a, b) => b.handledAt - a.handledAt).slice(0, 200)
/** 처리한 지 90일 지난 알림은 지움 */
const INBOX_KEEP = 90 * 86400000

function listenInbox(uid: string) {
  inboxUnsub = onSnapshot(inboxCol(uid), q => {
    const list: InboxItem[] = []
    q.forEach(d => {
      const v = d.data()
      list.push({
        id: d.id, kind: String(v.kind ?? 'unknown'), amount: Number(v.amount ?? 0), party: String(v.party ?? ''), date: String(v.date ?? ''),
        time: String(v.time ?? ''), dateFromText: v.dateFromText === true, account: String(v.account ?? ''), salary: v.salary === true,
        receivedAt: Number(v.receivedAt ?? 0), hid: String(v.hid ?? ''),
        status: v.status === 'saved' || v.status === 'ignored' ? v.status : 'pending', entryId: String(v.entryId ?? ''), handledAt: Number(v.handledAt ?? 0),
        merged: v.merged === true, cancelApplied: v.cancelApplied === true, noAuto: v.noAuto === true,
      })
    })
    list.sort((a, b) => b.receivedAt - a.receivedAt)
    const old = list.filter(x => x.status !== 'pending' && x.handledAt > 0 && Date.now() - x.handledAt > INBOX_KEEP)
    old.forEach(x => deleteDoc(doc(inboxCol(uid), x.id)).catch(() => {}))
    inboxAll = list.filter(x => !old.includes(x))
    set({ inbox: inboxOf(state.hid), inboxDone: inboxDoneOf(state.hid) })
  }, () => { /* 못 받아도 가계부는 그대로 */ })
}

/** 같은 문자를 두 번 받았는지 (단축어가 두 번 돈 경우) */
const sameItem = (a: InboxValues, b: InboxItem) =>
  a.kind === b.kind && a.amount === b.amount && a.party === b.party && a.date === b.date && a.time === b.time

/** 담기. 서버에 올라가면 'saved', 이미 있으면 'same', 인터넷이 없어 기기에만 있으면 'later' */
type InboxValues = Omit<InboxItem, 'id' | 'receivedAt' | 'hid' | 'status' | 'entryId' | 'handledAt' | 'merged' | 'cancelApplied' | 'noAuto'>
export async function addInbox(v: InboxValues, original = ''): Promise<'saved' | 'same' | 'later'> {
  // 이미 저장 · 제외한 같은 문자도 다시 담지 않음
  if (inboxMine(state.hid).some(x => sameItem(v, x))) return 'same'
  const ref = doc(inboxCol(state.user!.uid))
  keepOriginal(ref.id, original) // 원문은 이 기기에만 (0.63.0)
  const p = setDoc(ref, { ...v, receivedAt: Date.now(), hid: state.hid ?? '', status: 'pending' })
  try { await withTimeout(p, 8000); return 'saved' } catch { return 'later' }
}

// ───── 문자 우편함 (0.40.0): 단축어가 사파리 없이 '쓰기만' 하는 주소. 앱이 읽어 알림에 담고 바로 지움 ─────

const dropMeta = (uid: string) => doc(db!, 'users', uid, 'meta', 'drop')

async function loadDropKey(uid: string) {
  try {
    const d = await getDoc(dropMeta(uid))
    const k = d.get('key')
    if (state.user?.uid !== uid) return
    if (typeof k === 'string' && /^[A-Za-z0-9_-]{32}$/.test(k)) { set({ dropKey: k }); listenDrops(k) } else set({ dropKey: null })
  } catch { if (state.user?.uid === uid) set({ dropKey: null }) }
}

function listenDrops(key: string) {
  dropUnsub?.()
  dropUnsub = onSnapshot(collection(db!, 'drops', key, 'items'), q => {
    const list: Drop[] = []
    q.forEach(d => { if (!d.metadata.hasPendingWrites) list.push({ id: d.id, text: String(d.get('text') ?? ''), at: String(d.get('at') ?? '') }) })
    set({ drops: list })
  }, () => { /* 주소가 바뀌었거나 아직 규칙이 없으면 조용히 */ })
}

const randomKey = () => {
  const b = new Uint8Array(24); crypto.getRandomValues(b)
  return btoa(String.fromCharCode(...b)).replace(/\+/g, '-').replace(/\//g, '_') // 32자
}

/** 새 주소 만들기 (있으면 바꾸기: 남은 문자를 먼저 읽게 두고, 예전 주소는 막음) */
export async function makeDropKey(): Promise<string | null> {
  const uid = state.user?.uid
  if (!uid) return null
  const old = state.dropKey
  const key = randomKey()
  try {
    await withTimeout(setDoc(doc(db!, 'dropKeys', key), { uid, createdAt: Date.now() }), 8000)
    await withTimeout(setDoc(dropMeta(uid), { key }), 8000)
  } catch { set({ error: '주소를 만들지 못했어요. 인터넷을 확인해 주세요.' }); return null }
  if (old && old !== key) deleteDoc(doc(db!, 'dropKeys', old)).catch(() => {})
  set({ dropKey: key, drops: [] })
  listenDrops(key)
  return key
}

/** 단축어 '내용 가져오기'에 넣을 주소 (로그인 없이 쓰기만) */
export function dropUrl(key: string) {
  const pid = env.VITE_FIREBASE_PROJECT_ID as string
  const base = emulator ? `http://${location.hostname}:8085` : 'https://firestore.googleapis.com'
  return `${base}/v1/projects/${pid}/databases/(default)/documents/drops/${key}/items`
}

/** 읽어서 알림에 담은 문자 지우기 */
/**
 * 같은 글이 또 오면 한 번만 (0.42.0): 카톡을 닫을 때마다 단축어가 같은 클립보드를 다시 보내도, 저장한 뒤 알림에 또 뜨지 않게.
 * 이 기기에 글의 짧은 지문(해시)만 7일 둠. 원문은 두지 않음.
 */
const SEEN = 'chagok.dropSeen'
export function firstTimeDrop(text: string, now = Date.now()): boolean {
  let h = 0x811c9dc5
  for (let i = 0; i < text.length; i++) { h ^= text.charCodeAt(i); h = Math.imul(h, 0x01000193) >>> 0 }
  const id = h.toString(36)
  let seen: [string, number][] = []
  try { seen = (JSON.parse(localStorage.getItem(SEEN) ?? '[]') as [string, number][]).filter(([, t]) => now - t < 7 * 86400000) } catch { /* 처음이거나 못 읽으면 빈 목록 */ }
  const fresh = !seen.some(([k]) => k === id)
  if (fresh) seen = [...seen, [id, now] as [string, number]].slice(-300)
  try { localStorage.setItem(SEEN, JSON.stringify(seen)) } catch { /* 못 적어도 이번엔 담음 */ }
  return fresh
}

export function removeDrop(id: string) {
  const key = state.dropKey
  if (!key) return
  set({ drops: state.drops.filter(d => d.id !== id) })
  deleteDoc(doc(db!, 'drops', key, 'items', id)).catch(() => {})
}

function markInbox(id: string, v: Partial<Pick<InboxItem, 'status' | 'entryId' | 'handledAt' | 'merged' | 'cancelApplied' | 'noAuto'>>) {
  // 화면은 바로 바꾸고(서버 응답을 기다리지 않음), 서버에는 고친 칸만
  inboxAll = inboxAll.map(x => (x.id === id ? { ...x, ...v } : x))
  set({ inbox: inboxOf(state.hid), inboxDone: inboxDoneOf(state.hid) })
  setDoc(doc(inboxCol(state.user!.uid), id), v, { merge: true }).catch(() => set({ error: '알림 상태를 바꾸지 못했어요' }))
}
/** 저장함: 만든(또는 연결한) 내역 id 와 함께 '처리 완료'로 */
export const savedInbox = (id: string, entryId: string, extra: { merged?: boolean; cancelApplied?: boolean } = {}) =>
  markInbox(id, { status: 'saved', entryId, handledAt: Date.now(), merged: extra.merged ?? false, cancelApplied: extra.cancelApplied ?? false })
export const ignoreInbox = (id: string) => markInbox(id, { status: 'ignored', entryId: '', handledAt: Date.now() })
/** 되돌리기: 다시 확인 대기로 */
export const restoreInbox = (it: InboxItem) => markInbox(it.id, { status: 'pending', entryId: '', handledAt: 0, merged: false, cancelApplied: false, ...(it.merged ? { noAuto: true } : {}) })
/**
 * 저장 취소: 그 알림으로 만든 내역을 지우고 확인 대기로. 취소 반영은 되돌리지 않음.
 * 정기지출과 합친 것(0.51.0): 내역을 지우고 그 회차는 지난 날이면 확인 대기, 앞날이면 기록을 지움
 */
export function unsaveInbox(it: InboxItem): boolean {
  if (it.kind === 'cancel' || it.cancelApplied || !it.entryId) return false
  // 0.53.0: 정기지출 회차에 연결된 내역이면(합친 것 · 나중에 연결된 것 모두) 회차도 되돌림. 안드로이드 unsaveInbox 와 같음
  const linked = state.runs.filter(x => x.state === 'done' && x.entry === it.entryId)
  if (it.merged || linked.length) {
    const today = todaySeoul()
    const ws: Write[] = [gone('entries', it.entryId)]
    for (const r of linked) {
      ws.push(r.date > today ? gone('schedule_runs', runId(r.schedule, r.date)) : put('schedule_runs', runId(r.schedule, r.date), { schedule: r.schedule, date: r.date, state: 'pending', entry: '', deleted: false }))
    }
    commit(ws, '되돌리지 못했어요')
  } else if (state.entries.some(e => e.id === it.entryId)) deleteEntry(it.entryId)
  restoreInbox(linked.length ? { ...it, merged: true } : it)
  return true
}
/** 처리 내역 비우기 (확인 대기와 가계부 내역은 그대로) */
export function clearInboxHistory() {
  const uid = state.user!.uid
  const done = inboxDoneOf(state.hid)
  inboxAll = inboxAll.filter(x => !done.includes(x))
  set({ inboxDone: [] })
  for (let i = 0; i < done.length; i += 400) {
    const b = writeBatch(db!)
    done.slice(i, i + 400).forEach(x => b.delete(doc(inboxCol(uid), x.id)))
    b.commit().catch(() => set({ error: '처리 내역을 비우지 못했어요' }))
  }
}

// ───── 초대 코드로 들어가기 (안드로이드 FirebaseRemote.join 과 같은 쓰기) ─────

const CODE_CHARS = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'
/** 입력한 코드 → 대문자 8자리 (헷갈리는 글자 O→0 아님: 0·O·1·I 는 코드에 없음) */
export function normalizeCode(raw: string): string {
  return raw.toUpperCase().split('').filter(ch => CODE_CHARS.includes(ch)).join('').slice(0, 8)
}

/** 서버 응답이 없으면 기다리지 않고 실패 (코드는 'timeout') */
function withTimeout<T>(p: Promise<T>, ms: number): Promise<T> {
  return new Promise<T>((resolve, reject) => {
    const t = setTimeout(() => reject(Object.assign(new Error('timeout'), { code: 'timeout' })), ms)
    p.then(v => { clearTimeout(t); resolve(v) }, e => { clearTimeout(t); reject(e) })
  })
}

/** 실패 까닭 → 사람이 읽는 말 + 원래 코드 (캡처로 원인을 알 수 있게) */
export function reason(e: unknown): string {
  const code = String((e as { code?: string })?.code ?? 'unknown').replace(/^firestore\//, '')
  const text = code === 'permission-denied' ? '권한이 없어요'
    : code === 'timeout' || code === 'unavailable' || code === 'deadline-exceeded' ? '서버에 연결하지 못했어요. 인터넷 연결을 확인해 주세요'
    : code === 'failed-precondition' ? '브라우저 저장소를 쓰지 못했어요. 다른 탭의 moa.를 닫고 다시 열어 주세요'
    : '문제가 생겼어요'
  return `${text} (${code})`
}

export async function findInvite(code: string): Promise<Invite | null> {
  const d = await withTimeout(getDocFromServer(doc(db!, 'invites', code)), 15000)
  if (!d.exists()) return null
  return {
    code, hid: d.get('hid') ?? '', householdName: d.get('householdName') ?? '', inviterName: d.get('inviterName') ?? '',
    memberCount: d.get('memberCount') ?? 0, expiresAt: d.get('expiresAt')?.toMillis?.() ?? 0,
  }
}

export async function join(inv: Invite, myName: string) {
  const u = state.user!
  await withTimeout(updateDoc(houseRef(inv.hid), {
    [`members.${u.uid}`]: { name: myName.trim().slice(0, 20), role: 'member', joinedAt: serverTimestamp(), invite: inv.code },
    updatedAt: serverTimestamp(),
  }), 20000)
  await withTimeout(setDoc(metaRef(u.uid), { householdId: inv.hid, updatedAt: serverTimestamp() }), 20000)
  set({ hid: inv.hid, removed: false, loaded: false, recurLoaded: false })
  listen(inv.hid)
}

/** 나가기 (구성원). 관리자는 안드로이드 차곡에서 가족을 관리 */
export async function leave() {
  const u = state.user!, hid = state.hid!
  await updateDoc(houseRef(hid), { [`members.${u.uid}`]: deleteField(), updatedAt: serverTimestamp() })
  await deleteDoc(metaRef(u.uid)).catch(() => {})
  stopListening()
  set({ hid: null, household: null, entries: [], loaded: false, recurLoaded: false })
}

// ───── 관리자: 초대 코드 · 내보내기 · 가족 삭제 (안드로이드 Family.makeInvite · removeMember · deleteFamily 와 같은 문서) ─────
const INVITE_MS = 24 * 3600_000
const INVITE_KEY = 'chagok.invite'
export interface MyInvite { code: string; hid: string; expiresAt: number }
export function myInvite(): MyInvite | null {
  try { const v = JSON.parse(localStorage.getItem(INVITE_KEY) ?? 'null') as MyInvite | null; return v && v.hid === state.hid && v.expiresAt > Date.now() ? v : null } catch { return null }
}
const keepInvite = (v: MyInvite | null) => { try { if (v) localStorage.setItem(INVITE_KEY, JSON.stringify(v)); else localStorage.removeItem(INVITE_KEY) } catch { /* */ } }
export const showCode = (c: string) => (c.length === 8 ? `${c.slice(0, 4)}-${c.slice(4)}` : c)

export async function makeInvite(): Promise<MyInvite> {
  const u = state.user!, h = state.household!
  const old = myInvite()
  if (old) await deleteDoc(doc(db!, 'invites', old.code)).catch(() => {})
  const me = h.members.find(m => m.uid === u.uid)?.name || u.name
  let last: unknown = null
  for (let i = 0; i < 5; i++) {
    const r = crypto.getRandomValues(new Uint32Array(8))
    const code = [...r].map(x => CODE_CHARS[x % CODE_CHARS.length]).join('')
    const exp = Date.now() + INVITE_MS
    try {
      // 같은 코드가 이미 있으면 규칙이 덮어쓰기를 막음 → 다른 코드로 다시
      await withTimeout(setDoc(doc(db!, 'invites', code), { hid: h.id, createdBy: u.uid, expiresAt: Timestamp.fromMillis(exp), householdName: h.name, inviterName: me, memberCount: h.members.length }), 15000)
      const v = { code, hid: h.id, expiresAt: exp }
      keepInvite(v)
      return v
    } catch (e) { last = e }
  }
  throw last ?? new Error('invite')
}
export async function deleteInvite() {
  const v = myInvite()
  if (v) await deleteDoc(doc(db!, 'invites', v.code)).catch(() => {})
  keepInvite(null)
}
export async function removeMember(uid: string) {
  await updateDoc(houseRef(state.hid!), { [`members.${uid}`]: deleteField(), updatedAt: serverTimestamp() })
}
const FAMILY_COLLECTIONS = ['entries', 'categories', 'assets', 'asset_groups', 'budgets', 'favorites', 'notes', 'schedules', 'schedule_runs', 'installments', 'installment_parts', 'config']
/** 가족 가계부 삭제 (관리자): 모두의 연결이 끊기고, 휴대폰 moa. 에 있는 자료는 각자 남음 */
export async function deleteFamily() {
  const u = state.user!, hid = state.hid!
  await deleteInvite()
  for (const c of FAMILY_COLLECTIONS) {
    for (;;) {
      const q = await getDocs(query(collection(db!, 'households', hid, c), limit(400)))
      if (q.empty) break
      const b = writeBatch(db!)
      q.docs.forEach(d => b.delete(d.ref))
      await b.commit()
    }
  }
  await deleteDoc(houseRef(hid))
  await deleteDoc(metaRef(u.uid)).catch(() => {})
  stopListening()
  set({ hid: null, household: null, entries: [], loaded: false, recurLoaded: false })
}

/** 이름 바꾸기 (안드로이드 Family.rename): 내 이름은 누구나, 가족 이름은 관리자만. 실패하면 까닭 */
export async function rename(familyName: string | null, myName: string): Promise<string | null> {
  const u = state.user!, h = state.household!
  const mine = myName.trim().slice(0, 20), fam = familyName?.trim().slice(0, 20) ?? null
  if (!mine || fam === '') return '이름을 입력해주세요'
  const me = h.members.find(m => m.uid === u.uid)
  const p: Record<string, unknown> = {}
  if (fam !== null && h.ownerUid === u.uid && fam !== h.name) p.name = fam
  if (mine !== me?.name) p[`members.${u.uid}.name`] = mine
  if (!Object.keys(p).length) return null
  try { await updateDoc(houseRef(h.id), { ...p, updatedAt: serverTimestamp() }); return null } catch (e) { return reason(e) }
}

/** 지금 가족 가계부에서 자산이 누구 것인지 */
export const ownershipOf = (st: State) => new Ownership(st.user?.uid ?? '', new Map((st.household?.members ?? []).map(m => [m.uid, m.name])))

// ───── 내역 쓰기: 인터넷이 없어도 바로 화면에 반영되고, 연결되면 올라감 ─────

/** 새 내역이면 id 를 만들어 저장. 저장한 id 를 돌려줌 */
export function saveEntry(e: Entry): string {
  const me = state.user!.uid
  const id = e.id || newUid()
  const full: Entry = { ...e, id, createdAt: e.createdAt || Date.now(), createdBy: e.createdBy || me }
  setDoc(doc(db!, 'households', state.hid!, 'entries', id), { ...entryToDoc(full, me), updatedAt: serverTimestamp(), updatedBy: me })
    .catch(() => set({ error: '저장이 거절됐어요. 가족에서 빠졌는지 확인해 주세요' }))
  return id
}

export function deleteEntry(id: string) {
  const me = state.user!.uid
  setDoc(doc(db!, 'households', state.hid!, 'entries', id), { deleted: true, updatedAt: serverTimestamp(), updatedBy: me }, { merge: true })
    .catch(() => set({ error: '지우지 못했어요' }))
}

export function clearError() { set({ error: '' }) }

// ───── 즐겨찾기 · 월 메모 (안드로이드 FavoriteTable · NoteTable 과 같은 문서) ─────

/** 같은 내용이 이미 있으면 false */
export function saveFavorite(f: Omit<Favorite, 'id' | 'position'>): boolean {
  const same = state.favorites.some(x => x.kind === f.kind && x.amount === f.amount && x.category === f.category && x.account === f.account
    && x.toAccount === f.toAccount && x.note === f.note && x.counterparty === f.counterparty)
  if (same) return false
  const me = state.user!.uid
  const position = state.favorites.reduce((a, x) => Math.max(a, x.position), 0) + 1
  setDoc(doc(db!, 'households', state.hid!, 'favorites', newUid()), { ...favoriteToDoc({ ...f, id: '', position }), updatedAt: serverTimestamp(), updatedBy: me })
    .catch(() => set({ error: '즐겨찾기를 저장하지 못했어요' }))
  return true
}

export function saveNote(month: string, id: string, body: string) {
  const me = state.user!.uid
  setDoc(doc(db!, 'households', state.hid!, 'notes', id || newUid()), { month, body: body.trim(), deleted: false, updatedAt: serverTimestamp(), updatedBy: me })
    .catch(() => set({ error: '메모를 저장하지 못했어요' }))
}

export function deleteNote(id: string) {
  const me = state.user!.uid
  setDoc(doc(db!, 'households', state.hid!, 'notes', id), { deleted: true, updatedAt: serverTimestamp(), updatedBy: me }, { merge: true })
    .catch(() => set({ error: '메모를 삭제하지 못했어요' }))
}

// ───── 여러 문서를 한 번에 (분류 이름 바꾸기 · 자산 옮기기 등). 인터넷이 없어도 화면에 바로, 연결되면 올라감 ─────

type Doc = Record<string, unknown>
interface Write { col: string; id: string; data: Doc; merge?: boolean }

function put(col: string, id: string, data: Doc): Write { return { col, id, data } }
function patch(col: string, id: string, data: Doc): Write { return { col, id, data, merge: true } }
function gone(col: string, id: string): Write { return { col, id, data: { deleted: true }, merge: true } }

/** 한 묶음 최대 450개씩 나눠 씀 (Firestore 는 500개까지) */
function commit(ws: Write[], failText: string) {
  const me = state.user!.uid, hid = state.hid!
  for (let i = 0; i < ws.length; i += 450) {
    const b = writeBatch(db!)
    for (const w of ws.slice(i, i + 450)) {
      const ref = doc(db!, 'households', hid, w.col, w.id)
      const data = { ...w.data, updatedAt: serverTimestamp(), updatedBy: me }
      if (w.merge) b.set(ref, data, { merge: true }); else b.set(ref, data)
    }
    b.commit().catch(() => set({ error: failText }))
  }
}

const entryWrite = (e: Entry): Write => {
  const me = state.user!.uid
  return put('entries', e.id, entryToDoc({ ...e, createdAt: e.createdAt || Date.now(), createdBy: e.createdBy || me }, me))
}

/** 한 달 시작일 · 한 주 시작 (가족 모두 같이: households/{hid}/config/ledger, 안드로이드와 같은 칸) */
export function saveLedgerConfig(c: { monthStart?: number; weekStart?: number }) {
  const monthStart = c.monthStart ?? state.monthStart, weekStart = c.weekStart ?? getPrefs().weekStart
  if (c.weekStart !== undefined) setPrefs({ weekStart })
  if (c.monthStart !== undefined) set({ monthStart })
  commit([patch('config', 'ledger', { monthStart, weekStart, deleted: false })], '설정을 올리지 못했어요')
}

// ───── 예산 (BudgetTable: {달}_{분류 UTF-8 16진수 대문자}) ─────

export function hexOf(s: string): string {
  return [...new TextEncoder().encode(s)].map(b => b.toString(16).toUpperCase().padStart(2, '0')).join('')
}
export const budgetId = (month: string, category: string) => `${month}_${hexOf(category)}`

export function saveBudget(month: string, category: string, amount: number) {
  if (amount <= 0) { deleteBudget(month, category); return }
  commit([put('budgets', budgetId(month, category), { month, category, amount, deleted: false })], '예산을 저장하지 못했어요')
}
export function deleteBudget(month: string, category: string) { commit([gone('budgets', budgetId(month, category))], '예산을 지우지 못했어요') }

/** 지난달 예산을 이 달로 (이 달 예산은 지난달 것으로 바뀜) */
export function copyBudgets(from: string, to: string) {
  const src = state.budgets.filter(b => b.month === from)
  if (!src.length) return
  const ws = state.budgets.filter(b => b.month === to && !src.some(x => x.category === b.category)).map(b => gone('budgets', budgetId(to, b.category)))
  for (const b of src) ws.push(put('budgets', budgetId(to, b.category), { month: to, category: b.category, amount: b.amount, deleted: false }))
  commit(ws, '예산을 옮기지 못했어요')
}

// ───── 정기 일정 · 할부 ─────

/**
 * 저장. 새 일정이면 안드로이드(saveSchedule → RecurRunner)처럼 시작일부터 오늘까지 돌아온 날을 바로 처리:
 * 자동 입력은 내역 + 기록, 확인하고 입력은 '확인 대기' 기록. 내역 id 는 sch_{일정}_{날짜} 라 다른 폰이 같은 날을 넣어도 한 건.
 */
export function saveSchedule(s: Schedule, isNew: boolean) {
  const today = todaySeoul()
  const id = s.id || newUid()
  const position = isNew ? state.schedules.reduce((a, x) => Math.max(a, x.position), 0) + 1 : s.position
  const full: Schedule = { ...s, id, position }
  const ws: Write[] = [put('schedules', id, scheduleToDoc(full, today))]
  if (isNew && full.enabled) {
    for (const d of Recur.between(full.startDate, full.freq, full.anchor, full.startDate, today)) {
      if (full.mode === Mode.AUTO) {
        const e = Recur.entryOf(full, d)
        if (!state.entries.some(x => x.id === e.id)) ws.push(entryWrite(e))
        ws.push(put('schedule_runs', runId(id, d), { schedule: id, date: d, state: 'done', entry: e.id, deleted: false }))
      } else ws.push(put('schedule_runs', runId(id, d), { schedule: id, date: d, state: 'pending', entry: '', deleted: false }))
    }
  }
  commit(ws, '정기 일정을 저장하지 못했어요')
}

/** 삭제: 일정과 그 기록만 (이미 들어간 내역은 그대로) */
export function deleteSchedule(s: Schedule) {
  commit([gone('schedules', s.id), ...state.runs.filter(r => r.schedule === s.id).map(r => gone('schedule_runs', runId(r.schedule, r.date)))], '정기 일정을 지우지 못했어요')
}

/** 확인하고 입력: 고친 금액으로 내역을 넣고 그날 기록을 '입력됨'으로 */
export function confirmRun(s: Schedule, date: string, e: Entry) {
  const entry = { ...e, id: e.id || Recur.scheduleEntryUid(s.id, date) }
  commit([entryWrite(entry), put('schedule_runs', runId(s.id, date), { schedule: s.id, date, state: 'done', entry: entry.id, deleted: false })], '저장하지 못했어요')
  return entry.id
}
/**
 * 문자를 정기지출과 합치기 (0.40.0): 내역(고치거나 새로) + 그날 기록을 한 묶음으로. 알림은 처리 완료로.
 * 0.51.0: 문자에 찍힌 이름을 정기지출 거래처로 기억(비어 있을 때만) → 다음 달부터 이름으로 바로 찾음
 */
export function mergeRecurring(m: RecurMatch, sms: Entry, inboxId: string, party = '') {
  const { entry, run } = mergedEntry(m, sms)
  const ws: Write[] = [entryWrite(entry)]
  if (run) ws.push(put('schedule_runs', runId(run.schedule, run.date), { ...run, deleted: false }))
  const learned = learnName(m.schedule, party)
  if (learned) ws.push(patch('schedules', m.schedule.id, { counterparty: learned }))
  commit(ws, '정기지출과 합치지 못했어요')
  savedInbox(inboxId, entry.id, { merged: true })
  return entry
}
/**
 * 확실한 건 알아서 연결 (0.51.0, 시안 ①): 확인 대기 알림 중 정기지출과 이름이 맞거나 금액이 똑같고 하루 안인 것을 합침.
 * 되돌린 알림(noAuto) · 몇 분 안에 두 번 온 알림 · 취소 문자는 빼고, 한 회차에는 한 건만. 합친 건수를 돌려줌
 */
export function autoLinkInbox(): RecurMatch[] {
  if (!getPrefs().recurAutoLink) return []
  if (!state.hid || !state.loaded || !state.recurLoaded || !state.user || !state.inbox.length || !state.schedules.length) return []
  const today = todaySeoul()
  const twice = sameInInbox(state.inbox)
  const used = new Set<string>()
  const done: RecurMatch[] = []
  const me = state.user.uid, members = new Set((state.household?.members ?? []).map(m => m.uid))
  const r = { schedules: state.schedules.filter(s => forMe(s, me, members)), runs: state.runs, installments: [], parts: [] }
  for (const it of [...state.inbox].sort((a, b) => a.receivedAt - b.receivedAt)) {
    if (it.noAuto || it.kind === 'cancel' || twice.has(it.id) || it.amount <= 0) continue
    const m = recurMatch(it.kind, it.amount, it.party, it.date, r, state.entries, today)
    if (!m?.auto || used.has(runId(m.schedule.id, m.date))) continue
    used.add(runId(m.schedule.id, m.date))
    mergeRecurring(m, suggestInbox(it, state.entries, state.categories, state.assets).entry, it.id, it.party)
    done.push(m)
  }
  return done
}
/** 회차 창: 고른 알림과 이 회차를 합침 (이름도 기억). 이미 처리된 회차면 false */
export function linkOccurrence(it: InboxItem, s: Schedule, date: string): boolean {
  const m = occurrenceMatch(s, date, state.runs, state.entries, todaySeoul())
  if (!m) return false
  mergeRecurring(m, suggestInbox(it, state.entries, state.categories, state.assets).entry, it.id, it.party)
  return true
}

// ───── 이미 적은 내역 ↔ 정기지출 회차 (0.53.0) ─────

const runWrite = (s: Schedule, date: string, state: Run['state'], entry = '') => put('schedule_runs', runId(s.id, date), { schedule: s.id, date, state, entry, deleted: false })
const noAutoEntry = (id: string) => { const l = getPrefs().noAutoEntries; if (!l.includes(id)) setPrefs({ noAutoEntries: [...l, id].slice(-300) }) }

/** 회차 창에서 고른 내역을 이 회차로 (건너뛴 회차도). 내역 이름을 정기지출 거래처로 기억(비어 있을 때만) */
export function linkEntry(s: Schedule, date: string, e: Entry) {
  const ws = [runWrite(s, date, 'done', e.id)]
  const learned = learnName(s, e.counterparty || e.note)
  if (learned) ws.push(patch('schedules', s.id, { counterparty: learned }))
  commit(ws, '정기지출과 연결하지 못했어요')
}
/** 연결 풀기: 회차는 확인 대기로, 내역은 그대로 두고 다시 알아서 묶지 않음 */
export function unlinkRun(s: Schedule, date: string, entryId: string) {
  if (entryId) noAutoEntry(entryId)
  commit([runWrite(s, date, 'pending')], '연결을 풀지 못했어요')
}
/** 건너뛰기 취소: 지난 날이면 확인 대기, 앞날이면 기록을 지움 */
export function unskipRun(s: Schedule, date: string) {
  commit([date > todaySeoul() ? gone('schedule_runs', runId(s.id, date)) : runWrite(s, date, 'pending')], '건너뛰기를 취소하지 못했어요')
}
/** 확인 전 회차와 이미 적은 내역 중 확실한 것만 알아서 연결 (시안 ①). 되돌리기는 undoEntryLinks */
export function autoLinkEntries(): EntryLink[] {
  if (!getPrefs().recurAutoLink) return []
  if (!state.hid || !state.loaded || !state.recurLoaded || !state.user || !state.schedules.length || !state.entries.length) return []
  const members = new Set((state.household?.members ?? []).map(m => m.uid))
  const links = entryLinks({ schedules: state.schedules, runs: state.runs, installments: state.installments, parts: state.parts }, state.entries, todaySeoul(), members, new Set(getPrefs().noAutoEntries))
  if (links.length) commit(links.map(l => runWrite(l.schedule, l.date, 'done', l.entry.id)), '정기지출과 연결하지 못했어요')
  return links
}
export function undoEntryLinks(links: EntryLink[]) {
  for (const l of links) noAutoEntry(l.entry.id)
  commit(links.map(l => (l.prev ? runWrite(l.schedule, l.date, l.prev.state, l.prev.entry) : gone('schedule_runs', runId(l.schedule.id, l.date)))), '되돌리지 못했어요')
}

export function skipRun(s: Schedule, date: string) {
  commit([put('schedule_runs', runId(s.id, date), { schedule: s.id, date, state: 'skipped', entry: '', deleted: false })], '건너뛰지 못했어요')
}

/**
 * 할부 만들기 (안드로이드 createInstallment). replaceId 가 있으면 그 내역(일시불로 저장했던 것)을 지우고 할부로.
 * 날이 온 회차는 바로 넣고(ins_{할부}_{회차}), 메모 · 시각은 1회차에. 앞으로 회차는 그날 안드로이드 moa.가 넣음
 */
export function createInstallment(e: Entry, months: number, name: string, replaceId?: string) {
  const today = todaySeoul()
  const i: Installment = {
    id: newUid(), name, total: e.amount, months, startDate: e.date, category: e.category, account: e.account,
    note: e.note || e.counterparty, counterparty: e.counterparty, closed: false,
  }
  const ws: Write[] = []
  if (replaceId) ws.push(gone('entries', replaceId))
  ws.push(put('installments', i.id, installmentToDoc(i)))
  for (let n = 1; n <= months; n++) {
    const d = Recur.partDate(i.startDate, n)
    if (d > today) break
    const pe = Recur.partEntry(i, n)
    const full = n === 1 ? { ...pe, memo: e.memo, time: e.time } : pe
    ws.push(entryWrite(full), put('installment_parts', partId(i.id, n), { installment: i.id, number: n, entry: pe.id, date: d, deleted: false }))
  }
  commit(ws, '할부를 저장하지 못했어요')
}

/** 할부로 안 묶인 회차 내역을 할부 하나로 묶음 (0.55.2). 있는 내역은 그대로 회차에 잇고, 내역 없는 지난 회차는 '이미 입력됨'으로 둬서 다시 안 들어가게 함 */
export function bindInstallment(g: LooseInstallment) {
  const today = todaySeoul()
  const i: Installment = { id: newUid(), name: g.name, total: g.total, months: g.months, startDate: g.start, category: g.category, account: g.account, note: g.name, counterparty: g.counterparty, closed: false }
  const ws: Write[] = [put('installments', i.id, installmentToDoc(i))]
  for (let n = 1; n <= g.months; n++) {
    const d = Recur.partDate(g.start, n)
    const hit = g.found.find(x => x.n === n)
    if (hit) ws.push(put('installment_parts', partId(i.id, n), { installment: i.id, number: n, entry: hit.e.id, date: hit.e.date, deleted: false }))
    else if (d <= today) ws.push(put('installment_parts', partId(i.id, n), { installment: i.id, number: n, entry: '', date: d, deleted: false }))
  }
  commit(ws, '할부로 묶지 못했어요')
}

/** 남은 금액 한 번에 정리: 오늘 날짜 내역 하나 + 앞으로 회차 멈춤 */
export function payOffInstallment(i: Installment, remaining: number) {
  const ws: Write[] = []
  if (remaining > 0) ws.push(entryWrite({
    id: newUid(), kind: Kind.EXPENSE, amount: remaining, category: i.category, note: `${i.note || i.name} (남은 금액)`, date: todaySeoul(), account: i.account,
    toAccount: '', counterparty: i.counterparty, fee: 0, memo: '', remark: '', time: '', tags: '', autoDebit: false, createdAt: Date.now(), createdBy: '', updatedBy: '',
  }))
  ws.push(put('installments', i.id, installmentToDoc({ ...i, closed: true })))
  commit(ws, '정리하지 못했어요')
}
export function stopInstallment(i: Installment) { commit([put('installments', i.id, installmentToDoc({ ...i, closed: true }))], '멈추지 못했어요') }
/** 할부와 입력된 회차 내역까지 삭제 */
export function deleteInstallment(i: Installment) {
  const ps = state.parts.filter(p => p.installment === i.id)
  commit([...ps.filter(p => p.entry).map(p => gone('entries', p.entry)), ...ps.map(p => gone('installment_parts', partId(i.id, p.number))), gone('installments', i.id)], '할부를 지우지 못했어요')
}

export function deleteFavorite(f: Favorite) { commit([gone('favorites', f.id)], '즐겨찾기를 지우지 못했어요') }

// ───── 분류 관리 (안드로이드 saveCategory · deleteCategory · reorderCategories) ─────

const inCat = (c: string, name: string) => c === name || c.startsWith(name + SEP)
const kindOf = (income: boolean) => (income ? Kind.INCOME : Kind.EXPENSE)

/** 추가 · 수정. 이름이 바뀌면 하위 분류 · 내역 · 예산의 분류도 같이. 실패하면 까닭 */
export function saveCategory(old: Category | null, income: boolean, parent: string | null, leaf: string, icon: string, archived: boolean): string | null {
  const l = leaf.trim().replaceAll('›', '').trim()
  if (!l) return '이름을 입력해주세요'
  const full = parent !== null ? parent + SEP + l : l
  const all = state.categories.filter(c => c.income === income)
  if (all.some(c => c.name === full && c.id !== old?.id)) return '같은 이름의 분류가 이미 있어요'
  const ws: Write[] = []
  const doc0 = (c: Category) => ({ income: c.income, name: c.name, icon: c.icon, archived: c.archived, position: c.position, deleted: false })
  if (!old) {
    const siblings = all.filter(c => (parent === null ? !c.name.includes(SEP) : c.name.startsWith(parent + SEP)))
    ws.push(put('categories', newUid(), doc0({ id: '', income, name: full, icon, archived, position: siblings.reduce((a, c) => Math.max(a, c.position), 0) + 1 })))
  } else {
    ws.push(put('categories', old.id, doc0({ ...old, name: full, icon, archived })))
    if (old.name !== full) {
      if (!old.name.includes(SEP)) for (const ch of all.filter(c => c.name.startsWith(old.name + SEP)))
        ws.push(put('categories', ch.id, doc0({ ...ch, name: full + ch.name.slice(old.name.length) })))
      for (const e of state.entries.filter(e => e.kind === kindOf(income) && inCat(e.category, old.name)))
        ws.push(patch('entries', e.id, { category: full + e.category.slice(old.name.length) }))
      for (const b of state.budgets.filter(b => inCat(b.category, old.name))) {
        const to = full + b.category.slice(old.name.length)
        ws.push(gone('budgets', budgetId(b.month, b.category)), put('budgets', budgetId(b.month, to), { month: b.month, category: to, amount: b.amount, deleted: false }))
      }
    }
  }
  commit(ws, '분류를 저장하지 못했어요')
  return null
}

export const categoryUsage = (c: Category) => state.entries.filter(e => e.kind === kindOf(c.income) && inCat(e.category, c.name)).length

/** 삭제(하위 분류 포함). moveTo 가 있으면 내역을 그 분류로 */
export function deleteCategory(c: Category, moveTo: string | null) {
  const ws: Write[] = []
  if (moveTo !== null) for (const e of state.entries.filter(e => e.kind === kindOf(c.income) && inCat(e.category, c.name))) ws.push(patch('entries', e.id, { category: moveTo }))
  for (const b of state.budgets.filter(b => inCat(b.category, c.name))) ws.push(gone('budgets', budgetId(b.month, b.category)))
  for (const x of state.categories.filter(x => x.income === c.income && inCat(x.name, c.name))) ws.push(gone('categories', x.id))
  commit(ws, '분류를 지우지 못했어요')
}

/** 받은 순서대로 position 1, 2, 3… */
export function reorderCategories(items: Category[]) {
  commit(items.map((c, i) => patch('categories', c.id, { position: i + 1 })), '순서를 바꾸지 못했어요')
}

// ───── 자산 관리 (안드로이드 saveAsset · deleteAsset · deleteAssetWithEntries) ─────

const assetDoc = (a: Asset): Doc => ({
  name: a.name, groupName: a.groupName, openingBalance: a.openingBalance, memo: a.memo, position: a.position, hidden: a.hidden, archived: a.archived,
  kind: a.kind, bankName: a.bankName, color: a.color, border: a.border, last4: a.last4, payDay: a.payDay, payAccount: a.payAccount, owner: a.owner, deleted: false,
})

/** 종류에 맞는 묶음 이름 (없으면 만듦) */
function groupFor(kind: string, ws: Write[]): string {
  const groups = [...state.groups].sort((a, b) => a.position - b.position)
  const found = kind === AssetKind.CARD ? groups.find(g => g.isCard) : kind === AssetKind.CASH ? groups.find(g => g.name === '현금')
    : groups.find(g => g.name === '은행') ?? groups.find(g => !g.isCard && g.name !== '현금')
  if (found) return found.name
  const name = kind === AssetKind.CARD ? '카드' : kind === AssetKind.CASH ? '현금' : '은행'
  ws.push(put('asset_groups', newUid(), { name, isCard: kind === AssetKind.CARD, position: groups.reduce((a, g) => Math.max(a, g.position), 0) + 1, archived: false, deleted: false }))
  return name
}

function renameAssetWrites(from: string, to: string): Write[] {
  const ws: Write[] = []
  for (const e of state.entries) {
    const p: Doc = {}
    if (e.account === from) p.account = to
    if (e.toAccount === from) p.toAccount = to
    if (Object.keys(p).length) ws.push(patch('entries', e.id, p))
  }
  for (const a of state.assets.filter(a => a.payAccount === from)) ws.push(patch('assets', a.id, { payAccount: to }))
  return ws
}

/** 저장. 이름이 바뀌면 그 이름을 쓰던 내역 · 카드 출금 계좌도 같이. 실패하면 까닭 */
export function saveAsset(old: Asset | null, edited: Asset): string | null {
  const name = edited.name.trim()
  if (!name) return '이름을 입력해주세요'
  const clash = state.assets.find(a => a.name === name && a.id !== edited.id)
  if (clash) return ownershipOf(state).clashText(clash)
  const ws: Write[] = []
  const groupName = old && old.kind === edited.kind ? old.groupName : groupFor(edited.kind, ws)
  const position = old ? edited.position : state.assets.reduce((a, x) => Math.max(a, x.position), 0) + 1
  const id = edited.id || newUid()
  ws.push(put('assets', id, assetDoc({ ...edited, id, name, bankName: edited.bankName.trim(), groupName, position })))
  if (old && old.name !== name) ws.push(...renameAssetWrites(old.name, name))
  commit(ws, '자산을 저장하지 못했어요')
  return null
}

export const assetEntries = (name: string) => state.entries.filter(e => e.account === name || e.toAccount === name)
export function setAssetHidden(a: Asset, hidden: boolean) { commit([patch('assets', a.id, { hidden })], '바꾸지 못했어요') }

/** 삭제. moveTo 가 있으면 내역을 그 자산으로 옮긴 뒤 */
export function deleteAsset(a: Asset, moveTo: string | null) {
  const ws: Write[] = moveTo !== null ? renameAssetWrites(a.name, moveTo).filter(w => w.col === 'entries') : []
  for (const x of state.assets.filter(x => x.payAccount === a.name)) ws.push(patch('assets', x.id, { payAccount: '' }))
  ws.push(gone('assets', a.id))
  commit(ws, '자산을 지우지 못했어요')
}
/** 내역까지 함께 삭제 (이 자산이 출금 · 입금인 이체도) */
export function deleteAssetWithEntries(a: Asset) {
  const ws: Write[] = assetEntries(a.name).map(e => gone('entries', e.id))
  for (const x of state.assets.filter(x => x.payAccount === a.name)) ws.push(patch('assets', x.id, { payAccount: '' }))
  ws.push(gone('assets', a.id))
  commit(ws, '자산을 지우지 못했어요')
}
export function reorderAssets(items: Asset[]) { commit(items.map((a, i) => patch('assets', a.id, { position: i + 1 })), '순서를 바꾸지 못했어요') }

// ───── 여러 건 고르기 ─────

export function deleteEntries(list: Entry[]) { commit(list.map(e => gone('entries', e.id)), '지우지 못했어요') }
/** 되돌리기: 지운 내역을 그대로 다시 */
export function restoreEntries(list: Entry[]) { commit(list.map(entryWrite), '되돌리지 못했어요') }
/** 고른 내역의 쓴 사람을 한 번에 바꿈 (가족을 만든 사람만, 규칙도 막음, 0.56.0). 바뀐 내역의 원래 모습을 돌려줌 (되돌리기용) */
export function reassignEntries(list: Entry[], uid: string): Entry[] {
  const changed = list.filter(e => e.createdBy !== uid)
  if (changed.length) commit(changed.map(e => entryWrite({ ...e, createdBy: uid })), '작성자를 바꾸지 못했어요')
  return changed
}
/** 내역 합치기 (0.64.0): 바탕 내역을 합친 값으로 고치고 나머지는 지움. 되돌리기는 undoMerge */
export function mergeEntries(p: MergePlan) { commit([entryWrite(p.merged), ...p.rest.map(e => gone('entries', e.id))], '합치지 못했어요') }
export function undoMerge(p: MergePlan) { commit([entryWrite(p.base), ...p.rest.map(entryWrite)], '되돌리지 못했어요') }
/** 고른 내역을 오늘 날짜로 다시 입력 */
export function copyToToday(list: Entry[]) {
  const me = state.user!.uid, today = todaySeoul(), now = Date.now()
  commit(list.map(e => entryWrite({ ...e, id: newUid(), date: today, createdAt: now, createdBy: me, time: '' })), '복사하지 못했어요')
  return list.length
}

