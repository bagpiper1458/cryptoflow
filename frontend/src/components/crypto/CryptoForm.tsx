import {
  useEffect,
  useRef,
  useState,
} from 'react'

import type { FormEvent } from 'react'

import {
  LockKeyhole,
  UnlockKeyhole,
  KeyRound,
  Eye,
  EyeOff,
  Copy,
  RefreshCw,
  LoaderCircle,
  AlertCircle,
  CheckCircle,
  ArrowRight,
  ShieldCheck,
} from 'lucide-react'

import { Link } from 'react-router'

import { encrypt, decrypt } from '../../api/cryptoApi'
import { normalizeApiError } from '../../api/errors'
import { useAuth } from '../../hooks/useAuth'

import {
  base64ToBytes,
  base64ToUtf8,
  utf8ByteLength,
} from '../../utils/encoding'

import {
  generateAesKey,
  prepareCryptoInput,
  MAX_PLAINTEXT_BYTES,
  MAX_AAD_BYTES,
  MAX_PAYLOAD_BASE64_LENGTH,
} from '../../utils/cryptoValidation'

import type {
  CryptoMode,
} from '../../utils/cryptoValidation'

import {
  formatNumber,
} from '../../utils/formatters'

interface CryptoFormProps {
  mode: CryptoMode
}

interface CryptoOperationFormProps {
  mode: CryptoMode
  accessToken: string
}

interface CryptoResult {
  value: string
  label: string
  description: string
}

const inputClassName =
  'w-full min-w-0 rounded-lg border border-border ' +
  'bg-background px-4 py-3 text-sm outline-none ' +
  'placeholder:text-muted focus:border-primary ' +
  'focus:ring-1 focus:ring-primary disabled:opacity-50'

const secondaryButtonClassName =
  'inline-flex items-center justify-center gap-2 ' +
  'rounded-lg border border-border px-3 py-2 ' +
  'text-sm font-medium hover:bg-surface-hover ' +
  'disabled:opacity-50'

