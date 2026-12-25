// 내역 입력 · 수정 (안드로이드 ui/entry/EntryEditor: 폼 카드 + 앱 숫자판 + 아래에서 올라오는 고르기 창)
import { ComponentChildren } from 'preact'
import { useMemo, useState } from 'preact/hooks'
import { evaluate, hasOp, press, pretty } from './calc'
import { useAssetNames, useIcons } from './home'
import { Asset, Category, Entry, Favorite, Kind, SEP, Suggestion, WEEKDAYS, dateLabel, josa, numFmt, oneSpace, suggestions, todaySeoul, weekday } from './model'
import { AmountSheet, AssetMark, Avatar, Badge, ConfirmSheet, Icon, NumberPad, Segmented, Sheet, authorsOf, toast, useOwnership, useStore } from './parts'
import { setPrefs, usePrefs } from './prefs'
import { Recur, installmentName, linkOf, slotsFor } from './recur'
import { createInstallment, deleteEntry, deleteFavorite, linkEntry, saveEntry, saveFavorite, unlinkRun } from './store'
import { duplicate } from './suggest'
import { getOriginal, untilLabel } from './originals'
import { OriginalSheet } from './inbox'

export interface EditorProps {
  start: Entry
  /** 문자에서 읽었을 때 위에 보일 줄 */
  fromSms?: { reason: string; note: string; onSaved?: (e: Entry) => void }
  /** 미리 채운 새 내역 (정기 일정 '확인하고 입력'): 저장은 onSaved 가 함 */
  draft?: { title: string; onSaved: (e: Entry) => void }
  onClose: () => void
}

type Field = '' | 'amount' | 'fee'

