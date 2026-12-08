// 콘솔에서 복사한 firebaseConfig 덩어리(환경 변수 CHAGOK_WEB_CONFIG) → web/.env.production.local
// 값은 화면(로그)에 찍지 않는다. .env*.local 은 커밋하지 않음 (.gitignore)
import { existsSync, readFileSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

// GitHub Actions 는 비밀값으로, PC 에서는 web/firebase-config.txt (커밋 안 함) 로
const file = join(dirname(fileURLToPath(import.meta.url)), '..', 'firebase-config.txt')
const raw = process.env.CHAGOK_WEB_CONFIG || (existsSync(file) ? readFileSync(file, 'utf8') : '')
const pick = key => raw.match(new RegExp(`["']?${key}["']?\\s*:\\s*["']([^"']+)["']`))?.[1] ?? ''
const cfg = { VITE_FIREBASE_API_KEY: pick('apiKey'), VITE_FIREBASE_PROJECT_ID: pick('projectId'), VITE_FIREBASE_APP_ID: pick('appId') }
const missing = Object.entries(cfg).filter(([, v]) => !v).map(([k]) => k)
if (missing.length) {
  console.error(`CHAGOK_WEB_CONFIG 에서 ${missing.join(', ')} 를 찾지 못했어요. Firebase 콘솔의 firebaseConfig 를 통째로 web/firebase-config.txt 에 붙여넣어 주세요.`)
  process.exit(1)
}
const out = join(dirname(fileURLToPath(import.meta.url)), '..', '.env.production.local')
writeFileSync(out, Object.entries(cfg).map(([k, v]) => `${k}=${v}`).join('\n') + '\n')
console.log(`웹 설정 준비됨 (프로젝트 ${cfg.VITE_FIREBASE_PROJECT_ID})`)
