import { describe, expect, it } from 'vitest'

import {
  bytesToBase64,
  base64ToBytes,
  utf8ByteLength,
  utf8ToBase64,
  base64ToUtf8,
} from './encoding'

describe('bytesToBase64', () => {
  it('encodes an empty byte array', () => {
    expect(
      bytesToBase64(new Uint8Array()),
    ).toBe('')
  })

  it('encodes ASCII bytes', () => {
    const bytes = new Uint8Array([
      72, 101, 108, 108, 111,
    ])

    expect(bytesToBase64(bytes)).toBe('SGVsbG8=')
  })

  it('encodes arbitrary binary bytes', () => {
    const bytes = new Uint8Array([
      0, 1, 2, 253, 254, 255,
    ])

    expect(bytesToBase64(bytes)).toBe('AAEC/f7/')
  })
})

describe('base64ToBytes', () => {
  it.each([
    {
      input: '',
      expected: [],
    },
    {
      input: 'Zg==',
      expected: [102],
    },
    {
      input: 'Zg',
      expected: [102],
    },
    {
      input: 'Zm8=',
      expected: [102, 111],
    },
    {
      input: 'Zm8',
      expected: [102, 111],
    },
  ])('decodes valid Base64: "$input"', ({
    input,
    expected,
  }) => {
    expect(base64ToBytes(input)).toEqual(
      new Uint8Array(expected),
    )
  })

  it('round-trips all 256 possible byte values', () => {
    const original = Uint8Array.from(
      { length: 256 },
      (_, index) => index,
    )

    const encoded = bytesToBase64(original)
    const decoded = base64ToBytes(encoded)

    expect(decoded).toEqual(original)
  })

  it.each([
    '%%%',
    'SGV sbG8=',
    'SGVsbG8=\n',
    '-_',
    '=AAA',
    'Zg===',
    'A',
    'Zg=',
    'Zh==',
    'Zh',
    'Zm9=',
  ])('rejects invalid Base64: %j', (input) => {
    expect(() => {
      base64ToBytes(input)
    }).toThrow()
  })
})

describe('UTF-8 encoding and decoding', () => {
  it.each([
    {
      name: 'empty string',
      value: '',
      expectedBase64: '',
      expectedLength: 0,
    },
    {
      name: 'ASCII text',
      value: 'Hello, CryptoFlow!',
      expectedBase64: 'SGVsbG8sIENyeXB0b0Zsb3ch',
      expectedLength: 18,
    },
    {
      name: 'Chinese characters',
      value: '你好',
      expectedBase64: '5L2g5aW9',
      expectedLength: 6,
    },
    {
      name: 'emoji',
      value: '😀',
      expectedBase64: '8J+YgA==',
      expectedLength: 4,
    },
    {
      name: 'UTF-8 byte order mark',
      value: '\uFEFF',
      expectedBase64: '77u/',
      expectedLength: 3,
    },
    {
      name: 'null character',
      value: '\u0000',
      expectedBase64: 'AA==',
      expectedLength: 1,
    },
  ])('handles $name correctly', ({
    value,
    expectedBase64,
    expectedLength,
  }) => {
    expect(utf8ByteLength(value)).toBe(expectedLength)

    expect(utf8ToBase64(value)).toBe(expectedBase64)

    expect(base64ToUtf8(expectedBase64)).toBe(value)
  })

  it.each([
    '\uD800',
    '\uDC00',
  ])('rejects an unpaired Unicode surrogate: %j', (input) => {
    expect(() => {
      utf8ToBase64(input)
    }).toThrow('Input contains invalid Unicode.')
  })

  it.each([
    '/w==',
    'wK8=',
    '4oI=',
  ])('rejects invalid UTF-8 bytes: %s', (input) => {
    expect(() => {
      base64ToUtf8(input)
    }).toThrow()
  })
})