export function Editor({ start, fromSms, draft, onClose }: EditorProps) {
  const s = useStore()
  const original = start.id && !draft ? start : null
  const fresh = !original && !fromSms && !draft
  const [kind, setKind] = useState(start.kind)
  const [amount, setAmount] = useState(start.amount > 0 ? String(start.amount) : '')
  const [fee, setFee] = useState(start.fee > 0 ? String(start.fee) : '')
  const [date, setDate] = useState(start.date)
  const [category, setCategory] = useState(start.category)
  const [account, setAccount] = useState(start.account || '미지정')
  const [toAccount, setToAccount] = useState(start.toAccount)
  const [note, setNote] = useState(start.note)
  const [party, setParty] = useState(start.counterparty)
  const [memo, setMemo] = useState(start.memo)
  const [active, setActive] = useState<Field>(original ? '' : 'amount')
  const [picker, setPicker] = useState<'' | 'category' | 'account' | 'to' | 'date'>('')
  const [error, setError] = useState('')
  const [confirmDelete, setConfirmDelete] = useState(false)
  const [favOpen, setFavOpen] = useState(false)
  const [typing, setTyping] = useState<'' | 'note' | 'party'>('')
  const [offer, setOffer] = useState<Entry | null>(null)
  const [months, setMonths] = useState(1) // 할부 개월 (1 = 일시불)
  const [askMonths, setAskMonths] = useState(false)
  // 구성원 (0.55.1): 이미 적은 내역을 고칠 때, 가족을 만든 사람만 누가 쓴 건지 바꿀 수 있음
  const [author, setAuthor] = useState(original?.createdBy ?? '')
  const iconOf = useIcons()
  const names = useAssetNames()
  const accent = kind === Kind.INCOME ? 'var(--inc)' : kind === Kind.TRANSFER ? 'var(--transfer)' : 'var(--pri)'
  const assetOf = (n: string) => s.assets.find(a => a.name === n)
  const today = todaySeoul()
  // 할부: 새 내역 · 문자 내역 · 일시불로 저장했던 카드 내역에서 고를 수 있음. 이미 할부 회차인 내역은 안내만
  const partOf = original ? s.parts.find(p => p.entry === original.id) : undefined
  const partPlan = partOf ? s.installments.find(i => i.id === partOf.installment) : undefined
  const canSplit = !partOf && !draft && kind === Kind.EXPENSE && assetOf(account)?.kind === 'card'
  const split = canSplit ? months : 1

  function build(): Entry | null {
    const a = evaluate(amount) ?? 0
    if (a <= 0) { setError(hasOp(amount) ? '계산 결과를 확인해주세요' : '금액을 입력해주세요'); return null }
    if (kind !== Kind.TRANSFER && !category) { setError('분류를 골라주세요'); return null }
    if (kind === Kind.TRANSFER && (!toAccount || toAccount === account)) { setError('입금 자산을 출금과 다르게 골라주세요'); return null }
    if (kind !== Kind.INCOME && hasOp(fee) && evaluate(fee) === null) { setError('계산 결과를 확인해주세요'); return null }
    return {
      ...start, kind, amount: a, category: kind === Kind.TRANSFER ? '' : category, note: oneSpace(note), date, account: account || '미지정',
      toAccount: kind === Kind.TRANSFER ? toAccount : '', counterparty: kind === Kind.TRANSFER ? '' : oneSpace(party),
      fee: kind === Kind.INCOME ? 0 : evaluate(fee) ?? 0, memo: memo.trim(),
      ...(original && canReassign && author ? { createdBy: author } : {}),
    }
  }
  const draftForDupe = useMemo(() => ({ ...start, kind, amount: evaluate(amount) ?? 0, date }), [kind, amount, date])
  const dupe = useMemo(() => (original ? undefined : duplicate(draftForDupe, s.entries)), [draftForDupe, s.entries])

  function save(keepGoing = false) {
    const e = build()
    if (!e) return
    let saved = e
    if (split > 1) createInstallment(e, split, installmentName(e), original?.id)
    else if (draft) draft.onSaved(e)
    else saved = { ...e, id: saveEntry(e) }
    fromSms?.onSaved?.(saved)
    if (fresh) setPrefs({ lastEntryDate: e.date, lastEntrySavedOn: today })
    if (!keepGoing) { onClose(); return }
    setAmount(''); setFee(''); setNote(''); setParty(''); setMemo(''); setError(''); setOffer(null); setMonths(1); setActive('amount')
    toast('저장했어요. 이어서 적어 주세요')
  }


  function key(k: string) {
    setError('')
    const cur = active === 'fee' ? fee : amount
    const next = press(cur, k)
    if (active === 'fee') setFee(next); else setAmount(next)
  }
  function done() {
    const cur = active === 'fee' ? fee : amount
    if (hasOp(cur)) {
      const r = evaluate(cur)
      if (r === null) { setError('계산할 수 없는 식이에요'); return }
      if (active === 'fee') setFee(String(r)); else setAmount(String(r))
    }
    if (active === 'amount' && !original && kind !== Kind.TRANSFER && !category) setPicker('category')
    setActive('')
  }

  const showPoints = kind === Kind.EXPENSE && (fee !== '' || active === 'fee')
  const authors = authorsOf(s.household?.members ?? [])
  const wrote = original ? authors.get(original.createdBy) : undefined
  // 알림으로 저장한 내역이면 그 알림 원문 (이 기기에 남아 있을 때만, 0.63.0)
  const origOf = useMemo(() => {
    const id = original ? s.inboxDone.find(x => x.entryId === original.id)?.id : undefined
    const o = id ? getOriginal(id) : undefined
    return id && o ? { id, o } : undefined
  }, [original, s.inboxDone])
  const [showOrig, setShowOrig] = useState(false)
  // 정기지출 연계 (0.64.0): 저장된 지출 · 수입 내역. 묶였으면 어느 회차인지 · 풀기, 아니면 맞을 만한 회차를 골라 연결
  const live = original ? s.entries.find(x => x.id === original.id) ?? original : undefined
  const recurLink = useMemo(() => (live ? linkOf(live.id, s) : null), [live, s.runs, s.schedules])
  const slots = useMemo(() => (live && !recurLink && (live.kind === Kind.EXPENSE || live.kind === Kind.INCOME)
    ? slotsFor(live, s, s.user?.uid ?? '', new Set((s.household?.members ?? []).map(m => m.uid))) : []), [live, recurLink, s.schedules, s.runs, s.parts, s.household])
  const [slotPick, setSlotPick] = useState(false)
  const md = (d: string) => `${+d.slice(5, 7)}월 ${+d.slice(8, 10)}일`
  const canReassign = !!original && !!s.user && s.household?.ownerUid === s.user.uid && authors.size >= 2
  const fixed = original && original.updatedBy !== original.createdBy ? authors.get(original.updatedBy) : undefined
  const at = original?.createdAt ? new Date(original.createdAt).toLocaleString('ko-KR', { timeZone: 'Asia/Seoul', month: 'long', day: 'numeric', hour: 'numeric', minute: '2-digit' }) : ''
  const blurText = (f: 'note' | 'party') => setTimeout(() => setTyping(t => (t === f ? '' : t)), 120)
  const pickSuggestion = (sg: Suggestion, f: 'note' | 'party') => {
    if (f === 'note') setNote(sg.value); else setParty(sg.value)
    setTyping('')
    ;(document.activeElement as HTMLElement | null)?.blur()
    if (!original) setOffer(sg.last)
  }
  const paid = evaluate(amount) ?? 0, used = evaluate(fee) ?? 0

  return (
    <div class="ed">
      <div class="ed-top">
        <button class="icon-btn" aria-label="입력 닫기" onClick={onClose}><Icon name="close" /></button>
        <div class="tt">{original ? '내역 수정' : draft ? draft.title : fromSms ? '문자 내역 저장' : '내역 추가'}</div>
        <button class="icon-btn" style={{ color: 'var(--sub)' }} aria-label="즐겨찾기" onClick={() => { setActive(''); setFavOpen(true) }}><Icon name="star" /></button>
        {original && <button class="icon-btn" style={{ color: 'var(--sub)' }} aria-label="내역 삭제" onClick={() => setConfirmDelete(true)}><Icon name="trash" /></button>}
      </div>
      <div class="ed-body">
        <Segmented items={['지출', '수입', '이체']} selected={kind} colors={['var(--pri)', 'var(--inc)', 'var(--transfer)']}
          onSelect={k => { if (k !== kind) { setKind(k); setCategory(''); setFee('') } }} />
        {fromSms && (
          <div class="smsbox">
            <div class="h">문자에서 읽었어요</div>
            <div class="sub">{fromSms.reason || '분류를 골라 주세요'}</div>
            {fromSms.note && <div class="warn">{fromSms.note}</div>}
          </div>
        )}
        {dupe && <div class="warn">{+dupe.date.slice(5, 7)}월 {+dupe.date.slice(8)}일에 같은 금액 내역이 있어요 ({dupe.note || dupe.counterparty || dupe.category})</div>}

        <div class="card form">
          <Row1 label="일시" onClick={() => { setActive(''); setPicker('date') }}>{dateLabel(date, today)}</Row1>
          <Dv />
          <Row1 label="금액" onClick={() => setActive('amount')} minH={hasOp(amount) ? 70 : 54}
            trailing={kind === Kind.EXPENSE && !showPoints ? <button class="ptag" aria-label="포인트 · 할인 넣기" onClick={e => { e.stopPropagation(); setActive('fee') }}>+ 포인트</button> : undefined}>
            <Money expr={amount} focused={active === 'amount'} accent={accent} size={20} />
          </Row1>
          <Dv on={active === 'amount'} accent={accent} />
          {showPoints && <>
            <Row1 label="포인트" onClick={() => setActive('fee')} minH={(hasOp(fee) ? 64 : 50) + (paid > 0 && used > 0 ? 14 : 0)}>
              <div>
                <Money expr={fee} focused={active === 'fee'} accent={accent} size={15} />
                {paid > 0 && used > 0 && <div class="ptsum">총액 {numFmt(paid + used)}원 (결제액 + 포인트)</div>}
              </div>
            </Row1>
            <Dv on={active === 'fee'} accent={accent} />
          </>}
          {kind !== Kind.TRANSFER && <>
            <Row1 label="분류" onClick={() => { setActive(''); setPicker('category') }}>
              {category ? <><Badge category={category} icon={iconOf({ kind, category })} kind={kind} size={26} /><span class="ell">{category}</span></> : <span class="ph">분류 고르기</span>}
            </Row1>
            <Dv />
          </>}
          <Row1 label={kind === Kind.TRANSFER ? '출금' : '자산'} onClick={() => { setActive(''); setPicker('account') }}>
            <AssetValue a={assetOf(account)} name={account || '미지정'} />
          </Row1>
          <Dv />
          {partOf && <>
            <div class="r1"><span class="l">할부</span><span class="v" style={{ fontSize: 14 }}>{partPlan ? `${partPlan.months}개월 중 ${partOf.number}회차 · 전체 ${numFmt(partPlan.total)}원` : `${partOf.number}회차`}</span></div>
            <Dv />
          </>}
          {canSplit && <>
            <div class="r1 r1-m" style={{ paddingRight: 10 }}>
              <span class="l">할부</span>
              <div class="mchips" role="radiogroup" aria-label="할부">
                {[1, 3, 6, 12, 0].map(m => {
                  const on = m === 0 ? ![1, 3, 6, 12].includes(months) : months === m
                  return <button key={m} role="radio" aria-checked={on} class={on ? 'on' : ''} aria-label={m === 1 ? '일시불' : m === 0 ? '할부 개월 직접 입력' : `${m}개월`}
                    onClick={() => (m === 0 ? setAskMonths(true) : setMonths(m))}>{m === 1 ? '일시불' : m === 0 ? (on ? `${months}개월` : '직접') : `${m}개월`}</button>
                })}
              </div>
            </div>
            <Dv />
          </>}
          {kind === Kind.TRANSFER && <>
            <Row1 label="입금" onClick={() => { setActive(''); setPicker('to') }}
              trailing={<button class="icon-btn" style={{ width: 36, height: 36, color: 'var(--sub)' }} aria-label="출금 입금 바꾸기" onClick={e => { e.stopPropagation(); const t = account; setAccount(toAccount); setToAccount(t) }}><Icon name="swap" /></button>}>
              {toAccount ? <AssetValue a={assetOf(toAccount)} name={toAccount} /> : <span class="ph">입금 자산 고르기</span>}
            </Row1>
            <Dv />
            <Row1 label="수수료" onClick={() => setActive('fee')} minH={hasOp(fee) ? 64 : 50}>
              <Money expr={fee} focused={active === 'fee'} accent={accent} size={15} />
            </Row1>
            <Dv on={active === 'fee'} accent={accent} />
          </>}
          <TextRow label="내용" value={note} hint="선택" onInput={v => { setNote(v); setOffer(null) }} onFocus={() => { setActive(''); setTyping('note') }} onBlur={() => blurText('note')} />
          {typing === 'note' && <SuggestList list={suggestions(s.entries, kind, note, e => e.note)} query={note} onPick={sg => pickSuggestion(sg, 'note')} />}
          {kind !== Kind.TRANSFER && <>
            <Dv />
            <TextRow label={kind === Kind.INCOME ? '수입처' : '지출처'} value={party} hint="선택" onInput={v => { setParty(v); setOffer(null) }}
              onFocus={() => { setActive(''); setTyping('party') }} onBlur={() => blurText('party')} />
            {typing === 'party' && <SuggestList list={suggestions(s.entries, kind, party, e => e.counterparty)} query={party} onPick={sg => pickSuggestion(sg, 'party')} />}
          </>}
        </div>

        {offer && (
          <div class="lastrec">
            <div style={{ color: 'var(--pri-ink)', fontSize: 13, fontWeight: 700 }} class="ell">{offer.counterparty === party && party ? party : note} · 지난번 기록</div>
            <div class="row" style={{ marginTop: 8, gap: 10 }}>
              <Badge category={offer.category} icon={iconOf(offer)} kind={offer.kind} size={36} />
              <div class="grow">
                <div style={{ fontSize: 15, fontWeight: 700 }}>{offer.kind === Kind.TRANSFER ? '이체' : offer.category || '미분류'}</div>
                <div class="sub" style={{ fontSize: 12 }}>
                  {offer.kind === Kind.TRANSFER ? `${names(offer.account)} → ${names(offer.toAccount)}` : names(offer.account)}
                  {offer.note && offer.note !== note && ` · 내용 "${offer.note}"`} · {numFmt(offer.amount)}원
                </div>
              </div>
            </div>
            <div class="row" style={{ gap: 8, marginTop: 12 }}>
              <button class="sbtn" style={{ flex: 2.3, height: 46, borderRadius: 14, background: accent, fontSize: 15 }} onClick={() => {
                const last = offer
                if (last.kind === kind) {
                  if (kind !== Kind.TRANSFER && s.categories.some(c => c.name === last.category && c.income === (kind === Kind.INCOME))) setCategory(last.category)
                  if (s.assets.some(a => a.name === last.account)) setAccount(last.account)
                  if (kind === Kind.TRANSFER && s.assets.some(a => a.name === last.toAccount)) setToAccount(last.toAccount)
                }
                if (!note.trim()) setNote(last.note)
                if (!party.trim() && kind !== Kind.TRANSFER) setParty(last.counterparty)
                if (!amount) setAmount(String(last.amount))
                setOffer(null); setError('')
              }}>그대로 채우기</button>
              <button class="sbtn" style={{ flex: 1, height: 46, borderRadius: 14, background: 'var(--card)', color: 'var(--ink)', fontSize: 14 }} onClick={() => setOffer(null)}>괜찮아요</button>
            </div>
          </div>
        )}

        {split > 1 && paid > 0 && (
          <div class="ipreview">
            <b>매월 {numFmt(Recur.partAmount(paid, months, 2))}원 × {months}회 · {date.slice(0, 4)}년 {+date.slice(5, 7)}월 ~ {(d => `${d.slice(0, 4)}년 ${+d.slice(5, 7)}월`)(Recur.partDate(date, months))}</b>
            <span>{original ? '저장하면 이 내역 대신 할부로 나눠 들어가요' : '매달 이날 그 달 몫이 자동으로 들어가요'}{paid % months !== 0 ? ` (첫 달 ${numFmt(Recur.partAmount(paid, months, 1))}원)` : ''}</span>
          </div>
        )}
        <div class="card memo">
          <TextRow label="메모" value={memo} hint="메모 남기기" multi onInput={setMemo} onFocus={() => setActive('')} />
        </div>
        {canReassign && <AuthorChips members={s.household!.members} me={s.user!.uid} value={author} onPick={setAuthor} />}
        {origOf && (
          <button class="card origrow" aria-label="알림 원문 보기" onClick={() => setShowOrig(true)}>
            <span class="grow"><b>알림 원문</b><small>문자 · 이 기기에만 · {untilLabel(origOf.o)}까지</small></span>
            <span class="mut"><Icon name="right" size={16} /></span>
          </button>
        )}
        {live && (recurLink || slots.length > 0) && (
          <div class="card recurrow">
            <span class="l">정기지출</span>
            {recurLink ? <>
              <span class="v ell">{recurLink.schedule.name} · {md(recurLink.date)} 회차</span>
              {!live.id.startsWith('sch_') && <button class="unl" aria-label="정기지출 연결 풀기" onClick={() => { unlinkRun(recurLink.schedule, recurLink.date, live.id); toast('연결을 풀었어요') }}>풀기</button>}
            </> : <button class="lk" aria-label="정기지출과 연결하기" onClick={() => setSlotPick(true)}>연결하기 ›</button>}
          </div>
        )}
        {wrote && (
          <div class="author">
            <Avatar letter={wrote.letter} color={wrote.color} size={18} />
            {josa(wrote.name, '이', '가')} 적음{at && ` · ${at}`}{fixed && ` · ${josa(fixed.name, '이', '가')} 고침`}
          </div>
        )}
        {error && <div class="err" role="alert">{error}</div>}
        <div class="savebar">
          <button class="main" style={{ background: accent }} onClick={() => save()}>저장하기</button>
          {fresh && <>
            <button class="more" aria-label="저장하고 이어서 입력" onClick={() => save(true)}>계속</button>
          </>}
        </div>
      </div>
      {active && <NumberPad accent={accent} onKey={key} onDone={done} onClose={() => setActive('')} />}
      {slotPick && live && (
        <Sheet title="어느 정기지출의 회차인가요?" onClose={() => setSlotPick(false)}>
          {slots.map(x => {
            const skipped = s.runs.some(r => r.schedule === x.schedule.id && r.date === x.date && r.state === 'skipped')
            return (
              <button key={x.schedule.id + x.date} class="slot" onClick={() => { linkEntry(x.schedule, x.date, live); setSlotPick(false); toast(`'${x.schedule.name}' ${md(x.date)} 회차와 연결했어요`) }}>
                <span class="grow"><b class="ell">{x.schedule.name}</b><small class="ell">{md(x.date)} 회차 · {numFmt(x.schedule.amount)}원{x.why && ` · ${x.why}`}{skipped && ' · 건너뜀'}</small></span>
                {x.best && <span class="pill">추천</span>}
              </button>
            )
          })}
          <p class="sub small" style={{ margin: '12px 4px 0' }}>연결하면 그 회차가 '입력됨'이 되고 홈 지출 예정에서 빠져요.</p>
        </Sheet>
      )}
      {showOrig && origOf && <OriginalSheet id={origOf.id} onClose={() => setShowOrig(false)} />}

      {picker === 'date' && <DayPicker initial={date} onClose={() => setPicker('')} onPick={d => { setDate(d); setPicker('') }} />}
      {picker === 'category' && (
        <CategoryPicker list={s.categories.filter(c => c.income === (kind === Kind.INCOME) && !c.archived)} kind={kind}
          onClose={() => setPicker('')} onPick={c => { setCategory(c); setError(''); setPicker('') }} />
      )}
      {(picker === 'account' || picker === 'to') && (
        <AssetPicker current={picker === 'to' ? toAccount : account} others onClose={() => setPicker('')}
          onPick={n => { if (picker === 'to') setToAccount(n); else setAccount(n); setError(''); setPicker('') }} />
      )}
      {askMonths && <AmountSheet title="할부 개월" hint="2 ~ 60개월" initial={0} money={false} suffix="개월" maxDigits={2}
        check={v => (v >= 2 && v <= 60 ? null : '2 ~ 60개월로 넣어 주세요')} onSave={v => { setMonths(v); setAskMonths(false) }} onClose={() => setAskMonths(false)} />}
      {favOpen && <FavoriteSheet list={s.favorites.filter(f => f.kind === kind)} kindName={['지출', '수입', '이체'][kind] ?? ''} iconOf={iconOf}
        onPick={f => {
          setKind(f.kind); if (f.amount > 0) setAmount(String(f.amount)); setCategory(f.category)
          if (f.account && s.assets.some(a => a.name === f.account)) setAccount(f.account)
          setToAccount(f.toAccount); setNote(f.note); setParty(f.counterparty); setFee(f.fee > 0 ? String(f.fee) : ''); setError('')
          setActive(f.amount > 0 ? '' : 'amount'); setFavOpen(false)
        }}
        onAdd={() => {
          if (kind !== Kind.TRANSFER && !category) { toast('분류를 고르면 넣을 수 있어요'); return }
          const nm = (note.trim() || party.trim() || category.split(SEP).pop() || '이체').slice(0, 20)
          const ok = saveFavorite({ name: nm, kind, amount: evaluate(amount) ?? 0, category: kind === Kind.TRANSFER ? '' : category, account, toAccount: kind === Kind.TRANSFER ? toAccount : '',
            note: oneSpace(note), counterparty: oneSpace(party), fee: kind === Kind.TRANSFER ? evaluate(fee) ?? 0 : 0 })
          toast(ok ? '즐겨찾기에 추가했어요' : '이미 같은 즐겨찾기가 있어요')
        }}
        onClose={() => setFavOpen(false)} />}
      {confirmDelete && original && (
        <ConfirmSheet title="이 내역을 삭제할까요?" text="삭제한 내역은 되돌릴 수 없어요. 가족 모두의 가계부에서 지워져요." confirm="삭제"
          onClose={() => setConfirmDelete(false)} onConfirm={() => { deleteEntry(original.id); setConfirmDelete(false); onClose() }} />
      )}
    </div>
  )
}

