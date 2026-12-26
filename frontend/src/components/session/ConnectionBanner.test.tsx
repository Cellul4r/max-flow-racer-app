import { act, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { LiveConnection } from '@/api/live'
import { ConnectionBanner } from './ConnectionBanner'
import { useConnectionNews } from './useConnectionNews'

const start = Date.parse('2026-12-22T09:00:00Z')
const tryingIn = (seconds: number): LiveConnection =>
  ({ state: 'reconnecting', lostAt: start, nextTryAt: Date.now() + seconds * 1000 })
const trying: LiveConnection = { state: 'reconnecting', lostAt: start, nextTryAt: null }
const connected: LiveConnection = { state: 'connected' }

function Page({ connection }: { connection: LiveConnection }) {
  return <ConnectionBanner connection={connection} news={useConnectionNews(connection)}>The game closes soon.</ConnectionBanner>
}

describe('ConnectionBanner', () => {
  beforeEach(() => {
    vi.useFakeTimers({ now: start })
  })
  afterEach(() => {
    vi.useRealTimers()
  })

  const pass = (ms: number) => act(() => vi.advanceTimersByTime(ms))

  function show(first: LiveConnection) {
    const view = render(<Page connection={first} />)
    return (next: LiveConnection) => view.rerender(<Page connection={next} />)
  }

  it('says nothing while the first connection is made and works', () => {
    const change = show({ state: 'connecting' })
    pass(5_000)
    change(connected)
    expect(screen.queryByText(/connect/i)).not.toBeInTheDocument()
    expect(screen.queryByText('The game closes soon.')).not.toBeInTheDocument()
  })

  it('counts down to the next try, also long after the page opened', () => {
    const change = show(connected)
    pass(600_000)
    change(tryingIn(3))
    expect(screen.getByText('Connection lost — reconnecting in 3…')).toBeInTheDocument()
    pass(1_000)
    expect(screen.getByText('Connection lost — reconnecting in 2…')).toBeInTheDocument()
    pass(1_000)
    expect(screen.getByText('Connection lost — reconnecting in 1…')).toBeInTheDocument()
    change(trying)
    expect(screen.getByText('Reconnecting…')).toBeInTheDocument()
    change(tryingIn(4))
    expect(screen.getByText('Connection lost — reconnecting in 4…')).toBeInTheDocument()
  })

  it('says Reconnected for 3 seconds', () => {
    const change = show(tryingIn(1))
    change(connected)
    expect(screen.getAllByText('Reconnected')).not.toHaveLength(0)
    expect(screen.queryByText('The game closes soon.')).not.toBeInTheDocument()
    pass(2_900)
    expect(screen.getAllByText('Reconnected')).not.toHaveLength(0)
    pass(200)
    expect(screen.queryByText('Reconnected')).not.toBeInTheDocument()
  })

  it('tells screen readers once, not on every second or try', () => {
    const change = show(connected)
    const status = screen.getByRole('status')
    expect(status).toBeEmptyDOMElement()
    change(tryingIn(2))
    const heard = new Set<string | null>([status.textContent])
    pass(1_000)
    heard.add(status.textContent)
    change(trying)
    heard.add(status.textContent)
    change(tryingIn(4))
    heard.add(status.textContent)
    expect([...heard]).toEqual(['Connection lost. Reconnecting.'])
    change(connected)
    expect(status).toHaveTextContent(/^Reconnected$/)
  })

  it("adds the page's own message while the connection is lost", () => {
    show(tryingIn(2))
    expect(screen.getByText('The game closes soon.')).toBeInTheDocument()
  })
})
