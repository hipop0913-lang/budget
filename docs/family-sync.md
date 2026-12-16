# 가족 가계부 (Firebase 동기화) 설계

상태: **2단계 끝 (0.13.0) — 실기기·콘솔 확인 대기** · 2026-12-04

차곡을 Firebase(Firestore)에 연결해 가족이 함께 쓰는 가계부로 만든다. 같은 프로젝트(`calendar-41ed7`)를 쓰는
일정 앱 cal.은 가족 가계부의 **정기지출(schedules)** 을 읽어 브리핑에 보여 준다.

- 시안: `docs/design/newapp-mock-family-1.png` ~ `-4.png`
- 보안 규칙: 저장소 루트 `firestore.rules` (cal. 규칙 포함 전체본) · 시험 `firebase/test/rules.test.js`

---

## 1. 원칙

| 원칙 | 어떻게 |
|---|---|
| 로컬 우선 | Room 이 원본. 화면은 Room 만 본다. 동기화는 뒤에서 Room ↔ Firestore 를 맞출 뿐 |
| 막지 않음 | 로그인 안 함 · 설정 파일 없음 · 오프라인 · 동기화 오류 → 모두 지금처럼 기기 안에서 그대로 쓸 수 있음 |
| 덮어쓰지 않음 | 가족을 만들 때 기존 내역을 올릴지 물어봄. 들어갈 때는 묻지 않되 폰에 있던 내역은 먼저 백업 파일로 저장 |
| 개인정보 | 카드번호·CVC(`CardVault`), 알림 원문(`inbox`), 영수증 사진은 올리지 않음. 로그에 금액·내용·지출처를 남기지 않음 |
| 파괴적 마이그레이션 금지 | Room 4 → 5 Migration 작성, `MigrationTest` 로 확인 |

## 2. Firestore 구조

제안해 주신 구조를 그대로 쓰되, 아래 **★** 는 바꾸거나 더한 부분입니다(이유 함께).

```
households/{hid}                         { name, ownerUid, members: { uid: { name, role, joinedAt, invite? } }, createdAt, updatedAt }
households/{hid}/entries/{uid}           내역
households/{hid}/categories/{uid}
households/{hid}/asset_groups/{uid}      ★ 자산 묶음 (자산이 groupName 으로 가리킴)
households/{hid}/assets/{uid}            카드번호·CVC 없음 (last4 는 올림 — 아래 '결정할 것'). ★ owner: "" 가족 공통 · uid 면 그 사람 것
households/{hid}/budgets/{month}_{HEX}   ★ HEX = 분류 이름 UTF-8 의 16진수 대문자 ("교통/차량" 의 '/' 때문). 문서: { month, category, amount }
households/{hid}/schedules/{uid}         정기지출·반복 내역  ← cal. 이 읽음
households/{hid}/schedule_runs/{sid}_{date}  ★ 그날 처리 기록 { schedule: 일정uid, date, state: pending|skipped|done, entry: 내역uid }
                                         (0.48.0) done 의 entry 는 정기지출이 만든 sch_ 내역뿐 아니라, 따로 적어 둔 내역 uid 일 수도 있음(이미 적은 내역 연결)
households/{hid}/installments/{uid}
households/{hid}/installment_parts/{iid}_{n}  { installment: 할부uid, number, entry: 내역uid, date }
households/{hid}/favorites/{uid}
households/{hid}/notes/{uid}
households/{hid}/config/ledger           ★ { monthStart, weekStart } 달 시작일·주 시작 요일 (가족이 같은 기준으로 봐야 함)
invites/{code}                           { hid, createdBy, expiresAt, householdName, inviterName, memberCount }  (뒤 셋은 참여 전 미리 보기용)
users/{uid}/meta/chagok                  { householdId, updatedAt }   ← cal. 이 hid 를 찾는 곳
users/{uid}/inbox/{id}                   { kind, amount, party, date, time, dateFromText, account, salary, receivedAt, hid }
                                         ← 웹 단축어가 담은 '확인할 거래 알림' (문자 원문 없음, 본인만)
```

모든 가계부 문서 공통 칸: `updatedAt`(서버 시각), `updatedBy`(uid), `deleted`(bool). 내역은 `createdBy`(uid) 도.

### ★ 바꾼 점과 이유

1. **문서 id = 전역 id(uid 문자열)**. Room 의 Long id 는 기기마다 겹치므로 동기화 대상 표에 `uid` 칸을 더하고
   기존 행은 Migration 에서 무작위 값으로 채운다. 서로 가리키는 칸(`schedule_runs.scheduleId`,
   `installment_parts.entryId` 등)은 기기 안에서는 Long 그대로 두고, **올릴 때 uid 로 바꾸고 받을 때 되돌린다**.
   (표 구조를 크게 바꾸지 않아 기존 코드·백업과 맞음)
2. **자동으로 생기는 내역은 정해진 id** — 정기지출 `sch_{scheduleUid}_{YYYYMMDD}`, 할부 `ins_{installmentUid}_{n}`.
   지금은 앱을 열 때마다 `RecurRunner` 가 그날 온 정기지출·할부를 입력한다. 가족 폰 두 대가 각각 열면
   **같은 내역이 두 번** 생기는데, 같은 id 를 쓰면 같은 문서로 합쳐져 한 건만 남는다.
