import { createContext } from 'react'

import type { LoginRequest } from '../types/auth'
import type { UserProfileResponse } from '../types/user'

export interface AuthContextValue {
  accessToken: string | null
  user: UserProfileResponse | null
  isAuthenticated: boolean
  expiresAt: number | null

  signIn: (request: LoginRequest) => Promise<void>
  signOut: () => void
}

export const AuthContext =
  createContext<AuthContextValue | null>(null)