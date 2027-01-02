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
// 달 초(1~7일)엔 이번 달 지난 날이 거의 없어 목록 · 달력 시험이 비므로, 그때만 브라우저 시계를 이번 달 14일 오후 3시로 (문자 시각 12:31 보다 뒤) 옮긴다
const realNow = Date.now(), realDay = +new Date(realNow + 9 * 3600e3).toISOString().slice(8, 10)
const HID = 'h1', now = realDay < 8 ? Date.parse(`${new Date(realNow + 9 * 3600e3).toISOString().slice(0, 7)}-14T15:00:00+09:00`) : realNow
const pinClock = ctx => (now !== realNow ? ctx.clock.install({ time: now + (Date.now() - realNow) }) : Promise.resolve())  // 창마다 이어서 흐르게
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
  for (const [i, [name, isCard]] of [['현금', false], ['은행', false], ['카드', true]].entries())
    await put(`households/${HID}/asset_groups/g${i}`, { name, isCard, position: i + 1, archived: false })
  const assets = [['미지정', '현금', '', '', 0, 'cash', 0, 0, 0], ['생활 신용카드', '카드', '현대', '1234', 1, 'card', 1, 22, 14], ['체크카드', '카드', '국민', '5678', 2, 'card', 5, 0, 0],
    ['생활비통장', '은행', '농협', '', 3, 'bank', 3, 0, 0], ['현금', '현금', '', '', 4, 'cash', 0, 0, 0], ['엄마 국민카드', '카드', '국민', '9999', 5, 'card', 1, 0, 0, 'A']]
  for (const [i, [name, groupName, bankName, last4, position, kind, color, border, payDay, owner = '']] of assets.entries())
    await put(`households/${HID}/assets/a${i}`, { name, groupName, bankName, last4, position, kind, hidden: false, archived: false, openingBalance: 0, memo: '', color, border, payDay, payAccount: payDay ? '생활비통장' : '', owner })
  await put(`households/${HID}/favorites/f1`, { name: '점심', kind: 0, amount: 9000, category: '식비 › 점심식대', account: '체크카드', toAccount: '', note: '점심', counterparty: '', fee: 0, position: 1 })
  const e = (id, d, kind, amount, category, note, account, createdBy, extra = {}) => put(`households/${HID}/entries/${id}`, {
    kind, amount, category, note, date: day(d), account, toAccount: '', counterparty: '', fee: 0, memo: '', remark: '', time: '', tags: '', autoDebit: false,
    createdAt: now - (40 - d) * 3600e3, createdBy, ...extra })
  const d0 = +today.slice(8, 10)
  await e('e1', Math.max(1, d0), 0, 9800, '식비 › 점심식대', '점심', '체크카드', 'A')
  await e('e2', Math.max(1, d0 - 1), 0, 54320, '생활비 › 생활용품', '장보기', '생활 신용카드', 'A', { memo: '마트', counterparty: '동네마트' })
  await e('e3', Math.max(1, d0 - 2), 0, 182000, '고정지출 › 관리비', '관리비', '생활비통장', 'A')
  await e('e4', 1, 1, 3200000, '급여', '11월 급여', '생활비통장', 'A')
  await e('e5', 1, 0, 38000, '식비', '저녁 모임', '생활 신용카드', 'A')
  // 오늘 뒤 날짜 (할부 2/2 같은 것) → 목록 '다가올 내역' (0.45.0)
  if (d0 <= 25) await e('e6', d0 + 5, 0, 7000, '식비', '유산균(2/2)', '생활 신용카드', 'A')
  // 날짜가 지났는데 확인 안 한 정기지출 → 홈 '미확인' (0.46.0)
  if (d0 >= 3) await put(`households/${HID}/schedules/s0`, { name: '정수기 구독료', kind: 0, amount: 48900, category: '고정지출', account: '생활비통장', freq: 'monthly',
    anchor: d0 - 2, nextDate: day(d0 - 2), mode: 'confirm', enabled: true, deleted: false, toAccount: '', note: '', counterparty: '', fee: 0, startDate: day(d0 - 2), position: 0 })
  if (d0 >= 3) await put(`households/${HID}/schedule_runs/s0_${day(d0 - 2)}`, { schedule: 's0', date: day(d0 - 2), state: 'pending', entry: '' })
  await put(`households/${HID}/budgets/${ym}_`, { month: ym, category: '', amount: 2000000 })
  // 분류 예산 창의 지난 달 (0.59.0): 지난달 · 지지난달 식비
  const pm = k => { const [y, m] = ym.split('-').map(Number); const t = y * 12 + m - 1 - k; return `${Math.floor(t / 12)}-${String(t % 12 + 1).padStart(2, '0')}` }
  await e('p1', 1, 0, 412000, '식비', '장보기', '체크카드', 'A', { date: `${pm(1)}-15` })
  await e('p2', 1, 0, 455000, '식비', '장보기', '체크카드', 'A', { date: `${pm(2)}-15` })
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
    if (scheme === 'light') {
      // 동작 줄이기: 움직이지 않는 로고가 잠깐 보였다가 사라짐 (0.54.8)
      const sc = await browser.newContext({ ...devices['iPhone 13'], locale: 'ko-KR', reducedMotion: 'reduce' })
      await pinClock(sc)
      const sp = await sc.newPage()
      await sp.goto(URL)
      check(await sp.locator('.splash').isVisible(), '동작 줄이기여도 시작 화면(정지 로고)이 보임')
      await sp.waitForTimeout(400)
      await sp.screenshot({ path: join(out, 'light-0-splash-still.png') })
      await sp.locator('.splash').waitFor({ state: 'detached', timeout: 4000 })
      check(true, '정지 로고는 1초 안에 사라짐')
      await sc.close()
    }
    const ctx = await browser.newContext({ ...devices['iPhone 13'], colorScheme: scheme, locale: 'ko-KR', timezoneId: 'Asia/Seoul', reducedMotion: 'reduce' })
    await pinClock(ctx)
    await ctx.addInitScript(() => { window.__moaNoSplash = true }) // 시작 화면은 위에서 따로 봄
    const page = await ctx.newPage()
    page.on('pageerror', e => failures.push('page error: ' + e.message))
    page.on('console', m => { if (m.type() === 'error' || m.type() === 'warning') console.log('console:', m.text().slice(0, 200)) })
    const shot = async name => { await page.waitForTimeout(300); await page.screenshot({ path: join(out, `${scheme}-${name}.png`) }) }
    // 정기·할부 '정기·반복 전체' 목록 펼치기 (0.66.0부터 접혀 있음)
    const openAll = async () => { const f = page.locator('button.rfold'); await f.waitFor(); if (await f.getAttribute('aria-expanded') !== 'true') await f.click() }
    const uid = scheme === 'light' ? 'W' : 'W2'
    const d0 = +today.slice(8, 10)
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
    const key = async ks => { for (const k of ks) await page.getByRole('button', { name: k === '00' ? '숫자 00' : `숫자 ${k}`, exact: true }).click() }
    // 탭 이동 (덮인 화면이면 뒤로 가서 탭이 보이게)
    const nav = async name => {
      for (let i = 0; i < 4 && !(await page.locator('nav.nav').isVisible()); i++) await page.getByLabel('뒤로').first().click()
      await page.locator('nav').getByRole('tab', { name: new RegExp('^' + name) }).click()
    }
    const openMore = async () => { await nav('홈'); await page.getByRole('button', { name: /^더보기/ }).click() }

    // 0.46.0 홈 (안드로이드 Dashboard 와 같은 구성): 하단 탭 홈 · 달력 · 기록 · 통계 · 자산, 더보기는 톱니
    await page.getByRole('heading', { name: '최근 내역' }).waitFor()
    await page.waitForTimeout(400)
    check((await page.locator('nav.nav').textContent()).replace(/\s/g, '') === '홈달력통계자산' && await page.locator('.fab').count() === 0, `${scheme}: 하단 탭 '홈 · 달력 · 통계 · 자산', 홈엔 + 버튼 없음`)
    // 0.57.0 시안 ②: 남은 예산 크게 + 오른쪽 하루 권장, 아래 지출 · 예산 · 남은 날 · 지출 예정 (펼치기 없음)
    // 예산 · 정기지출을 다 받은 뒤에 봄 (받기 전엔 '이번 달 지출')
    const wait = async (fn, what) => { let ok = false; for (let i = 0; i < 40 && !(ok = await fn()); i++) await page.waitForTimeout(150); check(ok, what) }
    await wait(async () => /^(남은 예산|예산 초과 예상)$/.test(await page.locator('.spend .sp-head .lbl').textContent()), `${scheme}: 홈 카드 제목은 남은 예산`)
    await wait(async () => await page.locator('.spend .sp-bar .ahead').count() === 1, `${scheme}: 막대에 지출 예정 빗금 칸`)
    check(await page.locator('.spend .cmp.day .l').textContent() === '하루 권장', `${scheme}: 오른쪽 칸 '하루 권장'`)
    const perDay = +(await page.locator('.spend .cmp.day .v').textContent()).replace(/[^\d]/g, '')
    const dayCol = await page.locator('.spend .cmp.day .v').evaluate(el => getComputedStyle(el).color)
    check(perDay === 0 || dayCol === (scheme === 'light' ? 'rgb(22, 128, 91)' : 'rgb(101, 186, 154)'), `${scheme}: 하루 권장은 녹색 (${dayCol})`)
    const foot = await page.locator('.spend .sp-foot').textContent()
    check(/^지출 [\d,]+원 · 예산 [\d,]+원\d+일 남음$/.test(foot), `${scheme}: '지출 N원 · 예산 N원' + 'N일 남음' (${foot})`)
    check(await page.locator('.sp-use').count() === 0 && !(await page.locator('.spend').textContent()).includes('사용 가능'), `${scheme}: '사용 가능 금액' 줄 없음`)
    if (d0 >= 3) {
      // 0.60.0 시안 ①: 미확인은 배지 대신 날짜 칸을 주황으로 + '지남', 아래 줄 '확인 필요'
      check(await page.locator('.dsec .badge-w').count() === 0 && await page.locator('.dsec .chip-w').count() === 0 && await page.locator('.dsec .dbox.w').count() === 1,
        `${scheme}: 지출 예정 미확인은 날짜 칸 색 하나 (배지 없음)`)
      const od = await page.locator('.drow', { hasText: '정수기 구독료' }).first().textContent()
      check(od.includes('지남') && od.includes('확인 필요'), `${scheme}: 미확인 줄은 '지남' 날짜 칸 + '확인 필요' (${od})`)
    }
    if (scheme === 'light') await shot('4h-home')
    // 0.56.0: 지출 예정 목록 제목 옆 '이번 달 N원' = 위 카드 '지출 예정' (미리 적은 내역도 목록에)
    const cardAhead = ((await page.locator('.spend .sp-chip').textContent()).match(/^지출 예정 (약 )?([\d,]+)원 포함$/) ?? [])[2]
    const secAhead = ((await page.locator('.dsec .dtotal').textContent().catch(() => '')).match(/이번 달 (약 )?([\d,]+)원/) ?? [])[2]
    check(!!cardAhead && cardAhead === secAhead, `${scheme}: 지출 예정 목록 합계 = 카드 지출 예정 (${cardAhead} / ${secAhead})`)
    if (+today.slice(8, 10) <= 25) check((await page.locator('.dsec .drow', { hasText: '유산균(2/2)' }).textContent()).includes('미리 입력 · D-5'), `${scheme}: 미리 적은 유산균도 지출 예정에 '미리 입력 · D-5'`)
    const homeSpent = (foot.match(/^지출 ([\d,]+)원/) ?? [])[1]
    await page.getByRole('button', { name: /^더보기/ }).click()
    await page.getByText('정기·할부').waitFor()
    await shot('8-more')
    await page.getByLabel('뒤로').click()

    await nav('달력')
    check(await page.locator('.fab[aria-label="내역 추가"]').count() === 1, `${scheme}: 달력 탭 오른쪽 아래 + 버튼`)
    await page.getByText('저녁 모임').first().waitFor()
    await page.waitForTimeout(400)
    await shot('4-list')
    // 0.57.0 시안 ②: 목록 위 요약은 지출 · 수입 · 합계 세 칸, 지출은 홈과 같은 숫자
    const hero3 = await page.locator('.hero3').textContent()
    check(/^지출[\d,]+수입[\d,]+합계[+-]?[\d,]+$/.test(hero3) && !hero3.includes('예정'), `${scheme}: 목록 위 지출 · 수입 · 합계 (${hero3})`)
    const hsz = await page.locator('.hero3 b').evaluateAll(els => els.map(el => getComputedStyle(el).fontSize))
    check(hsz.length === 3 && new Set(hsz).size === 1, `${scheme}: 지출 · 수입 · 합계 글자 크기 같음 (${hsz})`)
    check(!!homeSpent && (await page.locator('.hero3 b.exp').textContent()) === homeSpent, `${scheme}: 목록 지출 = 홈 지출 (${homeSpent})`)
    check(await page.locator('.adot').count() >= 5, `${scheme}: 쓴 사람 동그라미 (2명이 되면 보임)`)
    const tcard = page.locator('section.today')
    // 0.56.7: 지출처가 제목, 내용은 금액 위에 작게
    const mart = page.locator('.erow', { hasText: '동네마트' }).first()
    check(await mart.locator('.t').textContent() === '동네마트' && await mart.locator('.anote').textContent() === '장보기', `${scheme}: 지출처가 제목, 내용은 금액 위에 작게`)
    check(await page.locator('.erow', { hasText: '저녁 모임' }).first().locator('.anote').count() === 0, `${scheme}: 지출처 없으면 내용이 제목, 금액 위는 비움`)
    check(await tcard.count() === 1 && (await tcard.locator('.thead').textContent()).includes('오늘'), `${scheme}: 목록 맨 위 오늘 카드`)
    check(await page.locator('.card.days .dhead .tdy').count() === 0, `${scheme}: 오늘은 아래 목록에 또 안 나옴`)
    check(await page.getByText('+ 오늘 내역 적기').count() === 0, `${scheme}: 오늘 카드엔 적기 버튼 없음`)
    // 0.45.0: 위 요약은 남은 예산 · 날짜 '12.7. 월 · N건' + 그날 합계 · 다가올 내역 따로 · 내가 쓴 줄엔 동그라미 없음
    // 1일이면 이번 달 지난 날이 없어 날짜 머리 줄도 없음
    const dh = page.locator('.card.days:not(.soon) .dhead.lg').first()
    if (+today.slice(8, 10) > 1) check(/^\d{1,2}\.\d{1,2}\.\s?[일월화수목금토]\s?· \d+건.*(지출|수입) [\d,]+$/.test((await dh.textContent()).replace(/\u00a0/g, ' ')), `${scheme}: 날짜 머리 '12.7. 월 · N건' + 작은 회색 '지출 N · 수입 N'`)
    check(/\d{1,2}\.\d{1,2}\./.test(await tcard.locator('.thead').textContent()), `${scheme}: 오늘 카드도 '12.14.' 표기`)
    if (+today.slice(8, 10) <= 25) {
      check(await page.locator('.soon-wrap').getByText('유산균(2/2)').count() === 1 && (await page.locator('.soon-wrap .dday').textContent()) === 'D-5', `${scheme}: 다가올 내역은 오늘 아래 따로, D-5`)
      check(await page.locator('.card.days:not(.soon)').getByText('유산균(2/2)').count() === 0, `${scheme}: 지난 내역엔 안 섞임`)
      await page.locator('.soon-wrap').scrollIntoViewIfNeeded(); await shot('4a-soon'); await page.evaluate(() => window.scrollTo(0, 0))
    }


    // 가계부 탭: 달력 · 월별 · 결산
    const listSpent = await page.locator('.hero3 b.exp').textContent()
    await page.locator('.tabs').getByRole('tab', { name: '달력' }).click()
    await page.locator('.cal').waitFor()
    // 0.56.0: 달력 보기 '쓴 돈' = 목록 '쓴 돈' (미리 적은 건 '예정'으로 따로)
    check(!!listSpent && (await page.locator('.calbar .exp').textContent()) === listSpent, `${scheme}: 달력 보기 지출 = 목록 쓴 돈 (${listSpent})`)
    if (+today.slice(8, 10) <= 25) check(!(await page.locator('.calbar').textContent()).includes('예정'), `${scheme}: 달력 보기엔 지출 예정 없음`)
    await shot('4b-calendar')
    await page.getByRole('button', { name: '주간 보기' }).click()
    await page.locator('.weekc').waitFor()
    if (scheme === 'light') await shot('4c-week')
    await page.getByRole('button', { name: '달력 보기' }).click()
    await page.getByRole('tab', { name: '월별' }).click()
    if (scheme === 'light') await shot('4d-year')
    await page.getByRole('tab', { name: '결산' }).click()
    await page.getByText('분류별 지출').waitFor()
    if (scheme === 'light') {
      await page.getByRole('button', { name: /메모 쓰기$/ }).click()
      await page.getByLabel('메모 내용').fill('자동차 보험 갱신 12/10')
      await page.getByRole('button', { name: '저장', exact: true }).click()
      await page.getByText('자동차 보험 갱신 12/10').waitFor()
    }
    await shot('4e-settle')
    await page.getByRole('tab', { name: '목록' }).click()

    // 직접 입력: 숫자판 → 완료하면 분류 창 → 하위 분류
    await page.getByRole('button', { name: '내역 추가' }).click()
    await page.locator('.pad').waitFor()
    await key(['1', '2', '00', '0'])
    if (scheme === 'light') await shot('5a-pad')
    await page.getByRole('button', { name: '완료' }).click()
    await page.locator('.cgrid').waitFor()
    if (scheme === 'light') await shot('5b-category')
    await page.locator('.cgrid button', { hasText: '교육' }).click()
    await page.locator('.sheet button.chip', { hasText: '교재비' }).click()
    await page.getByLabel('내용', { exact: true }).fill('아이 학원 교재')
    await page.getByRole('button', { name: '자산', exact: true }).click()
    await page.locator('.arow', { hasText: '생활 신용카드' }).waitFor()
    // 0.56.6: 구성원이 등록한 카드도 입력 창 'OO 것' 아래에 (고를 수 있음)
    check(await page.locator('.arow', { hasText: '엄마 국민카드' }).count() === 1 && await page.locator('.sheet .glabel', { hasText: '엄마 것' }).count() === 1,
      `${scheme}: 엄마 "나만" 카드도 내 입력 창 '엄마 것' 아래에 나옴`)
    await page.locator('.arow', { hasText: '생활 신용카드' }).click()
    await shot('5-editor')
    // 즐겨찾기: 오른쪽 위 별 → 지금 입력 넣기 → 목록에 보임
    await page.getByRole('button', { name: '즐겨찾기', exact: true }).click()
    await page.getByRole('button', { name: '지금 입력 넣기' }).click()
    await page.getByRole('button', { name: '즐겨찾기 아이 학원 교재' }).waitFor()
    if (scheme === 'light') await shot('5c-favorites')
    await page.getByRole('dialog', { name: '지출 즐겨찾기' }).getByLabel('닫기').click()
    await page.getByRole('button', { name: '저장하기' }).click()
    await page.getByText('아이 학원 교재').first().waitFor()
    const want = scheme === 'light' ? 1 : 2, rows = page.locator('.erow', { hasText: '아이 학원 교재' }).filter({ hasText: '교육 › 교재비' })
    for (let i = 0; i < 20 && await rows.count() < want; i++) await page.waitForTimeout(100)
    check(await rows.count() === want, `${scheme}: 숫자판 · 분류 창으로 저장`)

    // 계산기 + 포인트
    await page.getByRole('button', { name: '내역 추가' }).click()
    await key(['8']); await page.getByRole('button', { name: '더하기' }).click(); await key(['2'])
    check(await page.locator('.money .ex').first().textContent() === '8 + 2', `${scheme}: 계산식 표시`)
    await page.getByRole('button', { name: '모두 지우기' }).click()
    await page.getByRole('button', { name: '입력 닫기' }).click()

    // 단축어가 연 주소 (#sms=)
    const sms = '[Web발신]\n신한카드(1234)승인\n김*곡 12,000원 일시불\n' + today.slice(5).replace('-', '/') + ' 12:31 스타벅스강남점\n누적1,284,500원'
    await page.goto(`${URL}/add#sms=${encodeURIComponent(sms)}`)
    await page.getByText('확인할 거래 알림에 추가했어요').waitFor()
    check(!page.url().includes('sms='), `${scheme}: 읽은 뒤 주소에서 문자를 지움`)
    check(await page.locator('.collected .what').filter({ hasText: '12,000원' }).filter({ hasText: '스타벅스강남점' }).count() === 1, `${scheme}: 담은 값 12,000원 · 스타벅스강남점`)
    await shot('6-collected')
    // 같은 문자가 또 오면 한 번만
    await page.goto(`${URL}/add#sms=${encodeURIComponent(sms)}`)
    await page.getByText('이미 담아 둔 문자예요').waitFor()
    // 다른 문자 하나 더 (나중에 제외)
    const sms2 = `[Web발신]\nKB국민체크(5678)\n김*곡님\n${today.slice(5).replace('-', '/')} 19:41\n6,500원 이마트성수 사용`
    await page.goto(`${URL}/add#sms=${encodeURIComponent(sms2)}`)
    await page.getByText('확인할 거래 알림에 추가했어요').waitFor()
    await page.getByRole('button', { name: '가계부 열기' }).click()
    await page.locator('.ibx-banner').filter({ hasText: '2건' }).waitFor()
    check(true, `${scheme}: 홈에 '확인할 거래 알림 2건'`)
    if (scheme === 'light') await shot('6a-banner')
    await page.locator('.ibx-banner').click()
    await page.locator('.ibx').filter({ hasText: '스타벅스강남점' }).waitFor()
    check(await page.locator('.ibx').filter({ hasText: '스타벅스강남점' }).filter({ hasText: '생활 신용카드' }).count() === 1, `${scheme}: 알림함에서 카드 끝 4자리 → 생활 신용카드`)
    check((await page.evaluate(() => JSON.stringify(window.__state().inbox))).indexOf('누적') < 0, `${scheme}: 담은 알림에 원문 없음`)
    await shot('6b-inbox')
    // 0.63.0 알림 원문: 이 기기에만, 알림함 '원문 ›'
    await page.locator('.ibx').filter({ hasText: '스타벅스강남점' }).getByRole('button', { name: '알림 원문 보기' }).click()
    await page.locator('.orig-sheet .raw').filter({ hasText: today.slice(5, 7) + '/' }).filter({ hasText: '12:31 스타벅스강남점' }).waitFor()
    check(!(await page.locator('.orig-sheet .raw').textContent()).includes('누적'), `${scheme}: 원문도 잔액 · 누적 · 가린 이름은 지운 채로`)
    check((await page.locator('.orig-sheet small').textContent()).startsWith('이 기기에만 · '), `${scheme}: 알림함에서 원문 보기 (이 기기에만)`)
    if (scheme === 'light') await shot('6b-original')
    await page.locator('.sheet').getByRole('button', { name: '닫기' }).click()
    await page.locator('.orig-sheet').waitFor({ state: 'detached' })
    // 제외 → 되돌리기 → 제외
    const emart = page.locator('.ibx').filter({ hasText: '이마트성수' })
    await emart.getByRole('button', { name: '제외' }).click()
    await page.getByRole('button', { name: '되돌리기' }).click()
    await emart.waitFor()
    await emart.getByRole('button', { name: '제외' }).click()
    await emart.waitFor({ state: 'detached' })
    check(true, `${scheme}: 알림 제외 · 되돌리기`)
    // 고쳐서 저장 → 저장하면 알림에서 빠짐
    await page.locator('.ibx').filter({ hasText: '스타벅스강남점' }).getByRole('button', { name: '고쳐서 저장' }).click()
    await page.getByText('문자에서 읽었어요').waitFor()
    check((await page.locator('.money .mv').first().textContent()).includes('12,000'), `${scheme}: 문자 금액 12,000`)
    check(await page.getByRole('button', { name: '자산', exact: true }).filter({ hasText: '생활 신용카드' }).count() === 1, `${scheme}: 카드 끝 4자리 → 생활 신용카드`)
    await shot('6-sms')
    await page.getByRole('button', { name: '완료' }).click().catch(() => {})
    if (!(await page.locator('.cgrid').count())) await page.getByRole('button', { name: '분류', exact: true }).click()
    await page.locator('.cgrid button', { hasText: '식비' }).click()
    await page.locator('.sheet button.chip', { hasText: '식비 전체' }).click()
    await page.getByRole('button', { name: '저장하기' }).click()
    await page.getByText('확인할 거래 알림이 없어요').waitFor()
    check(true, `${scheme}: 저장하면 알림함이 비어요`)
    // 처리 완료 · 제외 탭: 저장함 · 제외함, 되돌리기 (앱과 같음)
    await page.getByRole('tab', { name: '처리 완료 · 제외' }).click()
    const hEmart = page.locator('.ibx-h').filter({ hasText: '이마트성수' })
    const hStar = page.locator('.ibx-h').filter({ hasText: '스타벅스강남점' })
    check((await hEmart.locator('.st').textContent()) === '제외함' && (await hStar.locator('.st').textContent()) === '저장됨', `${scheme}: 처리 내역에 저장됨 · 제외함`)
    check(await hStar.getByRole('button', { name: '저장한 내역 지우고 다시 확인 대기로' }).count() === 1, `${scheme}: 저장한 알림엔 저장 취소`)
    check(await hStar.getByRole('button', { name: '알림 원문 보기' }).count() === 1, `${scheme}: 처리 내역에서도 원문`)
    await shot('6d-inbox-history')
    await hEmart.getByRole('button', { name: '다시 확인 대기로' }).click()
    await page.getByRole('tab', { name: '확인 대기 1' }).click()
    await page.locator('.ibx').filter({ hasText: '이마트성수' }).getByRole('button', { name: '제외' }).click()
    await page.getByText('확인할 거래 알림이 없어요').waitFor()
    check(true, `${scheme}: 처리 내역에서 되돌리기 → 확인 대기`)
    await page.getByRole('button', { name: '뒤로' }).click()
    await page.getByText('스타벅스강남점').filter({ visible: true }).first().waitFor()
    check(await page.locator('.ibx-banner').count() === 0, `${scheme}: 다 확인하면 홈 알림 카드 숨김`)

    // 더보기 › 문자로 넣기 › 붙여넣기 (하나는 이미 있는 내역)
    await openMore()
    await page.getByText('정기·할부').waitFor()
    await page.getByText('문자로 넣기').click()
    await page.getByText('문자 붙여넣기').click()
    const md = today.slice(5).replace('-', '/')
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
    await page.locator('.erow').filter({ hasText: '분류 없음 · 눌러서' }).first().click()
    await page.locator('.sheet').waitFor()
    if (scheme === 'light') await shot('7b-pick')
    await page.locator('.sheet button.chip').filter({ hasText: /생활비$/ }).click()
    check(await page.getByRole('button', { name: '1건 저장' }).count() === 1, `${scheme}: 분류를 고른 1건만 저장`)
    await page.getByRole('button', { name: /건 저장/ }).click()
    await page.getByText('문자 오면 모아 두기').click()
    // 사파리 없이: 내 주소 만들기 → 단축어처럼 로그인 없이 REST 로 가린 문자를 넣으면 알림에 담기고 우편함은 비워짐
    await page.getByRole('button', { name: '내 주소 만들기' }).click()
    await page.getByText('② URL 에 붙여넣을 내 주소').waitFor()
    if (scheme === 'light') await shot('9-guide')
    const boxes = page.locator('.shortcut')
    const maskText = await boxes.nth(1).textContent(), dropAt = await boxes.nth(2).textContent()
    check(dropAt.includes('/documents/drops/') && dropAt.endsWith('/items'), `${scheme}: 단축어에 넣을 주소`)
    const amt = scheme === 'light' ? '7,700' : '8,800'
    const raw = `[Web발신]\n현대카드(1234)승인 김*곡 ${amt}원(일시불)${today.slice(5).replace('-', '/')} 08:05 파리바게뜨역삼 누적1,290,000원`
    const masked = raw.replace(new RegExp(maskText, 'g'), '')
    check(!masked.includes('1,290,000') && !masked.includes('김*곡'), `${scheme}: 가리는 식이 누적 · 이름을 지움`)
    const res = await fetch(dropAt, { method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ fields: { text: { stringValue: masked }, at: { stringValue: `${today.slice(0, 4)}년 ${+today.slice(5, 7)}월 ${+today.slice(8, 10)}일 오전 8:05` } } }) })
    check(res.status === 200, `${scheme}: 로그인 없이 우편함에 넣기`)
    const peek = await fetch(dropAt)
    check(peek.status !== 200, `${scheme}: 로그인 없이는 우편함을 못 읽음`)
    let got = null
    for (let i = 0; i < 50 && !got; i++) { await page.waitForTimeout(200); got = await page.evaluate(a => { const st = window.__state(); return st.drops.length === 0 && st.inbox.find(x => x.party === '파리바게뜨역삼' && x.amount === a) || null }, +amt.replace(',', '')) }
    check(!!got && got.time === '08:05' && got.account === '생활 신용카드', `${scheme}: 우편함 문자 → 확인할 거래 알림 (시각 · 카드 끝자리)`)
    check(!!got && JSON.stringify(got).indexOf('누적') < 0, `${scheme}: 알림에 원문 없음`)
    const admin = { Authorization: 'Bearer owner' } // 에뮬레이터 관리자 (규칙 무시)
    const left = await (await fetch(dropAt, { headers: admin })).json()
    check(!(left.documents ?? []).length, `${scheme}: 읽은 뒤 우편함 비움`)
    const realUid = await page.evaluate(() => window.__state().user.uid) // 로그인 sub 와 실제 uid 는 다름
    if (got) await fetch(`http://127.0.0.1:8085/v1/projects/demo-chagok/databases/(default)/documents/users/${realUid}/inbox/${got.id}`, { method: 'DELETE', headers: admin }) // 뒤 시험에 안 남게
    if (got) await page.waitForFunction(id => !window.__state().inbox.some(x => x.id === id), got.id)
    // 카톡 복사하고 닫기: 같은 글이 또 오면 담지 않고, 대화 글은 거름 (둘 다 우편함에선 지움)
    const post = text => fetch(dropAt, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ fields: { text: { stringValue: text } } }) })
    await post(masked); await post('4,000원만 입금해줄래?')
    let emptied = false
    for (let i = 0; i < 50 && !emptied; i++) { await page.waitForTimeout(200); emptied = !((await (await fetch(dropAt, { headers: admin })).json()).documents ?? []).length }
    await page.waitForTimeout(600)
    const again = await page.evaluate(() => window.__state().inbox.filter(x => x.party === '파리바게뜨역삼' || x.amount === 4000).length)
    check(emptied && again === 0, `${scheme}: 같은 글 다시 와도 한 번만 · 대화 글은 거름`)
    check(await page.locator('.shortcut', { hasText: '승인|결제' }).count() === 1, `${scheme}: 카톡 복사하고 닫기 안내`)
    await page.getByLabel('뒤로').click()
    await page.getByLabel('뒤로').click()
    await nav('달력')
    // 밝은 화면 차례엔 이마트를 골라 저장. 어두운 화면 차례엔 이마트가 이미 있어(같은 거래처라 분류도 채워짐) 주유소를 고름
    const [picked, skipped] = scheme === 'light' ? ['6,500', 'GS칼텍스주유소'] : ['23,000', '이마트성수']
    await page.locator('.erow', { hasText: '생활비' }).filter({ hasText: picked }).first().waitFor()
    check(await page.getByText(skipped).count() === (scheme === 'light' ? 0 : 1), `${scheme}: 고르지 않은 건 안 들어감`)

    // 통계 · 자산
    await nav('통계')
    await page.getByText('최근 6달').waitFor()
    // 0.47.0 통계 = 안드로이드: 소비 분석 · 비교 방식 · 분류별 지출 비교(이번 달 / 평균 막대)
    check(await page.getByRole('heading', { name: '소비 분석' }).count() === 1 && await page.getByText('분류별 지출 비교').count() === 1, `${scheme}: 통계 제목 · 분류별 지출 비교`)
    check(await page.locator('.st-mode button.on').textContent() === '달 전체 비교', `${scheme}: 비교 기본은 달 전체`)
    await page.locator('.st-mode button', { hasText: '오늘 날짜까지 비교' }).click()
    check(await page.evaluate(() => JSON.parse(localStorage.getItem('chagok.prefs') || '{}').statsSameDay === true), `${scheme}: 오늘 날짜까지 비교로 바꾸면 기억`)
    await page.locator('.st-mode button', { hasText: '달 전체 비교' }).click()
    // 0.56.0: 통계 이번 달 지출도 미리 적은 건 빼고 '예정 N원 빼고', 누가 썼나요 (가족 2명)
    if (+today.slice(8, 10) <= 25) check((await page.locator('.st-two').textContent()).includes('예정 7,000원 제외'), `${scheme}: 통계 이번 달 지출은 미리 적은 건 빼고`)
    check(await page.locator('.st-who .mrow').count() >= 2 && (await page.locator('.st-who').textContent()).includes('(나)'), `${scheme}: 통계 '누가 썼나요' 사람별 줄`)
    await shot('12-stats')
    await page.locator('.st-who .mrow').first().click()
    await page.getByText(/^내역 \d+건$/).first().waitFor()
    if (scheme === 'light') await shot('12c-stats-who')
    await page.keyboard.press('Escape')
    await page.waitForTimeout(300)
    await page.locator('.st-row').first().click()
    await page.getByText('하위 분류').or(page.getByText(/^내역 \d+건$/)).first().waitFor()
    if (scheme === 'light') await shot('12b-stats-sheet')
    await page.keyboard.press('Escape')
    await nav('자산')
    await page.locator('.alist').first().waitFor()
    await shot('13-assets')
    await page.getByRole('button', { name: /^\(현대\) 생활 신용카드, 자세히/ }).click()
    await page.locator('.cardface').first().waitFor()
    // 카드를 누르면 뒤집혀 이번 달 사용 · 결제일 (앱 CardSecretPanel 과 같은 정보)
    await page.locator('.sheet').getByRole('button', { name: /뒷면 보기$/ }).click()
    await page.locator('.sheet .as-flip.on').waitFor()
    check((await page.locator('.sheet .as-back').textContent()).includes('이번 달 사용'), `${scheme}: 자산 자세히 카드 뒤집기 → 이번 달 사용`)
    check(await page.locator('.sheet').getByText('내역 보기 ›').count() <= 1, `${scheme}: 자세히에 내역 줄`)
    if (scheme === 'light') await shot('13b-asset-detail')
    await page.keyboard.press('Escape')
    // 편집: − 삭제 · 순서 · 자산 추가 (앱과 같음)
    await page.getByRole('button', { name: '자산 편집' }).click()
    await page.locator('.as-er').first().waitFor()
    check(await page.getByRole('button', { name: '자산 추가' }).count() === 1 && await page.locator('.as-add').count() === 1, `${scheme}: 편집 모드는 위 추가 대신 아래 '자산 추가'`)
    if (scheme === 'light') await shot('13c-asset-edit')
    await page.getByRole('button', { name: '생활 신용카드 삭제' }).click()
    await page.locator('.sheet').getByText('(현대) 생활 신용카드 삭제').waitFor()
    check(await page.locator('.sheet').getByText('내역은 그대로, 목록에서만 빼요 (추천)').count() === 1, `${scheme}: 자산 삭제 문구 앱과 같음`)
    await page.locator('.sheet').getByRole('button', { name: '취소' }).click()
    await page.getByRole('button', { name: '편집 끝내기' }).click()
    await page.locator('.alist').first().waitFor()

    // 설정 › 테마 (라이트 기기에서 다크로 바꾸면 바로 바뀜)
    if (scheme === 'light') {
      await openMore()
      await page.getByText('설정', { exact: true }).click()
      await page.getByText('테마', { exact: true }).click()
      await page.getByRole('radio', { name: /다크/ }).click()
      check(await page.evaluate(() => document.documentElement.dataset.theme) === 'dark', 'light: 테마를 다크로 바꾸면 바로 바뀜')
      await shot('14-theme')
      await page.getByRole('radio', { name: /휴대폰 설정/ }).click()
      check(await page.evaluate(() => document.documentElement.dataset.theme) === 'light', 'light: 휴대폰 설정이면 기기를 따라감')
      await page.getByLabel('뒤로').click()
      // 0.56.6: 카드 넘기기에 구성원 카드도 (내 카드 뒤에, 'OO 카드')
      await page.getByText('자산 화면', { exact: true }).click()
      await page.getByText('카드 넘기기', { exact: true }).click()
      await page.getByLabel('뒤로').click()
      await page.getByLabel('뒤로').click()
      await nav('자산')
      await page.locator('.carousel').waitFor()
      await page.locator('.carousel').evaluate(el => { el.scrollLeft = el.scrollWidth; el.dispatchEvent(new Event('scroll')) })
      await page.getByText(/엄마 카드/).first().waitFor()
      check(await page.locator('.gh', { hasText: '엄마 것' }).filter({ hasText: '보기만' }).locator('xpath=following-sibling::*[1]').getByText('엄마 국민카드').count() === 0,
        "light: 카드 넘기기에서 엄마 카드는 아래 '엄마 것' 목록에 겹쳐 나오지 않음")
      await shot('14b-cards-theirs')
      await openMore()
      await page.getByText('설정', { exact: true }).click()
      await page.getByText('자산 화면', { exact: true }).click()
      await page.getByText('목록형', { exact: true }).click()
      await page.getByLabel('뒤로').click()
      await page.getByLabel('뒤로').click()
    }
    await nav('달력')

    // 찾기
    await page.getByRole('button', { name: '내역 찾기' }).click()
    await page.getByLabel('찾을 말').fill('스타벅스')
    await page.getByText(/찾은 내역 \d+건/).waitFor()
    if (scheme === 'light') await shot('15-search')
    await page.getByLabel('뒤로').click()

    // 엄마가 쓴 내역 → 쓴 사람 줄
    await page.getByText('장보기').first().click()
    await page.getByText('엄마가 적음', { exact: false }).waitFor()
    check(await page.getByRole('radiogroup', { name: '구성원' }).count() === 0, `${scheme}: 구성원이면 내역의 쓴 사람을 못 바꿈 (가족을 만든 사람만)`)
    if (scheme === 'light') await shot('10-edit')
    await page.getByLabel('입력 닫기').click()

    // ───── 2단계: 예산 · 정기·할부 · 할부 나누기 · 분류 관리 · 자산 추가 · 여러 건 고르기 (라이트에서 쓰고, 다크는 화면만) ─────
    const fsq = async fn => { let r; await env.withSecurityRulesDisabled(async c => { r = await fn(c.firestore(), await import('firebase/firestore')) }); return r }
    const poll = async (fn, what) => { let ok = false; for (let i = 0; i < 40 && !(ok = await fn()); i++) await page.waitForTimeout(150); check(ok, what) }
    const more = async name => { await openMore(); await page.locator('button.line', { hasText: name }).click() }
    const hex = t => Buffer.from(t, 'utf8').toString('hex').toUpperCase()
    // 가족을 만든 사람은 이미 적은 내역의 구성원을 바꿀 수 있음 (0.55.1). 잠깐 나(W)를 owner 로 두고 시험
    if (scheme === 'light') {
      const setOwner = u => fsq((db, f) => f.updateDoc(f.doc(db, `households/${HID}`), { ownerUid: u }))
      const by = () => fsq(async (db, f) => (await f.getDoc(f.doc(db, `households/${HID}/entries/e2`))).get('createdBy'))
      const myUid = await fsq(async (db, f) => Object.entries((await f.getDoc(f.doc(db, `households/${HID}`))).get('members')).find(([, m]) => m.name === '아내')?.[0])
      await setOwner(myUid)
      await page.waitForTimeout(400)
      await page.getByText('장보기').first().click()
      const grp = page.getByRole('radiogroup', { name: '구성원' })
      await grp.waitFor()
      check(await grp.getByRole('radio', { name: '엄마' }).getAttribute('aria-checked') === 'true', 'light: owner 는 수정할 때 구성원 칸이 보이고 지금 쓴 사람이 골라져 있음')
      await grp.getByRole('radio', { name: /\(나\)/ }).click()
      await shot('10b-edit-member')
      await page.getByRole('button', { name: '저장하기' }).click()
      await poll(async () => (await by()) === myUid, 'light: 구성원을 바꿔 저장하면 entries.createdBy 가 바뀜 (규칙 통과)')
      await page.getByText('장보기').first().click()
      await page.getByRole('radiogroup', { name: '구성원' }).getByRole('radio', { name: '엄마' }).click()
      await page.getByRole('button', { name: '저장하기' }).click()
      await poll(async () => (await by()) === 'A', 'light: 다시 엄마로 돌리면 createdBy = A')
      await setOwner('A')
      await page.waitForTimeout(400)
    }
    if (scheme === 'light') {
      await more('예산')
      // 0.59.1: 전체 예산 창도 지난 달 평균 (지난 달엔 식비만 있어서 같은 숫자)
      await page.getByRole('button', { name: /눌러서 바꾸기$/ }).click()
      check(await page.locator('.pm-head').getAttribute('aria-label') === '지난 2개월 평균 434,000원, 펼치기', 'light: 전체 예산 창 지난 달 평균')
      await page.locator('.pm-head').click()
      check(await page.locator('.pm-row').count() === 3, 'light: 전체 예산 창 펼치면 3줄')
      // 0.62.0: 계산기 소수점 — 예산 × 0.8
      await page.getByRole('button', { name: '모두 지우기' }).click()
      await key(['2', '00', '00', '00'])
      await page.getByRole('button', { name: '곱하기', exact: true }).click()
      await page.getByRole('button', { name: '소수점', exact: true }).click()
      await key(['8'])
      const amtTxt = (await page.locator('.amt').textContent()).replace(/\s/g, '')
      check(amtTxt.includes('2,000,000×0.8') && amtTxt.includes('=1,600,000원'), `light: 계산기 소수점 2,000,000 × 0.8 = 1,600,000 (${amtTxt})`)
      await page.getByRole('button', { name: '닫기' }).last().click()
      await page.waitForTimeout(300)
      await page.getByRole('button', { name: '식비 예산 정하기' }).click()
      // 0.59.0 시안 ②: 지난 달 평균 한 줄 → 펼치면 이번 달 + 지난 달 막대, 입력하면 초록 점선
      const pmHead = page.locator('.pm-head')
      check(await pmHead.getAttribute('aria-label') === '지난 2개월 평균 434,000원, 펼치기', `light: 분류 예산 창 지난 달 평균 (${await pmHead.getAttribute('aria-label')})`)
      await pmHead.click()
      check(await page.locator('.pm-row').count() === 3 && await page.locator('.pm-row.now').count() === 1, 'light: 펼치면 이번 달 1줄 + 지난 달 2줄')
      check(await page.locator('.pm-goal').count() === 0, 'light: 입력 전엔 점선 없음')
      await key(['3', '0', '0', '00', '0'])
      check(await page.locator('.pm-goal').count() === 3, 'light: 입력하면 줄마다 예산 점선')
      await shot('b-budget-past')
      await page.getByRole('button', { name: '저장', exact: true }).click()
      await poll(() => fsq(async (fs, { getDoc, doc }) => (await getDoc(doc(fs, `households/${HID}/budgets/${ym}_${hex('식비')}`))).get('amount') === 300000), 'light: 분류 예산 → budgets/{달}_{16진수} (안드로이드 BudgetTable 과 같은 id)')
      await page.getByLabel('뒤로').click()

      // 정기: 자동으로 입력 (오늘이 그날이라 바로 들어감)
      await more('정기·할부')
      await page.getByRole('button', { name: '정기·할부 추가' }).click()
      await page.getByText('정기지출 · 반복 내역').click()
      await page.getByLabel('일정 이름').fill('넷플릭스')
      await page.getByLabel('금액', { exact: true }).fill('17000')
      await page.getByRole('button', { name: '분류', exact: true }).click()
      await page.locator('.cgrid button', { hasText: '문화/여가' }).click()
      await shot('20-schedule-edit')
      await page.getByRole('button', { name: '저장하기' }).click()
      await page.locator('.prow', { hasText: '넷플릭스' }).filter({ hasText: '완료' }).first().waitFor()
      // 정기: 확인하고 입력 → 금액 확인 후 저장
      await page.getByRole('button', { name: '정기·할부 추가' }).click()
      await page.getByText('정기지출 · 반복 내역').click()
      await page.getByRole('button', { name: '분류', exact: true }).click()
      await page.locator('.cgrid button', { hasText: '고정지출' }).click()
      await page.locator('.sheet button.chip', { hasText: '관리비' }).click()
      check(await page.getByLabel('일정 이름').inputValue() === '관리비', 'light: 이름이 비었으면 고른 분류 이름이 들어감')
      await page.getByLabel('금액', { exact: true }).fill('180000')
      await page.getByRole('radio', { name: /^확인하고 입력/ }).click()
      await page.getByRole('button', { name: '저장하기' }).click()
      await page.getByRole('button', { name: '관리비 금액 확인하고 입력' }).waitFor()
      await shot('21-recur')
      await page.getByRole('button', { name: '관리비 금액 확인하고 입력' }).click()
      await page.getByText('정기 내역 저장').waitFor()
      await page.getByRole('button', { name: '저장하기' }).click()
      await page.locator('.prow', { hasText: '관리비' }).filter({ hasText: '완료' }).first().waitFor()
      // 0.66.0: 입력한 줄은 실제 금액 · '약' 없음, 머리는 '낸 돈 · 남은', 전체 목록은 접혀 있음
      check(!(await page.locator('.prow', { hasText: '관리비' }).filter({ hasText: '완료' }).first().innerText()).includes('약'), "light: 입력한 정기지출 줄에는 '약'이 없음")
      check((await page.locator('.rpaid').innerText()).startsWith('낸 돈 '), "light: 머리 '낸 돈 · 남은'")
      check(await page.locator('button.rfold').getAttribute('aria-expanded') === 'false' && await page.locator('button.prow', { hasText: '넷플릭스' }).count() === 0, 'light: 정기·반복 전체 목록은 접혀 있음')
      await page.getByRole('tab', { name: /^정기/ }).click()
      check((await page.locator('.card.box.first .k').innerText()).endsWith('월 정기지출'), "light: 정기 탭 머리 'N월 정기지출'")
      await page.getByRole('tab', { name: '전체' }).click()
      await fsq(async (fs, { getDocs, collection, getDoc, doc }) => {
        const sch = (await getDocs(collection(fs, `households/${HID}/schedules`))).docs.filter(d => d.id !== 's0')
        check(sch.length === 2, '정기 일정 2개')
        const KEYS = ['account', 'amount', 'anchor', 'category', 'counterparty', 'deleted', 'enabled', 'fee', 'freq', 'kind', 'mode', 'name', 'nextDate', 'note', 'owner', 'position', 'startDate', 'toAccount', 'updatedAt', 'updatedBy']
        for (const d of sch) {
          check(JSON.stringify(Object.keys(d.data()).sort()) === JSON.stringify(KEYS), `schedules 칸이 안드로이드 ScheduleDocs 와 같음: ${d.get('name')}`)
          check(d.get('freq') === 'monthly' && d.get('anchor') === +today.slice(8) && d.get('nextDate') === today && d.get('startDate') === today, `${d.get('name')}: 매월 ${+today.slice(8)}일 · 다음 날짜 오늘`)
          const run = await getDoc(doc(fs, `households/${HID}/schedule_runs/${d.id}_${today}`))
          const eid = `sch_${d.id}_${today.replace(/-/g, '')}`
          check(run.get('state') === 'done' && run.get('entry') === eid, `${d.get('name')}: schedule_runs/{일정}_{날짜} 입력됨 → ${eid.slice(0, 4)}…`)
          const en = await getDoc(doc(fs, `households/${HID}/entries/${eid}`))
          check(en.exists() && en.get('amount') === d.get('amount') && en.get('date') === today && en.get('category') === d.get('category'), `${d.get('name')}: 내역 id 가 안드로이드와 같은 sch_{일정}_{날짜}`)
        }
      })
      await page.getByLabel('뒤로').click()

      // 정기지출과 이름이 맞는 문자 → 알아서 연결 (0.51.0): 새로 적지 않고 자동으로 적힌 넷플릭스를 실제 시각 · 카드로 고침
      const nfx = `[Web발신]\n현대카드(1234)승인 김*곡 17,000원(일시불)${today.slice(5).replace('-', '/')} 09:12 넷플릭스 누적1,307,000원`
      const before = await fsq(async (fs, { getDocs, collection }) => (await getDocs(collection(fs, `households/${HID}/entries`))).size)
      const nfxOk = () => fsq(async (fs, { getDocs, collection }) => {
        const all = (await getDocs(collection(fs, `households/${HID}/entries`))).docs
        const n = all.filter(d => d.get('amount') === 17000 && d.get('date') === today && !d.get('deleted'))
        return all.length === before && n.length === 1 && n[0].id.startsWith('sch_') && n[0].get('time') === '09:12' && n[0].get('account') === '생활 신용카드'
      })
      // 0.61.0: 설정에서 정기지출 자동 연결을 끄면 맞는 문자도 알림함에 남음 → 다시 켜면 그때 연결
      await page.evaluate(() => { const k = 'chagok.prefs'; const p = JSON.parse(localStorage.getItem(k) ?? '{}'); p.recurAutoLink = false; localStorage.setItem(k, JSON.stringify(p)) })
      await page.goto(`${URL}/add#sms=${encodeURIComponent(nfx)}`)
      await page.getByText('확인할 거래 알림에 추가했어요').waitFor()
      await page.waitForTimeout(1500)
      check(await page.getByText("'넷플릭스' 정기지출을 알림과 연결했어요").count() === 0 && !(await nfxOk()), 'light: 자동 연결을 끄면 맞는 문자도 묻지 않고 합치지 않음')
      await page.goto(URL)
      await page.locator('nav.nav').waitFor()
      await openMore()
      await page.getByText('설정', { exact: true }).click()
      const sw = page.getByRole('switch', { name: '정기지출 자동 연결' })
      check(await sw.getAttribute('aria-checked') === 'false', 'light: 설정 정기지출 자동 연결 꺼짐')
      await sw.click()
      await page.getByText("'넷플릭스' 정기지출을 알림과 연결했어요").waitFor()
      check(await sw.getAttribute('aria-checked') === 'true', 'light: 다시 켜면 이름이 맞는 정기지출 문자는 묻지 않고 연결 · 알려 줌')
      await poll(nfxOk, 'light: 알아서 연결 → 넷플릭스 한 건만, 실제 시각 09:12 · 생활 신용카드로 고침')
      await page.getByLabel('뒤로').click()
      await page.getByLabel('뒤로').click()
      await page.getByRole('button', { name: /^확인할 거래 알림/ }).first().click()
      await page.getByRole('tab', { name: '처리 완료 · 제외' }).click()
      const hN = page.locator('.ibx-h').filter({ hasText: '넷플릭스' })
      check(await hN.locator('.st').textContent() === '정기지출', "light: 처리 내역에 '정기지출' 표시")
      await shot('6c-recur-auto')
      // 되돌리기 → 내역은 지우고 회차는 확인 대기, 알림도 확인 대기. 다시 자동으로 묶지 않음
      await hN.getByRole('button', { name: '정기지출 연결 되돌리기' }).click()
      await page.getByRole('tab', { name: /^확인 대기 1/ }).click()
      const nCard = page.locator('.ibx').filter({ hasText: "정기지출 '넷플릭스'와 같아요" })
      await nCard.waitFor()
      await poll(() => fsq(async (fs, { getDocs, collection }) => {
        const all = (await getDocs(collection(fs, `households/${HID}/entries`))).docs
        const runs = (await getDocs(collection(fs, `households/${HID}/schedule_runs`))).docs
        return !all.some(d => d.get('amount') === 17000 && d.get('date') === today && !d.get('deleted')) && runs.some(r => r.get('date') === today && r.get('state') === 'pending')
      }), 'light: 되돌리기 → 넷플릭스 내역 지우고 그날 회차는 확인 대기')
      await page.waitForTimeout(1200)
      check(await nCard.count() === 1, 'light: 되돌린 알림은 다시 자동으로 묶지 않음')
      check(await nCard.getByRole('button', { name: '별도 입력' }).count() === 1, 'light: 정기지출과 같은 문자엔 합치기 · 따로 적기')
      await shot('6c-recur-merge')
      await nCard.getByRole('button', { name: '합치기' }).click()
      await page.getByText('확인할 거래 알림이 없어요').waitFor()
      await poll(() => fsq(async (fs, { getDocs, collection, query, where }) => {
        const all = (await getDocs(collection(fs, `households/${HID}/entries`))).docs
        const n = all.filter(d => d.get('amount') === 17000 && d.get('date') === today && !d.get('deleted'))
        return all.length === before && n.length === 1 && n[0].id.startsWith('sch_') && n[0].get('time') === '09:12' && n[0].get('account') === '생활 신용카드'
      }), 'light: 합치기 → 넷플릭스 한 건만, 실제 시각 09:12 · 생활 신용카드로 고침')
      await page.getByLabel('뒤로').click()

      // 할부 나누기: 카드 지출 120만원 3개월
      await nav('달력')
      await page.getByRole('button', { name: '내역 추가' }).click()
      await key(['1', '2', '00', '00', '0'])
      await page.getByRole('button', { name: '완료' }).click()
      await page.locator('.cgrid button', { hasText: '생활비' }).click()
      await page.locator('.sheet button.chip', { hasText: '생활용품' }).click()
      await page.getByLabel('내용', { exact: true }).fill('냉장고')
      await page.getByRole('button', { name: '자산', exact: true }).click()
      await page.locator('.arow', { hasText: '생활 신용카드' }).click()
      await page.getByRole('radio', { name: '3개월' }).click()
      await page.locator('.ipreview').waitFor()
      await shot('22-split')
      await page.getByRole('button', { name: '저장하기' }).click()
      await poll(() => fsq(async (fs, { getDocs, collection, getDoc, doc }) => {
        const ins = (await getDocs(collection(fs, `households/${HID}/installments`))).docs
        if (ins.length !== 1) return false
        const i = ins[0]
        const KEYS = ['account', 'category', 'closed', 'counterparty', 'deleted', 'months', 'name', 'note', 'startDate', 'total', 'updatedAt', 'updatedBy']
        const part = await getDoc(doc(fs, `households/${HID}/installment_parts/${i.id}_1`))
        const en = await getDoc(doc(fs, `households/${HID}/entries/ins_${i.id}_1`))
        return JSON.stringify(Object.keys(i.data()).sort()) === JSON.stringify(KEYS) && i.get('total') === 1200000 && i.get('months') === 3
          && part.get('number') === 1 && part.get('entry') === `ins_${i.id}_1` && en.get('amount') === 400000 && en.get('account') === '생활 신용카드'
      }), 'light: 할부 3개월 → installments · installment_parts/{할부}_1 · 내역 ins_{할부}_1 (40만원)')
      await more('정기·할부')
      await page.getByRole('tab', { name: /^할부/ }).click()
      await page.locator('.prow', { hasText: '냉장고' }).first().waitFor()
      await shot('23-installments')
      // 할부로 안 묶인 회차 내역 (유산균(2/2)) → 할부로 묶기 (0.55.2)
      if (d0 <= 25) {
        check(await page.locator('.loose', { hasText: '유산균' }).count() === 1, 'light: 할부로 안 묶인 내역에 유산균(2/2)이 보임')
        await page.locator('.loose').getByRole('button', { name: '할부로 묶기' }).click()
        await poll(() => fsq(async (fs, { getDocs, collection, getDoc, doc }) => {
          const i = (await getDocs(collection(fs, `households/${HID}/installments`))).docs.find(x => x.get('name') === '유산균')
          if (!i || i.get('months') !== 2 || i.get('total') !== 14000) return false
          const p2 = await getDoc(doc(fs, `households/${HID}/installment_parts/${i.id}_2`))
          const p1 = await getDoc(doc(fs, `households/${HID}/installment_parts/${i.id}_1`))
          return p2.get('entry') === 'e6' && p1.exists() && p1.get('entry') === ''
        }), 'light: 할부로 묶기 → installments(유산균, 2개월) · 2회차는 있던 내역 e6 에 이음 · 지난 1회차는 이미 입력됨')
        check(await page.locator('.loose').count() === 0, 'light: 묶은 뒤엔 안 묶인 내역 칸이 사라짐')
      }
      await page.locator('.prow', { hasText: '냉장고' }).first().click()
      await page.getByText('한 번에 정리', { exact: false }).waitFor()
      await shot('24-installment')
      await page.getByLabel('뒤로').click()
      await page.getByLabel('뒤로').click()

      // 분류 이름 바꾸기 → 내역도 같이
      await more('분류 관리')
      await page.getByRole('button', { name: '생활비 수정' }).click()
      await page.getByLabel('분류 이름').fill('살림')
      await shot('25-category-sheet')
      await page.getByRole('button', { name: '저장', exact: true }).click()
      await page.getByRole('button', { name: '살림 하위 분류 펼치기' }).click()
      await shot('26-categories')
      await poll(() => fsq(async (fs, { getDoc, doc }) => (await getDoc(doc(fs, `households/${HID}/entries/e2`))).get('category') === '살림 › 생활용품'), 'light: 분류 이름을 바꾸면 하위 분류 · 내역도 같이 바뀜')
      await page.getByRole('button', { name: '살림 수정' }).click()
      await page.getByLabel('분류 이름').fill('생활비')
      await page.getByRole('button', { name: '저장', exact: true }).click()
      await poll(() => fsq(async (fs, { getDoc, doc }) => (await getDoc(doc(fs, `households/${HID}/entries/e2`))).get('category') === '생활비 › 생활용품'), 'light: 다시 원래 이름으로')
      await page.getByLabel('닫기').click()

      // 자산 추가 → 숨기기
      await nav('자산')
      await page.getByRole('button', { name: '자산 추가' }).click()
      await page.getByLabel('자산 이름').fill('비상금 통장')
      await page.getByRole('button', { name: '은행 고르기' }).click()
      await page.locator('.presets button', { hasText: '카카오뱅크' }).click()
      await page.locator('.sheet').getByRole('button', { name: '완료' }).click()
      await page.getByRole('tab', { name: '나만' }).click()
      await shot('27-asset-edit')
      await page.getByRole('button', { name: '저장하기' }).click()
      await poll(() => fsq(async (fs, { getDocs, collection, query, where, getDoc, doc }) => {
        const l = (await getDocs(query(collection(fs, `households/${HID}/assets`), where('name', '==', '비상금 통장')))).docs
        const me = await page.evaluate(() => window.__uidForTest?.() ?? '')
        const members = (await getDoc(doc(fs, `households/${HID}`))).get('members')
        const o = l[0]?.get('owner')
        return l.length === 1 && l[0].get('kind') === 'bank' && l[0].get('groupName') === '은행' && l[0].get('bankName') === '카카오뱅크' && l[0].get('position') === 6
          && o && o !== 'A' && members[o]?.name === '아내' && (!me || me === o)
      }), 'light: 자산 추가 "나만" → 은행 묶음 · 맨 뒤 순서 · owner = 나')
      // 엄마 것은 맨 아래 "엄마 것" · 보기만, 이름이 같으면 알려 줌
      await page.locator('.gh', { hasText: '엄마 것' }).waitFor()
      await page.getByRole('button', { name: '(국민) 엄마 국민카드, 자세히' }).click()
      await page.getByText('엄마 것이라 엄마만 고치거나 지울 수 있어요').waitFor()
      check(await page.locator('.sheet').getByRole('button', { name: /수정/ }).count() === 0, 'light: 엄마 카드는 수정 · 숨기기 · 삭제 단추 없음')
      await shot('28b-theirs')
      await page.keyboard.press('Escape')
      await page.getByRole('button', { name: '자산 추가' }).click()
      await page.getByLabel('자산 이름').fill('엄마 국민카드')
      await page.getByRole('button', { name: '저장하기' }).click()
      await page.getByText("엄마의 '엄마 국민카드'와 이름이 같아요", { exact: false }).waitFor()
      check(true, 'light: 다른 사람 자산과 이름이 같으면 알려 줌')
      await page.getByLabel('뒤로').click()
      await page.getByRole('button', { name: '(카카오뱅크) 비상금 통장, 자세히' }).click()
      await shot('28-asset-detail')
      await page.locator('.sheet').getByRole('button', { name: '숨기기' }).click()
      await page.getByText('숨긴 자산 1개 보기').waitFor()
      check(true, 'light: 자산 숨기기')

      // 여러 건 고르기: 길게 눌러 시작 → 삭제 → 되돌리기, 오늘로 복사
      await nav('달력')
      const hold = async text => {
        // 실제 손가락처럼 터치로 길게 누름
        const row = page.locator('.erow', { hasText: text }).first()
        await row.evaluate(el => el.scrollIntoView({ block: 'center' }))
        await page.waitForTimeout(100)
        const b = await row.boundingBox()
        const cdp = await ctx.newCDPSession(page), pt = [{ x: b.x + b.width / 2, y: b.y + b.height / 2 }]
        await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: pt })
        await page.waitForTimeout(650)
        await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] })
        await cdp.detach()
      }
      await hold('저녁 모임')
      await page.locator('.selhead', { hasText: '1건 선택' }).waitFor()
      await page.locator('.erow', { hasText: '장보기' }).first().evaluate(el => el.scrollIntoView({ block: 'center' }))
      await page.locator('.erow', { hasText: '장보기' }).first().click()
      await page.locator('.selhead', { hasText: '2건 선택' }).waitFor()
      check(await page.locator('.selbar .who').count() === 0, 'light: 구성원이면 고르기 막대에 쓴 사람 버튼 없음')
      await shot('29-select')
      await page.getByRole('button', { name: '삭제 2건' }).click()
      await page.getByText('2건을 삭제했어요').waitFor()
      await shot('30-undo')
      await poll(() => fsq(async (fs, { getDoc, doc }) => (await getDoc(doc(fs, `households/${HID}/entries/e5`))).get('deleted') === true), 'light: 고른 2건 삭제 (deleted true)')
      await page.getByRole('button', { name: '삭제 되돌리기' }).click()
      await page.getByText('저녁 모임').first().waitFor()
      await poll(() => fsq(async (fs, { getDoc, doc }) => (await getDoc(doc(fs, `households/${HID}/entries/e5`))).get('deleted') === false && (await getDoc(doc(fs, `households/${HID}/entries/e2`))).get('memo') === '마트'), 'light: 되돌리기 → 그대로 돌아옴')
      await hold('저녁 모임')
      await page.getByRole('button', { name: '오늘 날짜로 복사' }).click()
      await page.getByText('1건을 오늘 날짜로 복사했어요').waitFor()
      await poll(async () => await page.locator('.erow', { hasText: '저녁 모임' }).count() === 2, 'light: 오늘로 복사')
      // 0.64.0 내역 합치기: 두 '저녁 모임' → 하나로 (금액 더함, 가장 이른 내역이 바탕) → 되돌리기
      {
        const e5a = await fsq(async (fs, { getDoc, doc }) => (await getDoc(doc(fs, `households/${HID}/entries/e5`))).get('amount'))
        await hold('저녁 모임')
        await page.locator('.erow', { hasText: '저녁 모임' }).nth(1).evaluate(el => el.scrollIntoView({ block: 'center' }))
        await page.locator('.erow', { hasText: '저녁 모임' }).nth(1).click()
        await page.waitForTimeout(300)
        // 길게 누른 뒤 화면이 밀리며 다른 줄이 같이 골라졌으면 풀기
        for (const x of await page.locator('.erow.sel').filter({ hasNotText: '저녁 모임' }).all()) await x.click()
        await page.locator('.selhead', { hasText: '2건 선택' }).waitFor()
        await page.getByRole('button', { name: '고른 내역 하나로 합치기' }).click()
        const ms = page.locator('.sheet', { hasText: '2건을 하나로 합칠까요?' })
        await ms.waitFor()
        check((await ms.textContent()).includes(`${(e5a * 2).toLocaleString('ko-KR')}원`), 'light: 합치기 창에 합계 금액')
        await shot('29b-merge')
        await ms.getByRole('button', { name: '합치기', exact: true }).click()
        const mt = page.locator('.toast', { hasText: '2건을 하나로 합쳤어요' })
        await mt.waitFor()
        await poll(async () => await page.locator('.erow', { hasText: '저녁 모임' }).count() === 1 &&
          await fsq(async (fs, { getDoc, doc }) => (await getDoc(doc(fs, `households/${HID}/entries/e5`))).get('amount') === e5a * 2), 'light: 합치기 → 한 건, 금액 합계 (바탕은 먼저 쓴 내역)')
        await mt.getByRole('button', { name: /되돌리기/ }).click()
        await poll(async () => await page.locator('.erow', { hasText: '저녁 모임' }).count() === 2 &&
          await fsq(async (fs, { getDoc, doc }) => (await getDoc(doc(fs, `households/${HID}/entries/e5`))).get('amount') === e5a), 'light: 합치기 되돌리기 → 두 건 그대로')
      }
      // 0.56.0 쓴 사람 한꺼번에 바꾸기 (가족을 만든 사람만): 잠깐 나(W)를 owner 로
      {
        const setOwner = u => fsq((db, f) => f.updateDoc(f.doc(db, `households/${HID}`), { ownerUid: u }))
        const myUid = await fsq(async (db, f) => Object.entries((await f.getDoc(f.doc(db, `households/${HID}`))).get('members')).find(([, m]) => m.name === '아내')?.[0])
        const byA = () => fsq(async (db, f) => (await f.getDocs(f.collection(db, `households/${HID}/entries`))).docs.filter(d => !d.get('deleted') && d.get('createdBy') === 'A').length)
        const a0 = await byA()
        await setOwner(myUid)
        await page.waitForTimeout(1500)
        await hold('저녁 모임')
        await page.locator('.selhead', { hasText: /\d+건 선택/ }).waitFor({ timeout: 8000 })
        await page.locator('.selbar .who').click()
        await page.locator('.sel-who').waitFor()
        await shot('29b-select-who')
        await page.locator('.sel-who').getByRole('button', { name: '엄마', exact: true }).click()
        const msg = await page.getByText(/건을 엄마 내역으로 바꿨어요/).textContent()
        const n = +(msg.match(/(\d+)건을/)?.[1] ?? 0)
        await poll(async () => n > 0 && (await byA()) === a0 + n, `light: 고른 내역 쓴 사람을 엄마로 한꺼번에 (규칙 통과, ${a0}→${a0 + n})`)
        await page.locator('.toast').getByRole('button', { name: '되돌리기' }).click()
        await poll(async () => (await byA()) === a0, 'light: 쓴 사람 되돌리기')
        await setOwner('A')
        await page.waitForTimeout(400)
      }
    }
    // 화면만 (다크도)
    await nav('홈')
    const homeLeft = [await page.locator('.spend .lbl').first().textContent(), await page.locator('.spend .sp-amt').first().textContent()]
    await more('예산')
    await page.getByText('분류별 예산').waitFor()
    // 0.65.0: 위 카드는 홈과 같은 남은 예산(예정 지출까지 뺀 금액) + 쓴 돈 / 예정 지출(정기지출 · 할부)
    const budLeft = [await page.locator('.bsum .k').first().textContent(), await page.locator('.bsum .big3').textContent()]
    check(budLeft.join() === homeLeft.join(), `${scheme}: 예산 화면 남은 예산 = 홈 (${budLeft} / ${homeLeft})`)
    const blines = (await page.locator('.blines').textContent()).replace(/\s/g, '')
    check(blines.startsWith('쓴돈') && (!blines.includes('예정지출') || /정기지출\d+건|할부\d+건|미리적은내역\d+건/.test(blines)), `${scheme}: 쓴 돈 · 예정 지출 나눔 (${blines})`)
    check(await page.getByRole('button', { name: '지난달 그대로' }).count() === 0, `${scheme}: '지난달 그대로' 글자 없음`)
    if (await page.locator('.fprog').count()) {
      check(/^\d+ \/ \d+건 냄 · /.test(await page.locator('.fprog .l').textContent()), `${scheme}: 정기지출 낸 건수`)
      const fm = page.locator('button.fmore')
      if (await fm.count()) {
        const n0 = await page.locator('.card .brow .dbox').count()
        await fm.click()
        check(await page.locator('.card .brow .dbox').count() > n0 && (await fm.textContent()) === '접기', `${scheme}: 정기지출 더 보기 → 펼침`)
        await fm.click()
      }
    }
    await shot('b-budget')
    await page.getByLabel('뒤로').click()
    await more('정기·할부')
    await page.getByText('이번 달 일정').waitFor()
    await shot('r-recur')
    await page.getByLabel('뒤로').click()
    await nav('통계')
    await page.locator('button[aria-expanded]', { hasText: '정기지출' }).click()
    await page.getByText('정기 일정 관리').waitFor()
    await shot('s-fixed')
    if (scheme === 'dark' && d0 >= 3) {
      // 회차 창 (0.51.0): 자동이체 문자(이름이 달라 자동 연결 안 됨) → 홈 '정수기 구독료' 줄 → 맞을 만한 알림과 연결 → 이름 기억
      const cw = `[국민] ${today.slice(5).replace('-', '/')} 09:02 자동이체 48,900원 코웨이 잔액 1,234,567원`
      await page.goto(`${URL}/add#sms=${encodeURIComponent(cw)}`)
      await page.getByText('확인할 거래 알림에 추가했어요').waitFor()
      await page.getByRole('button', { name: '가계부 열기' }).click()
      await nav('홈')
      await page.locator('.drow', { hasText: '정수기 구독료' }).first().click()
      const sh = page.locator('.sheet', { hasText: '맞을 만한 알림' })
      await sh.waitFor()
      const cand = sh.locator('.oc-cand', { hasText: '코웨이' })
      check((await cand.textContent()).includes('금액이 같아요 · 2일 늦게'), 'dark: 회차 창에 맞을 만한 알림 · 이유 (금액이 같아요 · 2일 늦게)')
      check(await sh.getByRole('button', { name: '이대로 입력' }).count() === 1 && await sh.getByRole('button', { name: '금액 고치기' }).count() === 1
        && await sh.getByRole('button', { name: '이번 회차 건너뛰기' }).count() === 1, 'dark: 회차 창에 이대로 입력 · 금액 고치기 · 이번 달 건너뛰기')
      await shot('4j-occurrence')
      await cand.getByRole('button', { name: '이 알림과 연결' }).click()
      await page.getByText('알림과 연결했어요').waitFor()
      await poll(() => fsq(async (fs, { getDoc, doc }) => {
        const run = await getDoc(doc(fs, `households/${HID}/schedule_runs/s0_${day(d0 - 2)}`))
        const sc = await getDoc(doc(fs, `households/${HID}/schedules/s0`))
        const en = run.get('entry') ? await getDoc(doc(fs, `households/${HID}/entries/${run.get('entry')}`)) : null
        return run.get('state') === 'done' && sc.get('counterparty') === '코웨이' && sc.get('name') === '정수기 구독료' && en?.get('amount') === 48900 && en?.get('time') === '09:02'
      }), "dark: 연결 → 회차 입력됨 · 정기지출 거래처에 '코웨이' 기억 · 실제 시각")
      check(await page.locator('.drow', { hasText: '정수기 구독료' }).locator('.dbox.w').count() === 0, 'dark: 연결하면 미확인 표시가 사라짐')
      // 누구 것 (0.52.0): 정기지출을 엄마 것으로 → 엄마 카드도 고를 수 있고, 서버 owner, 목록 · 홈에 이름
      await more('정기·할부')
      await openAll()
      await page.locator('button.prow', { hasText: '정수기 구독료' }).click()
      const ownGroup = page.getByRole('radiogroup', { name: '소유자' })
      check(await ownGroup.getByRole('radio', { name: '가족 공통' }).getAttribute('aria-checked') === 'true', 'dark: 기존 정기지출은 가족 공통')
      check(await page.getByLabel('알림 이름', { exact: true }).inputValue() === '코웨이', "dark: 편집 화면 '알림 이름'에 기억한 가게 이름 (0.54.0)")
      await ownGroup.getByRole('radio', { name: '엄마' }).click()
      await page.getByRole('button', { name: '자산', exact: true }).click()
      await page.locator('.arow', { hasText: '엄마 국민카드' }).click()
      await shot('r-owner')
      await page.getByRole('button', { name: '저장하기' }).click()
      await poll(() => fsq(async (fs, { getDoc, doc }) => {
        const sc = await getDoc(doc(fs, `households/${HID}/schedules/s0`))
        return sc.get('owner') === 'A' && sc.get('account') === '엄마 국민카드'
      }), 'dark: 정기지출 누구 것 → schedules.owner (안드로이드와 같은 칸), 엄마 카드 고름')
      await openAll()
      check(await page.locator('button.prow', { hasText: '정수기 구독료' }).filter({ hasText: '엄마 · ' }).count() === 1, "dark: 정기 목록에 '엄마 · …'")
      // 이미 적은 내역 자동 연결 (0.53.0, 시안 ①): 따로 적어 둔 내역이 확인 전 회차와 금액 · 날짜가 같으면 알아서 연결 + 되돌리기
      const gd = day(d0 - 1), runPath = `households/${HID}/schedule_runs/s9_${gd}`
      await fsq(async (fs, { setDoc, doc, serverTimestamp }) => {
        await setDoc(doc(fs, `households/${HID}/schedules/s9`), { name: '가전 구독', kind: 0, amount: 33000, category: '고정지출', account: '생활비통장', freq: 'monthly',
          anchor: d0 - 1, nextDate: gd, mode: 'confirm', enabled: true, deleted: false, toAccount: '', note: '', counterparty: '', fee: 0, startDate: gd, position: 9, owner: '',
          updatedAt: serverTimestamp(), updatedBy: 'A' })
        await setDoc(doc(fs, `households/${HID}/entries/e9`), { kind: 0, amount: 33000, category: '주거/통신 › 가전구독', note: 'LG전자구독료', date: gd, account: '생활비통장',
          toAccount: '', counterparty: '', fee: 0, memo: '', remark: '', time: '', tags: '', autoDebit: false, createdAt: Date.now(), createdBy: 'A', deleted: false, updatedAt: serverTimestamp(), updatedBy: 'A' })
      })
      const linkToast = page.locator('.toast', { hasText: "'LG전자구독료' 내역을 가전 구독으로 연결했어요" })
      await linkToast.waitFor()
      await poll(() => fsq(async (fs, { getDoc, doc }) => { const r = await getDoc(doc(fs, runPath)); return r.get('state') === 'done' && r.get('entry') === 'e9' }),
        'dark: 이미 적은 내역 → 확인 전 회차와 알아서 연결 (schedule_runs.entry = 내역 id)')
      await shot('r-entrylink')
      await linkToast.getByRole('button', { name: '되돌리기' }).click()
      await poll(() => fsq(async (fs, { getDoc, doc }) => (await getDoc(doc(fs, runPath))).get('deleted') === true), 'dark: 토스트 되돌리기 → 회차 기록을 지움(원래 없었음)')
      await page.waitForTimeout(1500)
      check(await fsq(async (fs, { getDoc, doc }) => (await getDoc(doc(fs, runPath))).get('deleted') === true), 'dark: 되돌린 내역은 다시 알아서 안 묶음')
      // 정기·할부 일정 줄 → 회차 창 '이미 적은 내역' → 연결 · 이름 기억 → 연결 풀기 → 건너뛰기 → 건너뛰기 취소
      const gRow = page.locator('.prow button.r', { hasText: '가전 구독' })
      await gRow.click()
      let gs = page.locator('.sheet', { hasText: '기존 내역' })
      await gs.waitFor()
      const gc = gs.locator('.oc-cand', { hasText: 'LG전자구독료' })
      check((await gc.textContent()).includes('금액이 같아요 · 같은 날'), 'dark: 회차 창에 이미 적은 내역 · 이유')
      await shot('4k-occurrence-entry')
      await gc.getByRole('button', { name: '이 내역과 연결' }).click()
      await page.getByText('기존 내역과 연결했어요').waitFor()
      await poll(() => fsq(async (fs, { getDoc, doc }) => {
        const r = await getDoc(doc(fs, runPath)), sc = await getDoc(doc(fs, `households/${HID}/schedules/s9`))
        return r.get('state') === 'done' && r.get('entry') === 'e9' && r.get('deleted') === false && sc.get('counterparty') === 'LG전자구독료'
      }), "dark: 내역과 연결 → 회차 입력됨 · 정기지출 거래처에 'LG전자구독료' 기억")
      await gRow.click()
      gs = page.locator('.sheet', { hasText: '연결된 내역' })
      await gs.waitFor()
      await gs.getByRole('button', { name: '이 내역과 연결 풀기' }).click()
      await poll(() => fsq(async (fs, { getDoc, doc }) => (await getDoc(doc(fs, runPath))).get('state') === 'pending'), 'dark: 연결 풀기 → 확인 대기')
      await gRow.click()
      gs = page.locator('.sheet', { hasText: '맞을 만한 알림' })
      await gs.getByRole('button', { name: '이번 회차 건너뛰기' }).click()
      await poll(() => fsq(async (fs, { getDoc, doc }) => (await getDoc(doc(fs, runPath))).get('state') === 'skipped'), 'dark: 건너뛰기')
      await gRow.click()
      await page.locator('.sheet').getByRole('button', { name: '건너뛰기 취소' }).click()
      await poll(() => fsq(async (fs, { getDoc, doc }) => (await getDoc(doc(fs, runPath))).get('state') === 'pending'), 'dark: 건너뛰기 취소 → 확인 대기')
      // 0.64.0 정기지출 지난 내역 (시안 ④): 내역 없음 → 회차 창에서 연결 → 금액이 보임
      await openAll()
      await page.locator('button.prow', { hasText: '가전 구독' }).click()
      const past = page.locator('.card.past')
      await past.waitFor()
      await past.getByRole('button', { name: /내역 없음, 연결하기/ }).first().click()
      await page.locator('.sheet', { hasText: '기존 내역' }).getByRole('button', { name: '이 내역과 연결' }).first().click()
      await past.locator('.hrow', { hasText: '33,000' }).waitFor()
      check((await past.textContent()).includes('최근 1회 평균'), 'dark: 지난 내역 → 연결한 회차 금액 · 평균')
      await poll(() => fsq(async (fs, { getDoc, doc }) => (await getDoc(doc(fs, runPath))).get('entry') === 'e9'), 'dark: 지난 내역 연결 → schedule_runs.entry')
      await shot('r-history')
      await page.getByLabel('뒤로').click()
      await page.getByLabel('뒤로').click()
      // 0.64.0 내역에서 정기지출 연결 (시안 ③): '정기' 표시 → 편집 화면 정기지출 줄 → 풀기 → 연결하기 › 추천 회차
      await nav('달력')
      const lg = page.locator('.erow', { hasText: 'LG전자구독료' }).first()
      await lg.evaluate(el => el.scrollIntoView({ block: 'center' }))
      check(await lg.locator('.rbadge').count() === 1, "dark: 정기지출에 묶인 내역은 목록에 '정기'")
      await lg.click()
      const rr = page.locator('.recurrow')
      await rr.filter({ hasText: '가전 구독' }).waitFor()
      await rr.getByRole('button', { name: '정기지출 연결 풀기' }).click()
      await poll(() => fsq(async (fs, { getDoc, doc }) => (await getDoc(doc(fs, runPath))).get('state') === 'pending'), 'dark: 편집 화면에서 연결 풀기 → 확인 대기')
      await rr.getByRole('button', { name: '정기지출과 연결하기' }).click()
      const sl = page.locator('.sheet', { hasText: '어느 정기지출의 회차인가요?' })
      const best = sl.locator('.slot', { hasText: '가전 구독' }).first()
      await best.waitFor()
      check(await best.locator('.pill', { hasText: '추천' }).count() === 1, "dark: 이름 · 금액이 맞는 회차에 '추천'")
      await shot('r-slots')
      await best.click()
      await poll(() => fsq(async (fs, { getDoc, doc }) => { const r = await getDoc(doc(fs, runPath)); return r.get('state') === 'done' && r.get('entry') === 'e9' }), 'dark: 내역 → 정기지출 회차 연결 (입력됨)')
      await rr.filter({ hasText: '회차' }).waitFor()
      await page.getByLabel('입력 닫기').click()
    }
    if (scheme === 'dark') {
      // 내 이름 바꾸기 (구성원은 내 이름만)
      await openMore()
      await page.locator('button.card.fam').click()
      await page.getByRole('button', { name: '이름 바꾸기' }).click()
      check(await page.getByLabel('가족 이름').count() === 0, 'dark: 구성원에게는 가족 이름 칸이 없음')
      await page.getByLabel('가족에게 보일 내 이름').fill('딸')
      await shot('f-rename')
      await page.getByRole('button', { name: '저장', exact: true }).click()
      await page.getByText('이름을 바꿨어요').waitFor()
      await page.locator('.card', { hasText: '딸' }).first().waitFor()
      await page.getByLabel('뒤로').click()
    }
    await nav('달력')

    // 인터넷 끊김 → 적어 두면 연결될 때 올라감
    await ctx.setOffline(true)
    await page.getByRole('button', { name: '내역 추가' }).click()
    await page.locator('.pad').waitFor()
    await key(['4', '5', '00'])
    await page.getByRole('button', { name: '완료' }).click()
    await page.locator('.cgrid button', { hasText: '교육' }).click()
    await page.locator('.sheet button.chip', { hasText: '교재비' }).click()
    await page.getByRole('button', { name: '자산', exact: true }).click()
    await page.locator('.arow', { hasText: '생활 신용카드' }).click()
    await page.getByLabel('내용', { exact: true }).fill('커피')
    await page.getByRole('button', { name: '저장하기' }).click()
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
    check(joined.length === 2 && joined.every(([, m]) => m.invite === 'ABCD2345'), '구성원으로 들어감 (안드로이드와 같은 쓰기)')
    check(JSON.stringify(joined.map(([, m]) => m.name).sort()) === JSON.stringify(['딸', '아내']), '내 이름 바꾸기 → members.{uid}.name (안드로이드 renameMember 와 같은 칸)')
    const uids = new Set(joined.map(([u]) => u))
    for (const u of uids) {
      const meta = await getDoc(doc(fs, `users/${u}/meta/chagok`))
      check(meta.get('householdId') === HID, 'users/{uid}/meta/chagok 에 가족 id (cal. 이 찾는 곳)')
    }
    const mine = all.docs.filter(d => uids.has(d.get('createdBy')))
    const web = mine.filter(d => !/^(sch|ins)_/.test(d.id))
    check(web.length === 9, `웹 내역: 화면마다 4건 (입력 · 문자 · 붙여넣기 · 인터넷 끊김) + 오늘로 복사 1  실제 ${web.length}`)
    const occ = +today.slice(8, 10) >= 3 ? 1 : 0 // 회차 창에서 연결한 정수기 구독료 (시험용 일정 id 's0')
    check(mine.length - web.length === 3 + occ, `정기 2건 + 할부 1회차${occ ? ' + 회차 창 1건' : ''}  실제 ${mine.length - web.length}`)
    for (const d of mine) {
      const keys = Object.keys(d.data()).sort()
      check(JSON.stringify(keys) === JSON.stringify(ANDROID_KEYS), `칸 이름이 안드로이드와 같음: ${d.get('note') || d.get('counterparty')}`)
      check(Number.isInteger(d.get('amount')) && Number.isInteger(d.get('createdAt')) && typeof d.get('kind') === 'number', '숫자 칸은 정수')
      check(d.get('updatedBy') === d.get('createdBy') && d.get('deleted') === false && !('photoUri' in d.data()), 'updatedBy = 나 · deleted false · 사진 칸 없음')
      check(/^[0-9a-f]{32}$/.test(d.id) || /^(sch|ins)_([0-9a-f]{32}|s0)_\d+$/.test(d.id), 'id 는 안드로이드와 같은 32자 (정기 · 할부는 sch_ · ins_)')
    }
    const notes = (await getDocs(collection(fs, `households/${HID}/notes`))).docs
    check(notes.length === 1 && JSON.stringify(Object.keys(notes[0].data()).sort()) === JSON.stringify(['body', 'deleted', 'month', 'updatedAt', 'updatedBy']) && notes[0].get('month') === ym,
      '월 메모: 안드로이드 NoteTable 과 같은 칸')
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