3. **schedule_runs 공유** — '확인하고 입력' 정기지출을 엄마가 확인하면 아빠 폰에서도 대기 목록에서 빠져야 한다.
4. **asset_groups, config/ledger 추가** — 자산 화면 묶음과 달 시작일이 기기마다 다르면 합계가 달라 보인다.
5. **budgets id 인코딩** — 분류 이름에 `/` 가 있어(교통/차량) 그대로 문서 id 로 못 쓴다.
6. **초대 코드 8자리(영문 대문자+숫자, 0·O·1·I 제외)** — 규칙상 로그인한 누구나 코드로 한 건을 읽을 수 있으므로
   6자리 숫자(100만 개)는 짧은 시간에 다 시도해 볼 수 있다. 8자리는 약 1조 개. 유효 24시간(규칙에서 최대 2일), 관리자만 만듦.

### 이름으로 가리키는 칸

내역의 분류·자산은 지금처럼 **이름 문자열**(`"식비 › 점심식대"`, `"생활 신용카드"`)로 가리킨다. 그대로 올린다.
분류·자산 이름이 바뀌면 지금처럼 해당 내역들도 고쳐 쓰므로 그 내역들이 함께 올라간다.
이름이 같은 분류·자산이 두 폰에서 따로 생기면(Room 의 이름 유일 색인) 받는 쪽에서 **하나로 합친다**(먼저 올라간 uid 를 씀).

## 3. cal. 이 읽는 정기지출 규격 (지킴)

`households/{hid}/schedules/{id}`

| 필드 | 형식 | 차곡에서 |
|---|---|---|
| name | string | `ScheduleEntity.name` |
| kind | number | `Kind` 그대로 (0 지출 · 1 수입 · 2 이체) |
| amount | number | 원 단위 |
| category | string | 분류 전체 경로 |
| account | string | 자산 이름 |
| freq | string | daily · weekly · monthly · yearly |
| anchor | number | 매월 1~31 · 매주 1(월)~7(일) · 매년 MMDD |
| nextDate | string | `YYYY-MM-DD`, Asia/Seoul — 아래 참고 |
| mode | string | auto · confirm |
| enabled | bool | |
| deleted | bool | |
| updatedAt | timestamp | 서버 시각 |

규격 밖 칸(cal. 은 무시해도 됨): `toAccount, note, counterparty, fee, startDate, position, owner, updatedBy`. `owner`(0.47.0)는 누구 것인지: "" 가족 공통, uid 면 그 구성원 것.

### nextDate 를 '항상 최신'으로

지금 기기 안의 `nextDate` 는 "아직 처리 안 한 다음 날"이라, 오늘 통신비를 입력하고 나면 **오늘이 아닌 다음 달**이 된다.
cal. 브리핑이 "오늘 통신비 빠져나감"을 보여 주려면 오늘이 들어 있어야 하므로, **올리는 값은 이렇게 정한다**:

> `nextDate` = 시작일과 오늘(Asia/Seoul) 중 늦은 날부터 따져 **오늘 또는 그 뒤에 처음 돌아오는 날**

- 정기지출을 만들고·고치고·끄고·켤 때 올림
- 날이 바뀌면 다시 계산해 올림: 앱을 열 때 + **하루 한 번 WorkManager** (앱을 안 열어도)
- 가족 폰이 모두 꺼져 있으면 늦을 수 있으므로 **cal. 쪽 안전장치**: `nextDate < 오늘` 이면
  freq·anchor 로 오늘 이후 첫 날을 직접 계산(차곡 `Recur.next` 와 같은 규칙: 없는 날짜는 그달 말일) — cal. 문서에 함께 전달

### cal. 쪽에서 챙길 것

1. `users/{uid}/meta/chagok.householdId` 가 없으면(가족 없음·나감) 정기지출을 보여 주지 않는다.
2. `households/{hid}` 를 읽다 권한 오류(PERMISSION_DENIED)가 나면 가족에서 빠졌거나 가족이 삭제된 것 → 없음으로 처리.
3. `deleted == true` 또는 `enabled == false` 는 건너뛴다.
4. `nextDate < 오늘` 이면 위 안전장치로 계산한다.

## 4. 기기 안 (Room 4 → 5)

```
entries · categories · asset_groups · assets · notes · schedules · installments · favorites
  + uid TEXT NOT NULL (기존 행: 무작위 32자리 16진수로 채움) + UNIQUE INDEX
entries
  + createdBy TEXT NOT NULL DEFAULT ''   (쓴 사람 uid, 가족 연결 전 내역은 '')
  + updatedBy TEXT NOT NULL DEFAULT ''
sync_outbox (collection TEXT, docId TEXT, deleted INTEGER, at INTEGER, PRIMARY KEY(collection, docId))  새 표
sync_state  (collection TEXT PRIMARY KEY, pulledAt INTEGER)                                            새 표
sync_flag   (id INTEGER PRIMARY KEY, active INTEGER)   — 연결 중이고 '받은 것 적용 중'이 아닐 때만 1
```

- **올릴 것 모으기 = SQLite 트리거**. 동기화 대상 표마다 INSERT/UPDATE/DELETE 뒤에 `sync_outbox` 에 (표, uid) 를 넣는다.
  DAO 메서드 수십 개를 하나하나 고치지 않아도 되고, 빠뜨릴 일이 없다. 받은 문서를 Room 에 적을 때는
  `sync_flag.active = 0` 으로 꺼서 되올리지 않게 한다. 가족 연결 전에는 꺼져 있다.
- 지운 행은 트리거가 `deleted = 1` 로 남겨 `deleted: true` 로 올린다(기기 안에서는 지금처럼 진짜로 지움).
- **기기에만 있는 칸은 받을 때 지키기**: 내역의 `photoUri`(영수증 사진)는 올리지 않고, 다른 사람이 고친 내역을 받아도
  이 폰의 사진 칸은 그대로 둔다.
- `inbox`, 사진 파일, `CardVault`, 잠금·알림 설정은 동기화와 무관.

### Room 5 → 6 (0.29.0): 지출수단 누구 것