function CryptoOperationForm({
  mode,
  accessToken,
}: CryptoOperationFormProps) {
  const isEncrypt = mode === 'encrypt'

  const OperationIcon = isEncrypt
    ? LockKeyhole
    : UnlockKeyhole

  const [key, setKey] = useState('')
  const [data, setData] = useState('')
  const [aad, setAad] = useState('')

  const [showKey, setShowKey] = useState(false)

  const [isSubmitting, setIsSubmitting] =
    useState(false)

  const [error, setError] = useState<string | null>(
    null,
  )

  const [notice, setNotice] = useState<string | null>(
    null,
  )

  const [result, setResult] =
    useState<CryptoResult | null>(null)

  const activeRequest = useRef<AbortController | null>(
    null,
  )

  const copyRevision = useRef(0)

  const dataLength = isEncrypt
    ? utf8ByteLength(data)
    : data.length

  const dataLimit = isEncrypt
    ? MAX_PLAINTEXT_BYTES
    : MAX_PAYLOAD_BASE64_LENGTH

  const aadLength = utf8ByteLength(aad)

  useEffect(() => {
    return () => {
      activeRequest.current?.abort()
      activeRequest.current = null
      copyRevision.current += 1
    }
  }, [])

  function clearFeedback() {
    copyRevision.current += 1

    setError(null)
    setNotice(null)
    setResult(null)
  }

  function handleGenerateKey() {
    clearFeedback()

    try {
      setKey(generateAesKey())
      setShowKey(false)

      setNotice(
        'A secure 128-bit AES key was generated.',
      )
    } catch {
      setError(
        'Unable to generate a secure encryption key.',
      )
    }
  }

  function handleClear() {
    setKey('')
    setData('')
    setAad('')
    setShowKey(false)

    clearFeedback()
  }

  async function handleCopy(
    value: string,
    label: string,
  ) {
    const revision = ++copyRevision.current

    setNotice(null)

    try {
      await navigator.clipboard.writeText(value)

      if (revision === copyRevision.current) {
        setNotice(`${label} copied to clipboard.`)
      }
    } catch {
      if (revision === copyRevision.current) {
        setNotice(
          'Clipboard access failed. Please copy manually.',
        )
      }
    }
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()

    if (activeRequest.current) {
      return
    }

    clearFeedback()

    let prepared: ReturnType<typeof prepareCryptoInput>

    try {
      prepared = prepareCryptoInput(mode, {
        key,
        data,
        aad,
      })
    } catch (validationError: unknown) {
      setError(
        validationError instanceof Error
          ? validationError.message
          : 'Invalid cryptographic input.',
      )

      return
    }

    const controller = new AbortController()

    activeRequest.current = controller
    setIsSubmitting(true)

    try {
      let operationResult: CryptoResult

      if (isEncrypt) {
        const response = await encrypt(
          {
            keyBase64: prepared.keyBase64,
            plaintextBase64: prepared.dataBase64,
            aadBase64: prepared.aadBase64,
          },
          accessToken,
          controller.signal,
        )

        operationResult = {
          value: response.payloadBase64,
          label: 'Encrypted Payload (Base64)',
          description:
            'Contains the nonce, ciphertext, and authentication tag.',
        }
      } else {
        const response = await decrypt(
          {
            keyBase64: prepared.keyBase64,
            payloadBase64: prepared.dataBase64,
            aadBase64: prepared.aadBase64,
          },
          accessToken,
          controller.signal,
        )

        // Validate the returned Base64 before decoding.
        base64ToBytes(response.plaintextBase64)

        try {
          operationResult = {
            value: base64ToUtf8(
              response.plaintextBase64,
            ),
            label: 'Decrypted Plaintext (UTF-8)',
            description:
              'The payload was successfully authenticated and decrypted.',
          }
        } catch {
          operationResult = {
            value: response.plaintextBase64,
            label: 'Decrypted Data (Base64)',
            description:
              'The decrypted bytes are not valid UTF-8 text. ' +
              'Base64 preserves the original binary data.',
          }
        }
      }

      if (controller.signal.aborted) {
        return
      }

      setResult(operationResult)
    } catch (requestError: unknown) {
      if (controller.signal.aborted) {
        return
      }

      const apiError = normalizeApiError(requestError)

      setError(apiError.message)
    } finally {
      if (
        activeRequest.current === controller &&
        !controller.signal.aborted
      ) {
        activeRequest.current = null
        setIsSubmitting(false)
      }
    }
  }

  return (
    <section className="min-w-0 space-y-6">
      <div>
        <h1 className="text-3xl font-bold tracking-tight">
          {isEncrypt ? 'Encrypt Data' : 'Decrypt Data'}
        </h1>

        <p className="mt-2 text-muted">
          {isEncrypt
            ? 'Protect your data with AES-128-GCM authenticated encryption.'
            : 'Authenticate and decrypt an existing AES-128-GCM payload.'}
        </p>
      </div>

      <div className="flex items-start gap-3 rounded-xl
        border border-primary/20 bg-primary/5 p-4">
        <ShieldCheck
          className="mt-0.5 size-5 shrink-0 text-primary"
        />

        <div className="min-w-0 space-y-1">
          <p className="text-sm font-semibold">
            Server-side encryption service
          </p>

          <p className="text-xs leading-relaxed text-muted">
            Your key and data are sent to the backend for
            cryptographic processing. Use test data in
            this demonstration environment.
          </p>
        </div>
      </div>

      <form
        onSubmit={handleSubmit}
        autoComplete="off"
        noValidate
        className="min-w-0 rounded-xl border border-border
          bg-surface p-4 sm:p-6"
      >
        <fieldset
          disabled={isSubmitting}
          className="min-w-0 space-y-6"
        >
          <div className="flex flex-wrap items-center
            justify-between gap-2">
            <h2 className="text-lg font-semibold">
              {isEncrypt
                ? 'Encryption Configuration'
                : 'Decryption Configuration'}
            </h2>

            <span className="rounded-full border
              border-primary/20 bg-primary/10
              px-3 py-1 text-xs font-semibold text-primary">
              AES-128-GCM
            </span>
          </div>

          <div className="space-y-2">
            <div className="flex flex-wrap items-center
              justify-between gap-2">
              <label
                htmlFor="crypto-key"
                className="text-sm font-medium"
              >
                Encryption Key
              </label>

              {isEncrypt && (
                <button
                  type="button"
                  onClick={handleGenerateKey}
                  className="inline-flex items-center
                    gap-2 text-sm font-medium text-primary
                    hover:underline"
                >
                  <KeyRound className="size-4" />
                  Generate Key
                </button>
              )}
            </div>

            <div className="flex flex-wrap gap-2">
              <div className="relative min-w-0 flex-1">
                <input
                  id="crypto-key"
                  type={showKey ? 'text' : 'password'}
                  value={key}
                  onChange={(event) => {
                    setKey(event.target.value)
                    clearFeedback()
                  }}
                  placeholder="Enter Base64 AES key"
                  autoComplete="off"
                  spellCheck={false}
                  autoCapitalize="none"
                  className={`${inputClassName} pr-12 font-mono`}
                />

                <button
                  type="button"
                  aria-label={
                    showKey ? 'Hide key' : 'Show key'
                  }
                  aria-pressed={showKey}
                  onClick={() =>
                    setShowKey((previous) => !previous)
                  }
                  className="absolute inset-y-0 right-0
                    flex items-center px-3 text-muted
                    hover:text-foreground"
                >
                  {showKey
                    ? <EyeOff className="size-5" />
                    : <Eye className="size-5" />}
                </button>
              </div>

              <button
                type="button"
                disabled={!key}
                onClick={() =>
                  void handleCopy(key, 'Key')
                }
                className={secondaryButtonClassName}
              >
                <Copy className="size-4" />
                Copy key
              </button>
            </div>

            <p className="text-xs text-muted">
              128-bit key (16 bytes), encoded in Base64.
              Keep your key safe.
            </p>
          </div>

          <div className="space-y-2">
            <label
              htmlFor="crypto-data"
              className="text-sm font-medium"
            >
              {isEncrypt
                ? 'Plaintext'
                : 'Encrypted Payload (Base64)'}
            </label>

            <textarea
              id="crypto-data"
              value={data}
              onChange={(event) => {
                setData(event.target.value)
                clearFeedback()
              }}
              rows={6}
              spellCheck={false}
              autoCapitalize="none"
              autoComplete="off"
              placeholder={
                isEncrypt
                  ? 'Enter plaintext to encrypt...'
                  : 'Paste the encrypted Base64 payload...'
              }
              className={`${inputClassName} resize-y
                font-mono leading-relaxed`}
            />

            <p
              className={`text-right text-xs tabular-nums ${
                dataLength > dataLimit
                  ? 'text-danger'
                  : 'text-muted'
              }`}
            >
              {formatNumber(dataLength)} /{' '}
              {formatNumber(dataLimit)}{' '}
              {isEncrypt ? 'UTF-8 bytes' : 'characters'}
            </p>
          </div>

          <div className="space-y-2">
            <label
              htmlFor="crypto-aad"
              className="text-sm font-medium"
            >
              Additional Authenticated Data
              <span className="ml-2 text-xs text-muted">
                (Optional)
              </span>
            </label>

            <textarea
              id="crypto-aad"
              value={aad}
              onChange={(event) => {
                setAad(event.target.value)
                clearFeedback()
              }}
              rows={3}
              spellCheck={false}
              autoComplete="off"
              placeholder="Enter optional authenticated data..."
              className={`${inputClassName} resize-y`}
            />

            <p
              className={`text-right text-xs tabular-nums ${
                aadLength > MAX_AAD_BYTES
                  ? 'text-danger'
                  : 'text-muted'
              }`}
            >
              {formatNumber(aadLength)} /{' '}
              {formatNumber(MAX_AAD_BYTES)} UTF-8 bytes
            </p>

            <p className="text-xs text-muted">
              AAD is authenticated but not encrypted.
              The same AAD must be supplied during decryption.
            </p>
          </div>

          <div className="flex flex-wrap gap-3">
            <button
              type="submit"
              disabled={isSubmitting}
              className="inline-flex items-center
                justify-center gap-2 rounded-lg
                bg-primary px-5 py-3 text-sm font-semibold
                text-background hover:bg-primary-hover
                disabled:opacity-50"
            >
              {isSubmitting ? (
                <LoaderCircle className="size-5 animate-spin" />
              ) : (
                <OperationIcon className="size-5" />
              )}

              {isSubmitting
                ? isEncrypt
                  ? 'Encrypting...'
                  : 'Decrypting...'
                : isEncrypt
                  ? 'Encrypt Data'
                  : 'Decrypt Data'}
            </button>

            <button
              type="button"
              onClick={handleClear}
              className={secondaryButtonClassName}
            >
              <RefreshCw className="size-4" />
              Clear
            </button>
          </div>
        </fieldset>
      </form>

      {error && (
        <div
          role="alert"
          className="flex items-start gap-3 rounded-xl
            border border-danger/30 bg-danger/5 p-4"
        >
          <AlertCircle
            className="mt-0.5 size-5 shrink-0 text-danger"
          />

          <div className="min-w-0">
            <p className="text-sm font-semibold text-danger">
              Operation failed
            </p>

            <p className="mt-1 break-words text-sm text-muted">
              {error}
            </p>
          </div>
        </div>
      )}

      {result && (
        <section className="min-w-0 space-y-4 rounded-xl
          border border-border bg-surface p-4 sm:p-6">
          <div className="flex flex-wrap items-center
            justify-between gap-3">
            <h2 className="text-lg font-semibold">
              {isEncrypt
                ? 'Encryption Result'
                : 'Decryption Result'}
            </h2>

            <span
              role="status"
              className="inline-flex items-center
                gap-2 text-sm text-success"
            >
              <CheckCircle className="size-5" />
              Success
            </span>
          </div>

          <p className="text-sm text-muted">
            {result.description}
          </p>

          <label
            htmlFor="crypto-result"
            className="block text-sm font-medium"
          >
            {result.label}
          </label>

          <textarea
            id="crypto-result"
            value={result.value}
            readOnly
            rows={6}
            spellCheck={false}
            className={`${inputClassName} resize-y
              font-mono leading-relaxed`}
          />

          <div className="flex flex-wrap gap-3">
            <button
              type="button"
              onClick={() =>
                void handleCopy(
                  result.value,
                  isEncrypt ? 'Payload' : 'Result',
                )
              }
              className={secondaryButtonClassName}
            >
              <Copy className="size-4" />

              {isEncrypt
                ? 'Copy Payload'
                : 'Copy Result'}
            </button>

            <Link
              to={isEncrypt ? '/decrypt' : '/encrypt'}
              className={secondaryButtonClassName}
            >
              {isEncrypt
                ? 'Go to Decryption'
                : 'Go to Encryption'}

              <ArrowRight className="size-4" />
            </Link>

            <Link
              to="/dashboard"
              className="inline-flex items-center gap-2
                text-sm font-medium text-primary hover:underline"
            >
              View Dashboard
              <ArrowRight className="size-4" />
            </Link>
          </div>

          <p className="text-xs leading-relaxed text-muted">
            Inputs and results are not saved by this
            page. Keep any required key, payload, and AAD
            before navigating away.
          </p>
        </section>
      )}

      {notice && (
        <div
          role="status"
          className="rounded-lg border border-border
            bg-surface p-3 text-sm text-muted"
        >
          {notice}
        </div>
      )}
    </section>
  )
}

export default function CryptoForm({
  mode,
}: CryptoFormProps) {
  const { user, accessToken } = useAuth()

  if (!user || !accessToken) {
    return null
  }

  return (
    <CryptoOperationForm
      key={`${mode}:${user.id}`}
      mode={mode}
      accessToken={accessToken}
    />
  )
}