// @vitest-environment jsdom

import '../../test/setup'

import {
  afterEach,
  beforeEach,
  describe,
  expect,
  it,
  vi,
} from 'vitest'

import {
  fireEvent,
  render,
  screen,
} from '@testing-library/react'

import userEvent from '@testing-library/user-event'

import {
  MemoryRouter,
  Route,
  Routes,
} from 'react-router'

import { http, HttpResponse } from 'msw/http'

import { AuthContext } from '../../contexts/AuthContext'
import type { AuthContextValue } from '../../contexts/AuthContext'

import EncryptPage from '../../pages/EncryptPage'
import DecryptPage from '../../pages/DecryptPage'

import { server } from '../../test/mocks/server'

import {
  API_BASE_URL,
  TEST_ACCESS_TOKEN,
  TEST_USER,
} from '../../test/mocks/handlers'

import type { CryptoMode } from '../../utils/cryptoValidation'

const ENCRYPT_URL =
  `${API_BASE_URL}/crypto/encrypt`

const DECRYPT_URL =
  `${API_BASE_URL}/crypto/decrypt`

// Deterministic test fixtures.
// These are not real cryptographic results.
const KEY = 'AAECAwQFBgcICQoLDA0ODw=='

const PLAINTEXT = 'Hello, CryptoFlow!'

const PLAINTEXT_BASE64 =
  'SGVsbG8sIENyeXB0b0Zsb3ch'

const PAYLOAD = btoa('\x00'.repeat(31))

const UNICODE_PLAINTEXT = '你好，CryptoFlow!'

const UNICODE_PLAINTEXT_BASE64 =
  '5L2g5aW977yMQ3J5cHRvRmxvdyE='

const UNICODE_AAD = '驗證'

const UNICODE_AAD_BASE64 = '6amX6K2J'

const encryptRequest = vi.fn()
const decryptRequest = vi.fn()

beforeEach(() => {
  encryptRequest.mockClear()
  decryptRequest.mockClear()

  server.use(
    http.post(ENCRYPT_URL, async ({ request }) => {
      encryptRequest(
        await request.json(),
        request.headers.get('Authorization'),
      )

      return HttpResponse.json({
        payloadBase64: PAYLOAD,
      })
    }),

    http.post(DECRYPT_URL, async ({ request }) => {
      decryptRequest(
        await request.json(),
        request.headers.get('Authorization'),
      )

      return HttpResponse.json({
        plaintextBase64: PLAINTEXT_BASE64,
      })
    }),
  )
})

