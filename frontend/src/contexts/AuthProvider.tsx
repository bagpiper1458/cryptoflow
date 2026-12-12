import { useEffect, useState } from 'react'
import type { ReactNode } from 'react'

import axios from 'axios'

import { AuthContext } from './AuthContext'
import { login } from '../api/authApi'
import { getProfile } from '../api/userApi'
import apiClient from '../api/client'

import type { LoginRequest } from '../types/auth'
import type { UserProfileResponse } from '../types/user'

interface AuthSession {
  accessToken: string
  user: UserProfileResponse
  expiresAt: number
}

interface AuthProviderProps {
  children: ReactNode
}

export default function AuthProvider({
  children,
}: AuthProviderProps) {
  const [session, setSession] =
    useState<AuthSession | null>(null)

  async function signIn(
    request: LoginRequest,
  ): Promise<void> {
    const requestedAt = Date.now()

    const response = await login(request)

    if (
      typeof response.accessToken !== 'string' ||
      response.accessToken.length === 0 ||
      response.tokenType !== 'Bearer' ||
      !Number.isFinite(response.expiresIn) ||
      response.expiresIn <= 0
    ) {
      throw new Error('Invalid authentication response.')
    }

    const expiresAt =
      requestedAt + response.expiresIn * 1000

    const user = await getProfile(response.accessToken)

    if (Date.now() >= expiresAt) {
      throw new Error('The access token has expired.')
    }

    setSession({
      accessToken: response.accessToken,
      user,
      expiresAt,
    })
  }

  function signOut() {
    setSession(null)
  }

  // Automatically clear expired sessions.
  useEffect(() => {
    if (!session) {
      return
    }

    function checkExpiration() {
      if (session && Date.now() >= session.expiresAt) {
        setSession((current) =>
          current === session ? null : current,
        )
      }
    }

    const timeoutId = window.setTimeout(
      checkExpiration,
      Math.max(0, session.expiresAt - Date.now()),
    )

    window.addEventListener('focus', checkExpiration)

    document.addEventListener(
      'visibilitychange',
      checkExpiration,
    )

    return () => {
      window.clearTimeout(timeoutId)

      window.removeEventListener(
        'focus',
        checkExpiration,
      )

      document.removeEventListener(
        'visibilitychange',
        checkExpiration,
      )
    }
  }, [session])

  // Clear the current session when its token is rejected.
  useEffect(() => {
    const interceptorId =
      apiClient.interceptors.response.use(
        (response) => response,

        (error: unknown) => {
          if (
            axios.isAxiosError(error) &&
            error.response?.status === 401
          ) {
            const authorization =
              error.config?.headers.get('Authorization')

            setSession((current) => {
              if (
                current &&
                authorization ===
                  `Bearer ${current.accessToken}`
              ) {
                return null
              }

              return current
            })
          }

          return Promise.reject(error)
        },
      )

    return () => {
      apiClient.interceptors.response.eject(
        interceptorId,
      )
    }
  }, [])

  return (
    <AuthContext.Provider
      value={{
        accessToken: session?.accessToken ?? null,
        user: session?.user ?? null,
        isAuthenticated: session !== null,
        expiresAt: session?.expiresAt ?? null,
        signIn,
        signOut,
      }}
    >
      {children}
    </AuthContext.Provider>
  )
}