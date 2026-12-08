// 자산 탭 (안드로이드 ui/assets/AssetsScreen: 목록형 / 카드 넘기기, 누르면 자세히)
import { useState } from 'preact/hooks'
import { Asset, AssetKind, Kind, assetKind, numFmt } from './model'
import { AssetDeleteFlow } from './manage'
import { AddPill, AssetMark, BankPill, CardFront, Icon, Sheet, toast, useOwnership, useStore } from './parts'
import { setAssetHidden } from './store'
import { usePrefs } from './prefs'

const label = (a: Asset) => (a.bankName ? `(${a.bankName}) ${a.name}` : a.name)

export function AssetsScreen({ onEditAsset }: { onEditAsset: (a: Asset | null) => void }) {
  const s = useStore()
  const p = usePrefs()
  const [showHidden, setShowHidden] = useState(false)
  const [detail, setDetail] = useState<Asset | null>(null)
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
  const groups = new Map<string, Asset[]>()
  for (const a of sort(visible)) { const l = groups.get(a.groupName); if (l) l.push(a); else groups.set(a.groupName, [a]) }
  const cards = sort(visible.filter(a => assetKind(a) === AssetKind.CARD))
  const others = sort(visible.filter(a => assetKind(a) !== AssetKind.CARD))

  return (
    <div class="page">
      <div class="ahead row"><h1 class="grow">자산</h1><AddPill aria="자산 추가" onClick={() => onEditAsset(null)} /></div>
      {p.assetView === 'cards' ? <>
        {cards.length > 0 && <Carousel cards={cards} onOpen={setDetail} />}
        {others.length > 0 && <><div class="gh">은행 · 현금</div><ListCard items={others} onOpen={setDetail} /></>}
      </> : [...groups].map(([g, items]) => (
        <div key={g}><div class="gh">{g}</div><ListCard items={items} onOpen={setDetail} /></div>
      ))}
      {[...theirs].map(([who, items]) => (
        <div key={'t-' + who}><div class="gh row"><span class="grow">{who} 것</span><span style={{ fontWeight: 500 }}>보기만</span></div><ListCard items={sort(items)} onOpen={setDetail} /></div>
      ))}
      {!visible.length && <div class="sub" style={{ fontSize: 14, padding: 20 }}>자산이 없어요. 오른쪽 위 "추가"로 통장 · 카드 · 현금을 넣어 보세요.</div>}
      {hidden.length > 0 && <>
        <button class="sub" style={{ fontSize: 13, fontWeight: 700, margin: '16px 0 0 20px', padding: 6 }} onClick={() => setShowHidden(!showHidden)}>
          {showHidden ? '숨긴 자산 접기' : `숨긴 자산 ${hidden.length}개 보기`}
        </button>
        {showHidden && <ListCard items={sort(hidden)} onOpen={setDetail} />}
      </>}
      {detail && <AssetDetail a={detail} onClose={() => setDetail(null)} onEdit={() => { setDetail(null); onEditAsset(detail) }} />}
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

/** 카드 넘기기: 옆으로 밀어서 보고, 누르면 자세히 (뒷면 카드번호 · CVC 는 휴대폰 안에만) */
function Carousel({ cards, onOpen }: { cards: Asset[]; onOpen: (a: Asset) => void }) {
  const [page, setPage] = useState(0)
  const cur = cards[Math.min(page, cards.length - 1)]
  const info = [cur.payDay > 0 ? `${cur.payDay}일 결제` : '', cur.payAccount ? `${cur.payAccount} 출금` : ''].filter(Boolean).join(' · ')
  return <>
    <div class="row" style={{ padding: '16px 22px 8px' }}>
      <b class="grow" style={{ fontSize: 14, fontWeight: 800 }}>카드</b>
      <span class="mut" style={{ fontSize: 12 }}>밀어서 넘기기 · 눌러서 자세히</span>
    </div>
    <div class="carousel" onScroll={e => { const el = e.currentTarget as HTMLElement; const w = el.firstElementChild?.clientWidth ?? 1; setPage(Math.round(el.scrollLeft / (w + 12))) }}>
      {cards.map(a => <button key={a.id} aria-label={`${a.name} 카드, 자세히`} onClick={() => onOpen(a)}><CardFront a={a} /></button>)}
    </div>
    <div class="dots">{cards.map((a, i) => <i key={a.id} class={i === page ? 'on' : ''} />)}</div>
    <div class="card row" style={{ margin: '8px 16px', padding: '10px 8px 10px 16px' }}>
      <div class="grow">
        <div class="ell" style={{ fontSize: 15, fontWeight: 700 }}>{label(cur)}</div>
        {info && <div class="sub ell" style={{ fontSize: 12 }}>{info}</div>}
      </div>
      <button class="act" onClick={() => onOpen(cur)}>자세히</button>
    </div>
  </>
}

function AssetDetail({ a, onClose, onEdit }: { a: Asset; onClose: () => void; onEdit: () => void }) {
  const s = useStore()
  const [history, setHistory] = useState(false)
  const [del, setDel] = useState(false)
  const owner = useOwnership().ownerName(a)
  const list = s.entries.filter(e => e.account === a.name || e.toAccount === a.name)
  const pay = s.assets.find(x => x.name === a.payAccount)
  const payText = [a.payDay > 0 ? `매달 ${a.payDay}일` : '', a.payAccount ? `${pay ? label(pay) : a.payAccount} 출금` : ''].filter(Boolean).join(' · ')
  const names = new Map(s.assets.map(x => [x.name, label(x)]))
  if (del) return <AssetDeleteFlow a={a} onClose={() => setDel(false)} onDone={onClose} />
  if (history) return (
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
  return (
    <Sheet onClose={onClose}>
      {assetKind(a) === AssetKind.CARD ? <>
        <div style={{ padding: '0 28px' }}><CardFront a={a} /></div>
        <div class="mut" style={{ fontSize: 12, textAlign: 'center', marginTop: 8 }}>카드번호 · 유효기간 · CVC 는 휴대폰 bud. 안에만 있어요</div>
      </> : (
        <div class="row" style={{ gap: 12 }}><BankPill a={a} height={36} /><b class="ell" style={{ fontSize: 18, fontWeight: 800 }}>{a.name}</b></div>
      )}
      {assetKind(a) === AssetKind.CARD && payText && (
        <div class="row" style={{ padding: '16px 4px 0' }}><span class="sub grow" style={{ fontSize: 13 }}>결제</span><b style={{ fontSize: 14, fontWeight: 700 }}>{payText}</b></div>
      )}
      <button class="row" style={{ width: '100%', marginTop: 12, borderRadius: 16, background: 'var(--card2)', padding: '12px 16px' }} disabled={!list.length} onClick={() => setHistory(true)}>
        <div class="grow">
          <div style={{ fontSize: 14, fontWeight: 700 }}>{a.hidden ? '숨긴 자산' : '내역'}</div>
          <div class="sub" style={{ fontSize: 12, marginTop: 2 }}>{list.length ? `이 자산을 쓴 내역 ${numFmt(list.length)}건` : '아직 이 자산을 쓴 내역이 없어요'}</div>
        </div>
        {list.length > 0 && <span style={{ color: 'var(--pri-ink)', fontSize: 13, fontWeight: 700 }}>내역 보기 ›</span>}
      </button>
      {a.memo && <div class="sub" style={{ fontSize: 13, margin: '12px 4px 0' }}>{a.memo}</div>}
      {owner ? <div class="sub" style={{ fontSize: 13, textAlign: 'center', marginTop: 14 }}>{owner} 것이라 {owner}만 고치거나 지울 수 있어요</div> : <div class="btn2 in">
        <button onClick={onEdit}><Icon name="pen" size={16} />수정</button>
        <button onClick={() => { setAssetHidden(a, !a.hidden); toast(a.hidden ? '다시 보여요' : '자산을 숨겼어요'); onClose() }}><Icon name="eye" size={16} />{a.hidden ? '숨김 해제' : '숨기기'}</button>
        <button class="danger" onClick={() => setDel(true)}><Icon name="trash" size={16} />삭제</button>
      </div>}
    </Sheet>
  )
}
