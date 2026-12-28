import { delay, http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { server } from '../test/server'
import { ApiError, apiFetch, isProtectedHostPath, registerHostUnauthorizedHandler } from './http'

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

  it('sends no temporary X-Owner-Id header now that login cookies authenticate hosts', async () => {
    vi.stubEnv('VITE_API_BASE_URL', origin)
    server.use(http.get(`${origin}/example`, ({ request }) =>
      HttpResponse.json({ owner: request.headers.get('X-Owner-Id') }),
    ))
    await expect(apiFetch('/example')).resolves.toEqual({ owner: null })
  })

  it('retains HTTP status even when an error body contains invalid JSON', async () => {
    vi.stubEnv('VITE_API_BASE_URL', origin)
    server.use(http.get(`${origin}/example`, () => new HttpResponse('{', {
      status: 502, headers: { 'Content-Type': 'application/json' },
    })))
    await expect(apiFetch('/example')).rejects.toBeInstanceOf(ApiError)
  })

  it('distinguishes protected host endpoints from open/auth endpoints', () => {
    expect(isProtectedHostPath('/api/game-configurations')).toBe(true)
    expect(isProtectedHostPath('/api/sessions/12/start')).toBe(true)
    expect(isProtectedHostPath('/api/problems/3')).toBe(true)
    expect(isProtectedHostPath('/api/login/extend')).toBe(true)
    expect(isProtectedHostPath('/api/accounts/me/password')).toBe(true)

    expect(isProtectedHostPath('/api/login')).toBe(false)
    expect(isProtectedHostPath('/api/accounts/me')).toBe(false)
    expect(isProtectedHostPath('/api/problem-previews')).toBe(false)
    expect(isProtectedHostPath('/api/seats/me')).toBe(false)
  })

  it('pauses a 401 protected host request for re-login and retries it at most once', async () => {
    vi.stubEnv('VITE_API_BASE_URL', origin)
    let calls = 0
    server.use(http.post(`${origin}/api/game-configurations`, () => {
      calls += 1
      if (calls === 1) return HttpResponse.json({ message: 'Please log in first.' }, { status: 401 })
      return HttpResponse.json({ id: 99 }, { status: 201 })
    }))

    const handler = vi.fn().mockResolvedValue(true)
    const unregister = registerHostUnauthorizedHandler(handler)
    try {
      await expect(apiFetch('/api/game-configurations', { method: 'POST' })).resolves.toEqual({ id: 99 })
      expect(handler).toHaveBeenCalledTimes(1)
      expect(calls).toBe(2)
    } finally {
      unregister()
    }
  })

  it('throws 401 without looping if the retried host request still fails', async () => {
    vi.stubEnv('VITE_API_BASE_URL', origin)
    server.use(http.post(`${origin}/api/sessions`, () =>
      HttpResponse.json({ message: 'Please log in first.' }, { status: 401 }),
    ))

    const handler = vi.fn().mockResolvedValue(true)
    const unregister = registerHostUnauthorizedHandler(handler)
    try {
      await expect(apiFetch('/api/sessions', { method: 'POST' })).rejects.toMatchObject({ status: 401 })
      expect(handler).toHaveBeenCalledTimes(1)
    } finally {
      unregister()
    }
  })
})
