// 분류 관리 · 자산 관리 (안드로이드 ui/more/CategoryManager · ui/assets/AssetEditor · AssetDeleteFlow)
import { useState } from 'preact/hooks'
import { Asset, AssetKind, Category, Kind, SEP, assetKind, numFmt } from './model'
import { AddPill, AmountSheet, AssetMark, Badge, BankPill, CardFront, Choice, ConfirmSheet, Icon, SWATCHES, Segmented, Sheet, TopBar, toast, useOwnership, useStore } from './parts'
import { assetEntries, categoryUsage, deleteAsset, deleteAssetWithEntries, deleteCategory, reorderAssets, reorderCategories, saveAsset, saveCategory, setAssetHidden } from './store'

export const CATEGORY_ICONS = ['🍜', '☕', '🛒', '🚕', '🏠', '🎬', '💊', '👔', '🎁', '📙', '💵', '👶', '✈️', '🐶', '💡', '⛽', '📱', '💄', '🏋️', '🎮', '🍺', '🧾', '🏦', '💳', '📈', '🎓', '🚌', '🌱', '💰', '🍰', '🧸']

const swap = <T,>(l: T[], i: number, j: number) => { const c = l.slice(); [c[i], c[j]] = [c[j], c[i]]; return c }
const byPos = <T extends { position: number }>(l: T[]) => l.slice().sort((a, b) => a.position - b.position)

function Moves({ name, up, down }: { name: string; up?: () => void; down?: () => void }) {
  return <>
    <button class="mvbtn" aria-label={`${name} 위로`} disabled={!up} onClick={e => { e.stopPropagation(); up?.() }}><Icon name="up" size={16} /></button>
    <button class="mvbtn" aria-label={`${name} 아래로`} disabled={!down} onClick={e => { e.stopPropagation(); down?.() }}><Icon name="down" size={16} /></button>
  </>
}

// ───── 분류 관리 ─────

type CatEdit = { old: Category | null; parent: string | null }

export function CategoryManagerPage({ onClose }: { onClose: () => void }) {
  const s = useStore()
  const [income, setIncome] = useState(false)
  const [open, setOpen] = useState<Set<string>>(new Set())
  const [edit, setEdit] = useState<CatEdit | null>(null)
  const all = s.categories.filter(c => c.income === income)
  const roots = byPos(all.filter(c => !c.name.includes(SEP)))
  const subsOf = (r: Category) => byPos(all.filter(c => c.name.startsWith(r.name + SEP)))
  const kind = income ? Kind.INCOME : Kind.EXPENSE
  const toggle = (n: string) => { const o = new Set(open); if (o.has(n)) o.delete(n); else o.add(n); setOpen(o) }

  return (
    <div class="page">
      <TopBar title="분류 관리" onBack={onClose} close right={<AddPill aria="대분류 추가" onClick={() => setEdit({ old: null, parent: null })} />} />
      <div style={{ padding: '4px 16px 0' }}>
        <Segmented items={['지출', '수입']} selected={income ? 1 : 0} colors={['var(--pri)', 'var(--inc)']} onSelect={i => setIncome(i === 1)} />
      </div>
      <div class="mut" style={{ fontSize: 12, padding: '10px 22px 6px' }}>↑ ↓ 로 순서가 바뀌어요 · 누르면 수정</div>
      {roots.map((r, i) => {
        const subs = subsOf(r)
        const on = open.has(r.name)
        return (
          <div key={r.id} class="card ccard">
            <div class="crow">
              <button class="row grow" style={{ height: '100%', minWidth: 0, textAlign: 'left' }} aria-label={`${r.name} 수정`} onClick={() => setEdit({ old: r, parent: null })}>
                <Badge category={r.name} icon={r.icon} kind={kind} size={36} />
                <span class="nm ell" style={{ color: r.archived ? 'var(--mut)' : undefined }}>{r.name}</span>
                <span class="x">{r.archived ? '숨김' : subs.length ? `하위 ${subs.length}` : ''}</span>
              </button>
              <button class="mvbtn" aria-label={on ? `${r.name} 하위 분류 접기` : `${r.name} 하위 분류 펼치기`} aria-expanded={on} onClick={() => toggle(r.name)} style={{ color: 'var(--sub)' }}>{on ? '︿' : '﹀'}</button>
              <Moves name={r.name} up={i > 0 ? () => reorderCategories(swap(roots, i, i - 1)) : undefined} down={i < roots.length - 1 ? () => reorderCategories(swap(roots, i, i + 1)) : undefined} />
              <span style={{ width: 4 }} />
            </div>
            {on && (
              <div class="subs">
                {subs.map((c, j) => (
                  <div key={c.id}>
                    <button class="grow ell" style={{ textAlign: 'left', height: '100%', color: c.archived ? 'var(--mut)' : undefined }} aria-label={`${c.name} 수정`} onClick={() => setEdit({ old: c, parent: r.name })}>
                      {c.name.slice(r.name.length + SEP.length)}{c.archived ? ' (숨김)' : ''}
                    </button>
                    <Moves name={c.name} up={j > 0 ? () => reorderCategories(swap(subs, j, j - 1)) : undefined} down={j < subs.length - 1 ? () => reorderCategories(swap(subs, j, j + 1)) : undefined} />
                  </div>
                ))}
                <button class="addsub" onClick={() => setEdit({ old: null, parent: r.name })}>＋ 하위 분류 추가</button>
              </div>
            )}
          </div>
        )
      })}
      {!roots.length && <div class="secnote">분류가 없어요. 오른쪽 위 "추가"로 만들어 보세요.</div>}
      {edit && <CategorySheet income={income} edit={edit} onClose={() => setEdit(null)} />}
    </div>
  )
}

