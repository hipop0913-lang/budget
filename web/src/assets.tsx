// 자산 탭 (안드로이드 ui/assets/AssetsScreen: 목록형 / 카드 넘기기, 누르면 자세히)
// 0.49.0: 편집(− 삭제 · 순서) · 카드를 누르면 뒤집혀 이번 달 사용 · 결제일 · 문구를 앱과 같게
import { useState } from 'preact/hooks'
import { Asset, AssetKind, Entry, Kind, assetKind, numFmt, todaySeoul } from './model'
import { AssetDeleteFlow, Moves, swap } from './manage'
import { AddPill, AssetMark, BankPill, CardFront, Icon, Sheet, swatch, toast, useOwnership, useStore } from './parts'
import { reorderAssets, setAssetHidden } from './store'
import { usePrefs } from './prefs'

const label = (a: Asset) => (a.bankName ? `(${a.bankName}) ${a.name}` : a.name)

/** 이번 달(1일~오늘) 이 카드로 쓴 지출 (안드로이드 CardInfo.of) */
export function cardMonthUse(card: Asset, entries: Entry[], today = todaySeoul()): number {
  const prefix = today.slice(0, 7)
  return entries.filter(e => e.kind === Kind.EXPENSE && e.account === card.name && e.date.startsWith(prefix) && e.date <= today).reduce((n, e) => n + e.amount, 0)
}

/** 다른 자산 이름 → (은행) 이름 */
function payLabel(a: Asset, assets: Asset[]) {
  const p = assets.find(x => x.name === a.payAccount)
  return p ? label(p) : a.payAccount
}

/** 카드 뒷면: 이번 달 사용 · 매달 N일 결제 · 출금 계좌 (카드번호 · CVC 는 웹에 두지 않음) */
function CardBack({ a }: { a: Asset }) {
  const s = useStore()
  const [, , , ink] = swatch(a.color)
  const [from, to] = swatch(a.color)
  return (
    <div class="cardface as-back" style={{ background: `linear-gradient(135deg, ${from}, ${to})`, color: ink }}>
      <span class="strip" />
      <div class="row" style={{ marginTop: 'auto', alignItems: 'flex-end' }}>
        <div class="grow">
          <small style={{ opacity: 0.75 }}>이번 달 사용</small>
          <b style={{ fontSize: 18 }}>{numFmt(cardMonthUse(a, s.entries))}원</b>
        </div>
        <div style={{ textAlign: 'right' }}>
          <b style={{ fontSize: 13 }}>{a.payDay > 0 ? `매달 ${a.payDay}일 결제` : '결제일 없음'}</b>
          {a.payAccount && <small class="ell" style={{ opacity: 0.75 }}>{payLabel(a, s.assets)}</small>}
        </div>
      </div>
    </div>
  )
}

/** 누르면 뒤집히는 카드 */
export function FlipCard({ a, flipped, onFlip }: { a: Asset; flipped: boolean; onFlip: () => void }) {
  return (
    <button class={`as-flip ${flipped ? 'on' : ''}`} aria-label={`${a.name || '카드'} ${flipped ? '앞면 보기' : '뒷면 보기'}`} onClick={onFlip}>
      <div class="in"><div class="f"><CardFront a={a} /></div><div class="b"><CardBack a={a} /></div></div>
    </button>
  )
}

