export type LobbyMusicPlayer = {
  /** Plays the lobby track on a loop. `blocked`: the browser plays no sound until the page is clicked. */
  start: () => Promise<'playing' | 'blocked' | 'failed'>
  stop: () => void
  /** From 0 (quietest, but still heard) to 100 (loudest). */
  setVolume: (volume: number) => void
}

const TRACK = '/sound/music/game_lobby_music.mp3'

/**
 * The browser's volume (0 to 1) at both ends of the slider, chosen by ear (owner, 2026-12-22). The
 * track is mastered loud, so its own level is far too much; silence is the on/off button's job.
 */
const QUIETEST = 0.025
const LOUDEST = 0.2

/** Ears judge loudness in ratios, so equal steps on the slider multiply the volume equally. */
function loudness(volume: number) {
  return QUIETEST * (LOUDEST / QUIETEST) ** (volume / 100)
}

/** Lobby music for the projector. The track is only downloaded once the host turns music on. */
export function createLobbyMusicPlayer(initialVolume: number): LobbyMusicPlayer {
  let audio: HTMLAudioElement | null = null
  let volume = initialVolume

  return {
    async start() {
      if (!audio) {
        audio = new Audio(TRACK)
        audio.loop = true
        audio.volume = loudness(volume)
      }
      try {
        await audio.play()
        return 'playing'
      } catch (error) {
        const reason = error instanceof DOMException ? error.name : ''
        if (reason === 'NotAllowedError') return 'blocked'
        // Stopping before the track has loaded interrupts play(), which isn't a failure.
        return reason === 'AbortError' ? 'playing' : 'failed'
      }
    },
    stop() {
      audio?.pause()
    },
    setVolume(next) {
      volume = next
      if (audio) audio.volume = loudness(next)
    },
  }
}