```
assets + owner TEXT NOT NULL DEFAULT ''   ("" 가족 공통, 그 밖엔 그 사람 uid. 기존 자산은 모두 가족 공통)
```

- 규칙(`data/Ownership.kt`, 웹 `Ownership` 같은 규칙): 가족 공통 · 내 것만 입력 창에서 고르고 고치고 지움.
  다른 사람 것은 자산 화면 맨 아래 "엄마 것 · 보기만"에, 이체 입금 · 찾기 고르기 창에는 "엄마 것" 아래에 나옴.
  가족에서 나간 사람 것은 가족 공통으로 봄. 가족 가계부가 아니면 모두 내 것.
- 내역은 지금처럼 자산 **이름**으로 가리키므로 이름은 가족 안에서 하나. 다른 사람 자산과 겹치면
  "엄마의 '체크카드'와 이름이 같아요. '아내 체크카드'처럼…" 으로 알려 줌.
- 다른 사람 카드의 카드번호 · CVC 는 그 사람 폰에만 있어(CardVault) 앞면만 보임.
- 지키는 곳은 앱 화면(안드로이드 · 웹). 보안 규칙은 그대로라 다른 앱으로 고치는 것까지 막지는 않음.
- 시험: `MigrationTest.v5ToV6AddsAssetOwner`, `WebDocCompatTest.assetOwnerRoundTrip`, 웹 e2e(엄마 카드는 내 입력 창에 없음 · 보기만 · 이름 겹침 알림).

## 5. 동기화 흐름

```
[화면] ─쓰기→ [Room] ─트리거→ [sync_outbox] ─(로그인·연결·온라인)→ SyncWorker → Firestore
                ↑                                                              │
                └──────── 받은 문서 적용 (sync_flag 끔) ←── 스냅샷 리스너/조회 ←──┘
```

- **올리기**: `sync_outbox` 를 순서대로 읽어 400건씩 batch write. `updatedAt = serverTimestamp()`, `updatedBy = 내 uid`.
  Firestore 가 확인하면 outbox 에서 지움. 실패하면 남겨 두고 다음에 다시(지수 백오프). WorkManager(네트워크 연결 조건)로
  앱이 꺼져도 끝까지 올라감.
- **받기**: 앱이 켜져 있는 동안 표마다 `updatedAt > pulledAt` 스냅샷 리스너. 앱을 열 때 한 번 조회로 따라잡음.
  받은 문서는 uid 로 찾아 Room 에 upsert(`deleted` 면 지움), `pulledAt` 갱신.
- **충돌 = 문서 단위 마지막 저장 우선**. 같은 문서를 두 사람이 고치면 나중에 서버에 도착한 쪽이 남는다.
  단, 내가 아직 못 올린 문서(outbox 에 있음)는 받은 값으로 덮지 않고, 올라가면서 내 값이 이긴다(내가 마지막).
  가계부는 한 내역을 여러 사람이 동시에 고치는 일이 드물어 칸 단위 합치기는 하지 않는다.
- **0.30.0 부터 지운 내역은 다시 살아나지 않음 (내역 표만)**: 한 번 동기화할 때 받기 → 올리기 순서. 받은 문서가 `deleted` 인데
  내 폰에 그 내역의 고친 값이 아직 안 올라가 있으면(outbox 에 있고 내가 지운 것도 아님) 삭제가 이긴다. 내 고친 값은 버리지 않고
  `family` prefs 의 `dropped` 에 보관하고, 가족 화면에 "다른 가족이 지운 내역 N건 · 그대로 두기 / 되살리기" (되살리면 새 내역으로).
  다른 표(자산 · 분류 · 정기지출 등)는 예전처럼 마지막 저장 우선. 웹(0.31.x)은 아직 이 규칙이 없어, 웹에서 지운 직후 안드로이드 오프라인 수정이 겹치면 안드로이드 규칙이 적용된다.
- **상태 줄 (0.30.0)**: 오프라인이에요 / 동기화에 실패했어요 / 이 폰에 저장됐어요 · 올리기 전 + "안 올라간 N건" · 마지막 성공 시각 · 다시 시도(48dp).
- **로그**: `Log` 에는 표 이름·건수·오류 종류만. 금액·내용·지출처·이메일은 남기지 않음.
- **상태 한 줄**: "● 최신 상태 · 오후 3:12" / 문제 있을 때만 "아직 안 올라간 내역 3건 · 마지막 업데이트 …"(로그인 만료, 가족에서 빠짐, 네트워크).

### 처음 연결할 때 (시안 ②)

| 상황 | 선택 | 하는 일 |
|---|---|---|
| 가족 만들기 | **그대로 가져가기**(추천) / 빈 가계부로 시작 | 그대로: 모든 행을 outbox 에 넣고 올림 · 빈 가계부: 백업 파일 저장 → 내역·정기지출·할부·예산·즐겨찾기·메모 비움(분류·자산 목록은 남겨 올림) |
| 가족에 들어갈 때 | (묻지 않음) | 폰에 내역이 있으면 백업 파일로 저장 → 비우고 가족 내역을 받음. 비어 있으면 바로 받음 |
| 나가기 / 내보내짐 | — | 가족 자료 사본이 기기에 남고 동기화만 끊김. `users/{uid}/meta/chagok` 지움 |
| 백업 되돌리기 | 가족 가계부 › 이 폰에 저장된 백업 | 파일로 저장 · 지우기는 언제나, **되돌리기는 가족 밖에서만** (가족 모두의 가계부가 바뀌지 않게) |
| 더보기 › 백업 불러오기 | 가족 가계부 중 | **관리자만**, "가족 모두의 폰에서 바뀌어요" 한 번 더 알림. 구성원은 막음 |