function CategorySheet({ income, edit, onClose }: { income: boolean; edit: CatEdit; onClose: () => void }) {
  const s = useStore()
  const { old, parent } = edit
  const leaf0 = old ? (parent !== null ? old.name.slice(parent.length + SEP.length) : old.name) : ''
  const [name, setName] = useState(leaf0)
  const [icon, setIcon] = useState(old?.icon ?? '')
  const [error, setError] = useState('')
  const [del, setDel] = useState<'' | 'ask' | 'used' | 'move'>('')
  const usage = old ? categoryUsage(old) : 0
  const kids = old && parent === null ? s.categories.filter(c => c.income === income && c.name.startsWith(old.name + SEP)).length : 0
  const title = old ? '분류 수정' : parent !== null ? `${parent} › 하위 분류 추가` : '대분류 추가'
  const save = (archived: boolean) => {
    const e = saveCategory(old, income, parent, name, parent === null ? icon : old?.icon ?? '', archived)
    if (e) setError(e); else onClose()
  }

  if (del === 'ask' && old) return <ConfirmSheet title={`${old.name} 분류를 삭제할까요?`} text={kids ? `하위 분류 ${kids}개도 같이 지워져요.` : '쓴 내역이 없어서 바로 지워져요.'} confirm="삭제"
    onConfirm={() => { deleteCategory(old, null); onClose() }} onClose={() => setDel('')} />
  if (del === 'used' && old) return (
    <Sheet title={`${old.name} 분류에 내역 ${numFmt(usage)}건이 있어요`} text="숨기면 내역은 그대로 두고 고르는 목록에서만 빠져요." onClose={() => setDel('')}>
      <div class="btns">
        <button class="sbtn gray" onClick={() => { save(true); toast('분류를 숨겼어요') }}>숨기기</button>
        <button class="sbtn" onClick={() => setDel('move')}>옮기고 삭제</button>
      </div>
    </Sheet>
  )
  if (del === 'move' && old) {
    const targets = byPos(s.categories.filter(c => c.income === income && !c.archived && c.name !== old.name && !c.name.startsWith(old.name + SEP)))
      .sort((a, b) => a.name.localeCompare(b.name, 'ko'))
    return (
      <Sheet title="내역을 어느 분류로 옮길까요?" text={`${numFmt(usage)}건을 옮기고 ${old.name}${kids ? ' (하위 포함)' : ''} 분류를 지워요.`} onClose={() => setDel('')}>
        <div class="sheetlist" style={{ marginTop: 10 }}>
          {targets.map(c => <button key={c.id} class="pickrow" onClick={() => { deleteCategory(old, c.name); toast(`${numFmt(usage)}건을 ${c.name}(으)로 옮기고 지웠어요`); onClose() }}>{c.name}</button>)}
        </div>
      </Sheet>
    )
  }
  return (
    <Sheet title={title} onClose={onClose}>
      <div class="underline" style={{ marginTop: 16 }}>
        <input value={name} aria-label="분류 이름" placeholder={parent !== null ? '예: 점심' : '예: 식비'} maxLength={20} onInput={e => { setName((e.target as HTMLInputElement).value); setError('') }} />
      </div>
      {error && <div class="errline" style={{ padding: '8px 0 0' }} role="alert">{error}</div>}
      {parent === null && <>
        <div class="sub" style={{ fontSize: 13, margin: '16px 0 8px' }}>아이콘</div>
        <div class="icons" role="radiogroup" aria-label="아이콘">
          {['', ...CATEGORY_ICONS].map(ic => (
            <button key={ic || 'none'} class={ic === icon ? 'on' : ''} role="radio" aria-checked={ic === icon} aria-label={ic || '글자'} onClick={() => setIcon(ic)}
              style={ic ? undefined : { fontSize: 14, fontWeight: 800, color: 'var(--sub)' }}>{ic || '가'}</button>
          ))}
        </div>
      </>}
      <div class="btns">
        {old && <button class="sbtn gray" onClick={() => save(!old.archived)}>{old.archived ? '숨김 해제' : '숨기기'}</button>}
        {old && <button class="sbtn gray" style={{ color: 'var(--pri)' }} onClick={() => setDel(usage > 0 ? 'used' : 'ask')}>삭제</button>}
        <button class="sbtn" onClick={() => save(old?.archived ?? false)}>저장</button>
      </div>
    </Sheet>
  )
}

