import { Editor } from './editor'
import { Original } from './original'
import { useMemo, useState } from 'preact/hooks'
import { Entry, numFmt } from './model'
import { Parsed, SHORTCUT_MASK, parsePasted, splitMessages } from './parser'
import { Avatar, Badge, Icon, Sheet, useStore } from './parts'
import { Invite, clearError, dropUrl, findInvite, join, makeDropKey, normalizeCode, reason, saveEntry, signIn, signOut } from './store'
import { Suggestion, duplicate, suggest } from './suggest'

const Back = ({ title, onBack }: { title: string; onBack: () => void }) => (
  <div class="top">
    <button class="icon-btn" aria-label="뒤로" onClick={onBack}><Icon name="left" /></button>
    <div class="b" style={{ fontSize: 18 }}>{title}</div>
  </div>
)

/** 사파리에서 처음 열었을 때: 홈 화면에 추가하는 법 */
export function Intro({ onDone }: { onDone: () => void }) {
  return (
    <div class="screen">
      <div class="hero2">
        <img class="logo" src="/icon-180.png?v=0431" alt="moa." />
        <h2>아이폰에선<br />홈 화면에 추가해서 써요</h2>
        <div class="sub small">앱처럼 아이콘이 생기고, 주소창 없이 열려요.</div>
      </div>
      <div class="card steps">
        {['아래 공유 버튼 누르기', '\'홈 화면에 추가\' 고르기', '홈 화면의 moa. 아이콘으로 열기', 'Google로 로그인 → 초대 코드 입력'].map((t, i) => (
          <div class="step" key={i}><span class="n">{i + 1}</span>{t}</div>
        ))}
      </div>
      <p class="sub small" style={{ margin: '16px 6px' }}>인터넷이 끊겨도 적어 두면 연결될 때 올라가요.<br />은행·카드 알림 자동 입력은 아이폰에선 안 돼요. 대신 문자를 단축어로 넣을 수 있어요.</p>
      <button class="btn ghost" onClick={onDone}>이대로 사파리에서 쓰기</button>
    </div>
  )
}

export function Login() {
  const s = useStore()
  return (
    <div class="screen">
      <div class="hero2">
        <img class="logo" src="/icon-180.png?v=0431" alt="moa." />
        <h2>가족 가계부에<br />로그인해요</h2>
        <div class="sub small">안드로이드 moa.에서 가족을 만든 사람에게 초대 코드를 받아 두세요.</div>
      </div>
      <div style={{ marginTop: 28 }}><button class="btn" onClick={() => { clearError(); signIn() }}>Google로 로그인</button></div>
      {s.error && <div class="err">{s.error}</div>}
    </div>
  )
}

export function NotConfigured() {
  return <div class="center"><div><img class="logo" style={{ margin: '0 auto 16px' }} src="/icon-180.png?v=0431" alt="moa." /><div class="b">아직 준비 중이에요</div><div class="sub small">Firebase 웹 설정 없이 만든 화면이에요.</div></div></div>
}

