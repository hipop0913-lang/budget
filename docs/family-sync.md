# 가족 가계부 (Firebase 동기화) 설계

상태: **1단계 — 설계·시안 (확인 대기)** · 2026-12-04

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
| 덮어쓰지 않음 | 처음 연결할 때 꼭 물어봄(올리기/합치기/올리지 않기). 어느 쪽이든 먼저 백업 파일 저장 |
| 개인정보 | 카드번호·CVC(`CardVault`), 알림 원문(`inbox`), 영수증 사진은 올리지 않음. 로그에 금액·내용·지출처를 남기지 않음 |
| 파괴적 마이그레이션 금지 | Room 4 → 5 Migration 작성, `MigrationTest` 로 확인 |

## 2. Firestore 구조

제안해 주신 구조를 그대로 쓰되, 아래 **★** 는 바꾸거나 더한 부분입니다(이유 함께).

```
households/{hid}                         { name, ownerUid, members: { uid: { name, role, joinedAt, invite? } }, createdAt, updatedAt }
households/{hid}/entries/{uid}           내역
households/{hid}/categories/{uid}
households/{hid}/asset_groups/{uid}      ★ 자산 묶음 (자산이 groupName 으로 가리킴)
households/{hid}/assets/{uid}            카드번호·CVC 없음 (last4 는 올림 — 아래 '결정할 것')
households/{hid}/budgets/{month}_{cat}   ★ cat 은 퍼센트 인코딩 ("교통/차량" 의 '/' 때문), 전체 예산은 "_all"
households/{hid}/schedules/{uid}         정기지출·반복 내역  ← cal. 이 읽음
households/{hid}/schedule_runs/{sid}_{date}  ★ 그날 처리 기록(확인 대기·건너뜀·입력됨)
households/{hid}/installments/{uid}
households/{hid}/installment_parts/{iid}_{n}
households/{hid}/favorites/{uid}
households/{hid}/notes/{uid}
households/{hid}/config/ledger           ★ 달 시작일·주 시작 요일 (가족이 같은 기준으로 봐야 함)
invites/{code}                           { hid, createdBy, expiresAt }
users/{uid}/meta/chagok                  { householdId, updatedAt }   ← cal. 이 hid 를 찾는 곳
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

규격 밖 칸(cal. 은 무시해도 됨): `toAccount, note, counterparty, fee, startDate, position, updatedBy`.

### nextDate 를 '항상 최신'으로

지금 기기 안의 `nextDate` 는 "아직 처리 안 한 다음 날"이라, 오늘 통신비를 입력하고 나면 **오늘이 아닌 다음 달**이 된다.
cal. 브리핑이 "오늘 통신비 빠져나감"을 보여 주려면 오늘이 들어 있어야 하므로, **올리는 값은 이렇게 정한다**:

> `nextDate` = 시작일과 오늘(Asia/Seoul) 중 늦은 날부터 따져 **오늘 또는 그 뒤에 처음 돌아오는 날**

- 정기지출을 만들고·고치고·끄고·켤 때 올림
- 날이 바뀌면 다시 계산해 올림: 앱을 열 때 + **하루 한 번 WorkManager** (앱을 안 열어도)
- 가족 폰이 모두 꺼져 있으면 늦을 수 있으므로 **cal. 쪽 안전장치**: `nextDate < 오늘` 이면
  freq·anchor 로 오늘 이후 첫 날을 직접 계산(차곡 `Recur.next` 와 같은 규칙: 없는 날짜는 그달 말일) — cal. 문서에 함께 전달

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
- **로그**: `Log` 에는 표 이름·건수·오류 종류만. 금액·내용·지출처·이메일은 남기지 않음.
- **상태 한 줄**: "● 최신 상태 · 오후 3:12" / 문제 있을 때만 "아직 안 올라간 내역 3건 · 마지막 업데이트 …"(로그인 만료, 가족에서 빠짐, 네트워크).

### 처음 연결할 때 (시안 ②)

| 상황 | 선택 | 하는 일 |
|---|---|---|
| 가족 만들기 | **올리기**(추천) / 새로 시작 | 올리기: 모든 행을 outbox 에 넣고 올림 · 새로 시작: 백업 파일 저장 → 비움 |
| 자료 있는 가족에 참여 | **합치기**(추천) / 올리지 않기 | 공통: 먼저 백업 파일 저장 · 합치기: 받은 뒤 이름 같은 분류·자산·자산묶음 합침, 같은 날·금액·종류·내용·자산 내역은 한 건 · 올리지 않기: 비우고 가족 자료만 받음 |
| 나가기 / 내보내짐 | — | 가족 자료 사본이 기기에 남고 동기화만 끊김. `users/{uid}/meta/chagok` 지움 |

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

### 규칙 시험

```
cd firebase && npm i && npm test     # Firestore 에뮬레이터로 firebase/test/rules.test.js 실행 (Java 필요)
```

8개 묶음 통과(2026-12-04): cal. 본인 규칙 · 구성원만 읽기 · 만들기 · 참여(만료·없는 코드·owner 사칭·남 추가 막음)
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
| 2 | Firebase 연결(파일 있을 때만) · Google 로그인 · 가족 만들기/참여/나가기 · 초대 코드 · Room 4→5 + MigrationTest · outbox 트리거 · **schedules (+schedule_runs) 동기화** · `users/{uid}/meta/chagok` · nextDate 하루 한 번 갱신 | cal. 작업 시작 가능 |
| 3 | 나머지 표(내역·분류·자산·묶음·예산·할부·즐겨찾기·메모·config) · 쓴 사람 표시 | |
| 4 | 처음 연결 올리기·합치기 · 충돌·오프라인 시나리오 시험 | |

시험 방법: Firestore 를 직접 부르는 부분은 `Remote` 인터페이스 뒤에 두고, 동기화 엔진은 가짜 Remote 로 Robolectric 시험
(올리기·받기·충돌·중복 id·사진 칸 보존·로그에 금액 없음). 규칙은 에뮬레이터 시험. 실제 Firebase 연결은 실기기 확인.

## 11. 결정할 것 (추천)

1. 쓴 사람 표시 — **①** 아이콘 모서리 동그라미 (보드 ④)
2. 카드 `last4`(끝 4자리) 올리기 — **올림**(가족이 같은 카드를 알아보게). 싫으면 기기에만
3. 초대 코드 — **관리자만** 만들기, 8자리, 24시간
4. nextDate 의미 — **오늘 포함 다음 날**(3절). cal. 에 안전장치 계산도 전달
5. 관리자 넘기기 — 이번에는 없음(관리자는 나가지 못하고 '없애기'만). 필요하면 4단계 뒤에
