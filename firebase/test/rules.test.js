// firestore.rules 시험 (에뮬레이터). 실행: firebase/ 에서 npm i 후 npm test
const { test, before, after, beforeEach } = require('node:test');
const fs = require('node:fs');
const path = require('node:path');
const { initializeTestEnvironment, assertSucceeds, assertFails } = require('@firebase/rules-unit-testing');
const { doc, getDoc, setDoc, updateDoc, deleteDoc, deleteField, collection, getDocs, Timestamp } = require('firebase/firestore');

let env;
const HID = 'h1';
const now = () => Timestamp.now();
const inHours = (h) => Timestamp.fromMillis(Date.now() + h * 3600_000);

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-chagok',
    firestore: { rules: fs.readFileSync(path.join(__dirname, '../../firestore.rules'), 'utf8'), host: '127.0.0.1', port: 8085 },
  });
});
after(async () => { await env.cleanup(); });
beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'households', HID), {
      name: '우리집', ownerUid: 'mom', createdAt: now(), updatedAt: now(),
      members: { mom: { name: '엄마', role: 'owner', joinedAt: now() }, dad: { name: '아빠', role: 'member', joinedAt: now() } },
    });
    await setDoc(doc(db, 'households', HID, 'schedules', 's1'), { name: '통신비', updatedBy: 'mom', updatedAt: now() });
    await setDoc(doc(db, 'invites', 'K7QXM2PA'), { hid: HID, createdBy: 'mom', expiresAt: inHours(24) });
    await setDoc(doc(db, 'invites', 'OLDCODE2'), { hid: HID, createdBy: 'mom', expiresAt: Timestamp.fromMillis(Date.now() - 1000) });
  });
});
const as = (uid) => env.authenticatedContext(uid).firestore();
const anon = () => env.unauthenticatedContext().firestore();
const H = (db) => doc(db, 'households', HID);

test('cal. 기존 규칙: 본인 users 만', async () => {
  await assertSucceeds(setDoc(doc(as('mom'), 'users/mom/meta/chagok'), { householdId: HID }));
  await assertFails(getDoc(doc(as('dad'), 'users/mom/meta/chagok')));
  await assertFails(setDoc(doc(as('dad'), 'users/mom/events/e1'), { a: 1 }));
});

test('가족 문서: 구성원만 읽기, 목록 금지', async () => {
  await assertSucceeds(getDoc(H(as('dad'))));
  await assertFails(getDoc(H(as('kid'))));
  await assertFails(getDoc(H(anon())));
  await assertFails(getDocs(collection(as('mom'), 'households')));
});

test('가족 만들기: 나만 owner', async () => {
  const ok = { name: '새집', ownerUid: 'kid', createdAt: now(), updatedAt: now(), members: { kid: { name: '지우', role: 'owner', joinedAt: now() } } };
  await assertSucceeds(setDoc(doc(as('kid'), 'households', 'h2'), ok));
  await assertFails(setDoc(doc(as('kid'), 'households', 'h3'), { ...ok, ownerUid: 'mom' }));
  await assertFails(setDoc(doc(as('kid'), 'households', 'h4'), { ...ok, members: { ...ok.members, mom: { name: '엄마', role: 'member' } } }));
});

test('참여: 유효한 코드로 자기만 member', async () => {
  const kid = as('kid');
  await assertFails(updateDoc(H(kid), { 'members.kid': { name: '지우', role: 'member', joinedAt: now(), invite: 'OLDCODE2' }, updatedAt: now() })); // 만료
  await assertFails(updateDoc(H(kid), { 'members.kid': { name: '지우', role: 'member', joinedAt: now(), invite: 'NOPE2345' }, updatedAt: now() })); // 없는 코드
  await assertFails(updateDoc(H(kid), { 'members.kid': { name: '지우', role: 'owner', joinedAt: now(), invite: 'K7QXM2PA' }, updatedAt: now() })); // owner 로
  await assertFails(updateDoc(H(kid), { 'members.kid': { name: '지우', role: 'member', joinedAt: now(), invite: 'K7QXM2PA' }, 'members.friend': { name: '친구', role: 'member' }, updatedAt: now() })); // 남도 같이
  await assertFails(updateDoc(H(kid), { 'members.kid': { name: '지우', role: 'member', joinedAt: now(), invite: 'K7QXM2PA' }, name: '내집' })); // 다른 칸
  await assertSucceeds(updateDoc(H(kid), { 'members.kid': { name: '지우', role: 'member', joinedAt: now(), invite: 'K7QXM2PA' }, updatedAt: now() }));
  await assertSucceeds(getDoc(doc(kid, 'households', HID, 'schedules', 's1')));
});

