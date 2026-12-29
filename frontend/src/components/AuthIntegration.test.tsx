// @vitest-environment jsdom

import {
  act,
  fireEvent,
  render,
  screen,
} from '@testing-library/react'

import userEvent from '@testing-library/user-event'

import {
  describe,
  expect,
  it,
  vi,
} from 'vitest'

import { useState } from 'react'

import {
  Link,
  MemoryRouter,
  Route,
  Routes,
  useLocation,
} from 'react-router'

import { http, HttpResponse } from 'msw/http'

import '../test/setup'

import { server } from '../test/mocks/server'

import {
  REGISTER_URL,
  LOGIN_URL,
  PROFILE_URL,
  TEST_USERNAME,
  TEST_PASSWORD,
  TEST_ACCESS_TOKEN,
  TEST_USER,
  TEST_LOGIN_RESPONSE,
} from '../test/mocks/handlers'

import AuthForm from './AuthForm'
import AuthProvider from '../contexts/AuthProvider'
import ProtectedRoute from '../routes/ProtectedRoute'
import { useAuth } from '../hooks/useAuth'
import { getProfile } from '../api/userApi'

// Minimal protected page for testing authentication state.
// The actual DashboardPage is tested separately.
function TestDashboard() {
  const { user, accessToken, signOut } = useAuth()

  const [profileResult, setProfileResult] =
    useState('')

  async function checkProfile(token: string) {
    try {
      await getProfile(token)
      setProfileResult('Profile request succeeded')
    } catch {
      setProfileResult('Profile request rejected')
    }
  }

  return (
    <section>
      <h1>Test dashboard</h1>

      <p>Signed in as {user?.username}</p>

      <button
        type="button"
        onClick={signOut}
      >
        Log out
      </button>

      <Link to="/login">Open login</Link>

      <Link to="/register">Open register</Link>

      <button
        type="button"
        onClick={() => {
          if (accessToken) {
            void checkProfile(accessToken)
          }
        }}
      >
        Check current token
      </button>

      <button
        type="button"
        onClick={() => {
          void checkProfile('other-test-token')
        }}
      >
        Check other token
      </button>

      <p>{profileResult}</p>
    </section>
  )
}

function SessionProbe() {
  const { isAuthenticated, user, accessToken } = useAuth()
  const { pathname, search } = useLocation()

  return (
    <span
      hidden
      data-testid="session"
      data-route={pathname + search}
      data-anonymous={!isAuthenticated && user === null && accessToken === null}
    />
  )
}

function renderAuth(path = '/login', observeSession = false) {
  const user = userEvent.setup()

  const view = render(
    <MemoryRouter initialEntries={[path]}>
      <AuthProvider>
        {observeSession && <SessionProbe />}
        <Routes>
          <Route
            path="/login"
            element={<AuthForm mode="login" />}
          />

          <Route
            path="/register"
            element={<AuthForm mode="register" />}
          />

          <Route element={<ProtectedRoute />}>
            <Route
              path="/dashboard"
              element={<TestDashboard />}
            />
          </Route>
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  )

  return {
    user,
    ...view,
  }
}

type TestUser = ReturnType<typeof userEvent.setup>

async function submitLogin(user: TestUser) {
  await user.type(
    screen.getByLabelText('Username'),
    TEST_USERNAME,
  )

  await user.type(
    screen.getByLabelText(/^Password$/),
    TEST_PASSWORD,
  )

  await user.click(
    screen.getByRole('button', {
      name: 'Log in',
    }),
  )
}

interface RegistrationInput {
  username: string
  password: string
  confirmPassword: string
}

const validRegistration: RegistrationInput = {
  username: TEST_USERNAME,
  password: TEST_PASSWORD,
  confirmPassword: TEST_PASSWORD,
}

async function submitRegistration(
  user: TestUser,
  input: RegistrationInput = validRegistration,
) {
  fireEvent.change(
    screen.getByLabelText('Username'),
    {
      target: {
        value: input.username,
      },
    },
  )

  fireEvent.change(
    screen.getByLabelText(/^Password$/),
    {
      target: {
        value: input.password,
      },
    },
  )

  fireEvent.change(
    screen.getByLabelText('Confirm password'),
    {
      target: {
        value: input.confirmPassword,
      },
    },
  )

  await user.click(
    screen.getByRole('button', {
      name: 'Create account',
    }),
  )
}