// ───── 자산 관리 목록 ─────

export function AssetManagerPage({ onClose, onEdit }: { onClose: () => void; onEdit: (a: Asset | null) => void }) {
  const s = useStore()
  const order = s.groups.map(g => g.name)
  const gi = (g: string) => { const i = order.indexOf(g); return i < 0 ? 999 : i }
  const own = useOwnership()
  const list = s.assets.filter(a => !a.archived && own.mine(a)).sort((a, b) => gi(a.groupName) - gi(b.groupName) || a.position - b.position)
  const groups = new Map<string, Asset[]>()
  for (const a of list) { const l = groups.get(a.groupName); if (l) l.push(a); else groups.set(a.groupName, [a]) }
  /** 묶음 안에서 자리 바꾸기: 전체 순서를 그대로 두고 둘만 바꿔 position 을 다시 매김 */
  const move = (a: Asset, b: Asset) => reorderAssets(swap(list, list.indexOf(a), list.indexOf(b)))
  return (
    <div class="page">
      <TopBar title="자산 관리" onBack={onClose} right={<AddPill aria="자산 추가" onClick={() => onEdit(null)} />} />
      <div class="mut" style={{ fontSize: 12, padding: '4px 22px 0' }}>↑ ↓ 로 순서가 바뀌어요 · 누르면 수정</div>
      {[...groups].map(([g, items]) => (
        <div key={g}>
          <div class="gh">{g}</div>
          <div class="card ccard">
            {items.map((a, i) => (
              <div key={a.id} class="crow" style={i ? { borderTop: '1px solid var(--line)' } : undefined}>
                <button class="row grow" style={{ height: '100%', minWidth: 0, gap: 12, textAlign: 'left' }} aria-label={`${a.name} 수정`} onClick={() => onEdit(a)}>
                  <AssetMark a={a} />
                  <span class="ell" style={{ fontSize: 15, fontWeight: 600, color: a.hidden ? 'var(--mut)' : undefined }}>{a.name}</span>
                  {a.hidden && <span class="mut" style={{ fontSize: 12 }}>숨김</span>}
                  {own.onlyMe(a) && <span class="mut" style={{ fontSize: 11, fontWeight: 700 }}>나만</span>}
                </button>
                <Moves name={a.name} up={i > 0 ? () => move(a, items[i - 1]) : undefined} down={i < items.length - 1 ? () => move(a, items[i + 1]) : undefined} />
                <span style={{ width: 4 }} />
              </div>
            ))}
          </div>
        </div>
      ))}
      {!list.length && <div class="secnote">자산이 없어요. 오른쪽 위 "추가"로 통장 · 카드 · 현금을 넣어 보세요.</div>}
    </div>
  )
}

