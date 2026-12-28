import { afterEach, describe, expect, it, vi } from 'vitest'
import { createLobbyMusicPlayer } from './lobbyMusic'

/** Stands in for the browser's audio element, which jsdom can't play. */
function stubAudio(play: () => Promise<void>) {
  const created: { src: string; loop: boolean; volume: number; play: () => Promise<void>; pause: () => void }[] = []
  vi.stubGlobal('Audio', class {
    loop = false
    volume = 1
    play = vi.fn(play)
    pause = vi.fn()
    src: string
    constructor(src: string) {
      this.src = src
      created.push(this)
    }
  })
  return created
}

afterEach(() => vi.unstubAllGlobals())

describe('createLobbyMusicPlayer', () => {
  it('loads the track only once the host turns music on, then loops it', async () => {
    const created = stubAudio(() => Promise.resolve())
    const player = createLobbyMusicPlayer(35)
    player.stop()
    expect(created).toHaveLength(0)

    expect(await player.start()).toBe('playing')
    expect(created).toHaveLength(1)
    expect(created[0]).toMatchObject({ src: '/sound/music/game_lobby_music.mp3', loop: true })
    expect(created[0].volume).toBeCloseTo(0.052, 3)
  })

  it('pauses, and goes on with the same track when turned on again', async () => {
    const created = stubAudio(() => Promise.resolve())
    const player = createLobbyMusicPlayer(35)
    await player.start()
    player.stop()
    expect(created[0].pause).toHaveBeenCalledTimes(1)
    await player.start()
    expect(created).toHaveLength(1)
    expect(created[0].play).toHaveBeenCalledTimes(2)
  })

  it('reports a track the browser cannot play', async () => {
    stubAudio(() => Promise.reject(new DOMException('No supported source', 'NotSupportedError')))
    expect(await createLobbyMusicPlayer(35).start()).toBe('failed')
  })

  it('reports a browser that wants a click before it plays sound', async () => {
    stubAudio(() => Promise.reject(new DOMException('play() failed because the user has not interacted', 'NotAllowedError')))
    expect(await createLobbyMusicPlayer(35).start()).toBe('blocked')
  })

  it('does not count being turned off while loading as a failure', async () => {
    stubAudio(() => Promise.reject(new DOMException('Interrupted by pause()', 'AbortError')))
    expect(await createLobbyMusicPlayer(35).start()).toBe('playing')
  })

  it('changes the volume before and while the track plays', async () => {
    const created = stubAudio(() => Promise.resolve())
    const player = createLobbyMusicPlayer(35)
    player.setVolume(50)
    await player.start()
    expect(created[0].volume).toBeCloseTo(0.071, 3)
    // The loudest is far below the file's own level, and the quietest can still be heard.
    player.setVolume(100)
    expect(created[0].volume).toBeCloseTo(0.2)
    player.setVolume(0)
    expect(created[0].volume).toBeCloseTo(0.025)
  })
})