async function signInSuccessfully(user: TestUser) {
  await submitLogin(user)

  expect(
    await screen.findByRole('heading', {
      name: 'Test dashboard',
    }),
  ).toBeInTheDocument()
}

describe('Authentication navigation', () => {
  it('redirects unauthenticated users to login', async () => {
    renderAuth('/dashboard')

    expect(
      await screen.findByRole('heading', {
        name: 'Welcome back',
      }),
    ).toBeInTheDocument()

    expect(
      screen.queryByRole('heading', {
        name: 'Test dashboard',
      }),
    ).not.toBeInTheDocument()
  })

  it('navigates from login to registration', async () => {
    const { user } = renderAuth()

    expect(
      screen.queryByLabelText('Confirm password'),
    ).not.toBeInTheDocument()

    await user.click(
      screen.getByRole('link', {
        name: 'Register',
      }),
    )

    expect(
      await screen.findByRole('heading', {
        name: 'Create your account',
      }),
    ).toBeInTheDocument()

    expect(
      screen.getByLabelText('Confirm password'),
    ).toBeInTheDocument()
  })
})

describe('Registration validation and submission', () => {
  it.each([
    {
      name: 'invalid username',
      input: {
        ...validRegistration,
        username: 'a',
      },
      error: 'Username must contain',
    },
    {
      name: 'short password',
      input: {
        ...validRegistration,
        password: 'short',
        confirmPassword: 'short',
      },
      error: 'Password must contain at least 15 characters.',
    },
    {
      name: 'oversized UTF-8 password',
      input: {
        ...validRegistration,
        password: '😀'.repeat(19),
        confirmPassword: '😀'.repeat(19),
      },
      error: 'Password must not exceed 72 UTF-8 bytes.',
    },
    {
      name: 'null character',
      input: {
        ...validRegistration,
        password: `${TEST_PASSWORD}\0`,
        confirmPassword: `${TEST_PASSWORD}\0`,
      },
      error: 'Password must not contain null characters.',
    },
    {
      name: 'mismatched passwords',
      input: {
        ...validRegistration,
        confirmPassword: `${TEST_PASSWORD}different`,
      },
      error: 'Passwords do not match.',
    },
  ])('rejects $name without calling the API', async ({
    input,
    error,
  }) => {
    const registerRequest = vi.fn(() => {
      return HttpResponse.json(TEST_USER, {
        status: 201,
      })
    })

    server.use(
      http.post(REGISTER_URL, registerRequest),
    )

    const { user } = renderAuth('/register')

    await submitRegistration(user, input)

    expect(
      await screen.findByRole('alert'),
    ).toHaveTextContent(error)

    expect(
      registerRequest,
    ).not.toHaveBeenCalled()
  })

  it('registers successfully and normalizes the username', async () => {
    let requestBody: unknown

    server.use(
      http.post(REGISTER_URL, async ({ request }) => {
        requestBody = await request.json()

        return HttpResponse.json(TEST_USER, {
          status: 201,
        })
      }),
    )

    const { user } = renderAuth('/register')

    await submitRegistration(user, {
      ...validRegistration,
      username: `  ${TEST_USERNAME}  `,
    })

    expect(
      await screen.findByRole('status'),
    ).toHaveTextContent(
      'Account created successfully.',
    )

    expect(
      screen.getByRole('heading', {
        name: 'Welcome back',
      }),
    ).toBeInTheDocument()

    expect(requestBody).toEqual({
      username: TEST_USERNAME,
      password: TEST_PASSWORD,
    })

    expect(
      screen.getByLabelText(/^Password$/),
    ).toHaveValue('')
  })

  it('accepts a password containing exactly 72 UTF-8 bytes', async () => {
    const password = '😀'.repeat(18)

    const { user } = renderAuth('/register')

    await submitRegistration(user, {
      ...validRegistration,
      password,
      confirmPassword: password,
    })

    expect(
      await screen.findByRole('status'),
    ).toHaveTextContent(
      'Account created successfully.',
    )
  })

  it('displays a duplicate username error', async () => {
    server.use(
      http.post(REGISTER_URL, () => {
        return HttpResponse.json(
          {
            code: 'DUPLICATE_USERNAME',
            message: 'Username already exists.',
          },
          { status: 409 },
        )
      }),
    )

    const { user } = renderAuth('/register')

    await submitRegistration(user)

    expect(
      await screen.findByRole('alert'),
    ).toHaveTextContent(
      'Username already exists.',
    )

    expect(
      screen.getByRole('button', {
        name: 'Create account',
      }),
    ).toBeEnabled()
  })

  it('disables the form during registration', async () => {
    let finishRequest!: () => void

    const pendingResponse =
      new Promise<void>((resolve) => {
        finishRequest = resolve
      })

    server.use(
      http.post(REGISTER_URL, async () => {
        await pendingResponse

        return HttpResponse.json(TEST_USER, {
          status: 201,
        })
      }),
    )

    const { user } = renderAuth('/register')

    try {
      await submitRegistration(user)

      expect(
        screen.getByRole('button', {
          name: 'Please wait...',
        }),
      ).toBeDisabled()

      expect(
        screen.getByLabelText('Username'),
      ).toBeDisabled()

      expect(
        screen.getByLabelText(/^Password$/),
      ).toBeDisabled()

      expect(
        screen.getByLabelText('Confirm password'),
      ).toBeDisabled()
    } finally {
      finishRequest()
    }

    expect(
      await screen.findByRole('status'),
    ).toHaveTextContent(
      'Account created successfully.',
    )
  })
})

