import { useMemo, useState } from 'preact/hooks'
import { Entry, numFmt } from './model'
import { parsePasted, splitMessages } from './parser'
import { Avatar, Badge, IconCheck, IconLeft, colorOf, useStore } from './parts'
import { Invite, clearError, findInvite, join, leave, normalizeCode, reason, saveEntry, signIn, signOut } from './store'
import { duplicate, suggest } from './suggest'

const Back = ({ title, onBack }: { title: string; onBack: () => void }) => (
  <div class="top">
    <button class="icon-btn" aria-label="뒤로" onClick={onBack}><IconLeft /></button>
    <div class="b" style={{ fontSize: 18 }}>{title}</div>
  </div>
)

/** 사파리에서 처음 열었을 때: 홈 화면에 추가하는 법 */
export function Intro({ onDone }: { onDone: () => void }) {
  return (
    <div class="screen">
      <div class="hero">
        <div class="logo">bud<span class="dot">.</span></div>
        <h2>아이폰에선<br />홈 화면에 추가해서 써요</h2>
        <div class="sub small">앱처럼 아이콘이 생기고, 주소창 없이 열려요.</div>
      </div>
      <div class="card steps">
        {['아래 공유 버튼 누르기', '\'홈 화면에 추가\' 고르기', '홈 화면의 bud. 아이콘으로 열기', 'Google로 로그인 → 초대 코드 입력'].map((t, i) => (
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
      <div class="hero">
        <div class="logo">bud<span class="dot">.</span></div>
        <h2>가족 가계부에<br />로그인해요</h2>
        <div class="sub small">안드로이드 bud.에서 가족을 만든 사람에게 초대 코드를 받아 두세요.</div>
      </div>
      <div style={{ marginTop: 28 }}><button class="btn" onClick={() => { clearError(); signIn() }}>Google로 로그인</button></div>
      {s.error && <div class="err">{s.error}</div>}
    </div>
  )
}

export function NotConfigured() {
  return <div class="center"><div><div class="logo" style={{ margin: '0 auto 16px' }}>bud<span class="dot">.</span></div><div class="b">아직 준비 중이에요</div><div class="sub small">Firebase 웹 설정 없이 만든 화면이에요.</div></div></div>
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
      <div class="hero" style={{ paddingTop: 20 }}>
        <h2 style={{ marginTop: 0 }}>초대 코드를 넣어 주세요</h2>
        <div class="sub small">{s.removed ? '가족 가계부에서 빠졌어요. 다시 들어가려면 새 코드가 필요해요.' : '안드로이드 bud. › 더보기 › 가족 가계부에서 만든 8자리예요.'}</div>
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
          <div class="field" style={{ marginTop: 10 }}>
            <label style={{ width: 'auto' }}>가족에게 보일 이름</label>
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

/** 설정: 내 계정 · 가족 · 문자 넣기 안내 · 나가기 */
export function Settings({ onBack, onGuide, onPaste, onIntro }: { onBack: () => void; onGuide: () => void; onPaste: () => void; onIntro: () => void }) {
  const s = useStore()
  const [confirm, setConfirm] = useState(false)
  const members = s.household?.members ?? []
  const owner = s.household?.ownerUid === s.user?.uid
  return (
    <div class="screen">
      <Back title="설정" onBack={onBack} />
      <div class="card" style={{ padding: '16px 18px' }}>
        <div class="b" style={{ fontSize: 20 }}>{s.household?.name}</div>
        <div class="sub small">{members.length}명 · 안드로이드 bud.과 같은 가계부예요</div>
        <div style={{ marginTop: 12 }}>
          {members.map(m => (
            <div class="row" key={m.uid} style={{ gap: 10, padding: '7px 0' }}>
              <Avatar letter={[...m.name][0] ?? '?'} color={colorOf(members, m.uid)} size={34} />
              <div class="b grow">{m.name}{m.uid === s.user?.uid && <span class="mut" style={{ fontWeight: 500 }}> 나</span>}</div>
              {m.role === 'owner' && <span class="small" style={{ color: 'var(--pri-ink)', fontWeight: 800 }}>관리자</span>}
            </div>
          ))}
        </div>
      </div>
      <div class="card menu">
        <button onClick={onGuide}>문자 오면 바로 넣기 (단축어)</button>
        <button onClick={onPaste}>문자 붙여넣기</button>
        <button onClick={onIntro}>홈 화면에 추가하는 법</button>
      </div>
      <div class="card menu">
        <div class="mi"><div class="grow"><div>{s.user?.name}</div><div class="sub small" style={{ fontWeight: 500 }}>{s.user?.email}</div></div></div>
        <button onClick={() => signOut()}>로그아웃</button>
        {!owner && <button style={{ color: 'var(--pri-ink)' }} onClick={() => setConfirm(true)}>가족 가계부 나가기</button>}
      </div>
      {owner && <p class="sub small" style={{ margin: '12px 6px' }}>초대 · 구성원 관리는 안드로이드 bud.에서 해요.</p>}
      {confirm && (
        <div class="center" style={{ position: 'fixed', inset: 0, background: 'rgba(0,0,0,.4)', minHeight: 0 }} onClick={() => setConfirm(false)}>
          <div class="card" style={{ padding: 22, width: '100%', maxWidth: 340, textAlign: 'left' }} onClick={e => e.stopPropagation()}>
            <div class="b" style={{ fontSize: 18 }}>가족 가계부에서 나갈까요?</div>
            <div class="sub small" style={{ margin: '6px 0 18px' }}>다시 들어오려면 새 초대 코드가 필요해요.</div>
            <div class="row" style={{ gap: 8 }}>
              <button class="btn ghost" onClick={() => setConfirm(false)}>취소</button>
              <button class="btn" onClick={() => { setConfirm(false); leave().then(onBack).catch(() => {}) }}>나가기</button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}

/** 단축어 만드는 법 (문자 오면 웹 bud.을 열어 채움) */
export function Guide({ onBack }: { onBack: () => void }) {
  const url = `${location.origin}/add#sms=`
  const [copied, setCopied] = useState(false)
  const steps = [
    '단축어 앱 › 아래 \'자동화\' › 오른쪽 위 + › \'메시지\'',
    '\'메시지에 포함\'에 승인 (또는 \'보낸 사람\'에 카드사·은행 번호) › \'즉시 실행\' 켜기 › 다음',
    '\'새로운 빈 자동화\' › 동작 추가에서 \'URL 인코딩\' 검색해 넣기 › 입력을 \'단축어 입력\'의 \'내용\'으로',
    '\'텍스트\' 동작 넣고 아래 주소를 붙여넣은 뒤, 바로 뒤에 \'URL 인코딩된 텍스트\' 변수 넣기',
    '\'URL 열기\' 동작 넣기 (입력: 위 텍스트) › 완료',
  ]
  return (
    <div class="screen">
      <Back title="문자 오면 바로 넣기" onBack={onBack} />
      <p class="sub small" style={{ margin: '4px 6px 12px' }}>카드·은행 문자가 오면 단축어가 이 화면을 열어 금액·가게·카드를 채워요. 저장만 누르면 돼요. 문자 원문은 서버로 보내지 않고 폰 안에서만 읽어요.</p>
      <div class="card steps">
        {steps.map((t, i) => <div class="step" key={i} style={{ alignItems: 'flex-start', fontWeight: 600 }}><span class="n">{i + 1}</span><span>{t}</span></div>)}
      </div>
      <div class="sect">붙여넣을 주소</div>
      <div class="shortcut">{url}</div>
      <div style={{ marginTop: 10 }}>
        <button class="btn ghost" onClick={() => navigator.clipboard?.writeText(url).then(() => setCopied(true)).catch(() => {})}>{copied ? '복사했어요' : '주소 복사'}</button>
      </div>
      <p class="sub small" style={{ margin: '14px 6px' }}>
        단축어로 열면 사파리에서 열려요. 사파리에서도 한 번 로그인해 두세요.<br />
        아이폰 설정에 따라 실행 전에 알림을 한 번 눌러야 할 수 있어요.<br />
        문자(SMS)만 받을 수 있어요. 카드사 앱 알림만 오면 카드사에 문자 알림을 신청해 주세요.
      </p>
    </div>
  )
}

/** 문자 여러 개를 한 번에 붙여넣기 → 골라 저장 */
export function Paste({ onBack }: { onBack: () => void }) {
  const s = useStore()
  const [text, setText] = useState('')
  const [found, setFound] = useState<{ e: Entry; dupe: boolean }[] | null>(null)
  const [on, setOn] = useState<boolean[]>([])
  const [picking, setPicking] = useState<number | null>(null)
  const icons = useMemo(() => new Map(s.categories.map(c => [c.name, c.icon])), [s.categories])

  function find() {
    const now = Date.now()
    const items: { e: Entry; dupe: boolean }[] = []
    for (const m of splitMessages(text, now)) {
      const p = parsePasted(m, now)
      if (!p || p.amount <= 0 || p.kind === 'unknown') continue
      const e = suggest(p, m, s.entries, s.categories, s.assets).entry
      const dupe = !!duplicate(e, s.entries) || items.some(x => x.e.amount === e.amount && x.e.date === e.date && x.e.kind === e.kind)
      items.push({ e, dupe })
    }
    setFound(items); setOn(items.map(x => !x.dupe && (x.e.category !== '' || x.e.kind === 2)))
  }
  const count = on.filter(Boolean).length

  return (
    <div class="screen" style={{ paddingBottom: 'calc(env(safe-area-inset-bottom) + 110px)' }}>
      <Back title="문자 붙여넣기" onBack={onBack} />
      <textarea class="textbox" placeholder="메시지 앱에서 카드·은행 문자를 복사해 붙여넣어 주세요. 여러 개를 이어 붙여도 돼요."
        value={text} onInput={e => { setText((e.target as HTMLTextAreaElement).value); setFound(null) }} />
      {found === null ? (
        <div style={{ marginTop: 12 }}><button class="btn ghost" disabled={!text.trim()} onClick={find}>찾기</button></div>
      ) : found.length === 0 ? (
        <div class="card empty" style={{ marginTop: 12 }}>거래 문자를 찾지 못했어요</div>
      ) : <>
        <div class="sect">{found.length}건 찾았어요{found.some(x => x.dupe) && ' · 이미 있는 건 빼 뒀어요'}</div>
        <div class="card list">
          {found.map(({ e, dupe }, i) => (
            <button class="item" key={i} aria-pressed={on[i]}
              onClick={() => (e.category === '' && e.kind !== 2 && !on[i] ? setPicking(i) : setOn(on.map((v, j) => (j === i ? !v : v))))}>
              <span class={`check ${on[i] ? 'on' : ''}`}>{on[i] && <IconCheck />}</span>
              <Badge category={e.category} icon={icons.get(e.category.split(' › ')[0]) ?? ''} kind={e.kind} size={32} />
              <div class="grow">
                <div class="t ell">{e.counterparty || e.note || '내용 없음'}</div>
                <div class="m ell">{+e.date.slice(5, 7)}.{+e.date.slice(8)} · {e.account} · {e.category || (e.kind === 2 ? '이체' : '분류 없음 · 눌러서 고르기')}{dupe && ' · 이미 있음'}</div>
              </div>
              <div class={`amt ${e.kind === 1 ? 'inc' : e.kind === 2 ? 'trn' : 'exp'}`}>{numFmt(e.amount)}</div>
            </button>
          ))}
        </div>
      </>}
      {found && found.length > 0 && (
        <div class="save"><button disabled={count === 0} onClick={() => { found.forEach((x, i) => { if (on[i]) saveEntry(x.e) }); onBack() }}>{count}건 저장</button></div>
      )}
      <p class="sub small" style={{ margin: '14px 6px' }}>문자 원문은 저장하지 않고 이 화면 안에서만 읽어요.</p>
      {picking !== null && found && (
        <div class="sheet-bg" onClick={() => setPicking(null)}>
          <div class="sheet" onClick={ev => ev.stopPropagation()}>
            <div class="b" style={{ fontSize: 17, marginBottom: 14 }}>{found[picking].e.counterparty || numFmt(found[picking].e.amount) + '원'} 분류</div>
            <div class="chips">
              {s.categories.filter(c => !c.archived && !c.name.includes(' › ') && c.income === (found[picking].e.kind === 1)).map(c => (
                <button key={c.name} class="chip soft" onClick={() => {
                  setFound(found.map((x, j) => (j === picking ? { ...x, e: { ...x.e, category: c.name } } : x)))
                  setOn(on.map((v, j) => (j === picking ? true : v))); setPicking(null)
                }}>{c.icon && <span>{c.icon}</span>}{c.name}</button>
              ))}
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