function Row1({ label, onClick, children, trailing, minH = 50 }: { label: string; onClick: () => void; children: ComponentChildren; trailing?: ComponentChildren; minH?: number }) {
  return (
    <div class="r1" role="button" tabIndex={0} aria-label={label} style={{ minHeight: minH, cursor: 'pointer' }} onClick={onClick}
      onKeyDown={e => { if (e.key === 'Enter') onClick() }}>
      <span class="l">{label}</span>
      <span class="v">{children}</span>
      {trailing ?? <span class="chev"><Icon name="right" size={16} /></span>}
    </div>
  )
}

const Dv = ({ on, accent }: { on?: boolean; accent?: string }) => <div class={`dv ${on ? 'on' : ''}`} style={on ? { background: accent } : undefined} />

function TextRow({ label, value, hint, onInput, onFocus, onBlur, multi }: { label: string; value: string; hint: string; onInput: (v: string) => void; onFocus: () => void; onBlur?: () => void; multi?: boolean }) {
  return (
    <label class="r1" style={{ minHeight: multi ? 64 : 50, paddingRight: 16 }}>
      <span class="l">{label}</span>
      {multi
        ? <textarea rows={2} value={value} placeholder={hint} aria-label={label} onInput={e => onInput((e.target as HTMLTextAreaElement).value)} onFocus={onFocus} onBlur={onBlur} />
        : <input value={value} placeholder={hint} aria-label={label} enterkeyhint="next" onInput={e => onInput((e.target as HTMLInputElement).value)} onFocus={onFocus} onBlur={onBlur} />}
    </label>
  )
}

