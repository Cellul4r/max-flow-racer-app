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

/** Transport for Orval output. It never retries mutations or treats HTTP failures as success. */
export async function apiFetch<T>(path: string, options: RequestInit = {}): Promise<T> {
  const baseUrl = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/$/, '')
  const response = await fetch(`${baseUrl}${path}`, options)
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
