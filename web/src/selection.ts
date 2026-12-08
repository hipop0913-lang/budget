// 여러 건 고르기 (안드로이드 LedgerViewModel.selection): 길게 눌러 시작, 다 풀면 끝
import { useEffect, useRef, useState } from 'preact/hooks'

let ids: ReadonlySet<string> = new Set()
const subs = new Set<() => void>()
function set(next: Set<string>) { ids = next; subs.forEach(f => f()) }

export const getSelection = () => ids
export function useSelection(): ReadonlySet<string> {
  const [v, setV] = useState(ids)
  useEffect(() => { const f = () => setV(ids); subs.add(f); return () => { subs.delete(f) } }, [])
  return v
}
export function toggleSelect(id: string) { const n = new Set(ids); if (n.has(id)) n.delete(id); else n.add(id); set(n) }
/** 여러 개를 한꺼번에: 다 골라져 있으면 풀고, 아니면 다 고름 */
export function toggleMany(list: string[]) {
  const n = new Set(ids)
  if (list.every(i => n.has(i))) list.forEach(i => n.delete(i)); else list.forEach(i => n.add(i))
  set(n)
}
export function selectAll(list: string[]) { set(new Set(list)) }
export function endSelect() { if (ids.size) set(new Set()) }

/** 길게 누르기 (0.45초). 움직이면(스크롤) 취소, 길게 누른 뒤 따라오는 click 은 무시 */
export function useLongPress(onLong: () => void) {
  const t = useRef(0), at = useRef<[number, number]>([0, 0]), fired = useRef(false)
  const clear = () => { if (t.current) { clearTimeout(t.current); t.current = 0 } }
  return {
    fired,
    handlers: {
      onPointerDown: (e: PointerEvent) => {
        fired.current = false; at.current = [e.clientX, e.clientY]; clear()
        t.current = window.setTimeout(() => { t.current = 0; fired.current = true; navigator.vibrate?.(15); onLong() }, 450)
      },
      onPointerMove: (e: PointerEvent) => { if (Math.abs(e.clientX - at.current[0]) > 8 || Math.abs(e.clientY - at.current[1]) > 8) clear() },
      onPointerUp: clear, onPointerCancel: clear, onPointerLeave: clear,
      onContextMenu: (e: Event) => { e.preventDefault(); if (!fired.current) { clear(); fired.current = true; onLong() } },
    },
  }
}
