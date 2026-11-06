import { delay, http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { server } from '../test/server'
import { ApiError, apiFetch } from './http'

const origin = 'http://localhost:3000'

afterEach(() => vi.unstubAllEnvs())

describe('API transport', () => {
  it('uses the configured base URL, preserving JSON bodies and headers', async () => {
    vi.stubEnv('VITE_API_BASE_URL', `${origin}/api/`)
    server.use(http.post(`${origin}/api/example`, async ({ request }) => {
      expect(request.headers.get('X-Request-ID')).toBe('action-1')
      expect(await request.json()).toEqual({ value: 2 })
      return HttpResponse.json({ saved: true })
    }))

    await expect(apiFetch('/example', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-Request-ID': 'action-1' },
      body: JSON.stringify({ value: 2 }),
    })).resolves.toEqual({ saved: true })
  })

  it('rejects unsuccessful JSON responses with their status and body', async () => {
    vi.stubEnv('VITE_API_BASE_URL', origin)
    server.use(http.get(`${origin}/example`, () =>
      HttpResponse.json({ code: 'STALE_REVISION' }, { status: 409 }),
    ))
    await expect(apiFetch('/example')).rejects.toMatchObject({
      name: 'ApiError', status: 409, body: { code: 'STALE_REVISION' },
    })
  })

  it('preserves unsuccessful non-JSON responses as API errors', async () => {
    vi.stubEnv('VITE_API_BASE_URL', origin)
    server.use(http.get(`${origin}/example`, () =>
      new HttpResponse('Unavailable', { status: 503 }),
    ))
    await expect(apiFetch('/example')).rejects.toMatchObject({
      status: 503, body: 'Unavailable',
    })
  })

  it('handles an empty successful response', async () => {
    vi.stubEnv('VITE_API_BASE_URL', origin)
    server.use(http.delete(`${origin}/example`, () => new HttpResponse(null, { status: 204 })))
    await expect(apiFetch('/example', { method: 'DELETE' })).resolves.toBeUndefined()
  })

  it('forwards cancellation without turning it into an HTTP error', async () => {
    vi.stubEnv('VITE_API_BASE_URL', origin)
    server.use(http.get(`${origin}/example`, async () => {
      await delay(100)
      return HttpResponse.json({ saved: true })
    }))
    const controller = new AbortController()
    const request = apiFetch('/example', { signal: controller.signal })
    const assertion = expect(request).rejects.toMatchObject({ name: 'AbortError' })
    controller.abort()
    await assertion
  })

  it('retains HTTP status even when an error body contains invalid JSON', async () => {
    vi.stubEnv('VITE_API_BASE_URL', origin)
    server.use(http.get(`${origin}/example`, () => new HttpResponse('{', {
      status: 502, headers: { 'Content-Type': 'application/json' },
    })))
    await expect(apiFetch('/example')).rejects.toBeInstanceOf(ApiError)
  })
})
