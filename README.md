# 차곡 가계부 (pocket-ledger)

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
