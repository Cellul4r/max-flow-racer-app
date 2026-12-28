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

type HostUnauthorizedHandler = () => Promise<boolean>

let hostUnauthorizedHandler: HostUnauthorizedHandler | null = null

const PROTECTED_HOST_PATH =
  /^\/api\/(?:game-configurations|sessions|problems|login\/extend|accounts\/me\/password|accounts\/me\/confirmation-email|accounts\/me\/email)(?:[/?]|$)/

/** Returns whether an API path belongs to a protected host action that should pause for re-login on 401. */
export function isProtectedHostPath(path: string): boolean {
  return PROTECTED_HOST_PATH.test(path)
}

/** Registers the active host re-authentication handler; returns an unregister callback. */
export function registerHostUnauthorizedHandler(handler: HostUnauthorizedHandler): () => void {
  hostUnauthorizedHandler = handler
  return () => {
    if (hostUnauthorizedHandler === handler) {
      hostUnauthorizedHandler = null
    }
  }
}

async function executeApiFetch<T>(path: string, options: RequestInit, hasRetried: boolean): Promise<T> {
  const baseUrl = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/$/, '')
  const response = await fetch(`${baseUrl}${path}`, options)

  if (response.status === 401 && !hasRetried && isProtectedHostPath(path) && hostUnauthorizedHandler) {
    const recovered = await hostUnauthorizedHandler()
    if (recovered) {
      return executeApiFetch<T>(path, options, true)
    }
  }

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

/** Transport for Orval output. It never retries mutations or treats HTTP failures as success. */
export async function apiFetch<T>(path: string, options: RequestInit = {}): Promise<T> {
  return executeApiFetch<T>(path, options, false)
}
