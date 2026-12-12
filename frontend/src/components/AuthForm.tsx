import { useState } from 'react'
import type { FormEvent } from 'react'

import {
  AlertCircle,
  CheckCircle2,
  LoaderCircle,
  ShieldCheck,
} from 'lucide-react'

import {
  Link,
  Navigate,
  useLocation,
  useNavigate,
} from 'react-router'

import { register } from '../api/authApi'
import { normalizeApiError } from '../api/errors'
import { useAuth } from '../hooks/useAuth'

interface AuthFormProps {
  mode: 'login' | 'register'
}

const inputClassName =
  'w-full rounded-lg border border-border ' +
  'bg-background px-4 py-3 text-foreground ' +
  'outline-none placeholder:text-muted ' +
  'focus:border-primary focus:ring-1 focus:ring-primary ' +
  'disabled:opacity-50'

export default function AuthForm({
  mode,
}: AuthFormProps) {
  const { signIn, isAuthenticated } = useAuth()

  const navigate = useNavigate()
  const location = useLocation()

  const isRegister = mode === 'register'

  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] =
    useState('')

  const [error, setError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const registrationCompleted =
    !isRegister &&
    location.search === '?registered=1'

  if (isAuthenticated) {
    return <Navigate to="/dashboard" replace />
  }

  async function handleSubmit(
    event: FormEvent<HTMLFormElement>,
  ) {
    event.preventDefault()

    if (submitting) {
      return
    }

    setError('')

    const normalizedUsername = username.trim()

    if (
      !/^[a-zA-Z0-9_]{3,64}$/.test(normalizedUsername)
    ) {
      setError(
        'Username must contain 3–64 letters, numbers, or underscores.',
      )
      return
    }

    if (isRegister) {
      if (Array.from(password).length < 15) {
        setError(
          'Password must contain at least 15 characters.',
        )
        return
      }

      if (
        new TextEncoder().encode(password).length > 72
      ) {
        setError(
          'Password must not exceed 72 UTF-8 bytes.',
        )
        return
      }

      if (password.includes('\0')) {
        setError(
          'Password must not contain null characters.',
        )
        return
      }

      if (password !== confirmPassword) {
        setError('Passwords do not match.')
        return
      }
    }

    setSubmitting(true)

    try {
      const request = {
        username: normalizedUsername,
        password,
      }

      if (isRegister) {
        await register(request)

        setPassword('')
        setConfirmPassword('')

        void navigate('/login?registered=1', {
          replace: true,
        })
      } else {
        await signIn(request)
        setPassword('')
      }
    } catch (error: unknown) {
      const apiError = normalizeApiError(error)

      setError(apiError.message)
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <section className="mx-auto max-w-md py-10">
      <div className="mb-8 text-center">
        <div
          className="mx-auto mb-5 flex size-16
            items-center justify-center rounded-2xl
            border border-border bg-surface"
        >
          <ShieldCheck
            className="size-8 text-primary"
          />
        </div>

        <h1 className="text-3xl font-bold tracking-tight">
          {isRegister
            ? 'Create your account'
            : 'Welcome back'}
        </h1>

        <p className="mt-3 text-muted">
          {isRegister
            ? 'Get started with CryptoFlow.'
            : 'Log in to your CryptoFlow account.'}
        </p>
      </div>

      <form
        onSubmit={handleSubmit}
        className="space-y-5 rounded-xl
          border border-border bg-surface p-6"
      >
        {registrationCompleted && (
          <div
            role="status"
            className="flex items-start gap-3 rounded-lg
              border border-success/30 bg-success/10
              p-3 text-sm text-success"
          >
            <CheckCircle2
              className="mt-0.5 size-5 shrink-0"
            />

            Account created successfully.
            Please log in.
          </div>
        )}

        {error && (
          <div
            role="alert"
            className="flex items-start gap-3 rounded-lg
              border border-danger/30 bg-danger/10
              p-3 text-sm text-danger"
          >
            <AlertCircle
              className="mt-0.5 size-5 shrink-0"
            />

            {error}
          </div>
        )}

        <div>
          <label
            htmlFor="username"
            className="mb-2 block text-sm font-medium"
          >
            Username
          </label>

          <input
            id="username"
            name="username"
            type="text"
            autoComplete="username"
            value={username}
            onChange={(event) =>
              setUsername(event.target.value)
            }
            placeholder="Enter your username"
            maxLength={64}
            required
            disabled={submitting}
            className={inputClassName}
          />
        </div>

        <div>
          <label
            htmlFor="password"
            className="mb-2 block text-sm font-medium"
          >
            Password
          </label>

          <input
            id="password"
            name="password"
            type="password"
            autoComplete={
              isRegister
                ? 'new-password'
                : 'current-password'
            }
            value={password}
            onChange={(event) =>
              setPassword(event.target.value)
            }
            placeholder="Enter your password"
            required
            disabled={submitting}
            className={inputClassName}
          />

          {isRegister && (
            <p className="mt-2 text-xs text-muted">
              At least 15 characters and no more
              than 72 UTF-8 bytes.
            </p>
          )}
        </div>

        {isRegister && (
          <div>
            <label
              htmlFor="confirm-password"
              className="mb-2 block text-sm font-medium"
            >
              Confirm password
            </label>

            <input
              id="confirm-password"
              name="confirm-password"
              type="password"
              autoComplete="new-password"
              value={confirmPassword}
              onChange={(event) =>
                setConfirmPassword(event.target.value)
              }
              placeholder="Confirm your password"
              required
              disabled={submitting}
              className={inputClassName}
            />
          </div>
        )}

        <button
          type="submit"
          disabled={submitting}
          className="flex w-full items-center
            justify-center gap-2 rounded-lg
            bg-primary px-4 py-3 font-semibold
            text-background transition-colors
            hover:bg-primary-hover
            disabled:opacity-50"
        >
          {submitting && (
            <LoaderCircle
              className="size-4 animate-spin"
            />
          )}

          {submitting
            ? 'Please wait...'
            : isRegister
              ? 'Create account'
              : 'Log in'}
        </button>

        <p className="text-center text-sm text-muted">
          {isRegister
            ? 'Already have an account?'
            : "Don't have an account?"}

          {' '}

          <Link
            to={isRegister ? '/login' : '/register'}
            className="font-medium text-primary
              hover:underline"
          >
            {isRegister ? 'Log in' : 'Register'}
          </Link>
        </p>
      </form>
    </section>
  )
}