/** 즐겨찾기 창: 맨 위 '지금 입력 넣기', 누르면 채움, ✕ 두 번 눌러 지우기 */
function FavoriteSheet({ list, kindName, iconOf, onPick, onAdd, onClose }: {
  list: Favorite[]; kindName: string; iconOf: (x: { kind: number; category: string }) => string; onPick: (f: Favorite) => void; onAdd: () => void; onClose: () => void
}) {
  const [del, setDel] = useState('')
  return (
    <Sheet title={`${kindName} 즐겨찾기`} onClose={onClose}>
      <button class="favadd" onClick={onAdd}><Icon name="star" size={18} />지금 입력 넣기</button>
      {list.length === 0 ? <div class="sub" style={{ textAlign: 'center', padding: '28px 0', fontSize: 14 }}>즐겨찾기가 없어요</div> : (
        <div class="favlist">
          {list.map(f => {
            const ic = iconOf(f)
            const sub = [f.category.split(SEP).pop(), f.account].filter(Boolean).join(' · ')
            return (
              <div class="favrow" key={f.id}>
                <button class="pick" aria-label={`즐겨찾기 ${f.name}`} onClick={() => onPick(f)}>
                  <span class="fi">{ic || <Icon name="star" size={16} />}</span>
                  <span class="grow" style={{ minWidth: 0 }}><b class="ell">{f.name}</b>{sub && <span class="ell">{sub}</span>}</span>
                  {f.amount > 0 && <strong>{numFmt(f.amount)}원</strong>}
                </button>
                {del === f.id
                  ? <button class="favdel on" aria-label={`${f.name} 지우기`} onClick={() => { deleteFavorite(f); setDel('') }}>지우기</button>
                  : <button class="favdel" aria-label={`${f.name} 지우기`} onClick={() => setDel(f.id)}><Icon name="close" size={16} /></button>}
              </div>
            )
          })}
        </div>
      )}
    </Sheet>
  )
}