describe('Login integration', () => {
  it('logs in and retrieves the profile using a Bearer token', async () => {
    let loginBody: unknown
    let authorization: string | null = null

    server.use(
      http.post(LOGIN_URL, async ({ request }) => {
        loginBody = await request.json()

        return HttpResponse.json(
          TEST_LOGIN_RESPONSE,
        )
      }),

      http.get(PROFILE_URL, ({ request }) => {
        authorization =
          request.headers.get('Authorization')

        return HttpResponse.json(TEST_USER)
      }),
    )

    const { user } = renderAuth()

    await signInSuccessfully(user)

    expect(loginBody).toEqual({
      username: TEST_USERNAME,
      password: TEST_PASSWORD,
    })

    expect(authorization).toBe(
      `Bearer ${TEST_ACCESS_TOKEN}`,
    )

    expect(
      screen.getByText(
        `Signed in as ${TEST_USERNAME}`,
      ),
    ).toBeInTheDocument()

    expect(
      JSON.stringify(window.localStorage),
    ).not.toContain(TEST_ACCESS_TOKEN)

    expect(
      JSON.stringify(window.sessionStorage),
    ).not.toContain(TEST_ACCESS_TOKEN)

    expect(
      JSON.stringify(window.localStorage),
    ).not.toContain(TEST_PASSWORD)

    expect(
      JSON.stringify(window.sessionStorage),
    ).not.toContain(TEST_PASSWORD)
  })

  it('displays a login failure', async () => {
    server.use(
      http.post(LOGIN_URL, () => {
        return HttpResponse.json(
          {
            code: 'INVALID_CREDENTIALS',
            message: 'Invalid username or password.',
          },
          { status: 401 },
        )
      }),
    )

    const { user } = renderAuth()

    await submitLogin(user)

    expect(
      await screen.findByRole('alert'),
    ).toHaveTextContent(
      'Invalid username or password.',
    )

    expect(
      screen.getByRole('button', {
        name: 'Log in',
      }),
    ).toBeEnabled()

    expect(
      screen.queryByRole('heading', {
        name: 'Test dashboard',
      }),
    ).not.toBeInTheDocument()
  })

  it('does not establish a session if profile retrieval fails', async () => {
    server.use(
      http.get(PROFILE_URL, () => {
        return HttpResponse.json(
          {
            code: 'UNAUTHORIZED',
            message: 'Authentication required.',
          },
          { status: 401 },
        )
      }),
    )

    const { user } = renderAuth()

    await submitLogin(user)

    expect(
      await screen.findByRole('alert'),
    ).toHaveTextContent(
      'Authentication required.',
    )

    expect(
      screen.queryByRole('heading', {
        name: 'Test dashboard',
      }),
    ).not.toBeInTheDocument()
  })

  it.each([
    {
      name: 'invalid token type',
      response: {
        ...TEST_LOGIN_RESPONSE,
        accessToken: null,
      },
    },
    {
      name: 'empty token',
      response: {
        ...TEST_LOGIN_RESPONSE,
        accessToken: '',
      },
    },
    {
      name: 'unsupported authorization scheme',
      response: {
        ...TEST_LOGIN_RESPONSE,
        tokenType: 'Basic',
      },
    },
    {
      name: 'invalid expiration type',
      response: {
        ...TEST_LOGIN_RESPONSE,
        expiresIn: '900',
      },
    },
    {
      name: 'zero expiration',
      response: {
        ...TEST_LOGIN_RESPONSE,
        expiresIn: 0,
      },
    },
  ])('rejects malformed login response: $name', async ({
    response,
  }) => {
    const profileRequest = vi.fn(() => {
      return HttpResponse.json(TEST_USER)
    })

    server.use(
      http.post(LOGIN_URL, () => {
        return HttpResponse.json(response)
      }),

      http.get(PROFILE_URL, profileRequest),
    )

    const { user } = renderAuth()

    await submitLogin(user)

    expect(
      await screen.findByRole('alert'),
    ).toHaveTextContent(
      'An unexpected error occurred.',
    )

    expect(
      profileRequest,
    ).not.toHaveBeenCalled()

    expect(
      screen.queryByRole('heading', {
        name: 'Test dashboard',
      }),
    ).not.toBeInTheDocument()
  })
})

