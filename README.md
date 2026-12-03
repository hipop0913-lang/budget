# 차곡 가계부

이 저장소에는 두 앱이 있습니다.

| 폴더 | 앱 | 상태 |
|---|---|---|
| `newapp/` | **새 차곡** (`kr.co.chagok`) — Kotlin · Jetpack Compose · Room으로 새로 만든 앱 | 개발 중 (화면 되는 대로 배포) |
| `app/` | 기존 차곡 가계부 (`kr.co.pocketledger`) — APK에서 복원한 참고용 | 유지보수만 |

## 새 차곡 (`newapp/`)

- 기존 앱 자료는 **기존 앱 백업 파일(format `pocket-ledger`)을 불러와** 옮깁니다. 14개 표를 모두 읽고,
  아직 화면이 없는 기능의 표(정기지출·할부·즐겨찾기·반복 내역·알림 원문)는 원본을 보관했다가 기능이 생기면 옮깁니다.
- 새 앱 백업(format `chagok`)에는 그 보관 원본도 함께 들어갑니다.
- 기간 계산(한 달 시작일 · 한 주 시작 요일)은 기존 앱과 같습니다.
- 서명: 저장소 밖 `keystore.properties`(gitignore)에 키 경로와 비밀번호. 없으면 release는 서명 없이 빌드됩니다.
- 0.2.0: 금액 계산기(+ − × ÷), 내용·지출처 추천(S-1 펼침 + S-3 지난번 기록 채우기), 자산 추가·수정·삭제(카드 색·테두리 꾸미기,
  은행 이름 표시 "(농협) 생활비통장"), 자산 화면 A-1 카드 넘기기 / A-2 목록형(더보기에서 선택), 분류 관리(추가·이름·아이콘·순서·숨기기·삭제).
  자산·분류 이름을 바꾸면 그 이름을 쓰던 내역도 함께 바뀝니다. DB 1→2판 업그레이드는 `MigrationTest` 로 확인합니다.
- 카드번호·CVC(`data/CardVault.kt`, 0.2.1): 휴대폰 보안 칩(Android Keystore) AES-GCM 키로 암호화해 기기에만 저장합니다. 키는 지문·화면 잠금 인증 후 10초 동안만 쓸 수 있고,
  보는 동안·입력 창에서 화면 캡처를 막으며 10초 뒤 자동으로 가립니다. 카드번호는 검증식(Luhn)으로 확인하고 뒤 4자리를 앞면에 채웁니다.
  백업 파일에는 넣지 않습니다(폰을 바꾸면 다시 입력).
- 0.5.0 은행·카드 알림 모으기(`collect/`): 고른 앱의 새 거래 알림만 받아 "확인할 알림"에 모음(켜기 전 알림은 안 가져옴).
  해석 규칙은 기존 앱 그대로(`data/NotificationParser.kt`, 오전/오후 시각 버그만 고침), 예전 기록으로 분류·자산 추천(`collect/Suggest.kt`),
  앱별 자산 연결, 추천대로 모두 저장, 중복 경고, 원문 보기, 문자 붙여넣기. 기존 앱에서 알림이 안 모이던 세 원인
  (시작 시각 없으면 버림 · 복원하면 꺼짐 · 연결 끊김)은 처음부터 막음. 보관함은 백업에 넣지 않음. DB 2→3판.
- 0.6.0 통계 탭(`ui/stats/`): 이번 달 쓴 돈과 지난달 차이, 분류 비율 막대(위 5개 + 기타), 분류별 금액·지난달 대비,
  최근 6달 막대(누르면 그 달로), 분류를 누르면 하위 분류와 내역. 분류 색은 dataviz 검사(색약 구분) 통과한 순서 고정 5색.
- 0.7.0 정기·할부(`ui/recur/`, `data/Recur.kt`): 정기지출·반복 내역(매일/매주/매월/매년, 그날 자동 입력 또는 확인하고 입력),
  할부(카드 지출에서 개월 고르면 달마다 그 달 몫 자동 입력, 나머지 원 단위는 1회차, 남은 금액 한 번에 정리), 즐겨찾기(입력 화면 위 칩).
  앱을 열 때마다 그날이 온 것을 입력(`RecurRunner`, 두 번 들어가지 않음). 기존 앱의 반복·정기지출 일정·할부·즐겨찾기는 한 번 옮김
  (`LegacyRecur`, 할부 회차는 날짜·금액·내용으로 연결). DB 3→4판, 새 앱 백업에 함께 저장.