/** 금액 표시: 식이 있으면 위에 식, 아래에 결과. 입력 막대는 숫자 바로 뒤 */
function Money({ expr, focused, accent, size }: { expr: string; focused: boolean; accent: string; size: number }) {
  const calc = hasOp(expr)
  const v = calc ? evaluate(expr) : expr ? Number(expr) : null
  const bar = <span class="caret" style={{ height: size + 2, background: accent }} />
  return (
    <div class="money" aria-live="polite">
      {calc && <div class="ex">{pretty(expr)}{focused && bar}</div>}
      <div class={`mv ${expr ? '' : 'e'}`} style={{ fontSize: size }}>
        {focused && !expr && bar}
        {!expr ? '0' : v === null ? '= ?' : calc ? `= ${numFmt(v)}` : numFmt(v)}
        {focused && !calc && expr && bar}
        원
      </div>
    </div>
  )
}

function AssetValue({ a, name }: { a?: Asset; name: string }) {
  return <>{a && <AssetMark a={a} />}<span class="ell">{a?.name ?? name}</span></>
}

function SuggestList({ list, query, onPick }: { list: Suggestion[]; query: string; onPick: (s: Suggestion) => void }) {
  if (!list.length) return null
  const q = query.trim()
  return (
    <div class="sgl">
      {list.map(sg => {
        const i = sg.value.toLowerCase().indexOf(q.toLowerCase())
        const cat = sg.last.kind === Kind.TRANSFER ? `${sg.last.account} → ${sg.last.toAccount}` : sg.last.category || '미분류'
        return (
          <button key={sg.value} aria-label={`추천 ${sg.value}`} onPointerDown={e => e.preventDefault()} onClick={() => onPick(sg)}>
            <div class="grow">
              <div class="t ell">{i >= 0 ? <>{sg.value.slice(0, i)}<b>{sg.value.slice(i, i + q.length)}</b>{sg.value.slice(i + q.length)}</> : sg.value}</div>
              <div class="m ell">{cat} · {numFmt(sg.last.amount)}원</div>
            </div>
            <span class="mut" style={{ fontSize: 12 }}>{sg.count}회</span>
          </button>
        )
      })}
    </div>
  )
}

