import {
  afterEach,
  describe,
  expect,
  it,
  vi,
} from 'vitest'

import {
  AES_KEY_BYTES,
  MAX_PLAINTEXT_BYTES,
  MAX_AAD_BYTES,
  MIN_PAYLOAD_BYTES,
  MAX_PAYLOAD_BYTES,
  MAX_PAYLOAD_BASE64_LENGTH,
  prepareCryptoInput,
  generateAesKey,
} from './cryptoValidation'

import {
  base64ToBytes,
  base64ToUtf8,
  bytesToBase64,
} from './encoding'

// Test-only AES key.
const KEY = 'AAECAwQFBgcICQoLDA0ODw=='

const validInput = {
  key: KEY,
  data: 'Hello',
  aad: '',
}

// Synthetic payload for input validation only.
// This is not an actual AES-GCM encrypted payload.
function createPayload(length: number): string {
  return bytesToBase64(new Uint8Array(length))
}

describe('AES key validation', () => {
  it('normalizes an unpadded Base64 key', () => {
    const result = prepareCryptoInput('encrypt', {
      ...validInput,
      key: KEY.replace(/=+$/, ''),
    })

    expect(result.keyBase64).toBe(KEY)
  })

  it.each([0, 15, 17, 18])(
    'rejects a key containing %i bytes',
    (length) => {
      const key = bytesToBase64(
        new Uint8Array(length),
      )

      expect(() => {
        prepareCryptoInput('encrypt', {
          ...validInput,
          key,
        })
      }).toThrow(
        'The encryption key must contain exactly 16 bytes.',
      )
    },
  )

  it.each([
    '%%%',
    'Zh==',
  ])('rejects invalid Base64 key: %j', (key) => {
    expect(() => {
      prepareCryptoInput('encrypt', {
        ...validInput,
        key,
      })
    }).toThrow(
      'The encryption key must be valid Base64.',
    )
  })

  it('rejects an oversized encoded key', () => {
    const key = bytesToBase64(new Uint8Array(19))

    expect(key.length).toBeGreaterThan(24)

    expect(() => {
      prepareCryptoInput('encrypt', {
        ...validInput,
        key,
      })
    }).toThrow(
      'The encryption key must be valid Base64.',
    )
  })
})

describe('plaintext validation', () => {
  it('prepares Unicode plaintext and AAD', () => {
    const result = prepareCryptoInput('encrypt', {
      key: KEY,
      data: '你好',
      aad: '😀',
    })

    expect(result).toEqual({
      keyBase64: KEY,
      dataBase64: '5L2g5aW9',
      aadBase64: '8J+YgA==',
    })
  })

  it('accepts empty AAD', () => {
    const result = prepareCryptoInput(
      'encrypt',
      validInput,
    )

    expect(result.aadBase64).toBe('')
  })

  it('preserves whitespace-only plaintext', () => {
    const result = prepareCryptoInput('encrypt', {
      ...validInput,
      data: ' ',
    })

    expect(result.dataBase64).toBe('IA==')
  })

  it('rejects empty plaintext', () => {
    expect(() => {
      prepareCryptoInput('encrypt', {
        ...validInput,
        data: '',
      })
    }).toThrow('Plaintext is required.')
  })

  it.each([
    {
      name: 'ASCII',
      data: 'a'.repeat(MAX_PLAINTEXT_BYTES),
    },
    {
      name: 'Unicode',
      data: '😀'.repeat(MAX_PLAINTEXT_BYTES / 4),
    },
  ])('accepts maximum $name plaintext size', ({
    data,
  }) => {
    const result = prepareCryptoInput('encrypt', {
      ...validInput,
      data,
    })

    expect(
      base64ToBytes(result.dataBase64),
    ).toHaveLength(MAX_PLAINTEXT_BYTES)

    expect(
      base64ToUtf8(result.dataBase64),
    ).toBe(data)
  })

  it.each([
    {
      name: 'ASCII',
      data: 'a'.repeat(MAX_PLAINTEXT_BYTES + 1),
    },
    {
      name: 'Unicode',
      data: '😀'.repeat(MAX_PLAINTEXT_BYTES / 4) + 'a',
    },
  ])('rejects oversized $name plaintext', ({
    data,
  }) => {
    expect(() => {
      prepareCryptoInput('encrypt', {
        ...validInput,
        data,
      })
    }).toThrow(
      'Plaintext must not exceed 65,536 UTF-8 bytes.',
    )
  })

  it('rejects invalid Unicode plaintext', () => {
    expect(() => {
      prepareCryptoInput('encrypt', {
        ...validInput,
        data: '\uD800',
      })
    }).toThrow('Input contains invalid Unicode.')
  })
})