### 충돌 · 인터넷 끊김 (4단계 시험 `FamilyConflictTest`)

| 경우 | 결과 |
|---|---|
| 인터넷 없이 추가·수정·삭제 | 올릴 목록에 남았다가 연결되면 올라감 |
| 두 폰이 같은 내역을 고침 | 나중에 올라간 쪽이 남음 (문서 단위, 칸 단위로 합치지 않음) |
| 지운 뒤 다른 폰이 고침 | 고친 게 나중이면 다시 살아남 · 지운 게 나중이면 둘 다 없음 |
| 두 폰이 같은 날 정기지출을 각자 입력 | 같은 id(`sch_…`)라 한 건 · 처리 기록도 한 건 |
| 서버엔 적혔는데 응답을 못 받음 | 다시 올림(같은 문서라 겹치지 않음) |
| 올리는 사이에 또 고침 | 나중 것은 올릴 목록에 남아 다음에 올라가고, 받기가 덮지 않음 |
| 인터넷 없을 때 내보내짐 | 이 폰 자료는 그대로, 못 올린 것은 버리고 동기화만 끊김 |

화면: 맞추는 중에는 "맞추는 중…", 50건 넘게 올릴 때는 "올리는 중… 800 / 1,250건" 과 막대. 쓴 사람 동그라미는 구성원이 2명 이상일 때만.
쓴 사람 바꾸기(0.49.9 · 0.50.0): 가족을 만든 사람만 내역 수정 화면의 '구성원' 칸과 여러 개 고르기의 '쓴 사람' 버튼으로 `createdBy` 를 바꿈. 규칙 `keepsAuthor` 가 그 외에는 막음(빈 칸 채우기만 허용). 한꺼번에 바꾼 뒤 6초 동안 되돌리기.

## 6. 로그인 · 설정 파일 없을 때

- Firebase Auth + Google 로그인: Credential Manager(`androidx.credentials`) + `GetGoogleIdOption` → Firebase `GoogleAuthProvider`.
- `google-services.json` 은 커밋하지 않음(.gitignore). **파일이 있을 때만** `com.google.gms.google-services` 플러그인을 적용
  (cal. 과 같은 방식). 없으면 Firebase 가 초기화되지 않고, 가족 가계부 화면은 "이 버전에서는 가족 가계부를 쓸 수 없어요"만 보여 준다.
- 웹 클라이언트 id 는 플러그인이 만드는 `default_web_client_id` 리소스를 실행 중에 찾아 씀(코드에 적지 않음).

## 7. 보안 규칙 (`firestore.rules`)

한 프로젝트에 규칙 파일은 하나이므로 **cal. 규칙(`users/{uid}/**` 본인만)을 그대로 두고** 가계부 규칙을 더한 전체본.

| 대상 | 규칙 |
|---|---|
| `users/{uid}/**` | 본인만 읽고 쓰기 (cal. 기존, `meta/chagok` 포함) |
| `households/{hid}` 읽기 | members 에 있는 uid 만, 목록 조회 금지 |
| 만들기 | ownerUid = 나, members = 나 하나(role owner) |
| 참여 | **나만** role `member` 로 추가, 유효한(같은 가족 · 만료 전) 초대 코드 필요, 다른 칸 못 바꿈 |
| 구성원 | 내 이름 바꾸기 · 나가기만. 역할 바꾸기·남 추가/내보내기 불가 |
| owner | 가족 이름 · 구성원 내보내기 · 가족 없애기. 남 추가·역할 바꾸기·혼자 나가기 불가 |
| 하위 자료 | 구성원만 읽고 쓰기, `updatedBy` = 나. 문서 삭제는 owner 만(평소엔 `deleted: true`) |
| `invites/{code}` | 로그인 사용자는 코드로 **한 건만** 읽기(목록 금지), owner 가 만들고(8자리 형식, 2일 이내) 만든 사람이 지움 |
| `dropKeys/{key}` | 문자 우편함 주소(웹 0.40.0). 본인만 만들고(32자, `uid` = 나) 읽고 지움. 목록 금지 |
| `drops/{key}/items/{id}` | 아이폰 단축어가 **로그인 없이 쓰기만**(주소가 있을 때, `text` ≤ 2000자 · `at` 선택). 읽고 지우기는 주소 주인만, 고치기 금지 |

### 규칙 시험

```
cd firebase && npm i && npm test     # Firestore 에뮬레이터로 firebase/test/rules.test.js 실행 (Java 필요)
```

11개 묶음 통과(2026-12-16, 내역 쓴 사람은 만든 사람만 바꿈 포함). 10개 묶음 통과(2026-12-10, 문자 우편함 · REST 쓰기 포함). 8개 묶음 통과(2026-12-04): cal. 본인 규칙 · 구성원만 읽기 · 만들기 · 참여(만료·없는 코드·owner 사칭·남 추가 막음)
· 구성원 권한 · owner 권한 · 하위 자료 · 초대 코드.

### 콘솔에 붙여넣기

1. Firebase 콘솔 › `calendar-41ed7` › Firestore Database › **규칙** 탭
2. 지금 들어 있는 규칙을 먼저 복사해 둔다. `users/{uid}` 말고 다른 match 가 있으면 알려 주세요(합쳐서 다시 드림)
3. `firestore.rules` 전체를 붙여넣고 **게시**

## 8. 콘솔에서 할 일 (사용자)

