import { render } from 'preact'
import { App } from './app'
import { watchSystemTheme } from './prefs'
import { start } from './store'
import './styles.css'

watchSystemTheme()
start()
render(<App />, document.getElementById('app')!)

// 앱 화면 파일을 폰에 저장해 두어 인터넷 없이도 열림 (가계부 자료는 Firestore 가 따로 저장)
if ('serviceWorker' in navigator && import.meta.env.PROD) navigator.serviceWorker.register('/sw.js').catch(() => {})