/** 날짜 고르기: 한 번 누르면 바로 정해지고 닫힘 */
export function DayPicker({ initial, onClose, onPick }: { initial: string; onClose: () => void; onPick: (d: string) => void }) {
  const p = usePrefs()
  const [ym, setYm] = useState({ y: +initial.slice(0, 4), m: +initial.slice(5, 7) })
  const today = todaySeoul()
  const len = new Date(Date.UTC(ym.y, ym.m, 0)).getUTCDate()
  const first = `${ym.y}-${String(ym.m).padStart(2, '0')}-01`
  const offset = (weekday(first) - p.weekStart + 7) % 7
  const move = (n: number) => { const t = ym.y * 12 + ym.m - 1 + n; setYm({ y: Math.floor(t / 12), m: (t % 12) + 1 }) }
  return (
    <Sheet title="날짜" onClose={onClose}>
      <div class="row" style={{ marginTop: 10 }}>
        <b class="grow" style={{ fontSize: 16, fontWeight: 800 }}>{ym.y}년 {ym.m}월</b>
        <button class="icon-btn" style={{ color: 'var(--sub)' }} aria-label="이전 달" onClick={() => move(-1)}><Icon name="left" /></button>
        <button class="icon-btn" style={{ color: 'var(--sub)' }} aria-label="다음 달" onClick={() => move(1)}><Icon name="right" /></button>
      </div>
      <div class="dp">
        {Array.from({ length: 7 }, (_, i) => { const d = (p.weekStart + i) % 7; return <div key={'w' + i} class="wn" style={{ fontSize: 13, color: d === 0 ? 'var(--sunday)' : d === 6 ? 'var(--saturday)' : undefined }}>{WEEKDAYS[d]}</div> })}
        {Array.from({ length: offset }, (_, i) => <span key={'b' + i} />)}
        {Array.from({ length: len }, (_, i) => {
          const day = `${first.slice(0, 8)}${String(i + 1).padStart(2, '0')}`
          const dow = weekday(day), sel = day === initial, td = day === today
          return (
            <button key={day} class={`${sel ? 'on' : ''} ${td && !sel ? 'td' : ''}`} style={{ height: 48 }} onClick={() => onPick(day)}
              aria-label={`${ym.m}월 ${i + 1}일${td ? ', 오늘' : ''}${sel ? ', 지금 날짜' : ''}`}>
              <span style={{ width: 42, height: 42, fontSize: 16, fontWeight: sel || td ? 800 : 400, color: sel ? undefined : dow === 0 ? 'var(--sunday)' : dow === 6 ? 'var(--saturday)' : undefined }}>{i + 1}</span>
            </button>
          )
        })}
      </div>
    </Sheet>
  )
}

