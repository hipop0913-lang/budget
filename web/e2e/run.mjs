// 웹 차곡을 Firebase 에뮬레이터(로그인 · Firestore + 실제 보안 규칙)에 붙여 아이폰 크기로 끝까지 써 보고 화면을 찍는다.
// 실행: (저장소 루트에서) firebase emulators:exec --only firestore,auth --project demo-chagok "node web/e2e/run.mjs"
import { initializeTestEnvironment } from '@firebase/rules-unit-testing'
import { Timestamp, doc, getDoc, setDoc } from 'firebase/firestore'
import { spawn } from 'node:child_process'
import { mkdirSync, readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const here = dirname(fileURLToPath(import.meta.url))
const root = join(here, '..', '..')
const out = process.env.SHOT_DIR || join(root, 'build', 'shots-web')
mkdirSync(out, { recursive: true })
const { chromium, devices } = createRequire(import.meta.url)('playwright')

// ───── 안드로이드 관리자(엄마)가 만들어 둔 가족 ─────
const env = await initializeTestEnvironment({ projectId: 'demo-chagok', firestore: { host: '127.0.0.1', port: 8085, rules: readFileSync(join(root, 'firestore.rules'), 'utf8') } })
await env.clearFirestore()
const HID = 'h1', now = Date.now()
const today = new Date(now + 9 * 3600e3).toISOString().slice(0, 10)
const ym = today.slice(0, 7)
const day = n => `${ym}-${String(n).padStart(2, '0')}`
await env.withSecurityRulesDisabled(async ctx => {
  const db = ctx.firestore()
  const put = (path, data) => setDoc(doc(db, path), { ...data, updatedAt: Timestamp.now(), updatedBy: 'A', deleted: false })
  await setDoc(doc(db, 'households', HID), { name: '우리집', ownerUid: 'A', createdAt: Timestamp.now(), updatedAt: Timestamp.now(), members: { A: { name: '엄마', role: 'owner', joinedAt: Timestamp.fromMillis(now - 86400e3) } } })
  await setDoc(doc(db, 'users/A/meta/chagok'), { householdId: HID, updatedAt: Timestamp.now() })
  const cats = [['고정지출', '🏠', ['관리비', '통신료']], ['식비', '🍜', ['외식', '식료품', '간식,음료', '점심식대']], ['생활비', '🛒', ['생활용품', '편의점']],
    ['교통/차량', '🚕', ['주유', '대중교통']], ['교육', '📙', ['학원비', '교재비']], ['의료', '', []], ['문화/여가', '🖼️', []]]
  let pos = 0
  for (const [name, icon, subs] of cats) {
    await put(`households/${HID}/categories/c${++pos}`, { income: false, name, icon, archived: false, position: pos })
    for (const [j, s] of subs.entries()) await put(`households/${HID}/categories/c${pos}_${j}`, { income: false, name: `${name} › ${s}`, icon: '', archived: false, position: j + 1 })
  }
  await put(`households/${HID}/categories/i1`, { income: true, name: '급여', icon: '💰', archived: false, position: 1 })
  const assets = [['미지정', '현금', '', '', 0], ['생활 신용카드', '카드', '현대', '1234', 1], ['체크카드', '카드', '국민', '5678', 2], ['생활비통장', '은행', '농협', '', 3], ['현금', '현금', '', '', 4]]
  for (const [i, [name, groupName, bankName, last4, position]] of assets.entries())
    await put(`households/${HID}/assets/a${i}`, { name, groupName, bankName, last4, position, kind: '', hidden: false, archived: false, openingBalance: 0, memo: '', color: 0, border: 0, payDay: 0, payAccount: '' })
  const e = (id, d, kind, amount, category, note, account, createdBy, extra = {}) => put(`households/${HID}/entries/${id}`, {
    kind, amount, category, note, date: day(d), account, toAccount: '', counterparty: '', fee: 0, memo: '', remark: '', time: '', tags: '', autoDebit: false,
    createdAt: now - (40 - d) * 3600e3, createdBy, ...extra })
  const d0 = +today.slice(8, 10)
  await e('e1', Math.max(1, d0), 0, 9800, '식비 › 점심식대', '점심', '체크카드', 'A')
  await e('e2', Math.max(1, d0 - 1), 0, 54320, '생활비 › 생활용품', '장보기', '생활 신용카드', 'A', { memo: '마트' })
  await e('e3', Math.max(1, d0 - 2), 0, 182000, '고정지출 › 관리비', '관리비', '생활비통장', 'A')
  await e('e4', 1, 1, 3200000, '급여', '11월 급여', '생활비통장', 'A')
  await e('e5', 1, 0, 38000, '식비', '저녁 모임', '생활 신용카드', 'A')
  await put(`households/${HID}/budgets/${ym}_`, { month: ym, category: '', amount: 2000000 })
  await put(`households/${HID}/config/ledger`, { monthStart: 1, weekStart: 0 })
  await setDoc(doc(db, 'invites/ABCD2345'), { hid: HID, createdBy: 'A', expiresAt: Timestamp.fromMillis(now + 86400e3), householdName: '우리집', inviterName: '엄마', memberCount: 1 })
})

// ───── 웹 차곡 (개발 서버, 에뮬레이터에 붙음) ─────
const vite = spawn('npx', ['vite', '--port', '5173', '--strictPort'], {
  cwd: join(root, 'web'), stdio: 'pipe', detached: true,
  env: { ...process.env, VITE_USE_EMULATOR: '1', VITE_FIREBASE_API_KEY: 'demo-key', VITE_FIREBASE_PROJECT_ID: 'demo-chagok', VITE_FIREBASE_APP_ID: 'demo-app' },
})
await new Promise((ok, no) => { vite.stdout.on('data', b => { if (String(b).includes('Local')) ok() }); setTimeout(() => no(new Error('vite timeout')), 30000) })
const URL = 'http://127.0.0.1:5173'

const chip = (page, name) => page.locator('button.chip').filter({ hasText: new RegExp(`(^|[^가-힣 ])${name}$`) }).first()
const browser = await chromium.launch()
const failures = []
const check = (ok, what) => { console.log(`${ok ? 'ok  ' : 'FAIL'} ${what}`); if (!ok) failures.push(what) }
try {
  for (const scheme of ['light', 'dark']) {
    const ctx = await browser.newContext({ ...devices['iPhone 13'], colorScheme: scheme, locale: 'ko-KR', timezoneId: 'Asia/Seoul' })
    const page = await ctx.newPage()
    page.on('pageerror', e => failures.push('page error: ' + e.message))
    page.on('console', m => { if (m.type() === 'error' || m.type() === 'warning') console.log('console:', m.text().slice(0, 200)) })
    const shot = name => page.screenshot({ path: join(out, `${scheme}-${name}.png`) })
    const uid = scheme === 'light' ? 'W' : 'W2'
    await page.goto(URL)
    await page.getByText('홈 화면에 추가해서 써요').waitFor()
    if (scheme === 'light') await shot('1-intro')
    await page.getByText('이대로 사파리에서 쓰기').click()
    await page.getByText('Google로 로그인').waitFor()
    if (scheme === 'light') await shot('2-login')
    await page.evaluate(([u, n]) => window.__signInForTest(u, n), [uid, '아내'])
    await page.getByText('초대 코드를 넣어 주세요').waitFor()
    await page.getByLabel('초대 코드').fill('abcd-2345')
    await page.getByText("'우리집'").waitFor()
    if (scheme === 'light') await shot('3-join')
    await page.getByRole('button', { name: '들어가기' }).click()
    await page.getByText('저녁 모임').first().waitFor()
    await page.waitForTimeout(400)
    await shot('4-list')
    check(await page.locator('.dot').count() >= 5, `${scheme}: 쓴 사람 동그라미 (2명이 되면 보임)`)

    // 직접 입력
    await page.getByLabel('내역 추가').click()
    await page.getByLabel('금액').fill('12000')
    await page.getByPlaceholder('어디에 썼나요?').fill('아이 학원 교재')
    await chip(page, '교육').click()
    await chip(page, '교재비').click()
    await chip(page, '생활 신용카드').click()
    await shot('5-editor')
    await page.getByRole('button', { name: '저장' }).click()
    await page.getByText('아이 학원 교재').first().waitFor()

    // 단축어가 연 주소 (#sms=)
    const sms = '[Web발신]\n신한카드(1234)승인\n김*곡 12,000원 일시불\n' + today.slice(5).replace('-', '/') + ' 12:31 스타벅스강남점\n누적1,284,500원'
    await page.goto(`${URL}/add#sms=${encodeURIComponent(sms)}`)
    await page.getByText('문자에서 읽었어요').waitFor()
    check(!page.url().includes('sms='), `${scheme}: 읽은 뒤 주소에서 문자를 지움`)
    check(await page.getByLabel('금액').inputValue() === '12,000', `${scheme}: 문자 금액 12,000`)
    check(await page.locator('.chip.on', { hasText: '생활 신용카드' }).count() === 1, `${scheme}: 카드 끝 4자리 → 생활 신용카드`)
    await shot('6-sms')
    await chip(page, '식비').click()
    await page.getByRole('button', { name: '저장' }).click()
    await page.getByText('스타벅스강남점').first().waitFor()

    // 붙여넣기 (하나는 이미 있는 내역)
    const md = today.slice(5).replace('-', '/')
    await page.getByText('문자 붙여넣기').click()
    await page.locator('textarea').fill([
      `[Web발신]\n신한카드(1234)승인\n김*곡 12,000원 일시불\n${md} 12:31 스타벅스강남점\n누적1,284,500원`,
      `[Web발신]\nKB국민체크(5678)\n김*곡님\n${md} 19:41\n6,500원 이마트성수 사용`,
      `[Web발신]\n[농협] ${md} 09:12\n출금 23,000원\nGS칼텍스주유소\n잔액1,204,000원`,
    ].join('\n\n'))
    await page.getByRole('button', { name: '찾기' }).click()
    await page.getByText('3건 찾았어요', { exact: false }).waitFor()
    check(await page.getByText('이미 있음', { exact: false }).count() === (scheme === 'light' ? 1 : 2), `${scheme}: 이미 있는 문자는 빼 둠`)
    check(await page.getByText('분류 없음', { exact: false }).count() >= 1, `${scheme}: 분류를 못 고른 건 표시`)
    await shot('7-paste')
    // 분류 없는 건 눌러서 고르면 체크됨 (안드로이드처럼 분류 필수). 주유소는 그냥 둠
    await page.getByText('체크카드 · 분류 없음', { exact: false }).click()
    await page.locator('.sheet').waitFor()
    if (scheme === 'light') await shot('7b-pick')
    await page.locator('.sheet button.chip').filter({ hasText: /생활비$/ }).click()
    check(await page.getByRole('button', { name: '1건 저장' }).count() === 1, `${scheme}: 분류를 고른 1건만 저장`)
    await page.getByRole('button', { name: /건 저장/ }).click()
    await page.locator('.item', { hasText: '생활비' }).filter({ hasText: '6,500' }).waitFor()
    check(await page.getByText('GS칼텍스주유소').count() === 0, `${scheme}: 고르지 않은 건 안 들어감`)

    // 설정 · 단축어 안내
    await page.getByLabel('설정').click()
    await page.getByText('문자 오면 바로 넣기 (단축어)').waitFor()
    if (scheme === 'light') await shot('8-settings')
    await page.getByText('문자 오면 바로 넣기 (단축어)').click()
    if (scheme === 'light') await shot('9-guide')
    await page.getByLabel('뒤로').click()
    await page.getByLabel('뒤로').click()

    // 엄마가 쓴 내역 → 쓴 사람 줄
    await page.getByText('장보기').first().click()
    await page.getByText('엄마가 적음', { exact: false }).waitFor()
    if (scheme === 'light') await shot('10-edit')
    await page.getByLabel('닫기').click()

    // 인터넷 끊김 → 적어 두면 연결될 때 올라감
    await ctx.setOffline(true)
    await page.getByLabel('내역 추가').click()
    await page.getByLabel('금액').fill('4500')
    await page.getByPlaceholder('어디에 썼나요?').fill('커피')
    await chip(page, '식비').click()
    await page.getByRole('button', { name: '저장' }).click()
    await page.getByText('아직 안 올라간 게', { exact: false }).waitFor()
    if (scheme === 'light') await shot('11-offline')
    await ctx.setOffline(false)
    await page.getByText('아직 안 올라간 게', { exact: false }).waitFor({ state: 'detached', timeout: 20000 })
    check(true, `${scheme}: 인터넷이 돌아오면 올라감`)
    await ctx.close()
  }

  // ───── 웹이 쓴 문서가 안드로이드 형식과 같은지 ─────
  const ANDROID_KEYS = ['kind', 'amount', 'category', 'note', 'date', 'account', 'toAccount', 'counterparty', 'fee', 'memo', 'remark', 'time', 'tags', 'autoDebit', 'createdAt', 'createdBy', 'deleted', 'updatedAt', 'updatedBy'].sort()
  await env.withSecurityRulesDisabled(async ctx => {
    const { getDocs, collection } = await import('firebase/firestore')
    const fs = ctx.firestore()
    const all = await getDocs(collection(fs, `households/${HID}/entries`))
    const h = await getDoc(doc(fs, `households/${HID}`))
    const joined = Object.entries(h.get('members')).filter(([, m]) => m.role === 'member')
    check(joined.length === 2 && joined.every(([, m]) => m.invite === 'ABCD2345' && m.name === '아내'), '구성원으로 들어감 (안드로이드와 같은 쓰기)')
    const uids = new Set(joined.map(([u]) => u))
    for (const u of uids) {
      const meta = await getDoc(doc(fs, `users/${u}/meta/chagok`))
      check(meta.get('householdId') === HID, 'users/{uid}/meta/chagok 에 가족 id (cal. 이 찾는 곳)')
    }
    const web = all.docs.filter(d => uids.has(d.get('createdBy')))
    check(web.length === 8, `웹 내역 화면마다 4건 (입력 · 문자 · 붙여넣기 · 인터넷 끊김)  실제 ${web.length}`)
    for (const d of web) {
      const keys = Object.keys(d.data()).sort()
      check(JSON.stringify(keys) === JSON.stringify(ANDROID_KEYS), `칸 이름이 안드로이드와 같음: ${d.get('note') || d.get('counterparty')}`)
      check(Number.isInteger(d.get('amount')) && Number.isInteger(d.get('createdAt')) && typeof d.get('kind') === 'number', '숫자 칸은 정수')
      check(d.get('updatedBy') === d.get('createdBy') && d.get('deleted') === false && !('photoUri' in d.data()), 'updatedBy = 나 · deleted false · 사진 칸 없음')
      check(/^[0-9a-f]{32}$/.test(d.id), 'id 는 안드로이드와 같은 32자')
    }
  })
} catch (e) {
  for (const c of browser.contexts()) for (const p of c.pages()) await p.screenshot({ path: join(out, 'fail.png') }).catch(() => {})
  throw e
} finally {
  await browser.close()
  try { process.kill(-vite.pid) } catch {}
  await env.cleanup()
}
if (failures.length) { console.error('\n실패:\n' + failures.join('\n')); process.exit(1) }
console.log('\n모두 통과')
