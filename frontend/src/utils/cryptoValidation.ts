import {
  base64ToBytes,
  bytesToBase64,
  utf8ByteLength,
  utf8ToBase64,
} from './encoding'

export type CryptoMode = 'encrypt' | 'decrypt'

export const AES_KEY_BYTES = 16
export const MAX_PLAINTEXT_BYTES = 65_536
export const MAX_AAD_BYTES = 4_096

export const MIN_PAYLOAD_BYTES = 28
export const MAX_PAYLOAD_BYTES =
  MAX_PLAINTEXT_BYTES + MIN_PAYLOAD_BYTES

export const MAX_PAYLOAD_BASE64_LENGTH =
  Math.ceil(MAX_PAYLOAD_BYTES / 3) * 4

interface CryptoInput {
  key: string
  data: string
  aad: string
}

interface PreparedCryptoInput {
  keyBase64: string
  dataBase64: string
  aadBase64: string
}

function validateKey(value: string): string {
  let bytes: Uint8Array

  try {
    if (value.length > 24) {
      throw new Error()
    }

    bytes = base64ToBytes(value)
  } catch {
    throw new Error(
      'The encryption key must be valid Base64.',
    )
  }

  if (bytes.length !== AES_KEY_BYTES) {
    throw new Error(
      'The encryption key must contain exactly 16 bytes.',
    )
  }

  return bytesToBase64(bytes)
}

function validatePlaintext(
  value: string,
): string {
  const length = utf8ByteLength(value)

  if (length === 0) {
    throw new Error('Plaintext is required.')
  }

  if (length > MAX_PLAINTEXT_BYTES) {
    throw new Error(
      'Plaintext must not exceed 65,536 UTF-8 bytes.',
    )
  }

  return utf8ToBase64(value)
}

function validatePayload(
  value: string,
): string {
  if (value.length === 0) {
    throw new Error('Encrypted payload is required.')
  }

  if (value.length > MAX_PAYLOAD_BASE64_LENGTH) {
    throw new Error('Encrypted payload is too large.')
  }

  let bytes: Uint8Array

  try {
    bytes = base64ToBytes(value)
  } catch {
    throw new Error(
      'The encrypted payload must be valid Base64.',
    )
  }

  if (bytes.length < MIN_PAYLOAD_BYTES) {
    throw new Error(
      'The encrypted payload must contain at least 28 bytes.',
    )
  }

  if (bytes.length > MAX_PAYLOAD_BYTES) {
    throw new Error(
      'The encrypted payload must not exceed 65,564 bytes.',
    )
  }

  return bytesToBase64(bytes)
}

function validateAad(value: string): string {
  if (utf8ByteLength(value) > MAX_AAD_BYTES) {
    throw new Error(
      'AAD must not exceed 4,096 UTF-8 bytes.',
    )
  }

  return utf8ToBase64(value)
}

export function prepareCryptoInput(
  mode: CryptoMode,
  input: CryptoInput,
): PreparedCryptoInput {
  const keyBase64 = validateKey(input.key)

  const dataBase64 =
    mode === 'encrypt'
      ? validatePlaintext(input.data)
      : validatePayload(input.data)

  const aadBase64 = validateAad(input.aad)

  return {
    keyBase64,
    dataBase64,
    aadBase64,
  }
}

export function generateAesKey(): string {
  if (!window.isSecureContext) {
    throw new Error(
      'Key generation requires a secure browser context.',
    )
  }

  const bytes = new Uint8Array(AES_KEY_BYTES)

  window.crypto.getRandomValues(bytes)

  return bytesToBase64(bytes)
}