export function CategoryPicker({ list, kind, onClose, onPick, top, footer }: { list: Category[]; kind: number; onClose: () => void; onPick: (c: string) => void; top?: ComponentChildren; footer?: ComponentChildren }) {
  const [root, setRoot] = useState<Category | null>(null)
  const roots = list.filter(c => !c.name.includes(SEP)).sort((a, b) => a.position - b.position)
  return (
    <Sheet title={root?.name ?? '분류'} onClose={onClose}>
      <div style={{ height: 12 }} />
      {top}
      {!root ? (
        <div class="cgrid">
          {roots.map(c => (
            <button key={c.id} onClick={() => (list.some(x => x.name.startsWith(c.name + SEP)) ? setRoot(c) : onPick(c.name))}>
              <Badge category={c.name} icon={c.icon} kind={kind} size={44} />
              <span class="ell" style={{ maxWidth: '100%' }}>{c.name}</span>
            </button>
          ))}
        </div>
      ) : <>
        <div class="chips">
          <button class="chip strong" onClick={() => onPick(root.name)}>{root.name} 전체</button>
          {list.filter(x => x.name.startsWith(root.name + SEP)).sort((a, b) => a.position - b.position).map(x => (
            <button key={x.id} class="chip" onClick={() => onPick(x.name)}>{x.name.slice(root.name.length + SEP.length)}</button>
          ))}
        </div>
        <button class="sub" style={{ marginTop: 16, padding: '8px 4px', fontSize: 14 }} onClick={() => setRoot(null)}>‹ 분류 다시 고르기</button>
      </>}
      {footer}
    </Sheet>
  )
}