test('구성원: 역할 바꾸기·남 내보내기 불가, 이름·나가기는 가능', async () => {
  const dad = as('dad');
  await assertFails(updateDoc(H(dad), { 'members.dad.role': 'owner' }));
  await assertFails(updateDoc(H(dad), { 'members.mom': deleteField() }));
  await assertFails(updateDoc(H(dad), { name: '아빠집' }));
  await assertFails(deleteDoc(H(dad)));
  await assertSucceeds(updateDoc(H(dad), { 'members.dad.name': '아빠곰', updatedAt: now() }));
  await assertSucceeds(updateDoc(H(dad), { 'members.dad': deleteField(), updatedAt: now() }));
  await assertFails(getDoc(doc(dad, 'households', HID, 'schedules', 's1')));
});

test('owner: 내보내기·이름 바꾸기·없애기 가능, 남 추가·역할 변경·혼자 나가기 불가', async () => {
  const mom = as('mom');
  await assertFails(updateDoc(H(mom), { 'members.kid': { name: '지우', role: 'member' } }));
  await assertFails(updateDoc(H(mom), { 'members.dad.role': 'owner' }));
  await assertFails(updateDoc(H(mom), { 'members.mom': deleteField() }));
  await assertSucceeds(updateDoc(H(mom), { name: '행복한집', updatedAt: now() }));
  await assertSucceeds(updateDoc(H(mom), { 'members.dad': deleteField(), updatedAt: now() }));
  await assertSucceeds(deleteDoc(H(mom)));
});

test('가계부 자료: 구성원만, updatedBy 는 나, 문서 지우기는 owner', async () => {
  const s = (db) => doc(db, 'households', HID, 'schedules', 's2');
  await assertSucceeds(setDoc(s(as('dad')), { name: '보험', updatedBy: 'dad', updatedAt: now() }));
  await assertFails(setDoc(s(as('dad')), { name: '보험', updatedBy: 'mom', updatedAt: now() }));
  await assertFails(setDoc(s(as('kid')), { name: '보험', updatedBy: 'kid', updatedAt: now() }));
  await assertFails(getDocs(collection(as('kid'), 'households', HID, 'schedules')));
  await assertSucceeds(getDocs(collection(as('dad'), 'households', HID, 'schedules')));
  await assertSucceeds(updateDoc(s(as('dad')), { deleted: true, updatedBy: 'dad', updatedAt: now() }));
  await assertFails(deleteDoc(s(as('dad'))));
  await assertSucceeds(deleteDoc(s(as('mom'))));
});

test('초대 코드: 코드로 한 건만, 목록 금지, owner 가 만들고 만든 사람이 지움', async () => {
  await assertSucceeds(getDoc(doc(as('kid'), 'invites', 'K7QXM2PA')));
  await assertFails(getDoc(doc(anon(), 'invites', 'K7QXM2PA')));
  await assertFails(getDocs(collection(as('kid'), 'invites')));
  await assertSucceeds(setDoc(doc(as('mom'), 'invites', 'ABCD2345'), { hid: HID, createdBy: 'mom', expiresAt: inHours(24) }));
  await assertFails(setDoc(doc(as('mom'), 'invites', 'abcd2345'), { hid: HID, createdBy: 'mom', expiresAt: inHours(24) })); // 형식
  await assertFails(setDoc(doc(as('mom'), 'invites', 'ABCD2346'), { hid: HID, createdBy: 'mom', expiresAt: inHours(72) })); // 너무 김
  await assertFails(setDoc(doc(as('dad'), 'invites', 'ABCD2347'), { hid: HID, createdBy: 'dad', expiresAt: inHours(24) })); // owner 만
  await assertFails(setDoc(doc(as('mom'), 'invites', 'K7QXM2PA'), { hid: HID, createdBy: 'mom', expiresAt: inHours(24) })); // 덮어쓰기
  await assertFails(deleteDoc(doc(as('dad'), 'invites', 'K7QXM2PA')));
  await assertSucceeds(deleteDoc(doc(as('mom'), 'invites', 'K7QXM2PA')));
});

test('한 번에 400건 올리기 (batch 안 get() 호출 한도)', async () => {
  const { writeBatch, serverTimestamp } = require('firebase/firestore');
  const db = as('dad');
  const b = writeBatch(db);
  for (let i = 0; i < 400; i++) {
    const col = ['entries', 'categories', 'assets', 'budgets', 'schedule_runs'][i % 5];
    b.set(doc(db, 'households', HID, col, 'd' + i), { amount: i, updatedBy: 'dad', updatedAt: serverTimestamp(), deleted: false });
  }
  await assertSucceeds(b.commit());
  // 남의 이름으로 올리기는 안 됨
  const bad = writeBatch(db);
  bad.set(doc(db, 'households', HID, 'entries', 'x'), { updatedBy: 'mom', updatedAt: serverTimestamp() });
  await assertFails(bad.commit());
});
