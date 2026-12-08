// Firebase(같은 프로젝트) 연결 · 가족 가계부 읽고 쓰기.
// 문서 형식 · 규칙은 안드로이드 차곡과 같음 (docs/family-sync.md): 쓸 때 updatedBy = 나, 지울 때 deleted: true
import { FirebaseApp, initializeApp } from 'firebase/app'
import {
  Auth, GoogleAuthProvider, browserLocalPersistence, browserPopupRedirectResolver, connectAuthEmulator, getRedirectResult,
  indexedDBLocalPersistence, initializeAuth, onAuthStateChanged, signInWithCredential, signInWithRedirect, signOut as fbSignOut,
} from 'firebase/auth'
import {
  Firestore, Unsubscribe, collection, connectFirestoreEmulator, deleteDoc, deleteField, doc, getDoc, getDocFromServer, initializeFirestore,
  onSnapshot, persistentLocalCache, persistentMultipleTabManager, serverTimestamp, setDoc, updateDoc,
} from 'firebase/firestore'
import {
  Asset, AssetGroup, Budget, Category, Entry, Favorite, Member, Note, assetFromDoc, categoryFromDoc, entryFromDoc, entryToDoc, favoriteFromDoc,
  favoriteToDoc, groupFromDoc, newUid, noteFromDoc,
} from './model'

export interface User { uid: string; name: string; email: string }
export interface Household { id: string; name: string; ownerUid: string; members: Member[] }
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
  monthStart: number
  /** 아직 서버에 안 올라간 내역 수 (인터넷 끊김) */
  pending: number
  /** 첫 자료를 받았는지 */
  loaded: boolean
  /** 가족에서 빠졌거나 가족이 없어짐 */
  removed: boolean
  error: string
}

const initial: State = {
  configured: false, loading: true, user: null, hid: undefined, household: null, entries: [], categories: [], assets: [], budgets: [],
  groups: [], favorites: [], notes: [], monthStart: 1, pending: 0, loaded: false, removed: false, error: '',
}

let state: State = initial
const listeners = new Set<() => void>()
export const getState = () => state
export function subscribe(fn: () => void) { listeners.add(fn); return () => { listeners.delete(fn) } }
function set(p: Partial<State>) { state = { ...state, ...p }; listeners.forEach(f => f()) }

let app: FirebaseApp | null = null
let auth: Auth | null = null
let db: Firestore | null = null
let unsubs: Unsubscribe[] = []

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
    if (!u) { set({ ...initial, configured: true, loading: false }); return }
    set({ loading: false, user: { uid: u.uid, name: u.displayName ?? '', email: u.email ?? '' }, hid: undefined, error: '' })
    findFamily(u.uid)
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
  unsubs.push(onSnapshot(doc(db!, 'households', hid, 'config', 'ledger'), d => {
    const ms = d.get('monthStart')
    if (typeof ms === 'number' && ms >= 1 && ms <= 31) set({ monthStart: ms })
  }, fail))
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
    : code === 'failed-precondition' ? '브라우저 저장소를 쓰지 못했어요. 다른 탭의 bud.를 닫고 다시 열어 주세요'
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
  set({ hid: inv.hid, removed: false, loaded: false })
  listen(inv.hid)
}

/** 나가기 (구성원). 관리자는 안드로이드 차곡에서 가족을 관리 */
export async function leave() {
  const u = state.user!, hid = state.hid!
  await updateDoc(houseRef(hid), { [`members.${u.uid}`]: deleteField(), updatedAt: serverTimestamp() })
  await deleteDoc(metaRef(u.uid)).catch(() => {})
  stopListening()
  set({ hid: null, household: null, entries: [], loaded: false })
}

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