describe('encrypted payload validation', () => {
  it('accepts the minimum payload size', () => {
    const payload = createPayload(MIN_PAYLOAD_BYTES)

    const result = prepareCryptoInput('decrypt', {
      ...validInput,
      data: payload,
    })

    expect(result.dataBase64).toBe(payload)
  })

  it('normalizes an unpadded payload', () => {
    const payload = createPayload(MIN_PAYLOAD_BYTES)

    const result = prepareCryptoInput('decrypt', {
      ...validInput,
      data: payload.replace(/=+$/, ''),
    })

    expect(result.dataBase64).toBe(payload)
  })

  it('accepts the maximum payload size', () => {
    const payload = createPayload(MAX_PAYLOAD_BYTES)

    expect(payload.length).toBe(
      MAX_PAYLOAD_BASE64_LENGTH,
    )

    const result = prepareCryptoInput('decrypt', {
      ...validInput,
      data: payload,
    })

    expect(
      base64ToBytes(result.dataBase64),
    ).toHaveLength(MAX_PAYLOAD_BYTES)
  })

  it('rejects an empty payload', () => {
    expect(() => {
      prepareCryptoInput('decrypt', {
        ...validInput,
        data: '',
      })
    }).toThrow('Encrypted payload is required.')
  })

  it('rejects a truncated payload', () => {
    const payload = createPayload(
      MIN_PAYLOAD_BYTES - 1,
    )

    expect(() => {
      prepareCryptoInput('decrypt', {
        ...validInput,
        data: payload,
      })
    }).toThrow(
      'The encrypted payload must contain at least 28 bytes.',
    )
  })

  it.each([
    '%%%',
    'Zh==',
  ])('rejects invalid Base64 payload: %j', (data) => {
    expect(() => {
      prepareCryptoInput('decrypt', {
        ...validInput,
        data,
      })
    }).toThrow(
      'The encrypted payload must be valid Base64.',
    )
  })

  it('rejects oversized decoded payload with valid encoded length', () => {
    const payload = createPayload(
      MAX_PAYLOAD_BYTES + 1,
    )

    expect(payload.length).toBe(
      MAX_PAYLOAD_BASE64_LENGTH,
    )

    expect(() => {
      prepareCryptoInput('decrypt', {
        ...validInput,
        data: payload,
      })
    }).toThrow(
      'The encrypted payload must not exceed 65,564 bytes.',
    )
  })

  it('rejects oversized encoded payload', () => {
    const payload = createPayload(
      MAX_PAYLOAD_BYTES + 2,
    )

    expect(payload.length).toBeGreaterThan(
      MAX_PAYLOAD_BASE64_LENGTH,
    )

    expect(() => {
      prepareCryptoInput('decrypt', {
        ...validInput,
        data: payload,
      })
    }).toThrow('Encrypted payload is too large.')
  })
})

describe('AAD validation', () => {
  it.each([
    {
      name: 'ASCII',
      aad: 'a'.repeat(MAX_AAD_BYTES),
    },
    {
      name: 'Unicode',
      aad: '😀'.repeat(MAX_AAD_BYTES / 4),
    },
  ])('accepts maximum $name AAD size', ({
    aad,
  }) => {
    const result = prepareCryptoInput('encrypt', {
      ...validInput,
      aad,
    })

    expect(
      base64ToBytes(result.aadBase64),
    ).toHaveLength(MAX_AAD_BYTES)

    expect(
      base64ToUtf8(result.aadBase64),
    ).toBe(aad)
  })

  it.each([
    {
      name: 'ASCII',
      aad: 'a'.repeat(MAX_AAD_BYTES + 1),
    },
    {
      name: 'Unicode',
      aad: '😀'.repeat(MAX_AAD_BYTES / 4) + 'a',
    },
  ])('rejects oversized $name AAD', ({
    aad,
  }) => {
    expect(() => {
      prepareCryptoInput('encrypt', {
        ...validInput,
        aad,
      })
    }).toThrow(
      'AAD must not exceed 4,096 UTF-8 bytes.',
    )
  })

  it('rejects invalid Unicode AAD', () => {
    expect(() => {
      prepareCryptoInput('encrypt', {
        ...validInput,
        aad: '\uD800',
      })
    }).toThrow('Input contains invalid Unicode.')
  })

  it('rejects oversized AAD during decryption', () => {
    expect(() => {
      prepareCryptoInput('decrypt', {
        ...validInput,
        data: createPayload(MIN_PAYLOAD_BYTES),
        aad: 'a'.repeat(MAX_AAD_BYTES + 1),
      })
    }).toThrow(
      'AAD must not exceed 4,096 UTF-8 bytes.',
    )
  })
})

describe('generateAesKey', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('generates a 16-byte key using Web Crypto', () => {
    const getRandomValues = vi.fn(
      (bytes: Uint8Array) => {
        // Deterministic test data only.
        bytes.set(
          Uint8Array.from(
            { length: AES_KEY_BYTES },
            (_, index) => index,
          ),
        )

        return bytes
      },
    )

    vi.stubGlobal('window', {
      isSecureContext: true,
      crypto: {
        getRandomValues,
      },
    })

    const key = generateAesKey()

    expect(
      getRandomValues,
    ).toHaveBeenCalledTimes(1)

    expect(
      getRandomValues,
    ).toHaveBeenCalledWith(
      expect.any(Uint8Array),
    )

    expect(
      base64ToBytes(key),
    ).toHaveLength(16)

    expect(key).toBe(KEY)
  })

  it('rejects insecure browser contexts', () => {
    const getRandomValues = vi.fn()

    vi.stubGlobal('window', {
      isSecureContext: false,
      crypto: {
        getRandomValues,
      },
    })

    expect(() => {
      generateAesKey()
    }).toThrow(
      'Key generation requires a secure browser context.',
    )

    expect(
      getRandomValues,
    ).not.toHaveBeenCalled()
  })
})