afterEach(() => {
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

function renderForm(
  mode: CryptoMode = 'encrypt',
  authenticated = true,
) {
  const user = userEvent.setup()

  const auth: AuthContextValue = {
    accessToken: authenticated
      ? TEST_ACCESS_TOKEN
      : null,

    user: authenticated ? TEST_USER : null,

    isAuthenticated: authenticated,

    expiresAt: authenticated
      ? Date.now() + 900_000
      : null,

    signIn: vi.fn(async () => undefined),
    signOut: vi.fn(),
  }

  render(
    <MemoryRouter initialEntries={[`/${mode}`]}>
      <AuthContext.Provider value={auth}>
        <Routes>
          <Route
            path="/encrypt"
            element={<EncryptPage />}
          />

          <Route
            path="/decrypt"
            element={<DecryptPage />}
          />
        </Routes>
      </AuthContext.Provider>
    </MemoryRouter>,
  )

  return user
}

function keyInput() {
  return screen.getByLabelText('Encryption Key')
}

function dataInput(mode: CryptoMode = 'encrypt') {
  return screen.getByLabelText(
    mode === 'encrypt'
      ? 'Plaintext'
      : 'Encrypted Payload (Base64)',
  )
}

function aadInput() {
  return screen.getByLabelText(
    /Additional Authenticated Data/,
  )
}

function submitButton(mode: CryptoMode = 'encrypt') {
  return screen.getByRole('button', {
    name: mode === 'encrypt'
      ? 'Encrypt Data'
      : 'Decrypt Data',
  })
}

function fillForm(
  mode: CryptoMode = 'encrypt',
  key = KEY,
  data = mode === 'encrypt' ? PLAINTEXT : PAYLOAD,
  aad = '',
) {
  fireEvent.change(keyInput(), {
    target: { value: key },
  })

  fireEvent.change(dataInput(mode), {
    target: { value: data },
  })

  fireEvent.change(aadInput(), {
    target: { value: aad },
  })
}

function expectNoCryptoRequests() {
  expect(encryptRequest).not.toHaveBeenCalled()
  expect(decryptRequest).not.toHaveBeenCalled()
}

describe('CryptoForm rendering', () => {
  it('renders the encryption form', () => {
    renderForm('encrypt')

    expect(
      screen.getByRole('heading', {
        name: 'Encrypt Data',
      }),
    ).toBeInTheDocument()

    expect(keyInput()).toHaveValue('')
    expect(dataInput()).toHaveValue('')
    expect(aadInput()).toHaveValue('')

    expect(
      screen.getByRole('button', {
        name: 'Generate Key',
      }),
    ).toBeEnabled()

    expect(
      screen.getByRole('button', {
        name: 'Copy key',
      }),
    ).toBeDisabled()

    expect(submitButton()).toBeEnabled()
  })

  it('renders the decryption form without key generation', () => {
    renderForm('decrypt')

    expect(
      screen.getByRole('heading', {
        name: 'Decrypt Data',
      }),
    ).toBeInTheDocument()

    expect(dataInput('decrypt')).toHaveValue('')

    expect(
      screen.queryByRole('button', {
        name: 'Generate Key',
      }),
    ).not.toBeInTheDocument()

    expect(submitButton('decrypt')).toBeEnabled()
  })

  it('does not render the form without an authenticated user', () => {
    renderForm('encrypt', false)

    expect(
      screen.queryByRole('heading', {
        name: 'Encrypt Data',
      }),
    ).not.toBeInTheDocument()

    expectNoCryptoRequests()
  })
})

describe('Key generation and input controls', () => {
  it('generates a valid 128-bit Base64 key', async () => {
    vi.stubGlobal('isSecureContext', true)

    const user = renderForm()

    await user.click(
      screen.getByRole('button', {
        name: 'Generate Key',
      }),
    )

    const key = (
      keyInput() as HTMLInputElement
    ).value

    expect(key).toHaveLength(24)
    expect(atob(key)).toHaveLength(16)

    expect(keyInput()).toHaveAttribute(
      'type',
      'password',
    )

    expect(
      screen.getByText(
        'A secure 128-bit AES key was generated.',
      ),
    ).toBeInTheDocument()

    expectNoCryptoRequests()
  })

  it('reports key generation failure in an insecure context', async () => {
    vi.stubGlobal('isSecureContext', false)

    const user = renderForm()

    await user.click(
      screen.getByRole('button', {
        name: 'Generate Key',
      }),
    )

    expect(screen.getByRole('alert'))
      .toHaveTextContent(
        'Unable to generate a secure encryption key.',
      )

    expect(keyInput()).toHaveValue('')
    expectNoCryptoRequests()
  })

  it('toggles key visibility without modifying the key', async () => {
    const user = renderForm()

    fireEvent.change(keyInput(), {
      target: { value: KEY },
    })

    expect(keyInput()).toHaveAttribute(
      'type',
      'password',
    )

    await user.click(
      screen.getByRole('button', {
        name: 'Show key',
      }),
    )

    expect(keyInput()).toHaveAttribute(
      'type',
      'text',
    )

    expect(keyInput()).toHaveValue(KEY)

    await user.click(
      screen.getByRole('button', {
        name: 'Hide key',
      }),
    )

    expect(keyInput()).toHaveAttribute(
      'type',
      'password',
    )

    expect(keyInput()).toHaveValue(KEY)
  })

  it('counts UTF-8 bytes instead of JavaScript characters', () => {
    renderForm()

    fireEvent.change(dataInput(), {
      target: { value: '你好' },
    })

    fireEvent.change(aadInput(), {
      target: { value: '驗證' },
    })

    expect(
      screen.getByText('6 / 65,536 UTF-8 bytes'),
    ).toBeInTheDocument()

    expect(
      screen.getByText('6 / 4,096 UTF-8 bytes'),
    ).toBeInTheDocument()
  })
})

describe('Successful cryptographic requests', () => {
  it('encrypts Unicode data and sends the correct Bearer token', async () => {
    const user = renderForm()

    fillForm(
      'encrypt',
      KEY,
      UNICODE_PLAINTEXT,
      UNICODE_AAD,
    )

    await user.click(submitButton())

    const result = await screen.findByLabelText(
      'Encrypted Payload (Base64)',
    )

    expect(result).toHaveValue(PAYLOAD)
    expect(result).toHaveAttribute('readonly')

    expect(encryptRequest).toHaveBeenCalledTimes(1)

    expect(encryptRequest).toHaveBeenCalledWith(
      {
        keyBase64: KEY,
        plaintextBase64: UNICODE_PLAINTEXT_BASE64,
        aadBase64: UNICODE_AAD_BASE64,
      },
      `Bearer ${TEST_ACCESS_TOKEN}`,
    )

    expect(decryptRequest).not.toHaveBeenCalled()

    expect(
      screen.getByRole('heading', {
        name: 'Encryption Result',
      }),
    ).toBeInTheDocument()

    expect(
      screen.getByRole('link', {
        name: 'Go to Decryption',
      }),
    ).toHaveAttribute('href', '/decrypt')

    expect(
      screen.getByRole('link', {
        name: 'View Dashboard',
      }),
    ).toHaveAttribute('href', '/dashboard')
  })

  it('supports encryption with empty AAD', async () => {
    const user = renderForm()

    fillForm()

    await user.click(submitButton())

    expect(
      await screen.findByLabelText(
        'Encrypted Payload (Base64)',
      ),
    ).toHaveValue(PAYLOAD)

    expect(encryptRequest).toHaveBeenCalledWith(
      {
        keyBase64: KEY,
        plaintextBase64: PLAINTEXT_BASE64,
        aadBase64: '',
      },
      `Bearer ${TEST_ACCESS_TOKEN}`,
    )
  })

  it('decrypts a payload and displays UTF-8 plaintext', async () => {
    const user = renderForm('decrypt')

    fillForm('decrypt', KEY, PAYLOAD, UNICODE_AAD)

    await user.click(submitButton('decrypt'))

    expect(
      await screen.findByLabelText(
        'Decrypted Plaintext (UTF-8)',
      ),
    ).toHaveValue(PLAINTEXT)

    expect(decryptRequest).toHaveBeenCalledTimes(1)

    expect(decryptRequest).toHaveBeenCalledWith(
      {
        keyBase64: KEY,
        payloadBase64: PAYLOAD,
        aadBase64: UNICODE_AAD_BASE64,
      },
      `Bearer ${TEST_ACCESS_TOKEN}`,
    )

    expect(encryptRequest).not.toHaveBeenCalled()

    expect(
      screen.getByRole('heading', {
        name: 'Decryption Result',
      }),
    ).toBeInTheDocument()
  })

  it('preserves non-UTF-8 decrypted bytes as Base64', async () => {
    // 0xFF is not a valid standalone UTF-8 byte.
    const binaryBase64 = '/w=='

    server.use(
      http.post(DECRYPT_URL, () => {
        return HttpResponse.json({
          plaintextBase64: binaryBase64,
        })
      }),
    )

    const user = renderForm('decrypt')

    fillForm('decrypt')

    await user.click(submitButton('decrypt'))

    expect(
      await screen.findByLabelText(
        'Decrypted Data (Base64)',
      ),
    ).toHaveValue(binaryBase64)

    expect(
      screen.getByText(
        /The decrypted bytes are not valid UTF-8 text/,
      ),
    ).toBeInTheDocument()
  })

  it('rejects malformed Base64 returned by the backend', async () => {
    server.use(
      http.post(DECRYPT_URL, () => {
        return HttpResponse.json({
          plaintextBase64: '%%%',
        })
      }),
    )

    const user = renderForm('decrypt')

    fillForm('decrypt')

    await user.click(submitButton('decrypt'))

    expect(
      await screen.findByRole('alert'),
    ).toHaveTextContent(
      'An unexpected error occurred.',
    )

    expect(
      screen.queryByRole('heading', {
        name: 'Decryption Result',
      }),
    ).not.toBeInTheDocument()
  })
})

describe('Cryptographic input validation', () => {
  const cases: {
    name: string
    mode: CryptoMode
    key: string
    data: string
    aad: string
    message: string
  }[] = [
    {
      name: 'invalid Base64 key',
      mode: 'encrypt',
      key: '%%%',
      data: PLAINTEXT,
      aad: '',
      message:
        'The encryption key must be valid Base64.',
    },
    {
      name: 'incorrect key length',
      mode: 'encrypt',
      key: 'AA==',
      data: PLAINTEXT,
      aad: '',
      message:
        'The encryption key must contain exactly 16 bytes.',
    },
    {
      name: 'empty plaintext',
      mode: 'encrypt',
      key: KEY,
      data: '',
      aad: '',
      message: 'Plaintext is required.',
    },
    {
      name: 'oversized plaintext',
      mode: 'encrypt',
      key: KEY,
      data: 'a'.repeat(65_537),
      aad: '',
      message:
        'Plaintext must not exceed 65,536 UTF-8 bytes.',
    },
    {
      name: 'oversized AAD',
      mode: 'encrypt',
      key: KEY,
      data: PLAINTEXT,
      aad: 'a'.repeat(4_097),
      message:
        'AAD must not exceed 4,096 UTF-8 bytes.',
    },
    {
      name: 'invalid Base64 payload',
      mode: 'decrypt',
      key: KEY,
      data: '%%%',
      aad: '',
      message:
        'The encrypted payload must be valid Base64.',
    },
    {
      name: 'truncated payload',
      mode: 'decrypt',
      key: KEY,
      data: btoa('\x00'.repeat(27)),
      aad: '',
      message:
        'The encrypted payload must contain at least 28 bytes.',
    },
    {
      name: 'empty payload',
      mode: 'decrypt',
      key: KEY,
      data: '',
      aad: '',
      message: 'Encrypted payload is required.',
    },
  ]

  it.each(cases)(
    'rejects $name without invoking the API',
    async ({ mode, key, data, aad, message }) => {
      const user = renderForm(mode)

      fillForm(mode, key, data, aad)

      await user.click(submitButton(mode))

      expect(
        screen.getByRole('alert'),
      ).toHaveTextContent(message)

      expectNoCryptoRequests()
    },
  )
})

describe('Backend failures', () => {
  it('displays a backend encryption failure', async () => {
    server.use(
      http.post(ENCRYPT_URL, () => {
        return HttpResponse.json(
          {
            code: 'CRYPTO_OPERATION_FAILED',
            message:
              'Unable to complete the cryptographic operation.',
          },
          { status: 500 },
        )
      }),
    )

    const user = renderForm()

    fillForm()

    await user.click(submitButton())

    expect(
      await screen.findByRole('alert'),
    ).toHaveTextContent(
      'Unable to complete the cryptographic operation.',
    )

    expect(
      screen.queryByRole('heading', {
        name: 'Encryption Result',
      }),
    ).not.toBeInTheDocument()

    expect(submitButton()).toBeEnabled()
  })

  it('displays an AES-GCM authentication failure', async () => {
    server.use(
      http.post(DECRYPT_URL, () => {
        return HttpResponse.json(
          {
            code: 'DECRYPTION_FAILED',
            message:
              'Decryption authentication failed.',
          },
          { status: 400 },
        )
      }),
    )

    const user = renderForm('decrypt')

    fillForm('decrypt')

    await user.click(submitButton('decrypt'))

    expect(
      await screen.findByRole('alert'),
    ).toHaveTextContent(
      'Decryption authentication failed.',
    )

    expect(
      screen.queryByRole('heading', {
        name: 'Decryption Result',
      }),
    ).not.toBeInTheDocument()

    expect(submitButton('decrypt')).toBeEnabled()
  })
})

describe('Loading and state management', () => {
  it('disables form controls while encryption is pending', async () => {
    let releaseRequest = () => {}

    const pendingRequest = new Promise<void>(
      (resolve) => {
        releaseRequest = resolve
      },
    )

    server.use(
      http.post(ENCRYPT_URL, async ({ request }) => {
        encryptRequest(
          await request.json(),
          request.headers.get('Authorization'),
        )

        await pendingRequest

        return HttpResponse.json({
          payloadBase64: PAYLOAD,
        })
      }),
    )

    const user = renderForm()

    fillForm()

    try {
      await user.click(submitButton())

      const pendingButton =
        await screen.findByRole('button', {
          name: 'Encrypting...',
        })

      expect(pendingButton).toBeDisabled()
      expect(keyInput()).toBeDisabled()
      expect(dataInput()).toBeDisabled()
      expect(aadInput()).toBeDisabled()

      expect(
        screen.getByRole('button', {
          name: 'Clear',
        }),
      ).toBeDisabled()

      expect(
        screen.getByRole('button', {
          name: 'Generate Key',
        }),
      ).toBeDisabled()

      await user.click(pendingButton)
    } finally {
      releaseRequest()
    }

    expect(
      await screen.findByLabelText(
        'Encrypted Payload (Base64)',
      ),
    ).toHaveValue(PAYLOAD)

    expect(encryptRequest).toHaveBeenCalledTimes(1)

    expect(keyInput()).toBeEnabled()
    expect(submitButton()).toBeEnabled()
  })

  it('clears inputs, results and key visibility', async () => {
    const user = renderForm()

    fillForm('encrypt', KEY, PLAINTEXT, 'test-aad')

    await user.click(
      screen.getByRole('button', {
        name: 'Show key',
      }),
    )

    await user.click(submitButton())

    await screen.findByRole('heading', {
      name: 'Encryption Result',
    })

    await user.click(
      screen.getByRole('button', {
        name: 'Clear',
      }),
    )

    expect(keyInput()).toHaveValue('')
    expect(dataInput()).toHaveValue('')
    expect(aadInput()).toHaveValue('')

    expect(keyInput()).toHaveAttribute(
      'type',
      'password',
    )

    expect(
      screen.queryByRole('heading', {
        name: 'Encryption Result',
      }),
    ).not.toBeInTheDocument()

    expect(
      screen.getByRole('button', {
        name: 'Copy key',
      }),
    ).toBeDisabled()
  })

  it('removes a stale result when input changes', async () => {
    const user = renderForm()

    fillForm()

    await user.click(submitButton())

    await screen.findByRole('heading', {
      name: 'Encryption Result',
    })

    fireEvent.change(dataInput(), {
      target: { value: 'Updated plaintext' },
    })

    expect(
      screen.queryByRole('heading', {
        name: 'Encryption Result',
      }),
    ).not.toBeInTheDocument()

    expect(dataInput()).toHaveValue(
      'Updated plaintext',
    )
  })

  it('clears validation feedback when input changes', async () => {
    const user = renderForm()

    fillForm('encrypt', '%%%', PLAINTEXT)

    await user.click(submitButton())

    expect(
      screen.getByRole('alert'),
    ).toBeInTheDocument()

    fireEvent.change(keyInput(), {
      target: { value: KEY },
    })

    expect(
      screen.queryByRole('alert'),
    ).not.toBeInTheDocument()

    expectNoCryptoRequests()
  })
})

describe('Clipboard and navigation', () => {
  it('copies the encryption key', async () => {
    const user = renderForm()

    fireEvent.change(keyInput(), {
      target: { value: KEY },
    })

    await user.click(
      screen.getByRole('button', {
        name: 'Copy key',
      }),
    )

    expect(
      await screen.findByText(
        'Key copied to clipboard.',
      ),
    ).toBeInTheDocument()

    expect(
      await navigator.clipboard.readText(),
    ).toBe(KEY)
  })

  it('copies the encrypted payload', async () => {
    const user = renderForm()

    fillForm()

    await user.click(submitButton())

    await screen.findByRole('heading', {
      name: 'Encryption Result',
    })

    await user.click(
      screen.getByRole('button', {
        name: 'Copy Payload',
      }),
    )

    expect(
      await screen.findByText(
        'Payload copied to clipboard.',
      ),
    ).toBeInTheDocument()

    expect(
      await navigator.clipboard.readText(),
    ).toBe(PAYLOAD)
  })

  it('handles clipboard access failure gracefully', async () => {
    const user = renderForm()

    vi.spyOn(
      navigator.clipboard,
      'writeText',
    ).mockRejectedValueOnce(
      new Error('Clipboard unavailable'),
    )

    fireEvent.change(keyInput(), {
      target: { value: KEY },
    })

    await user.click(
      screen.getByRole('button', {
        name: 'Copy key',
      }),
    )

    expect(
      await screen.findByText(
        'Clipboard access failed. Please copy manually.',
      ),
    ).toBeInTheDocument()

    expect(keyInput()).toHaveValue(KEY)
  })

  it('does not persist sensitive inputs when navigating to decryption', async () => {
    const user = renderForm()

    fillForm('encrypt', KEY, PLAINTEXT, 'test-aad')

    await user.click(submitButton())

    await screen.findByRole('heading', {
      name: 'Encryption Result',
    })

    await user.click(
      screen.getByRole('link', {
        name: 'Go to Decryption',
      }),
    )

    expect(
      await screen.findByRole('heading', {
        name: 'Decrypt Data',
      }),
    ).toBeInTheDocument()

    expect(keyInput()).toHaveValue('')
    expect(dataInput('decrypt')).toHaveValue('')
    expect(aadInput()).toHaveValue('')

    expect(
      screen.queryByRole('heading', {
        name: 'Encryption Result',
      }),
    ).not.toBeInTheDocument()
  })
})