1. 프로젝트 설정 › 내 앱 › **앱 추가 › Android**
   - 패키지 이름 `kr.co.chagok`, 앱 닉네임 `차곡`
   - **SHA-1 (릴리스, 지금 보내 드리는 APK 서명)**: `95:EE:34:18:90:56:49:B7:47:CE:4A:4D:FF:77:B0:13:B8:B1:84:03`
   - 같은 화면 › 디지털 지문 추가 › **SHA-256**: `D5:66:08:5E:F6:11:0E:F2:E0:40:F3:FB:B1:D9:2A:8F:14:9D:1C:AE:12:16:13:C9:F1:94:8A:25:FA:E3:EC:F0`
   - 디버그: 직접 PC 에서 디버그 빌드를 설치할 때만 필요.
     `keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android` 의 SHA-1 추가
2. Authentication › 로그인 방법 › **Google** 이 사용 설정인지 확인(cal. 이 이미 쓰면 그대로)
3. `google-services.json` 내려받기 → 이 대화에 파일로 올려 주기. 빌드할 때 `newapp/google-services.json` 에만 두고
   **커밋하지 않음**. (작업 컨테이너는 세션마다 새로 만들어지므로 새 세션에서는 다시 필요)
4. Firestore 규칙 게시(7절)

## 9. 화면 (시안)

문구는 짧고 담백하게: "각자 적어도 한 가계부로 모여요", "초대받았어요", "가족 없이 혼자 쓰면 지금이랑 똑같아요" 같은 말투.

| 보드 | 내용 |
|---|---|
| ① `newapp-mock-family-1` | 더보기 › 가족 가계부: 로그인 전(함께 보는 것/올리지 않는 것) → 가족 만들기 · 초대 코드로 참여 → 코드 8자리 + 내 이름 |
| ② `-2` | 처음 연결: 가족 만들 때 올리기/새로 시작, 자료 있는 가족 참여 때 합치기/올리지 않기 (먼저 백업 저장) |
| ③ `-3` | 가족 화면: 동기화 상태 한 줄 · 구성원(이름·역할) · 초대 코드(복사·보내기·지우기) · 나가기/없애기, 구성원 메뉴(내보내기) |
| ④ `-4` | 쓴 사람 표시 ①②③ 중 고르기 + 공통 '내역 보기'의 작성·수정한 사람 |

**작성자**: 새 앱에는 아직 '작성자' 칸이 없다(기존 앱 `remark` 는 비고). 내역에 `createdBy`(uid)·`updatedBy` 를 새로 두고,
이름·색은 `households.members` 에서 가져온다. 가족 연결 전 내역은 올린 사람으로 표시.

## 10. 단계

| 단계 | 내용 | 끝나면 |
|---|---|---|
| 1 | 이 문서 · 시안 · 규칙 초안과 시험 | **사용자 확인** |
| 2 ✅ | Firebase 연결(파일 있을 때만) · Google 로그인 · 가족 만들기/참여/나가기 · 초대 코드 · Room 4→5 + MigrationTest · outbox 트리거 · **schedules 동기화** · `users/{uid}/meta/chagok` · nextDate 하루 한 번 갱신 | cal. 작업 시작 가능 |
| 3 ✅ | 나머지 표(내역·분류·자산·묶음·예산·할부·즐겨찾기·메모·config) + **schedule_runs** · 쓴 사람 표시 | |
| 4 ✅ | 처음 연결(올리기·새로 시작·들어갈 때 백업) · 충돌·오프라인 시나리오 시험 | |
| 5 ✅ | **아이폰용 웹 차곡** (12절) · 단축어 문자 입력 · 붙여넣기 | 배포 후 아이폰에서 사용 |

### 2단계에서 한 것 (0.13.0)

- `family/` : `Remote`(Firestore 창구) · `FirebaseRemote` · `GoogleAuth`(Credential Manager) · `FamilySync`(outbox 올리기 → 받기) · `Family`(화면 상태 · 만들기/참여/초대/나가기/삭제) · `SyncWorker`(하루 한 번 + 인터넷 연결되면 다시)
- `data/SyncTriggers.kt` : uid 자동 채움 + schedules 변경을 `sync_outbox` 에 쌓는 SQLite 트리거
- 화면 `ui/family/FamilyScreen.kt` (더보기 › 가족 › 가족 가계부)
- 백업 파일에 `uid` (내역은 `createdBy`·`updatedBy` 도) 를 넣어, 백업을 되살려도 가족 가계부에서 같은 문서로 이어짐
- **schedule_runs 는 3단계로 미룸**: 2단계에서는 내역이 동기화되지 않아, 처리 기록만 공유하면 다른 폰이 자기 자동 입력을 건너뛰게 됨.
  대신 자동 입력 내역 id 를 `sch_{일정uid}_{yyyyMMdd}` · `ins_{할부uid}_{회차}` 로 정해, 3단계에서 두 폰이 같은 날을 입력해도 하나로 합쳐짐
- 가족 만들 때는 이 폰의 정기지출을 바로 올림(올리기/새로 시작 시트는 내역 동기화와 함께 3·4단계)
- 들어갈 때 백업 파일은 앱 안 `files/family-backups/` 에 저장(되살리기 화면은 4단계)

시험 방법: Firestore 를 직접 부르는 부분은 `Remote` 인터페이스 뒤에 두고, 동기화 엔진은 가짜 Remote 로 Robolectric 시험
(올리기·받기·충돌·중복 id·사진 칸 보존·로그에 금액 없음). 규칙은 에뮬레이터 시험. 실제 Firebase 연결은 실기기 확인.

### 3단계에서 한 것 (0.14.0)

- **모든 표 동기화**: 내역 · 분류 · 자산 묶음 · 자산 · 정기지출 · 할부 · 처리 기록(schedule_runs) · 할부 회차 · 예산 · 즐겨찾기 · 메모 + `config/ledger`.
  표마다 올리기/받기 규칙은 `family/SyncTables.kt`, 순서는 분류 → 묶음 → 자산 → 내역 → 정기지출 → 할부 → 처리 기록 → 회차 → 예산 → 즐겨찾기 → 메모 → 설정
  (가리키는 쪽보다 가리켜지는 쪽이 먼저 오도록)
