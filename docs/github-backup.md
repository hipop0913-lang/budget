# GitHub 이 막혔을 때

GitHub 계정이 정지되거나 저장소가 사라져도 가계부를 계속 쓰고 고칠 수 있게 준비해 둔 것.

## 1. 그대로 되는 것 · 멈추는 것

| | GitHub 이 막히면 |
|---|---|
| 폰에 설치된 차곡 (안드로이드) | **그대로 됨** — 앱과 데이터는 폰에 있음 |
| 가족 가계부 데이터 | **그대로 됨** — Firebase(`calendar-41ed7`)에 있음, GitHub 과 상관없음 |
| 아이폰 웹 차곡 (이미 올린 것) | **그대로 됨** — Firebase Hosting 에 있음 |
| cal. | 그대로 됨 |
| 웹 새로 올리기 (GitHub Actions) | 멈춤 → 3절 PC 에서 올리기 |
| 클라우드에서 Claude 로 코드 고치기 | 멈춤 → 2절로 새 저장소에 옮긴 뒤 다시 |

## 2. 소스 되살리기

백업 파일 `chagok-source-YYYYMMDD.bundle` 은 커밋 기록까지 전부 들어 있는 git 묶음 파일이다(비밀 파일은 처음부터 저장소에 없으므로 안 들어 있음).
구글 드라이브 등 GitHub 이 아닌 곳에 둔다. 새 작업을 할 때마다 새 묶음으로 바꿔 둔다.

```
git clone chagok-source-YYYYMMDD.bundle budget
cd budget
# 새 저장소(새 GitHub 계정 · GitLab · Bitbucket 등)를 빈 상태로 만든 뒤
git remote set-url origin <새 저장소 주소>
git push -u origin --all
```

그다음 Claude Code 에서 새 저장소를 연결하거나, PC 의 Claude Code 로 `budget` 폴더를 열어 이어서 작업한다.

## 3. GitHub 없이 웹 올리기 (PC)

필요한 것: Node 20 이상(nodejs.org), Firebase 프로젝트에 권한 있는 구글 계정.

1. `web/firebase-config.txt` 를 만들어 Firebase 콘솔의 `const firebaseConfig = { … };` 를 통째로 붙여넣음 (커밋 안 됨)
2. 명령 창에서
   ```
   cd budget/web
   npm ci
   npm run deploy -- chagok-home      ← 사이트 id
   ```
3. 처음 한 번 구글 로그인 창이 뜸 → 로그인. 끝나면 `올림: https://chagok-home.web.app`
4. 다음부터는 `npm run deploy` 만 (사이트 id 는 `web/site.txt` 에 기억, 커밋 안 됨)

시험(`npm test`)이 실패하면 올리지 않는다. 차곡 사이트에만 올리고 cal. 사이트 · 보안 규칙은 건드리지 않는다.

## 4. 안드로이드 앱 빌드에 필요한 것 (GitHub 밖에 보관)

- 서명 키 `chagok-release.jks` 와 `서명키-보관안내.txt` (0.1.0 때 받은 것). **잃어버리면 기존 앱 위에 업데이트 설치가 안 됨**
- `newapp/google-services.json` (Firebase 콘솔 › 프로젝트 설정 › 안드로이드 앱에서 다시 받을 수 있음)
- 마지막으로 받은 APK

클라우드 작업 환경(budget)에 넣어 두면 컨테이너가 바뀌어도 다시 올릴 필요가 없다. 환경 설정 › 환경 변수에 사용자가 직접 넣는다.

- `MOA_KEYSTORE_B64`: `chagok-release.jks` 를 base64 한 값
- `MOA_KEYSTORE_PASSWORD`: 서명 키 비밀번호 (보관 안내 파일)
- `MOA_GOOGLE_SERVICES_B64`: `google-services.json` 을 base64 한 값

`newapp/build.gradle` 이 빌드할 때 이 값으로 `newapp/google-services.json`, `build/moa-release.jks` 를 만든다(둘 다 .gitignore).
`keystore.properties` 가 있으면 그쪽이 먼저. 안드로이드 SDK 는 환경의 설정 스크립트가 `/opt/android-sdk` 에 깔고 `local.properties` 를 쓴다.
단위 시험용 `build/legacy-sample.json` 은 `./gradlew :app:testDebugUnitTest --tests '*LegacyBackupSampleTest*'` 로 만든다.

## 5. 같이 보관할 것 체크

- [ ] 소스 묶음 `chagok-source-YYYYMMDD.bundle` (작업할 때마다 새로)
- [ ] 서명 키 + 보관 안내
- [ ] 최신 APK
- [ ] `firebaseConfig` 복사본 (콘솔에서 다시 볼 수 있음)
- [ ] 배포용 서비스 계정 JSON — 3절 방식이면 필요 없음. 잃어버리면 콘솔에서 새 키를 만들고 옛 키는 지움