// ───── 자산 추가 · 수정 ─────

const BANKS = ['농협', '국민', '신한', '우리', '하나', '기업', '카카오뱅크', '토스뱅크', '케이뱅크', 'SC제일', '우체국', '새마을', '수협', '부산', '대구']
const CARDS = ['국민', '신한', '삼성', '현대', '롯데', '우리', '하나', 'BC', '농협', '카카오뱅크', '토스']
const BORDER_STYLES = ['없음', '얇게', '보통', '굵게']
const BORDER_COLORS: [string, string][] = [['자동', 'var(--mut)'], ['금색', '#D9B25A'], ['은색', '#C4C8CF'], ['로즈골드', '#D9A0A0'], ['흰색', '#FFFFFF'], ['검정', '#16171A'], ['코랄', '#F25B50'], ['블루', '#2176FF']]
/** 안드로이드 CardDesign: 예전 값(1~3)도 읽고, 새 값은 style + 10×(color+1) */
const borderStyle = (b: number) => (b <= 0 ? 0 : b < 10 ? (b === 1 ? 1 : b === 2 ? 3 : 2) : Math.min(3, Math.max(1, b % 10)))
const borderColor = (b: number) => (b <= 0 ? 0 : b < 10 ? (b === 3 ? 1 : 0) : Math.min(7, Math.max(0, Math.floor(b / 10) - 1)))
const encodeBorder = (style: number, color: number) => (style === 0 ? 0 : style + 10 * (color + 1))
const KINDS: [string, string, string][] = [[AssetKind.CASH, '현금', '지갑·용돈'], [AssetKind.BANK, '은행', '통장·계좌'], [AssetKind.CARD, '카드', '신용·체크']]
const blankAsset = (): Asset => ({ id: '', name: '', groupName: '', kind: AssetKind.BANK, bankName: '', last4: '', hidden: false, archived: false, position: 0, openingBalance: 0, memo: '', color: 2, border: 0, payDay: 0, payAccount: '', owner: '' })