export function AssetsScreen({ onEditAsset }: { onEditAsset: (a: Asset | null) => void }) {
  const s = useStore()
  const p = usePrefs()
  const [showHidden, setShowHidden] = useState(false)
  const [edit, setEdit] = useState(false)
  const [detail, setDetail] = useState<Asset | null>(null)
  const [deleting, setDeleting] = useState<Asset | null>(null)
  const order = s.groups.map(g => g.name)
  const gi = (g: string) => { const i = order.indexOf(g); return i < 0 ? 999 : i }
  const sort = (l: Asset[]) => l.slice().sort((a, b) => gi(a.groupName) - gi(b.groupName) || a.position - b.position)
  const own = useOwnership()
  const everything = s.assets.filter(a => !a.archived)
  // 가족 공통 · 내 것은 위에, 다른 사람 것은 맨 아래 "엄마 것"에 (보기만)
  const all = everything.filter(a => own.mine(a))
  const theirs = new Map<string, Asset[]>()
  for (const a of everything.filter(a => !own.mine(a) && !a.hidden)) { const k = own.ownerName(a) ?? ''; const l = theirs.get(k); if (l) l.push(a); else theirs.set(k, [a]) }
  const visible = all.filter(a => !a.hidden)
  const hidden = all.filter(a => a.hidden)
  const byGroup = (l: Asset[]) => { const m = new Map<string, Asset[]>(); for (const a of sort(l)) { const x = m.get(a.groupName); if (x) x.push(a); else m.set(a.groupName, [a]) } return m }
  // 다른 구성원이 등록한 카드도 내 카드 뒤에 같이 넘겨 봄 (0.56.6, 보기만)
  const theirCards = sort(everything.filter(a => !own.mine(a) && !a.hidden && assetKind(a) === AssetKind.CARD))
  const cards = [...sort(visible.filter(a => assetKind(a) === AssetKind.CARD)), ...theirCards]
  const others = sort(visible.filter(a => assetKind(a) !== AssetKind.CARD))
  const live = (a: Asset | null) => (a ? s.assets.find(x => x.id === a.id) ?? a : null)

  return (
    <div class="page">
      <div class="ahead row">
        <h1 class="grow">자산</h1>
        <button class={`as-editbtn ${edit ? 'on' : ''}`} aria-label={edit ? '편집 끝내기' : '자산 편집'} onClick={() => setEdit(!edit)}>{edit ? '완료' : '편집'}</button>
        {!edit && <AddPill aria="자산 추가" onClick={() => onEditAsset(null)} />}
      </div>
      {edit ? <>
        {[...byGroup(all)].map(([g, items]) => (
          <div key={'e-' + g}>
            <div class="gh">{g}</div>
            <div class="card as-elist">
              {items.map((a, i) => (
                <div key={a.id} class="as-er">
                  <button class="minus" aria-label={`${a.name} 삭제`} onClick={() => setDeleting(a)}><i /></button>
                  <button class="row grow" style={{ gap: 12, minWidth: 0, height: '100%', textAlign: 'left' }} aria-label={`${label(a)}, 눌러서 수정`} onClick={() => onEditAsset(a)}>
                    <AssetMark a={a} />
                    <span class="grow" style={{ minWidth: 0 }}>
                      <span class="ell" style={{ display: 'block', fontSize: 15, fontWeight: 600, color: a.hidden ? 'var(--mut)' : undefined }}>{a.name}</span>
                      {a.hidden && <span class="mut" style={{ display: 'block', fontSize: 12 }}>숨김</span>}
                    </span>
                  </button>
                  <Moves name={a.name} up={i > 0 ? () => reorderAssets(swap(items, i, i - 1)) : undefined} down={i < items.length - 1 ? () => reorderAssets(swap(items, i, i + 1)) : undefined} />
                  <span style={{ width: 4 }} />
                </div>
              ))}
            </div>
          </div>
        ))}
        <button class="as-add" onClick={() => onEditAsset(null)}><Icon name="plus" size={18} />자산 추가</button>
      </> : <>
        {p.assetView === 'cards' ? <>
          {cards.length > 0 && <Carousel cards={cards} ownerOf={a => own.ownerName(a)} onOpen={setDetail} />}
          {others.length > 0 && <><div class="gh">은행 · 현금</div><ListCard items={others} onOpen={setDetail} /></>}
        </> : [...byGroup(visible)].map(([g, items]) => (
          <div key={g}><div class="gh">{g}</div><ListCard items={items} onOpen={setDetail} /></div>
        ))}
        {[...theirs].map(([who, all]) => [who, p.assetView === 'cards' ? all.filter(a => assetKind(a) !== AssetKind.CARD) : all] as const).filter(([, items]) => items.length > 0).map(([who, items]) => (
          <div key={'t-' + who}><div class="gh row"><span class="grow">{who} 것</span><span style={{ fontWeight: 500 }}>보기만</span></div><ListCard items={sort(items)} onOpen={setDetail} /></div>
        ))}
        {!visible.length && <div class="sub" style={{ fontSize: 14, padding: 20 }}>자산이 없어요</div>}
        {hidden.length > 0 && <>
          <button class="sub" style={{ fontSize: 13, fontWeight: 700, margin: '16px 0 0 20px', padding: 6 }} onClick={() => setShowHidden(!showHidden)}>
            {showHidden ? '숨긴 자산 접기' : `숨긴 자산 ${hidden.length}개 보기`}
          </button>
          {showHidden && <ListCard items={sort(hidden)} onOpen={setDetail} />}
        </>}
      </>}
      {detail && <AssetDetail a={live(detail)!} onClose={() => setDetail(null)} onEdit={() => { setDetail(null); onEditAsset(detail) }} />}
      {deleting && <AssetDeleteFlow a={deleting} onClose={() => setDeleting(null)} onDone={() => setDeleting(null)} />}
    </div>
  )
}