/** 자산 고르기. 가족 공통 · 내 것을 위에, others 면 다른 구성원 것도 "엄마 것" 아래에 (고를 수 있음, 수정 · 삭제는 소유자만).
 * 0.56.6: 입력 화면 · 정기 일정도 others (구성원이 등록한 카드로 쓴 내역도 적을 수 있게) */
export function AssetPicker({ current, onClose, onPick, footer, all, others }: { current: string; onClose: () => void; onPick: (n: string) => void; footer?: ComponentChildren; all?: boolean; others?: boolean }) {
  const s = useStore()
  const own = useOwnership()
  const order = s.groups.map(g => g.name)
  const groups = new Map<string, Asset[]>()
  const theirs = new Map<string, Asset[]>()
  for (const a of s.assets.filter(x => !x.archived && (all || !x.hidden || x.name === current))) {
    const m = own.mine(a) || a.name === current ? groups : others ? theirs : null
    if (!m) continue
    const k = m === groups ? a.groupName : `${own.ownerName(a)} 것`
    const l = m.get(k); if (l) l.push(a); else m.set(k, [a])
  }
  const idx = (g: string) => { const i = order.indexOf(g); return i < 0 ? 999 : i }
  return (
    <Sheet title="자산" onClose={onClose}>
      {[...[...groups].sort((a, b) => idx(a[0]) - idx(b[0])), ...theirs].map(([g, items]) => (
        <div key={g}>
          <div class="glabel">{g}</div>
          {items.sort((a, b) => a.position - b.position).map(a => (
            <button key={a.id} class={`arow ${a.name === current ? 'on' : ''}`} aria-label={(a.bankName ? `(${a.bankName}) ${a.name}` : a.name) + (own.ownerName(a) ? `, ${own.ownerName(a)} 것` : '') + (a.name === current ? ', 선택됨' : '')} onClick={() => onPick(a.name)}>
              <AssetMark a={a} />
              <span class="grow ell">{a.name}</span>
              {own.onlyMe(a) && <span class="mut" style={{ fontSize: 11, fontWeight: 700, marginRight: 4 }}>나만</span>}
              {a.name === current && <span class="ck">✓</span>}
            </button>
          ))}
        </div>
      ))}
      {footer}
    </Sheet>
  )
}

/** 구성원 고르기 (안드로이드 AuthorChips): 나 먼저. 가족을 만든 사람만 보임 */
function AuthorChips({ members, me, value, onPick }: { members: { uid: string; name: string }[]; me: string; value: string; onPick: (uid: string) => void }) {
  const people = [...members].sort((a, b) => Number(a.uid !== me) - Number(b.uid !== me))
  return (
    <div class="card box ed-who">
      <div class="k" style={{ fontWeight: 700 }}>구성원</div>
      <div class="own-chips" role="radiogroup" aria-label="구성원">
        {people.map(m => <button key={m.uid} role="radio" aria-checked={m.uid === value} class={m.uid === value ? 'on' : ''} onClick={() => onPick(m.uid)}>{(m.name || '이름 없음') + (m.uid === me ? ' (나)' : '')}</button>)}
      </div>
    </div>
  )
}
