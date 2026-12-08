import { useMemo, useState } from 'preact/hooks'
import { Entry, Kind, SEP, WEEKDAYS, josa, numFmt, rootOf, weekday } from './model'
import { Avatar, IconClose, IconTrash, authorsOf, useStore } from './parts'
import { deleteEntry, saveEntry } from './store'
import { duplicate } from './suggest'

export interface EditorProps {
  start: Entry
  /** 문자에서 읽었을 때 위에 보일 줄 */
  fromSms?: { reason: string; note: string }
  onClose: () => void
}

/** 내역 추가 · 고치기 (안드로이드 EntryEditor 와 같은 검사) */
export function Editor({ start, fromSms, onClose }: EditorProps) {
  const s = useStore()
  const [kind, setKind] = useState(start.kind)
  const [amount, setAmount] = useState(start.amount ? numFmt(start.amount) : '')
  const [date, setDate] = useState(start.date)
  const [note, setNote] = useState(start.note)
  const [party, setParty] = useState(start.counterparty)
  const [memo, setMemo] = useState(start.memo)
  const [category, setCategory] = useState(start.category)
  const [account, setAccount] = useState(start.account || '미지정')
  const [toAccount, setToAccount] = useState(start.toAccount)
  const [error, setError] = useState('')
  const [confirmDelete, setConfirmDelete] = useState(false)
  const editing = start.id !== ''

  const cats = s.categories.filter(c => !c.archived && c.income === (kind === Kind.INCOME))
  const roots = cats.filter(c => !c.name.includes(SEP))
  const root = rootOf(category)
  const subs = cats.filter(c => c.name.startsWith(root + SEP))
  const assets = s.assets.filter(a => !a.archived && (!a.hidden || a.name === account || a.name === toAccount))
  const a = Number(amount.replace(/[^\d]/g, '')) || 0

  const draft = (): Entry => ({
    ...start, kind, amount: a, date, note: note.trim(), memo: memo.trim(),
    category: kind === Kind.TRANSFER ? '' : category,
    account: account || '미지정', toAccount: kind === Kind.TRANSFER ? toAccount : '',
    counterparty: kind === Kind.TRANSFER ? '' : party.trim(), fee: kind === start.kind && kind !== Kind.INCOME ? start.fee : 0, // 지출은 포인트 · 할인 (앱에서 넣은 값 유지)
  })
  const dupe = useMemo(() => (editing ? undefined : duplicate(draft(), s.entries)), [editing, kind, a, date, s.entries])

  function save() {
    if (a <= 0) { setError('금액을 넣어주세요'); return }
    if (kind !== Kind.TRANSFER && !category) { setError('분류를 골라주세요'); return }
    if (kind === Kind.TRANSFER && (!toAccount || toAccount === account)) { setError('입금 자산을 출금과 다르게 골라주세요'); return }
    saveEntry(draft())
    onClose()
  }

  const authors = authorsOf(s.household?.members ?? [])
  const wrote = editing ? authors.get(start.createdBy) : undefined
  const fixed = editing && start.updatedBy !== start.createdBy ? authors.get(start.updatedBy) : undefined
  const at = start.createdAt ? new Date(start.createdAt).toLocaleString('ko-KR', { timeZone: 'Asia/Seoul', month: 'long', day: 'numeric', hour: 'numeric', minute: '2-digit' }) : ''
  const kinds: [number, string, string][] = [[Kind.EXPENSE, '지출', ''], [Kind.INCOME, '수입', 'inc-on'], [Kind.TRANSFER, '이체', 'trn-on']]

  return (
    <div class="screen" style={{ paddingBottom: 'calc(env(safe-area-inset-bottom) + 110px)' }}>
      <div class="top">
        <button class="icon-btn" aria-label="닫기" onClick={onClose}><IconClose /></button>
        <div class="grow" style={{ textAlign: 'center' }}>
          <div class="seg" role="tablist">
            {kinds.map(([k, label, cls]) => (
              <button key={k} role="tab" aria-selected={kind === k} class={kind === k ? `on ${cls}` : ''}
                onClick={() => { if (k !== kind) { setKind(k); setCategory('') } }}>{label}</button>
            ))}
          </div>
        </div>
        {editing ? <button class="icon-btn" aria-label="지우기" onClick={() => setConfirmDelete(true)}><IconTrash /></button> : <div style={{ width: 40 }} />}
      </div>

      {fromSms && (
        <div class="banner">
          <div class="h">문자에서 읽었어요</div>
          <div class="sub">{fromSms.reason || '분류를 골라 주세요'}</div>
          {fromSms.note && <div class="warn">{fromSms.note}</div>}
        </div>
      )}
      {dupe && <div class="warn" style={{ marginTop: 10 }}>{+dupe.date.slice(5, 7)}월 {+dupe.date.slice(8)}일에 같은 금액 내역이 있어요 ({dupe.note || dupe.counterparty || dupe.category})</div>}

      <label class="date-btn">
        {+date.slice(5, 7)}월 {+date.slice(8, 10)}일 ({WEEKDAYS[weekday(date)]}) ›
        <input type="date" value={date} aria-label="날짜" onInput={e => { const v = (e.target as HTMLInputElement).value; if (v) setDate(v) }} />
      </label>
      <div class="amount">
        <input inputMode="numeric" placeholder="0" value={amount} aria-label="금액" autoFocus={!editing && !fromSms}
          onInput={e => { const d = (e.target as HTMLInputElement).value.replace(/[^\d]/g, '').slice(0, 12); setAmount(d ? numFmt(Number(d)) : ''); setError('') }} />
        <span>원</span>
      </div>
      <div class="field">
        <label>내용</label>
        <input value={note} placeholder={kind === Kind.INCOME ? '어디서 받았나요?' : kind === Kind.TRANSFER ? '무엇을 옮겼나요?' : '어디에 썼나요?'}
          onInput={e => setNote((e.target as HTMLInputElement).value)} />
      </div>
      {kind !== Kind.TRANSFER && (
        <div class="field">
          <label>{kind === Kind.INCOME ? '입금처' : '지출처'}</label>
          <input value={party} placeholder="선택" onInput={e => setParty((e.target as HTMLInputElement).value)} />
        </div>
      )}

      {kind !== Kind.TRANSFER && <>
        <div class="sect">분류</div>
        <div class="chips">
          {roots.map(c => (
            <button key={c.name} class={`chip ${root === c.name ? 'on' : ''}`} onClick={() => { setCategory(c.name); setError('') }}>
              {c.icon && <span>{c.icon}</span>}{c.name}
            </button>
          ))}
        </div>
        {subs.length > 0 && (
          <div class="chips" style={{ marginTop: 8 }}>
            {subs.map(c => {
              const leaf = c.name.slice(root.length + SEP.length)
              return <button key={c.name} class={`chip soft ${category === c.name ? 'on' : ''}`} onClick={() => setCategory(category === c.name ? root : c.name)}>{leaf}</button>
            })}
          </div>
        )}
      </>}

      <div class="sect">{kind === Kind.TRANSFER ? '출금 자산' : '자산'}</div>
      <div class="chips">
        {assets.map(x => <button key={x.name} class={`chip ${account === x.name ? 'on' : ''}`} onClick={() => setAccount(x.name)}>{x.name}</button>)}
      </div>
      {kind === Kind.TRANSFER && <>
        <div class="sect">입금 자산</div>
        <div class="chips">
          {assets.filter(x => x.name !== account).map(x => <button key={x.name} class={`chip ${toAccount === x.name ? 'on' : ''}`} onClick={() => { setToAccount(x.name); setError('') }}>{x.name}</button>)}
        </div>
      </>}

      <div class="field" style={{ marginTop: 10 }}>
        <label>메모</label>
        <input value={memo} placeholder="메모 남기기" onInput={e => setMemo((e.target as HTMLInputElement).value)} />
      </div>
      {wrote && (
        <div class="author">
          <Avatar letter={wrote.letter} color={wrote.color} size={18} />
          {josa(wrote.name, '이', '가')} 적음{at && ` · ${at}`}{fixed && ` · ${josa(fixed.name, '이', '가')} 고침`}
        </div>
      )}
      {error && <div class="err">{error}</div>}

      <div class="save"><button onClick={save}>저장</button></div>

      {confirmDelete && (
        <div class="center" style={{ position: 'fixed', inset: 0, background: 'rgba(0,0,0,.4)', minHeight: 0 }} onClick={() => setConfirmDelete(false)}>
          <div class="card" style={{ padding: 22, width: '100%', maxWidth: 340, textAlign: 'left' }} onClick={e => e.stopPropagation()}>
            <div class="b" style={{ fontSize: 18 }}>이 내역을 지울까요?</div>
            <div class="sub small" style={{ margin: '6px 0 18px' }}>가족 모두의 가계부에서 지워져요.</div>
            <div class="row" style={{ gap: 8 }}>
              <button class="btn ghost" onClick={() => setConfirmDelete(false)}>취소</button>
              <button class="btn" onClick={() => { deleteEntry(start.id); onClose() }}>지우기</button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
