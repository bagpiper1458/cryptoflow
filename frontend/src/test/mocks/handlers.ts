import { http, HttpResponse } from 'msw/http'

import type { StatusResponse } from '../../types/api'
import type { LoginResponse } from '../../types/auth'
import type { UserProfileResponse } from '../../types/user'

export const API_BASE_URL =
  'http://cryptoflow.test/api/v1'

export const STATUS_URL =
  `${API_BASE_URL}/status`

export const REGISTER_URL =
  `${API_BASE_URL}/auth/register`

export const LOGIN_URL =
  `${API_BASE_URL}/auth/login`

export const PROFILE_URL =
  `${API_BASE_URL}/users/me`

export const ONLINE_STATUS: StatusResponse = {
  application: 'CryptoFlow',
  status: 'UP',
}

// Test-only authentication fixtures.
export const TEST_USERNAME = 'frontend_test'

export const TEST_PASSWORD =
  'CryptoFlow-Test-2026!'

export const TEST_ACCESS_TOKEN =
  'cryptoflow-test-access-token'

export const TEST_USER: UserProfileResponse = {
  id: 1,
  username: TEST_USERNAME,
  createdAt: '2026-12-18T00:00:00Z',
}

export const TEST_LOGIN_RESPONSE: LoginResponse = {
  accessToken: TEST_ACCESS_TOKEN,
  tokenType: 'Bearer',
  expiresIn: 900,
}

export const handlers = [
  http.get(STATUS_URL, () => {
    return HttpResponse.json(ONLINE_STATUS)
  }),

  http.post(REGISTER_URL, () => {
    return HttpResponse.json(TEST_USER, {
      status: 201,
    })
  }),

  http.post(LOGIN_URL, () => {
    return HttpResponse.json(TEST_LOGIN_RESPONSE)
  }),

  http.get(PROFILE_URL, ({ request }) => {
    const authorization =
      request.headers.get('Authorization')

    if (
      authorization !==
      `Bearer ${TEST_ACCESS_TOKEN}`
    ) {
      return HttpResponse.json(
        {
          code: 'UNAUTHORIZED',
          message: 'Authentication required.',
        },
        { status: 401 },
      )
    }

    return HttpResponse.json(TEST_USER)
  }),
]