/** 초대 코드 8자리로 들어가기 */
export function Join() {
  const s = useStore()
  const [code, setCode] = useState('')
  const [inv, setInv] = useState<Invite | null>(null)
  const [name, setName] = useState(s.user?.name.slice(0, 20) ?? '')
  const [msg, setMsg] = useState('')
  const [busy, setBusy] = useState(false)

  async function check(c: string) {
    setInv(null); setMsg('')
    if (c.length !== 8) return
    setBusy(true)
    try {
      const v = await findInvite(c)
      if (!v) setMsg('없는 코드예요. 다시 확인해 주세요')
      else if (v.expiresAt < Date.now()) setMsg('시간이 지난 코드예요. 새 코드를 받아 주세요')
      else setInv(v)
    } catch (e) { setMsg('코드를 확인하지 못했어요. ' + reason(e)) }
    setBusy(false)
  }
  async function go() {
    if (!inv) return
    setBusy(true)
    try { await join(inv, name || '가족') } catch (e) { setMsg('들어가지 못했어요. ' + reason(e)) }
    setBusy(false)
  }

  return (
    <div class="screen">
      <div class="hero2" style={{ paddingTop: 20 }}>
        <h2 style={{ marginTop: 0 }}>초대 코드를 넣어 주세요</h2>
        <div class="sub small">{s.removed ? '가족 가계부에서 빠졌어요. 다시 들어가려면 새 코드가 필요해요.' : '휴대폰 moa. › 더보기 › 가족 가계부에서 만든 8자리예요.'}</div>
      </div>
      <div class="code">
        {Array.from({ length: 8 }, (_, i) => <span key={i} class={`box ${i === code.length ? 'cur' : ''}`}>{code[i] ?? ''}</span>)}
        <input autoFocus autoCapitalize="characters" autoComplete="one-time-code" aria-label="초대 코드" value={code}
          onInput={e => { const c = normalizeCode((e.target as HTMLInputElement).value); setCode(c); check(c) }} />
      </div>
      {busy && <div class="sub small" style={{ textAlign: 'center' }}>확인하는 중…</div>}
      {msg && <div class="err" style={{ textAlign: 'center' }}>{msg}</div>}
      {inv && (
        <div class="card" style={{ padding: 18, marginTop: 14 }}>
          <div class="row" style={{ gap: 12 }}>
            <Avatar letter={[...inv.inviterName][0] ?? '?'} color="#F25B50" size={44} />
            <div>
              <div class="b" style={{ fontSize: 17 }}>'{inv.householdName}'</div>
              <div class="sub small">{inv.inviterName}님이 초대했어요 · 지금 {inv.memberCount}명</div>
            </div>
          </div>
          <div class="kv" style={{ marginTop: 10 }}>
            <label>가족에게 보일 이름</label>
            <input value={name} onInput={e => setName((e.target as HTMLInputElement).value.slice(0, 20))} />
          </div>
          <div style={{ marginTop: 16 }}><button class="btn" disabled={busy || !name.trim()} onClick={go}>들어가기</button></div>
        </div>
      )}
      <div style={{ marginTop: 28, textAlign: 'center' }}>
        <button class="sub small" onClick={() => signOut()}>다른 계정으로 로그인</button>
      </div>
    </div>
  )
}