- 트리거 v2(`data/SyncTriggers.kt`): 표마다 넣기·고치기·지우기를 outbox 에 쌓음. 문서 id 가 바뀌면(예산의 분류 이름 변경 등) 옛 문서는 지움으로 올림
- **같은 이름 분류·묶음·자산**: 두 폰에서 따로 만들었으면 uid 가 작은 쪽이 남고, 진 쪽 문서는 지움으로 올림 (몇 번 주고받으면 두 폰이 같아짐, 시험으로 확인)
- **처리 기록은 되돌리지 않음**: 입력됨·건너뜀을 받은 뒤 다른 폰의 '확인 대기'가 오면 무시하고 이 폰 값을 다시 올림
- 영수증 사진(photoUri)은 올리지 않고, 받을 때도 이 폰의 사진 칸을 지우지 않음. 카드번호·CVC·알림 원문은 그대로 폰 안에만
- 설정: 이 폰에서 바꾸고 아직 못 올렸으면 이 폰 값이 이김. 받은 설정이 다르면 화면 기간을 다시 계산
- 받기는 500건씩 나눠 받음(처음 연결 때 수천 건), 올리기는 400건씩(규칙의 get() 한도 안, 에뮬레이터로 확인)
- **2단계 가족에서 올라오는 경우**: 관리자 폰은 정기지출 말고 나머지 표를 모두 올림. 구성원 폰은 백업(`before-family-update`) 후 가족 것으로 바꿈
- 쓴 사람 표시(시안 ①): 내역 아이콘 오른쪽 아래 구성원 색 동그라미, 수정 화면 아래 "엄마가 적음 · 시각 · 아빠가 고침"
- 내역 수정 화면이 uid · 쓴 사람을 지우던 문제 고침

## 11. 정한 것 (2026-12-04)

1. 쓴 사람 표시 — **①** 아이콘 모서리 동그라미
2. 가족에 들어갈 때 — **묻지 않고 바로 들어감** (폰에 있던 내역은 백업 파일로만 저장)
3. 카드 `last4` — 올림 · 초대 코드 — 관리자만, 8자리, 24시간 (따로 말씀 없어 추천대로)
4. nextDate — 오늘 포함 다음 날, cal. 에 안전장치 계산 전달
5. 관리자 넘기기 — 이번에는 없음

## 12. 아이폰 (웹 차곡)

차곡은 안드로이드 앱이라 아이폰에는 설치할 수 없다. 같은 Firestore 를 쓰는 **웹 앱(PWA)** 을 따로 만들어
사파리에서 열고 '홈 화면에 추가'해 쓴다. 시안: `docs/design/newapp-mock-family-iphone.png`

| | 웹 차곡 (추천) | 아이폰 앱 (Swift) |
|---|---|---|
| 필요한 것 | 없음 (Firebase Hosting 무료) | Mac + Xcode, Apple 개발자 등록(연 129,000원) |
| 설치 | 사파리 › 홈 화면에 추가 | TestFlight / App Store 심사 |
| 만들 양 | 목록·입력·이번 달 요약 | 앱 하나 새로 |

- 되는 것: 가족 내역 보기·입력·수정·삭제, 이번 달 지출·예산, 오프라인 입력(Firestore 웹 오프라인 저장)
- 안 되는 것: 은행·카드 알림 자동 입력(아이폰이 다른 앱 알림 읽기를 막음), 통계·결산·자산 꾸미기(처음엔)
- 정기지출·할부 자동 입력은 안드로이드 차곡이 맡는다(같은 정해진 id 라 웹이 해도 겹치진 않지만, 규칙을 두 곳에 두지 않으려고)
- 웹도 같은 문서 형식·보안 규칙을 따른다(`updatedBy` = 나, 지울 땐 `deleted: true`, `createdBy` 기록)
- 배포 · 콘솔에서 할 일: 12-4. 만든 것과 시험: 12-3 · 12-5

### 12-1. 아이폰에서 카드·은행 문자 넣기

아이폰은 다른 앱이 문자·알림을 읽지 못하게 막아 두어, 편한가계부 같은 앱도 **단축어 자동화 + 한 번 누르기**로 넣는다
(문자 수신 자동화 → '편한가계부에 추가' 동작). 웹 차곡은 이렇게 한다. 시안: `docs/design/newapp-mock-family-iphone-sms.png`

1. **단축어 자동화 (기본)**: 메시지 자동화(보낸 사람 = 카드사·은행 번호) → `https://…/add#sms=<문자>` 열기
   → 웹 차곡이 주소의 `#` 뒤(서버로 전송되지 않음)에서 문자를 읽어 금액·가게·카드·날짜를 채운 확인 화면 → 저장.
   문자 해석은 안드로이드 `NotificationParser` 규칙을 웹으로 옮겨 같은 결과가 나오게 하고, 같은 시험 문장으로 확인.
   단축어는 iCloud 링크로 만들어 드리고 설정 순서를 안내.
   - 단축어로 열면 사파리에서 열린다(홈 화면 앱과 로그인이 따로라 사파리에서도 한 번 로그인).
   - iOS 17 이후 자동화는 '즉시 실행'을 고를 수 있지만 기기·버전에 따라 확인 알림을 눌러야 할 수 있음.
