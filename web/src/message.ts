// AES-GCM authenticates both the account and the alert id. The key is synced privately
// for Safari and the standalone app. This is not end-to-end encryption.
const bytes = (s: string) => Uint8Array.from(atob(s), c => c.charCodeAt(0))
const encode = (a: Uint8Array) => btoa(Array.from(a, b => String.fromCharCode(b)).join(''))
export const newMessageKey = () => encode(crypto.getRandomValues(new Uint8Array(32)))
const keyOf = (key: string) => crypto.subtle.importKey('raw', bytes(key), 'AES-GCM', false, ['encrypt', 'decrypt'])
const params = (iv: Uint8Array, id: string) => ({ name: 'AES-GCM', iv, additionalData: new TextEncoder().encode(id) })

export async function sealMessage(key: string, id: string, text: string) {
  const iv = crypto.getRandomValues(new Uint8Array(12))
  const body = await crypto.subtle.encrypt(params(iv, id), await keyOf(key), new TextEncoder().encode(text))
  return encode(iv) + '.' + encode(new Uint8Array(body))
}

export async function openMessage(key: string, id: string, payload: string) {
  const [iv, body] = payload.split('.')
  const plain = await crypto.subtle.decrypt(params(bytes(iv), id), await keyOf(key), bytes(body))
  return new TextDecoder().decode(plain)
}

// Keep amounts, dates and times readable. Redact number groups, including card suffixes.
export function hideNumbers(text: string) {
  return text.replace(/(?:\d{1,3}(?:,\d{3})+|\d+)\s*(?:원|KRW)|(?:₩\s*[\d,]+)|(?:20\d\d[./-])?\d{1,2}[./-]\d{1,2}(?![\d-])|\d{1,2}:\d{2}(?::\d{2})?|[\d*●•]+(?:-[\d*●•]+)*/gi,
    value => /[원₩:]|KRW|[./]/i.test(value) || /^(?:20\d\d-)?\d{1,2}-\d{1,2}$/.test(value) || value.replace(/-/g, '').length < 4
      ? value : value.replace(/\d/g, '•'))
}