describe.each([
  {
    title: 'Authentication capacity recovery',
    status: 503,
    code: 'AUTH_SERVICE_UNAVAILABLE',
    message: 'The authentication service is temporarily unavailable. Please try again later.',
  },
  {
    title: 'Authentication request size recovery',
    status: 413,
    code: 'REQUEST_TOO_LARGE',
    message: 'The request body exceeds the allowed size.',
  },
])('$title', ({ status, code, message }) => {
  it.each(['register', 'login'] as const)(
    'handles a %s overload and sends another POST only on explicit resubmission',
    async (mode) => {
      const registering = mode === 'register'
      const posts: string[] = []
      let recovered = false
      let profiles = 0

      function respond(action: 'register' | 'login') {
        posts.push(action)
        if (!recovered) {
          return HttpResponse.json(
            { code, message },
            { status, headers: { 'Cache-Control': 'no-store' } },
          )
        }

        return action === 'register'
          ? HttpResponse.json(TEST_USER, { status: 201 })
          : HttpResponse.json(TEST_LOGIN_RESPONSE)
      }

      server.use(
        http.post(REGISTER_URL, () => respond('register')),
        http.post(LOGIN_URL, () => respond('login')),
        http.get(PROFILE_URL, () => {
          profiles++
          return HttpResponse.json(TEST_USER)
        }),
      )

      const path = '/' + mode
      const { user } = renderAuth(path, true)
      if (registering) {
        await submitRegistration(user)
      } else {
        await submitLogin(user)
      }

      expect((await screen.findByRole('alert')).textContent).toBe(message)
      const session = screen.getByTestId('session')
      expect(session).toHaveAttribute('data-route', path)
      expect(session).toHaveAttribute('data-anonymous', 'true')
      expect(screen.queryByRole('status')).not.toBeInTheDocument()
      expect(screen.queryByText('Test dashboard')).not.toBeInTheDocument()
      const submit = screen.getByRole('button', {
        name: registering ? 'Create account' : 'Log in',
      })
      expect(submit).toBeEnabled()
      expect(screen.getByLabelText('Username')).toBeEnabled()
      expect(screen.getByLabelText('Password')).toBeEnabled()
      expect(profiles).toBe(0)
      expect(posts).toEqual([mode])

      // Complete another interaction without submitting after the server recovers.
      recovered = true
      await user.tab()
      expect(profiles).toBe(0)
      expect(posts).toEqual([mode])
      await user.click(submit)

      if (registering) {
        expect(await screen.findByRole('status')).toHaveTextContent(
          'Account created successfully.',
        )
        expect(session).toHaveAttribute('data-route', '/login?registered=1')
        expect(session).toHaveAttribute('data-anonymous', 'true')
        expect(profiles).toBe(0)
      } else {
        expect(await screen.findByRole('heading', {
          name: 'Test dashboard',
        })).toBeInTheDocument()
        expect(session).toHaveAttribute('data-route', '/dashboard')
        expect(session).toHaveAttribute('data-anonymous', 'false')
        expect(profiles).toBe(1)
      }
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
      expect(posts).toEqual([mode, mode])
    },
  )
})

