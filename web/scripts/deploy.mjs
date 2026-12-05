// GitHub 없이 PC 에서 웹 차곡 올리기 (GitHub 이 막혀도 쓸 수 있게)
// 준비: Node 20+, web/firebase-config.txt 에 콘솔의 firebaseConfig 통째로
// 실행: cd web && npm ci && npm run deploy -- <사이트 id>      (처음 한 번 구글 로그인 창이 뜸)
import { execSync } from 'node:child_process'
import { existsSync, readFileSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const web = join(dirname(fileURLToPath(import.meta.url)), '..')
const root = join(web, '..')
const siteFile = join(web, 'site.txt')
const site = (process.argv[2] || (existsSync(siteFile) ? readFileSync(siteFile, 'utf8') : '')).trim()
if (!/^[a-z0-9-]+$/.test(site)) { console.error('사이트 id 를 넣어 주세요: npm run deploy -- chagok-home'); process.exit(1) }
writeFileSync(siteFile, site + '\n') // 다음부터는 npm run deploy 만

const run = (cmd, cwd = web) => execSync(cmd, { cwd, stdio: 'inherit' })
run('node scripts/config-env.mjs')
run('npm test')
run('npm run build')
const project = readFileSync(join(web, '.env.production.local'), 'utf8').match(/VITE_FIREBASE_PROJECT_ID=(.+)/)[1].trim()
const fb = 'npx -y firebase-tools@13.29.1'
try { execSync(`${fb} projects:list`, { cwd: root, stdio: 'ignore' }) } catch { run(`${fb} login`, root) }
run(`${fb} target:apply hosting chagok ${site} --project ${project}`, root)
run(`${fb} deploy --only hosting:chagok --project ${project} --non-interactive`, root)
console.log(`\n올림: https://${site}.web.app`)
