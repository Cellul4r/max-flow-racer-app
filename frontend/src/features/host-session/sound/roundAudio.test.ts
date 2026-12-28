import { afterEach, describe, expect, it, vi } from 'vitest'
import { createRoundAudioPlayer } from './roundAudio'

function stubAudio({ rejectPlay }: { rejectPlay?: (src: string) => DOMException | null } = {}) {
  const created: { src: string; loop: boolean; volume: number; currentTime: number; play: ReturnType<typeof vi.fn>; pause: ReturnType<typeof vi.fn> }[] = []

  class FakeAudio {
    src: string
    loop = false
    volume = 1
    currentTime = 0
    play = vi.fn(() => {
      const err = rejectPlay?.(this.src)
      return err ? Promise.reject(err) : Promise.resolve()
    })
    pause = vi.fn()

    constructor(src: string) {
      this.src = src
      created.push(this)
    }
  }

  vi.stubGlobal('Audio', FakeAudio)
  return created
}

function stubAudioContext() {
  const osc = {
    type: 'sine',
    frequency: { setValueAtTime: vi.fn(), exponentialRampToValueAtTime: vi.fn() },
    connect: vi.fn(),
    start: vi.fn(),
    stop: vi.fn(),
  }
  const gain = {
    gain: { setValueAtTime: vi.fn(), exponentialRampToValueAtTime: vi.fn() },
    connect: vi.fn(),
  }
  const createOscillator = vi.fn(() => osc)
  const createGain = vi.fn(() => gain)

  class FakeAudioContext {
    state = 'running'
    currentTime = 1
    destination = {}
    resume = vi.fn().mockResolvedValue(undefined)
    createOscillator = createOscillator
    createGain = createGain
  }

  vi.stubGlobal('AudioContext', FakeAudioContext)
  return { createOscillator, osc }
}

afterEach(() => {
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe('createRoundAudioPlayer', () => {
  it('fetches round music only when started, loops at calibrated volume, and updates music volume independently', () => {
    const created = stubAudio()
    const player = createRoundAudioPlayer(35, 65)
    expect(created).toHaveLength(0)

    player.startRoundMusic()
    expect(created).toHaveLength(1)
    expect(created[0]).toMatchObject({ src: '/sound/music/round_loop.mp3', loop: true })
    expect(created[0].volume).toBeCloseTo(0.052, 3)

    player.setMusicVolume(100)
    expect(created[0].volume).toBeCloseTo(0.2, 3)

    player.stopRoundMusic()
    expect(created[0].pause).toHaveBeenCalledTimes(1)
    expect(created[0].currentTime).toBe(0)
  })

  it('uses the SFX volume curve and caches missing SFX MP3s after first failure with Web Audio fallback', async () => {
    const created = stubAudio({
      rejectPlay: () => new DOMException('NotSupportedError', 'NotSupportedError'),
    })
    const { createOscillator } = stubAudioContext()

    const player = createRoundAudioPlayer(35, 100)
    player.playCue('answerRight')
    expect(created).toHaveLength(1)
    expect(created[0].src).toBe('/sound/sfx/answer_right.mp3')
    expect(created[0].volume).toBeCloseTo(0.6, 3)

    await Promise.resolve()
    await Promise.resolve()
    expect(createOscillator).toHaveBeenCalledTimes(2)

    // Subsequent call uses Web Audio directly without calling broken <audio>.play again.
    player.playCue('answerRight')
    expect(created[0].play).toHaveBeenCalledTimes(1)
    expect(createOscillator).toHaveBeenCalledTimes(4)
  })

  it('stays silent on browser autoplay NotAllowedError without synthesizing or caching missing', async () => {
    const created = stubAudio({
      rejectPlay: () => new DOMException('Blocked', 'NotAllowedError'),
    })
    const { createOscillator } = stubAudioContext()

    const player = createRoundAudioPlayer(35, 50)
    player.playCue('countdownTick')
    await Promise.resolve()

    expect(createOscillator).not.toHaveBeenCalled()
    player.playCue('countdownTick')
    expect(created[0].play).toHaveBeenCalledTimes(2)
  })
})