/** 단축어 만드는 법 (0.40.0: 사파리 없이 우편함으로. 예전 'URL 열기' 방식도 계속 받음) */
export function Guide({ onBack }: { onBack: () => void }) {
  const s = useStore()
  const [copied, setCopied] = useState('')
  const [busy, setBusy] = useState(false)
  const [renew, setRenew] = useState(false)
  const copy = (what: string, text: string) => navigator.clipboard?.writeText(text).then(() => setCopied(what)).catch(() => {})
  const make = async () => { setBusy(true); await makeDropKey(); setBusy(false); setRenew(false); setCopied('') }
  const key = s.dropKey
  const url = key ? dropUrl(key) : ''
  const oldUrl = `${location.origin}/add#sms=`
  const steps = [
    '단축어 앱 › \'자동화\' › 오른쪽 위 + › \'메시지\'',
    '\'메시지에 포함\'에 원 입력 (보낸 사람에 카드사·은행을 골라도 돼요) › \'즉시 실행\' 고르고 \'실행 시 알림\' 끄기 › 다음 › \'새로운 빈 자동화\'',
    '\'텍스트 바꾸기\' 넣기 › 화살표를 펼쳐 \'정규 표현식\' 켜기 › 찾기에 아래 ① 붙여넣기, 바꾸기는 비워 두기, 대상은 \'단축어 입력\'',
    '\'URL 내용 가져오기\' 넣기 › URL 에 아래 ② 붙여넣기 › 화살표를 펼쳐 방법 POST, 요청 본문 JSON',
    '새로운 필드 › 사전 › 키 fields. 그 안에 사전 text, 또 그 안에 텍스트 stringValue 를 만들고 값에 \'바뀐 텍스트\' 변수 넣기',
    '같은 fields 안에 사전 at › 텍스트 stringValue › 값에 \'현재 날짜\' 변수 (문자에 시각이 없을 때 쓰여요) › 완료',
  ]
  return (
    <div class="screen">
      <Back title="문자 오면 모아 두기" onBack={onBack} />
      <p class="sub small" style={{ margin: '4px 6px 12px' }}>카드·은행 문자가 오면 단축어가 뒤에서 보내요. 사파리는 열리지 않아요. 기본 설정은 잔액과 계좌번호 등을 일부 지워요. 앱을 열면 개인 우편함에서 본문을 가져와 암호화하고, 알림을 저장하거나 제외하면 본문도 지워요.</p>
      <details class="old">
        <summary>가린 내용까지 원문으로 받으려면</summary>
        <p class="sub small">먼저 자동화의 보낸 사람을 은행·카드사로 제한하세요. ‘원’만 조건으로 쓰면 개인 대화도 전송될 수 있어요.</p>
        <p class="sub small">기존 자동화의 ‘URL 내용 가져오기’ › fields › text › stringValue에서 ‘바뀐 텍스트’를 ‘단축어 입력’의 메시지 본문으로 바꾸세요. 주소와 현재 날짜는 그대로 둬요.</p>
        <p class="sub small">이 경우 전체 문자가 본인 계정의 서버 우편함에 전송돼 앱을 열 때까지 별도 암호화 없이 남아요. 민감한 문자라면 기본 설정을 유지하거나 직접 붙여넣으세요. 이미 지운 내용은 복원되지 않아요.</p>
      </details>
      {key === undefined ? <div class="card empty">불러오는 중…</div> : !key ? (
        <div class="card" style={{ padding: 18 }}>
          <div class="b" style={{ fontSize: 16, marginBottom: 6 }}>먼저 내 주소를 만들어요</div>
          <p class="sub small" style={{ margin: '0 0 14px' }}>단축어가 문자를 넣을 나만의 주소예요. 넣기만 되고, 주소를 알아도 내역은 볼 수 없어요.</p>
          <button class="btn" disabled={busy} onClick={make}>{busy ? '만드는 중…' : '내 주소 만들기'}</button>
        </div>
      ) : <>
        <div class="card steps">
          {steps.map((t, i) => <div class="step" key={i} style={{ alignItems: 'flex-start', fontWeight: 600 }}><span class="n">{i + 1}</span><span>{t}</span></div>)}
        </div>
        <div class="sect">요청 본문은 이렇게</div>
        <div class="shortcut tree">{'fields  사전\n   text  사전\n      stringValue  텍스트 = 바뀐 텍스트\n   at  사전\n      stringValue  텍스트 = 현재 날짜'}</div>
        <div class="sect">① 찾기에 붙여넣을 식</div>
        <div class="shortcut">{SHORTCUT_MASK}</div>
        <div style={{ marginTop: 10 }}><button class="btn ghost" onClick={() => copy('mask', SHORTCUT_MASK)}>{copied === 'mask' ? '복사했어요' : '식 복사'}</button></div>
        <div class="sect">② URL 에 붙여넣을 내 주소</div>
        <div class="shortcut">{url}</div>
        <div style={{ marginTop: 10 }}><button class="btn ghost" onClick={() => copy('url', url)}>{copied === 'url' ? '복사했어요' : '주소 복사'}</button></div>
        <p class="sub small" style={{ margin: '14px 6px' }}>
          아이폰이 '자동화 실행 중' 알림을 잠깐 띄울 수 있어요. 문자(SMS)만 받을 수 있어요. 카드사 앱 알림만 오면 카드사에 문자 알림을 신청해 주세요.<br />
          {s.drops.length > 0 && <>지금 우편함에 {s.drops.length}건 있어요. 가족 가계부를 열면 바로 알림에 담겨요.<br /></>}
        </p>
        <div class="card" style={{ padding: 14 }}>
          {!renew ? <button class="sub small" onClick={() => setRenew(true)}>주소가 남에게 알려졌다면 새 주소로 바꾸기</button> : <>
            <p class="small" style={{ margin: '0 0 10px' }}>새 주소를 만들면 지금 주소는 막혀요. 단축어의 URL 도 새 주소로 바꿔야 해요.</p>
            <div class="row" style={{ gap: 8 }}>
              <button class="btn ghost" onClick={() => setRenew(false)}>그대로 두기</button>
              <button class="btn" disabled={busy} onClick={make}>새 주소 만들기</button>
            </div>
          </>}
        </div>
      </>}
      <details class="old">
        <summary class="sub small">예전 방식 (사파리로 열기)</summary>
        <p class="sub small" style={{ margin: '8px 6px' }}>이미 만든 단축어도 그대로 받아요. 단축어가 'URL 열기'로 아래 주소 끝에 'URL 인코딩된 텍스트'를 붙여 열면, 사파리에서 읽고 알림에 담아요.</p>
        <div class="shortcut">{oldUrl}</div>
      </details>
    </div>
  )
}