function ListCard({ items, onOpen }: { items: Asset[]; onOpen: (a: Asset) => void }) {
  const own = useOwnership()
  return (
    <div class="card alist">
      {items.map(a => {
        const sub = assetKind(a) === AssetKind.CARD ? [a.bankName, a.payDay > 0 ? `${a.payDay}일 결제` : ''].filter(Boolean).join(' · ') : ''
        return (
          <button key={a.id} aria-label={`${label(a)}, 자세히`} onClick={() => onOpen(a)}>
            <AssetMark a={a} />
            <div class="grow">
              <div class="ell" style={{ fontSize: 15, fontWeight: 600 }}>{a.name}</div>
              {sub && <div class="sub ell" style={{ fontSize: 12, marginTop: 1 }}>{sub}</div>}
            </div>
            {own.onlyMe(a) && <span class="mut" style={{ fontSize: 11, fontWeight: 700, marginRight: 6 }}>나만</span>}
            <span class="mut"><Icon name="right" size={16} /></span>
          </button>
        )
      })}
    </div>
  )
}

/** 카드 넘기기: 옆으로 밀어서 보고, 누르면 뒤집혀 이번 달 사용 · 결제 (카드번호 · CVC 는 저장하지 않음) */
function Carousel({ cards, ownerOf, onOpen }: { cards: Asset[]; ownerOf: (a: Asset) => string | null | undefined; onOpen: (a: Asset) => void }) {
  const [page, setPage] = useState(0)
  const [flipped, setFlipped] = useState<Record<string, boolean>>({})
  const cur = cards[Math.min(page, cards.length - 1)]
  const who = ownerOf(cur)
  const info = [who ? `${who} 카드` : '', cur.payDay > 0 ? `${cur.payDay}일 결제` : '', cur.payAccount ? `${cur.payAccount} 출금` : ''].filter(Boolean).join(' · ')
  return <>
    <div class="row" style={{ padding: '16px 22px 8px' }}>
      <b class="grow" style={{ fontSize: 14, fontWeight: 800 }}>카드</b>
    </div>
    <div class="carousel" onScroll={e => { const el = e.currentTarget as HTMLElement; const w = el.firstElementChild?.clientWidth ?? 1; setPage(Math.round(el.scrollLeft / (w + 12))) }}>
      {cards.map(a => <div class="as-slot" key={a.id}><FlipCard a={a} flipped={!!flipped[a.id]} onFlip={() => setFlipped({ ...flipped, [a.id]: !flipped[a.id] })} /></div>)}
    </div>
    <div class="dots">{cards.map((a, i) => <i key={a.id} class={i === page ? 'on' : ''} />)}</div>
    <div class="card row" style={{ margin: '8px 16px', padding: '10px 8px 10px 16px' }}>
      <div class="grow">
        <div class="ell" style={{ fontSize: 15, fontWeight: 700 }}>{label(cur)}</div>
        {info && <div class="sub ell" style={{ fontSize: 12 }}>{info}</div>}
      </div>
      <button class="act" aria-label={`${cur.name} 자세히`} onClick={() => onOpen(cur)}>자세히</button>
    </div>
  </>
}

/** 이 자산을 쓴 내역 건수 + 내역 보기 (앱 UsageRow) */
export function UsageRow({ title, count, onHistory }: { title: string; count: number; onHistory: () => void }) {
  return (
    <button class="as-usage" disabled={!count} onClick={onHistory}>
      <div class="grow">
        <b>{title}</b>
        <small>{count ? `이 자산을 쓴 내역 ${numFmt(count)}건` : '아직 이 자산을 쓴 내역이 없어요'}</small>
      </div>
      {count > 0 && <span class="go">내역 보기 ›</span>}
    </button>
  )
}

