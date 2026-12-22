export class ApiError<T = unknown> extends Error {
  readonly status: number
  readonly body: T

  constructor(status: number, body: T) {
    super(`API request failed with HTTP ${status}`)
    this.name = 'ApiError'
    this.status = status
    this.body = body
  }
}

export type ErrorType<T> = ApiError<T>

const OWNER_HEADER = 'X-Owner-Id'

/** Temporary host identity read until HOST-AUTH replaces it. Shared by HTTP and STOMP CONNECT. */
export function getDevOwnerId(): string {
  return import.meta.env.VITE_DEV_OWNER_ID || '1'
}

/**
 * Adds the temporary host identity the backend reads until HOST-AUTH replaces it.
 * This is not authentication: any browser can claim any owner ID.
 */
function withOwner(init: RequestInit['headers']): Headers {
  const headers = new Headers(init)
  if (!headers.has(OWNER_HEADER)) headers.set(OWNER_HEADER, getDevOwnerId())
  return headers
}

/** Transport for Orval output. It never retries mutations or treats HTTP failures as success. */
export async function apiFetch<T>(path: string, options: RequestInit = {}): Promise<T> {
  const baseUrl = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/$/, '')
  const response = await fetch(`${baseUrl}${path}`, { ...options, headers: withOwner(options.headers) })
  const text = await response.text()
  let body: unknown = undefined

  if (text) {
    if (response.headers.get('content-type')?.includes('json')) {
      try {
        body = JSON.parse(text)
      } catch (error) {
        if (response.ok) throw error
        body = text
      }
    } else {
      body = text
    }
  }

  if (!response.ok) throw new ApiError(response.status, body)
  return body as T
}