2. **모아서 붙여넣기 (같이)**: 문자 여러 개를 복사해 한 번에 붙여넣기 → 찾은 건 골라 저장. 같은 날·금액·가게 내역이 이미 있으면 빼고 보여 줌.
3. 서버(Cloud Functions)로 받는 방식은 원문이 서버를 거치고 유료 요금제(Blaze)가 필요해 하지 않음.

문자(SMS)만 받을 수 있다. 카드사 앱 푸시·카카오톡 알림은 못 받으므로 카드사 **문자 알림 신청**이 필요할 수 있다.

### 12-2. Mac 이 필요한가

- **웹 차곡: 필요 없음.** 이 작업 환경에서 만들고 Firebase Hosting 에 올림. 아이폰은 사파리만.
- 아이폰 앱(App Store/TestFlight)으로 만들 때만 빌드에 macOS 가 필요. 내 Mac 이 없어도 클라우드 Mac 빌드
  (GitHub Actions macOS, Codemagic 등)로는 가능하지만 Apple 개발자 등록(연 129,000원)은 필요. 지금 계획에는 없음.

### 12-3. 만든 것 (5단계, `web/`)

Vite + Preact + TypeScript, Firebase JS 10 (모듈식). 화면은 안드로이드 차곡 색·말투를 따름.

| 파일 | 내용 |
|---|---|
| `src/model.ts` | 문서 ↔ 내역 변환(안드로이드 `EntryTable` 과 같은 칸), 달 시작일 기간 계산, 분류 색(자바 hashCode 와 같은 값), 구성원 색 |
| `src/parser.ts` | 안드로이드 `NotificationParser` 를 옮김 + 문자 여러 개 나누기 |
| `src/suggest.ts` | 안드로이드 `Suggest` 규칙(지난번 같은 가게의 분류·자산) + 문자의 카드 끝 4자리 → 그 자산, 중복 의심 |
| `src/store.ts` | 로그인(리다이렉트, 같은 주소에서) · 가족 찾기(`users/{uid}/meta/chagok`) · 초대 코드로 들어가기(안드로이드와 같은 쓰기) · 실시간 받기 · 저장/지우기 |
| `src/home.tsx` | 가계부 탭: 목록 · 달력(주간 보기, 많이 쓴 날) · 월별 · 결산(월 메모) — 안드로이드 `HomeScreen` 과 같은 배치 |
| `src/editor.tsx` | 추가·고치기·지우기(안드로이드와 같은 검사): 숫자판 계산기 · 포인트 · 분류 창 · 자산 창 · 즐겨찾기 · 지난 기록 · 쓴 사람 줄 · 같은 금액 경고 |
| `src/stats.tsx` · `src/assets.tsx` | 통계(합계 · 비중 막대 · 분류별 · 최근 6달) · 자산(목록형/카드 넘기기, 카드 앞면, 쓴 내역). 카드번호 · CVC 는 없음 |
| `src/more.tsx` | 더보기 · 가족(내 이름 · 관리자는 가족 이름 바꾸기) · 설정(테마 · 한 주 시작 · 자산 화면) · 문자로 넣기 · 내역 찾기 |
| `src/model.ts` · `calc.ts` · `search.ts` | 안드로이드 `Stats` · `HighDays` · `Calc` · `SearchCalc` 를 옮김 (`test/parity.test.ts` 가 안드로이드 시험 값으로 확인) |
| `src/other.tsx` | 홈 화면 추가 안내 · 로그인 · 초대 코드 · 단축어 안내 · 문자 붙여넣기(분류 없으면 눌러서 고름) |
| `src/recur.ts` | 안드로이드 `Recur` · `PlanCalc` · `BudgetCalc` 와 `ScheduleDocs` · 할부 문서 변환을 옮김 (`test/recur.test.ts`) |
| `src/budget.tsx` | 예산: 전체 · 정기지출 · 분류별, 지난달 그대로 (문서 id `{달}_{분류 UTF-8 16진수}`) |
| `src/recurpage.tsx` | 정기·할부(전체 · 정기 · 할부 탭, 확인하고 입력 · 건너뛰기, 즐겨찾기) · 정기 일정 추가/수정 · 할부 자세히(한 번에 정리 · 멈추기 · 삭제) |
| `src/manage.tsx` | 분류 관리(이름 바꾸면 하위 분류 · 내역 · 예산도 같이, 숨기기 · 옮기고 삭제, ↑↓ 순서) · 자산 관리/추가/수정(색 · 테두리 · 결제일 · 출금 계좌) · 자산 삭제(숨기기 · 옮기고 삭제 · 내역까지) |
| `src/selection.ts` | 여러 건 고르기: 내역을 길게 눌러 시작, 날짜를 누르면 그날 전부 → 삭제(되돌리기) · 오늘로 복사 |
| `src/app.tsx` | `#sms=` 를 읽고 바로 주소에서 지움(로그인 다녀오는 동안만 세션에 둠) → 채운 입력 화면 |

- 오프라인: Firestore 웹 저장소(IndexedDB). 끊긴 채 저장하면 "아직 안 올라간 게 N건" → 연결되면 올라감
- 쓴 사람 동그라미: 구성원 2명 이상일 때만(안드로이드와 같음), 같은 색 순서
- 문자 원문은 서버로 보내지 않고 저장하지 않음(주소의 `#` 뒤는 서버에 전송되지 않음)
- 화면 · 색 · 글꼴(Pretendard)은 안드로이드 `Theme.kt` 값 그대로, 라이트/다크/휴대폰 설정. 화면 설정(테마 · 한 주 시작 · 자산 화면)은 기기마다
- 웹 0.30.0 부터 예산 · 정기·할부 · 분류 관리 · 자산 추가/고치기 · 카드 할부 나누기 · 여러 건 고르기도 웹에서 됨
- 정기 일정의 자동 입력은 안드로이드 bud.(RecurRunner)가 맡음. 웹은 새 일정 · 새 할부를 만들 때만 시작일~오늘 사이 지난 날을 바로 넣음
  (내역 id 가 `sch_{일정}_{날짜}` · `ins_{할부}_{회차}` 라 두 기기가 같은 날을 넣어도 한 건)