type Pasted = { e: Entry; dupe: boolean; text: string; item: Parsed; suggestion: Suggestion }

export function Paste({ onBack, initial }: { onBack: () => void; initial?: string }) {
  const s = useStore()
  function analyze(value: string) {
    const now = Date.now(), items: Pasted[] = []
    for (const m of splitMessages(value, now)) {
      const p = parsePasted(m, now)
      if (!p || p.amount <= 0 || p.kind === 'unknown') continue
      const suggestion = suggest(p, m, s.entries, s.categories, s.assets)
      const e = suggestion.entry
      const dupe = !!duplicate(e, s.entries) || items.some(x => x.e.amount === e.amount && x.e.date === e.date && x.e.kind === e.kind)
      items.push({ e, dupe, text: m, item: p, suggestion })
    }
    return items
  }
  const checked = (items: Pasted[]) => items.map(x => !x.dupe && x.suggestion.quick)
  const [text, setText] = useState(initial ?? '')
  const [found, setFound] = useState(() => initial?.trim() ? analyze(initial) : null)
  const [on, setOn] = useState(() => checked(found ?? []))
  const [picking, setPicking] = useState<number | null>(null)
  const [source, setSource] = useState<Pasted | null>(null)
  const [manual, setManual] = useState(false)
  const icons = useMemo(() => new Map(s.categories.map(c => [c.name, c.icon])), [s.categories])

  function find(value: string) {
    setText(value)
    const items = analyze(value)
    setFound(items); setOn(checked(items)); setManual(false)
  }
  async function paste() {
    const clip = await navigator.clipboard?.readText?.().catch(() => '')
    if (clip?.trim()) find(text.trim() ? text + '\n\n' + clip : clip)
    else setManual(true)
  }
  const original = source && <Original source={source} onClose={() => setSource(null)} />
  if (found?.length === 1) {
    const row = found[0]
    return <>
      <Editor start={row.e} onClose={onBack} fromSms={{ reason: row.suggestion.reason, note: row.suggestion.note, onOriginal: () => setSource(row) }} />
      {original}
    </>
  }
  const count = on.filter(Boolean).length

  return (
    <div class="screen" style={{ paddingBottom: 'calc(env(safe-area-inset-bottom) + 110px)' }}>
      <Back title="문자·카톡 붙여넣기" onBack={onBack} />
      <p class="sub small">메시지나 카카오톡에서 거래 알림을 길게 눌러 복사하세요. 여러 건은 빈 줄로 나눠 주세요.</p>
      <button class="btn clip-paste" onClick={paste}><Icon name="copy" size={18} /> {text.trim() ? '추가로 붙여넣기' : '복사한 알림 붙여넣기'}</button>
      {manual && <p role="status" class="sub small">아래 칸을 길게 눌러 ‘붙여넣기’를 선택하세요.</p>}
      <textarea class="textbox msg-input" aria-label="거래 알림 입력" placeholder="이곳에 직접 붙여넣어도 돼요"
        value={text} onInput={e => {
          const value = (e.target as HTMLTextAreaElement).value
          if ((e as InputEvent).inputType === 'insertFromPaste') find(value)
          else { setText(value); setFound(null) }
        }} />
      {original}
      {found === null ? (
        <div style={{ marginTop: 12 }}><button class="btn ghost" disabled={!text.trim()} onClick={() => find(text)}>찾기</button></div>
      ) : found.length === 0 ? (
        <div class="card empty" style={{ marginTop: 12 }}>거래를 찾지 못했어요. 금액과 입금·결제 등 거래 내용이 포함됐는지 확인하세요.</div>
      ) : <>
        <div class="sect">{found.length}건 찾았어요{found.some(x => x.dupe) && ' · 이미 있는 건 빼 뒀어요'}</div>
        <div class="card plist">
          {found.map(({ e, dupe }, i) => (
            <div class="msg-row" key={i}>
            <button class="erow" aria-pressed={on[i]}
              onClick={() => (e.category === '' && e.kind !== 2 && !on[i] ? setPicking(i) : setOn(on.map((v, j) => (j === i ? !v : v))))}>
              <span class={`check ${on[i] ? 'on' : ''}`}>{on[i] && <Icon name="check" size={16} />}</span>
              <Badge category={e.category} icon={icons.get(e.category.split(' › ')[0]) ?? ''} kind={e.kind} size={32} />
              <div class="grow">
                <div class="t ell" style={{ textAlign: 'left' }}>{e.counterparty || e.note || '내용 없음'}</div>
                <div class="m ell">{+e.date.slice(5, 7)}.{+e.date.slice(8)} {e.time} · {e.account} · {e.category || (e.kind === 2 ? '이체' : '분류 없음 · 눌러서 고르기')}{dupe && ' · 이미 있음'}</div>
              </div>
              <div class={`a ${e.kind === 1 ? 'inc' : e.kind === 2 ? 'trn' : 'exp'}`}>{numFmt(e.amount)}</div>
            </button>
            <button class="msg-action" onClick={() => setSource(found[i])}>원문 <Icon name="right" size={14} /></button>
            </div>
          ))}
        </div>
      </>}
      {found && found.length > 0 && (
        <div class="savefix"><button class="btn" disabled={count === 0} onClick={() => { found.forEach((x, i) => { if (on[i]) saveEntry(x.e) }); onBack() }}>{count}건 저장</button></div>
      )}
      <p class="sub small" style={{ margin: '14px 6px' }}>붙여넣은 원문은 이 화면에서만 읽어요. 선택한 거래 정보만 가계부에 저장돼요.</p>
      {picking !== null && found && (
        <Sheet title={`${found[picking].e.counterparty || numFmt(found[picking].e.amount) + '원'} 분류`} onClose={() => setPicking(null)}>
          <div class="chips" style={{ marginTop: 14 }}>
            {s.categories.filter(c => !c.archived && !c.name.includes(' › ') && c.income === (found[picking].e.kind === 1)).map(c => (
              <button key={c.name} class="chip" onClick={() => {
                setFound(found.map((x, j) => (j === picking ? { ...x, e: { ...x.e, category: c.name } } : x)))
                setOn(on.map((v, j) => (j === picking ? true : v))); setPicking(null)
              }}>{c.icon && <span>{c.icon} </span>}{c.name}</button>
            ))}
          </div>
        </Sheet>
      )}
    </div>
  )
}