describe('Authentication session management', () => {
  it('logs out and returns to login', async () => {
    const { user } = renderAuth()

    await signInSuccessfully(user)

    await user.click(
      screen.getByRole('button', {
        name: 'Log out',
      }),
    )

    expect(
      await screen.findByRole('heading', {
        name: 'Welcome back',
      }),
    ).toBeInTheDocument()
  })

  it.each([
    'login',
    'register',
  ])('redirects authenticated users away from %s', async (
    route,
  ) => {
    const { user } = renderAuth()

    await signInSuccessfully(user)

    await user.click(
      screen.getByRole('link', {
        name: `Open ${route}`,
      }),
    )

    expect(
      await screen.findByRole('heading', {
        name: 'Test dashboard',
      }),
    ).toBeInTheDocument()

    expect(
      screen.queryByLabelText(/^Password$/),
    ).not.toBeInTheDocument()
  })

  it('clears the current session on an authenticated HTTP 401', async () => {
    const { user } = renderAuth()

    await signInSuccessfully(user)

    server.use(
      http.get(PROFILE_URL, () => {
        return HttpResponse.json(
          {
            code: 'UNAUTHORIZED',
            message: 'Authentication required.',
          },
          { status: 401 },
        )
      }),
    )

    await user.click(
      screen.getByRole('button', {
        name: 'Check current token',
      }),
    )

    expect(
      await screen.findByRole('heading', {
        name: 'Welcome back',
      }),
    ).toBeInTheDocument()
  })

  it('preserves the session when another token receives HTTP 401', async () => {
    const { user } = renderAuth()

    await signInSuccessfully(user)

    await user.click(
      screen.getByRole('button', {
        name: 'Check other token',
      }),
    )

    expect(
      await screen.findByText(
        'Profile request rejected',
      ),
    ).toBeInTheDocument()

    expect(
      screen.getByRole('heading', {
        name: 'Test dashboard',
      }),
    ).toBeInTheDocument()
  })

  it.each([
    'focus',
    'visibilitychange',
  ])('clears an expired session on %s', async (
    eventName,
  ) => {
    const { user } = renderAuth()

    await signInSuccessfully(user)

    const futureTime =
      Date.now() +
      TEST_LOGIN_RESPONSE.expiresIn * 1000 +
      1000

    const clock = vi.spyOn(
      Date,
      'now',
    ).mockReturnValue(futureTime)

    try {
      act(() => {
        if (eventName === 'focus') {
          window.dispatchEvent(
            new Event('focus'),
          )
        } else {
          document.dispatchEvent(
            new Event('visibilitychange'),
          )
        }
      })

      expect(
        await screen.findByRole('heading', {
          name: 'Welcome back',
        }),
      ).toBeInTheDocument()
    } finally {
      clock.mockRestore()
    }
  })

  it('does not restore an in-memory session after remounting the provider', async () => {
    const { user, unmount } = renderAuth()

    await signInSuccessfully(user)

    unmount()

    renderAuth('/dashboard')

    expect(
      await screen.findByRole('heading', {
        name: 'Welcome back',
      }),
    ).toBeInTheDocument()
  })
})