export function AssetHistorySheet({ a, onClose }: { a: Asset; onClose: () => void }) {
  const s = useStore()
  const list = s.entries.filter(e => e.account === a.name || e.toAccount === a.name)
  const names = new Map(s.assets.map(x => [x.name, label(x)]))
  return (
    <Sheet title={`${label(a)} 내역 ${numFmt(list.length)}건`} onClose={onClose}>
      <div style={{ marginTop: 8 }}>
        {list.map(e => {
          const title = e.note || e.counterparty || (e.kind === Kind.TRANSFER ? '이체' : e.category || '미분류')
          const sub = e.kind === Kind.TRANSFER ? (e.account === a.name ? `→ ${names.get(e.toAccount) ?? e.toAccount}` : `← ${names.get(e.account) ?? e.account}`) : e.category || '미분류'
          const delta = e.kind === Kind.INCOME ? e.amount : e.kind === Kind.EXPENSE ? -e.amount : e.account === a.name ? -(e.amount + e.fee) : e.amount
          return (
            <div key={e.id} class="row" style={{ padding: '9px 4px' }}>
              <span class="sub" style={{ width: 50, fontSize: 13, flex: 'none' }}>{+e.date.slice(5, 7)}.{+e.date.slice(8)}</span>
              <div class="grow"><div class="ell" style={{ fontSize: 15, fontWeight: 600 }}>{title}</div><div class="sub ell" style={{ fontSize: 12 }}>{sub}</div></div>
              <b style={{ fontSize: 15, fontWeight: 800, color: delta > 0 ? 'var(--inc)' : 'var(--ink)' }}>{delta > 0 ? '+' : '-'}{numFmt(Math.abs(delta))}</b>
            </div>
          )
        })}
      </div>
    </Sheet>
  )
}

function AssetDetail({ a, onClose, onEdit }: { a: Asset; onClose: () => void; onEdit: () => void }) {
  const s = useStore()
  const [history, setHistory] = useState(false)
  const [del, setDel] = useState(false)
  const [flipped, setFlipped] = useState(false)
  const owner = useOwnership().ownerName(a)
  const count = s.entries.filter(e => e.account === a.name || e.toAccount === a.name).length
  const card = assetKind(a) === AssetKind.CARD
  const payText = [a.payDay > 0 ? `매달 ${a.payDay}일` : '', a.payAccount ? `${payLabel(a, s.assets)} 출금` : ''].filter(Boolean).join(' · ')
  if (del) return <AssetDeleteFlow a={a} onClose={() => setDel(false)} onDone={onClose} />
  if (history) return <AssetHistorySheet a={a} onClose={onClose} />
  return (
    <Sheet onClose={onClose}>
      {card ? (
        <div style={{ padding: '0 28px' }}>{owner ? <CardFront a={a} /> : <FlipCard a={a} flipped={flipped} onFlip={() => setFlipped(!flipped)} />}</div>
      ) : (
        <div class="row" style={{ gap: 12 }}><BankPill a={a} height={36} /><b class="ell" style={{ fontSize: 18, fontWeight: 800 }}>{a.name}</b></div>
      )}
      {card && payText && (
        <div class="row" style={{ padding: '16px 4px 0' }}><span class="sub grow" style={{ fontSize: 13 }}>결제</span><b style={{ fontSize: 14, fontWeight: 700 }}>{payText}</b></div>
      )}
      <UsageRow title={a.hidden ? '숨긴 자산' : '내역'} count={count} onHistory={() => setHistory(true)} />
      {a.memo && <div class="sub" style={{ fontSize: 13, margin: '12px 4px 0' }}>{a.memo}</div>}
      {owner ? <div class="sub" style={{ fontSize: 13, textAlign: 'center', marginTop: 14 }}>{owner} 것이라 {owner}만 고치거나 지울 수 있어요</div> : <div class="btn2 in">
        <button class="solid" onClick={onEdit}><Icon name="pen" size={16} />수정</button>
        <button onClick={() => { setAssetHidden(a, !a.hidden); toast(a.hidden ? '다시 보이게 했어요' : '숨겼어요. 자산 화면 맨 아래에서 다시 볼 수 있어요'); onClose() }}><Icon name="eye" size={16} />{a.hidden ? '숨김 해제' : '숨기기'}</button>
        <button class="danger" onClick={() => setDel(true)}><Icon name="trash" size={16} />삭제</button>
      </div>}
    </Sheet>
  )
}
