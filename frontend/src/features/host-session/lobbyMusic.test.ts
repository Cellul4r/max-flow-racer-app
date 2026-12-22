import { afterEach, describe, expect, it, vi } from 'vitest'
import { createLobbyMusicPlayer } from './lobbyMusic'

afterEach(() => {
  vi.unstubAllGlobals()
  vi.useRealTimers()
})

describe('createLobbyMusicPlayer', () => {
  it('returns false gracefully when AudioContext is unavailable', () => {
    vi.stubGlobal('AudioContext', undefined)
    vi.stubGlobal('webkitAudioContext', undefined)

    const player = createLobbyMusicPlayer()
    expect(player.start()).toBe(false)
    expect(player.isPlaying()).toBe(false)
    expect(() => player.stop()).not.toThrow()
  })

  it('starts, stays idempotent on double start, and cleanly stops/closes AudioContext', () => {
    vi.useFakeTimers()
    const osc = {
      type: 'sine' as OscillatorType,
      frequency: { setValueAtTime: vi.fn() },
      connect: vi.fn(),
      start: vi.fn(),
      stop: vi.fn(),
    }
    const gain = {
      gain: { setValueAtTime: vi.fn(), exponentialRampToValueAtTime: vi.fn(), setTargetAtTime: vi.fn() },
      connect: vi.fn(),
    }
    const close = vi.fn().mockResolvedValue(undefined)
    class FakeAudioContext {
      currentTime = 0
      state = 'running'
      destination = {}
      createOscillator = vi.fn(() => osc)
      createGain = vi.fn(() => gain)
      resume = vi.fn().mockResolvedValue(undefined)
      close = close
    }
    vi.stubGlobal('AudioContext', FakeAudioContext)

    const player = createLobbyMusicPlayer()
    expect(player.start()).toBe(true)
    expect(player.isPlaying()).toBe(true)
    expect(player.start()).toBe(true)

    vi.advanceTimersByTime(500)
    expect(osc.start.mock.calls.length).toBeGreaterThan(2)

    player.stop()
    expect(player.isPlaying()).toBe(false)
    expect(close).toHaveBeenCalledTimes(1)
  })
})