- 검증: `:app` 의 `LegacyBackupSampleTest` 가 기존 앱 코드로 실제 백업을 만들고,
  `:newapp` 의 `BackupImportTest` 가 그것을 불러와 건수·합계가 같은지 확인합니다. `ScreenshotTest` 는 화면을 PNG로 저장합니다.

```
./gradlew :app:testDebugUnitTest --tests '*LegacyBackupSampleTest*' :newapp:testDebugUnitTest :newapp:assembleRelease
```

---

# 기존 차곡 가계부 (pocket-ledger)

원본 소스를 잃어버려서 **v2.30.44 APK를 디컴파일해 복원한 프로젝트**입니다.
UI를 코드로 직접 그리는 순수 Android 앱이라 외부 라이브러리 의존성은 없습니다.

## 빌드

- Android Studio에서 이 폴더를 열거나, 명령줄에서 `./gradlew assembleDebug`
- JDK 17 이상, Android SDK 35 필요
- 버전: `versionCode 84` / `versionName 2.30.45` (`app/build.gradle`)

## ⚠️ 설치 전 주의 (데이터 보존)

기존에 설치된 앱과 **같은 서명 키로 서명해야** 업데이트로 설치되고 데이터가 유지됩니다.

- 원래 서명 키(`.jks`/`.keystore`)가 있으면 그 키로 release 빌드에 서명하세요.
- 키를 잃어버렸다면 새 키로는 "업데이트"가 안 되고, 기존 앱을 지워야 설치됩니다.
  앱을 지우면 데이터도 같이 지워지므로, **반드시 앱의 백업 기능으로 백업 파일을 먼저 저장**한 뒤
  새로 설치하고 복원하세요.

## 복원 과정에서 손으로 고친 부분

jadx로 디컴파일한 뒤, jadx가 제대로 복원하지 못한 메서드는 원본 바이트코드(dex)를 보고 다시 작성했습니다.

- `EntryEditorDialog` 생성자, `refreshInstallment()`
- `MainActivity.render()`의 이월 잔액 계산, `onActivityResult()`의 백업/복원 부분
- `SettingsData.generate()`, `SettingsData.isCard()`
- `AutoDebitEditor` 생성자의 금액·결제수단 초기화
- `MoneyInput.key()`, `RepeatingBackspace.onTouch()`, `ReceiptViewer.ZoomImage.onTouchEvent()`
- `ReceiptImages.load()`, `NotificationInboxStore.offer()`, `LedgerDb`의 분류 이전 코드
- 그 밖에 루프 변수, 제네릭 캐스트 같은 자잘한 컴파일 오류

검증으로 원본 APK와 새로 빌드한 APK의 클래스별 문자열 상수와 프레임워크 API 호출 횟수를 비교했습니다.
남은 차이는 모두 컴파일러 차이(javac와 R8)로 설명되는 것들입니다.
다만 실제 기기에서 화면을 하나하나 눌러 보는 테스트는 아직 하지 않았습니다.

## 알림 수집 버그 수정 (2.30.45)

증상: 은행·카드 알림이 어느 순간부터 보관함에 쌓이지 않음.

1. **수집 시작 시각이 비어 있으면 모든 알림을 버리던 문제**
   `NotificationCollection.receive()`가 `notification_enabled_at`의 기본값을 `Long.MAX_VALUE`로 읽고 있었습니다.
   그래서 이 값이 없는 상태(이 검사가 생기기 전 버전에서 수집을 켜 둔 채 업데이트한 경우)에서는
   화면에 "수집 중"으로 나오면서도 모든 알림이 버려졌습니다.
   이제 기본값은 0이고, `repair()`가 빠진 값을 채웁니다.
2. **백업을 복원하면 수집이 꺼지던 문제**
   `BackupStore.restore()`가 `notification_collection`을 false로 바꾸고 있었습니다.
   이제 켜짐/꺼짐 상태는 그대로 두고 시작 시각만 새로 기록합니다.
3. **리스너 연결이 끊긴 뒤 다시 연결하지 않던 문제**
   앱 업데이트나 절전 기능으로 프로세스가 종료되면 연결이 끊긴 채로 남을 수 있었습니다.
   이제 `MainActivity.onResume()`에서 `NotificationCollection.ensureBound()`로 다시 연결을 요청합니다.