export function AssetEditorPage({ original, onClose }: { original: Asset | null; onClose: () => void }) {
  const s = useStore()
  const [a, setA] = useState<Asset>(() => original ? { ...original, kind: assetKind(original) } : blankAsset())
  const [sheet, setSheet] = useState<'' | 'bank' | 'pay' | 'payday' | 'balance' | 'delete'>('')
  const [error, setError] = useState('')
  const own = useOwnership()
  const up = (p: Partial<Asset>) => { setA({ ...a, ...p }); setError('') }
  const k = a.kind
  const used = original ? assetEntries(original.name).length : 0
  const bs = borderStyle(a.border), bc = borderColor(a.border)
  const pay = s.assets.find(x => x.name === a.payAccount)

  function save() {
    const e = saveAsset(original, { ...a, last4: k === AssetKind.CARD ? a.last4 : '', payDay: k === AssetKind.CARD ? a.payDay : 0, payAccount: k === AssetKind.CARD ? a.payAccount : '', border: k === AssetKind.CARD ? a.border : 0 })
    if (e) setError(e); else { toast(original ? '자산을 고쳤어요' : '자산을 넣었어요'); onClose() }
  }

  return (
    <div class="page" style={{ paddingBottom: 0 }}>
      <TopBar title={original ? '자산 수정' : '자산 추가'} onBack={onClose} />
      <div style={{ padding: '4px 16px 0' }}>
        {original ? <Segmented items={KINDS.map(x => x[1])} selected={KINDS.findIndex(x => x[0] === k)} onSelect={i => up({ kind: KINDS[i][0] })} />
          : <div class="kinds" role="radiogroup" aria-label="자산 종류">
            {KINDS.map(([v, t, d]) => (
              <button key={v} role="radio" aria-checked={k === v} class={k === v ? 'on' : ''} onClick={() => up({ kind: v })}>
                <Icon name={v === AssetKind.CARD ? 'card' : v === AssetKind.BANK ? 'bank' : 'wallet'} size={24} /><b>{t}</b><small>{d}</small>
              </button>
            ))}
          </div>}
      </div>
      {k === AssetKind.CARD && <div style={{ padding: '16px 44px 0' }} aria-hidden="true"><CardFront a={a} /></div>}
      <div class="card namecard">
        {k !== AssetKind.CARD && <BankPill a={a} height={36} />}
        <input value={a.name} aria-label="자산 이름" maxLength={20} placeholder={k === AssetKind.CARD ? '예: 생활비 카드' : k === AssetKind.BANK ? '예: 월급 통장' : '예: 지갑'} onInput={e => up({ name: (e.target as HTMLInputElement).value })} />
        {k !== AssetKind.CASH && <button class="bankbtn" aria-label={k === AssetKind.CARD ? '카드사 고르기' : '은행 고르기'} onClick={() => setSheet('bank')}>{a.bankName || (k === AssetKind.CARD ? '카드사' : '은행')} ▾</button>}
      </div>
      {k !== AssetKind.CASH && (
        <div class="card box">
          <div class="k" style={{ marginBottom: 10 }}>색</div>
          <div class="swatches" role="radiogroup" aria-label="색">
            {SWATCHES.map(([n, from, to], i) => <button key={n} role="radio" aria-checked={a.color === i} aria-label={n} class={a.color === i ? 'on' : ''}
              style={{ background: `linear-gradient(135deg, ${from}, ${to})`, boxShadow: a.color === i ? undefined : n === '화이트' ? 'inset 0 0 0 1px var(--line)' : undefined }} onClick={() => up({ color: i })} />)}
          </div>
          {k === AssetKind.CARD && <>
            <div class="k" style={{ margin: '16px 0 8px' }}>테두리</div>
            <div class="presets" role="radiogroup" aria-label="테두리 굵기">
              {BORDER_STYLES.map((t, i) => <button key={t} role="radio" aria-checked={bs === i} class={bs === i ? 'on' : ''} onClick={() => up({ border: encodeBorder(i, bc) })}>{t}</button>)}
            </div>
            {bs > 0 && <div class="presets" role="radiogroup" aria-label="테두리 색" style={{ marginTop: 8 }}>
              {BORDER_COLORS.map(([t, c], i) => <button key={t} role="radio" aria-checked={bc === i} class={bc === i ? 'on' : ''} onClick={() => up({ border: encodeBorder(bs, i) })}>
                <i style={{ display: 'inline-block', width: 10, height: 10, borderRadius: 5, background: c, marginRight: 6, boxShadow: 'inset 0 0 0 1px rgba(0,0,0,.15)' }} />{t}
              </button>)}
            </div>}
          </>}
        </div>
      )}
      <div class="card fcard">
        {k === AssetKind.CARD ? <>
          <label class="frow"><span class="l">뒤 4자리</span>
            <input inputMode="numeric" aria-label="카드 뒤 4자리" placeholder="1234" maxLength={4} value={a.last4} onInput={e => { const v = (e.target as HTMLInputElement).value.replace(/\D/g, '').slice(0, 4); (e.target as HTMLInputElement).value = v; up({ last4: v }) }} />
          </label>
          <button class="frow" aria-label="결제일" onClick={() => setSheet('payday')}><span class="l">결제일</span><span class={`v ${a.payDay ? '' : 'mut'}`}>{a.payDay ? `매달 ${a.payDay}일` : '정하지 않음'}</span><span class="mut"><Icon name="right" size={16} /></span></button>
          <button class="frow" aria-label="출금 계좌" onClick={() => setSheet('pay')}><span class="l">출금 계좌</span><span class={`v ell ${a.payAccount ? '' : 'mut'}`}>{a.payAccount ? (pay?.bankName ? `(${pay.bankName}) ${a.payAccount}` : a.payAccount) : '정하지 않음'}</span><span class="mut"><Icon name="right" size={16} /></span></button>
        </> : (
          <button class="frow" aria-label="시작 잔액" onClick={() => setSheet('balance')}><span class="l">시작 잔액</span><span class="v">{numFmt(a.openingBalance)}원</span><span class="mut"><Icon name="right" size={16} /></span></button>
        )}
        <label class="frow"><span class="l">메모</span><input aria-label="메모" placeholder="없음" maxLength={60} value={a.memo} onInput={e => up({ memo: (e.target as HTMLInputElement).value })} /></label>
      </div>
      {own.inFamily && <div class="card box">
        <div class="k" style={{ marginBottom: 8, fontWeight: 700 }}>누구 것</div>
        <Segmented items={['가족 공통', '나만']} selected={a.owner === own.me ? 1 : 0} onSelect={i => up({ owner: i === 1 ? own.me : '' })} />
        <div class="mut" style={{ fontSize: 12, marginTop: 8 }}>{a.owner === own.me ? '내 입력 창에만 보여요. 가족은 자산 화면에서 보기만 해요' : '가족 모두 입력할 때 고를 수 있어요'}</div>
      </div>}
      {k === AssetKind.CARD && <div class="mut" style={{ fontSize: 12, padding: '8px 22px 0' }}>카드번호 · 유효기간 · CVC 는 휴대폰 bud. 에서만 넣을 수 있어요 (서버에 올리지 않아요)</div>}
      {original && <>
        <div class="sub" style={{ fontSize: 13, padding: '14px 22px 0' }}>{used ? `이 자산을 쓴 내역 ${numFmt(used)}건` : '아직 이 자산을 쓴 내역이 없어요'}</div>
        <div class="btn2">
          <button onClick={() => { setAssetHidden(original, !original.hidden); toast(original.hidden ? '다시 보여요' : '자산을 숨겼어요'); onClose() }}>{original.hidden ? '숨김 해제' : '숨기기'}</button>
          <button class="danger" onClick={() => setSheet('delete')}>삭제</button>
        </div>
      </>}
      {error && <div class="errline" role="alert">{error}</div>}
      <button class="bigbtn" onClick={save}>저장하기</button>

      {sheet === 'bank' && <BankSheet card={k === AssetKind.CARD} current={a.bankName} onClose={() => setSheet('')} onPick={b => { up({ bankName: b }); setSheet('') }} />}
      {sheet === 'pay' && (
        <Sheet title="카드 대금 출금 계좌" onClose={() => setSheet('')}>
          <div class="sheetlist" style={{ marginTop: 10 }}>
            <button class={`pickrow ${!a.payAccount ? 'on' : ''}`} onClick={() => { up({ payAccount: '' }); setSheet('') }}>정하지 않음</button>
            {s.assets.filter(x => !x.archived && assetKind(x) !== AssetKind.CARD && x.id !== a.id && (own.mine(x) || x.name === a.payAccount)).map(x => (
              <button key={x.id} class={`pickrow ${a.payAccount === x.name ? 'on' : ''}`} onClick={() => { up({ payAccount: x.name }); setSheet('') }}><AssetMark a={x} /><span class="ell">{x.name}</span></button>
            ))}
          </div>
        </Sheet>
      )}
      {sheet === 'payday' && <AmountSheet title="결제일" hint="매달 며칠에 카드값이 나가요? (1~31)" initial={a.payDay} money={false} suffix="일" maxDigits={2}
        check={v => (v < 1 || v > 31 ? '1~31 사이로 넣어 주세요' : null)} extra={a.payDay ? { label: '결제일 없애기', onClick: () => { up({ payDay: 0 }); setSheet('') } } : undefined}
        onSave={v => { up({ payDay: v }); setSheet('') }} onClose={() => setSheet('')} />}
      {sheet === 'balance' && <AmountSheet title="시작 잔액" hint="bud. 을 쓰기 전 이 자산에 있던 돈" initial={a.openingBalance} check={v => (v < 0 ? '0 이상으로 넣어 주세요' : null)}
        onSave={v => { up({ openingBalance: v }); setSheet('') }} onClose={() => setSheet('')} />}
      {sheet === 'delete' && original && <AssetDeleteFlow a={original} onClose={() => setSheet('')} onDone={onClose} />}
    </div>
  )
}

