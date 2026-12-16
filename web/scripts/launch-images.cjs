// 아이폰 홈 화면 웹앱 실행 이미지(public/launch/*.png)를 시작 화면 마지막 장면으로 다시 만듦.
// 쓰는 법 (web/ 에서): node scripts/launch-images.cjs   — 크기를 바꾸면 index.html 의 apple-touch-startup-image 도 같이
const { execFileSync } = require('node:child_process')
const { mkdtempSync, writeFileSync } = require('node:fs')
const { tmpdir } = require('node:os')
const { join, resolve } = require('node:path')
const { chromium } = require('playwright')

const web = resolve(__dirname, '..')
const SIZES = [[440, 956, 3], [430, 932, 3], [428, 926, 3], [420, 912, 3], [414, 896, 3], [414, 896, 2], [402, 874, 3], [393, 852, 3], [390, 844, 3], [375, 812, 3], [375, 667, 2], [320, 568, 2]]
const dir = mkdtempSync(join(tmpdir(), 'launch-'))
execFileSync(join(web, 'node_modules/.bin/esbuild'), ['src/splash.tsx', '--bundle', '--format=iife', '--global-name=SP', '--jsx-import-source=preact', '--jsx=automatic', `--outfile=${dir}/sp.js`, '--log-level=warning'], { cwd: web })
writeFileSync(join(dir, 'page.html'), `<!doctype html><html><head><meta charset="utf-8"><style>
@font-face { font-family: Pretendard; font-weight: 600; src: url(file://${web}/public/fonts/pretendard-semibold.woff2) format('woff2'); }
html,body{margin:0;height:100%;overflow:hidden} canvas{width:100vw;height:100vh;display:block}</style><script src="sp.js"></script></head><body><canvas id="c"></canvas></body></html>`)

;(async () => {
  const b = await chromium.launch()
  for (const [w, h, d] of SIZES) for (const dark of [false, true]) {
    const ctx = await b.newContext({ viewport: { width: w, height: h }, deviceScaleFactor: d })
    const p = await ctx.newPage()
    await p.goto(`file://${dir}/page.html`)
    await p.evaluate(async ([w, h, d, dark]) => {
      if (dark) document.documentElement.dataset.theme = 'dark'
      await document.fonts.load('600 14px Pretendard')
      const cv = document.getElementById('c'); cv.width = w * d; cv.height = h * d
      SP.drawSplash(cv.getContext('2d'), 1970, w, h, d)
    }, [w, h, d, dark])
    await p.screenshot({ path: join(web, 'public/launch', `launch-${w * d}x${h * d}${dark ? '-dark' : ''}.png`) })
    await ctx.close()
  }
  await b.close()
})()