- 카드번호 · 유효기간 · CVC 는 웹에서 넣거나 보지 않음(휴대폰 안에만)

아이폰 실행 이미지(`web/public/launch/*.png`, `index.html` 의 apple-touch-startup-image): 시작 화면(`splash.tsx`) 마지막 장면을 기종 크기별로 찍은 것. 로고나 색을 바꾸면 `web/` 에서 `node scripts/launch-images.cjs` 로 다시 만든다. 아이폰은 홈 화면에 추가할 때 이미지를 받아 두므로, 바뀐 것을 보려면 홈 화면 아이콘을 지우고 다시 추가해야 할 수 있다.

### 12-4. 배포와 콘솔에서 할 일 (처음 한 번)

cal. 의 Hosting 을 덮어쓰지 않도록 **차곡 전용 사이트**를 따로 만든다. 올리기는 GitHub Actions(`.github/workflows/web-deploy.yml`, 손으로 실행).

1. **웹 앱 추가**: Firebase 콘솔 › `calendar-41ed7` › 프로젝트 설정 › 내 앱 › 웹(`</>`) 추가 (Hosting 체크는 안 해도 됨).
   나오는 `const firebaseConfig = { … }` 를 통째로 복사해 둔다
2. **사이트 추가**: 콘솔 › Hosting › 맨 아래 **다른 사이트 추가** › 사이트 id (영문 소문자·숫자·`-`, 예 `chagok-home`).
   주소는 `https://<사이트 id>.web.app`
3. **로그인 허용 도메인**: 콘솔 › Authentication › 설정 › 승인된 도메인 › `<사이트 id>.web.app` 추가
4. **Google 로그인 돌아올 주소**: Google Cloud 콘솔 › API 및 서비스 › 사용자 인증 정보 › OAuth 2.0 클라이언트의 *Web client (auto created by Google Service)* ›
   승인된 리디렉션 URI 에 `https://<사이트 id>.web.app/__/auth/handler` 추가 (사파리가 다른 주소의 로그인 저장소를 막아서, 웹 앱 주소에서 바로 로그인하게 함)
5. **배포용 서비스 계정**: Google Cloud 콘솔 › IAM 및 관리자 › 서비스 계정 › 만들기(이름 예 `chagok-web-deploy`) › 역할 **Firebase Hosting 관리자** ›
   만든 계정 › 키 › 키 추가 › JSON → 파일이 내려받아짐 (이 파일은 저장소·채팅에 올리지 않음)
6. **GitHub 비밀값**: 저장소 › Settings › Secrets and variables › Actions › New repository secret 3개

   | 이름 | 값 |
   |---|---|
   | `CHAGOK_WEB_CONFIG` | 1의 `firebaseConfig` 덩어리 통째로 |
   | `CHAGOK_WEB_SITE` | 2의 사이트 id (예 `chagok-home`) |
   | `CHAGOK_FIREBASE_SA` | 5의 JSON 파일 내용 통째로 |

7. **올리기**: GitHub › Actions › **아이폰 웹 배포** › Run workflow (코드를 고칠 때마다 다시 실행)
8. 아이폰 사파리에서 `https://<사이트 id>.web.app` › 공유 › 홈 화면에 추가 › 열기 › Google 로그인 › 초대 코드

PC 에서 직접 올리려면(GitHub 없이): `web/firebase-config.txt` 에 firebaseConfig 를 붙여넣고 `cd web && npm ci && npm run deploy -- <사이트 id>`.
`--only hosting:chagok` 이라 규칙·cal. 사이트는 그대로. 자세히는 `docs/github-backup.md`.

### 12-5. 시험

- `cd web && npm test`: 문자 해석 · 기간 계산 · 분류 색 · 추천 · 안드로이드 계산 그대로인지 (vitest 36개, 정기 · 할부 · 예산 계산 포함)
- `web/e2e/run.mjs`: Firebase 에뮬레이터(로그인 + Firestore + 실제 `firestore.rules`)에 붙여 아이폰 13 크기 브라우저로 끝까지 써 봄
  (밝은/어두운 화면, 103개 확인). 시작 안내 → 로그인 → 초대 코드로 들어가기 → 목록(쓴 사람 동그라미) → 직접 입력 →
  `/add#sms=` (금액 · 카드 끝자리 → 자산 · 읽은 뒤 주소에서 지움) → 붙여넣기(이미 있는 건 빼 둠 · 분류 고르기) → 설정 · 단축어 안내 →
  예산 · 정기 일정(자동 입력 · 확인하고 입력) · 할부 3개월 · 분류 이름 바꾸기 · 자산 추가/숨기기 · 길게 눌러 고르기 → 삭제 · 되돌리기 · 오늘로 복사 →
  인터넷 끊고 저장 → 연결되면 올라감. 마지막에 웹이 쓴 문서의 칸 이름이 안드로이드 `EntryTable` 과 똑같은지, id 32자, `updatedBy` = 나,
  사진 칸 없음, `users/{uid}/meta/chagok`(cal. 이 찾는 곳)까지 확인.
  실행: 저장소 루트에서 `firebase emulators:exec --only firestore,auth --project demo-chagok "node web/e2e/run.mjs"` (화면은 `build/shots-web/`)
- 안드로이드 `WebDocCompatTest`: 웹 모양 문서(추가·이체·고침·`deleted: true`)를 `FamilySync` 가 그대로 받는지