function BankSheet({ card, current, onClose, onPick }: { card: boolean; current: string; onClose: () => void; onPick: (b: string) => void }) {
  const list = card ? CARDS : BANKS
  const [typed, setTyped] = useState(list.includes(current) ? '' : current)
  return (
    <Sheet title={card ? '카드사' : '은행'} onClose={onClose}>
      <div class="presets" style={{ marginTop: 14 }}>
        <button class={!current ? 'on' : ''} onClick={() => onPick('')}>없음</button>
        {list.map(b => <button key={b} class={b === current ? 'on' : ''} onClick={() => onPick(b)}>{b}</button>)}
      </div>
      <div class="sub" style={{ fontSize: 13, margin: '16px 0 6px' }}>직접 입력</div>
      <div class="row" style={{ gap: 8 }}>
        <div class="underline grow"><input value={typed} aria-label={card ? '카드사 직접 입력' : '은행 직접 입력'} maxLength={10} placeholder={card ? '예: 씨티' : '예: 광주'} style={{ fontSize: 17 }} onInput={e => setTyped((e.target as HTMLInputElement).value)} /></div>
        <button class="minibtn" disabled={!typed.trim()} onClick={() => onPick(typed.trim())}>넣기</button>
      </div>
    </Sheet>
  )
}

/** 자산 삭제: 내역이 없으면 바로, 있으면 숨기기 · 옮기고 삭제 · 내역도 함께 삭제 */
export function AssetDeleteFlow({ a, onClose, onDone }: { a: Asset; onClose: () => void; onDone: () => void }) {
  const s = useStore()
  const own = useOwnership()
  const used = assetEntries(a.name).length
  const [step, setStep] = useState<'pick' | 'move' | 'wipe'>('pick')
  const [opt, setOpt] = useState(0)
  if (!used) return <ConfirmSheet title={`${a.name} 자산을 삭제할까요?`} text="쓴 내역이 없어서 바로 지워져요." confirm="삭제"
    onConfirm={() => { deleteAsset(a, null); toast('자산을 지웠어요'); onDone() }} onClose={onClose} />
  if (step === 'move') return (
    <Sheet title="내역을 어느 자산으로 옮길까요?" text={`${numFmt(used)}건을 옮기고 ${a.name}을(를) 지워요.`} onClose={onClose}>
      <div class="sheetlist" style={{ marginTop: 10 }}>
        {s.assets.filter(x => !x.archived && x.id !== a.id && own.mine(x)).map(x => (
          <button key={x.id} class="pickrow" onClick={() => { deleteAsset(a, x.name); toast(`${numFmt(used)}건을 ${x.name}(으)로 옮기고 지웠어요`); onDone() }}><AssetMark a={x} /><span class="ell">{x.name}</span></button>
        ))}
      </div>
    </Sheet>
  )
  if (step === 'wipe') return <ConfirmSheet title="정말 내역까지 지울까요?" text={`${a.name} 자산과 내역 ${numFmt(used)}건이 함께 지워져요. 되돌릴 수 없어요.`} confirm="모두 삭제"
    onConfirm={() => { deleteAssetWithEntries(a); toast('자산과 내역을 지웠어요'); onDone() }} onClose={onClose} />
  return (
    <Sheet title={`${a.name}에 내역 ${numFmt(used)}건이 있어요`} onClose={onClose}>
      <Choice title="숨기기" desc="내역은 그대로, 목록에서만 숨겨요" on={opt === 0} onClick={() => setOpt(0)} />
      <Choice title="다른 자산으로 옮기고 삭제" desc="내역을 고른 자산으로 옮긴 뒤 지워요" on={opt === 1} onClick={() => setOpt(1)} />
      <Choice title="내역도 함께 삭제" desc={`${numFmt(used)}건을 모두 지워요`} on={opt === 2} onClick={() => setOpt(2)} />
      <div class="btns">
        <button class="sbtn gray" onClick={onClose}>취소</button>
        <button class="sbtn" onClick={() => {
          if (opt === 0) { setAssetHidden(a, true); toast('자산을 숨겼어요'); onDone() } else setStep(opt === 1 ? 'move' : 'wipe')
        }}>{opt === 0 ? '숨기기' : '다음'}</button>
      </div>
    </Sheet>
  )
}
