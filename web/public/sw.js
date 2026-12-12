// 앱 화면 파일만 저장 (가계부 자료는 Firestore 가 기기에 따로 저장). 새 버전이 있으면 다음에 열 때 바뀜
const CACHE = 'chagok-shell-v3'
self.addEventListener('install', e => { self.skipWaiting(); e.waitUntil(caches.open(CACHE).then(c => c.addAll(['/', '/manifest.webmanifest', '/icon-180.png?v=0431', '/icon-192.png?v=0431', '/icon-512.png?v=0431', '/icon-maskable-512.png?v=0431']))) })
self.addEventListener('activate', e => e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k.startsWith('chagok-shell-') && k !== CACHE).map(k => caches.delete(k)))).then(() => self.clients.claim())))
self.addEventListener('fetch', e => {
  const u = new URL(e.request.url)
  if (e.request.method !== 'GET' || u.origin !== location.origin || u.pathname.startsWith('/__/')) return
  // 화면(주소)은 서버 먼저, 안 되면 저장본. 파일(assets)은 저장본 먼저
  const page = e.request.mode === 'navigate'
  e.respondWith(caches.open(CACHE).then(async c => {
    const hit = await c.match(page ? '/' : e.request)
    const net = fetch(e.request).then(r => { if (r.ok) c.put(page ? '/' : e.request, r.clone()); return r })
    return page ? net.catch(() => hit) : hit || net
  }))
})
