const textEncoder = new TextEncoder()

const textDecoder = new TextDecoder('utf-8', {
  fatal: true,
  ignoreBOM: true,
})

export function bytesToBase64(
  bytes: Uint8Array,
): string {
  let binary = ''

  for (const byte of bytes) {
    binary += String.fromCharCode(byte)
  }

  return btoa(binary)
}

export function base64ToBytes(
  value: string,
): Uint8Array {
  if (!/^[A-Za-z0-9+/]*={0,2}$/.test(value)) {
    throw new Error('Invalid Base64 format.')
  }

  const binary = atob(value)

  const bytes = Uint8Array.from(
    binary,
    (character) => character.charCodeAt(0),
  )

  const canonical = bytesToBase64(bytes)
  const unpadded = canonical.replace(/=+$/, '')

  if (value !== canonical && value !== unpadded) {
    throw new Error('Invalid Base64 encoding.')
  }

  return bytes
}

export function utf8ByteLength(
  value: string,
): number {
  return textEncoder.encode(value).length
}

export function utf8ToBase64(
  value: string,
): string {
  const bytes = textEncoder.encode(value)

  if (textDecoder.decode(bytes) !== value) {
    throw new Error('Input contains invalid Unicode.')
  }

  return bytesToBase64(bytes)
}

export function base64ToUtf8(
  value: string,
): string {
  return textDecoder.decode(base64ToBytes(value))
}