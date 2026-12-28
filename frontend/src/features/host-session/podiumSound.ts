const DRUM_ROLL = '/sound/podium/drum_roll.mp3'
const CHEER = '/sound/podium/cheer.mp3'

const QUIETEST = 0.08
const LOUDEST = 0.6

function loudness(volume: number) {
  return QUIETEST * (LOUDEST / QUIETEST) ** (volume / 100)
}

export type PodiumSoundPlayer = {
  /** Loops the drum roll while the podium steps rise. Downloads only when called. */
  startDrumRoll: () => void
  /** Stops the drum roll and plays the cheer once when 1st place appears. */
  playCheer: () => void
  setVolume: (volume: number) => void
  stop: () => void
}

/**
 * Plays the podium's drum roll and cheer (WEB-11f). Tracks are only fetched when sound is enabled
 * and fail silently when files aren't deployed yet or the browser blocks playback.
 */
export function createPodiumSoundPlayer(initialVolume: number): PodiumSoundPlayer {
  let drum: HTMLAudioElement | null = null
  let cheer: HTMLAudioElement | null = null
  let volume = initialVolume
  let stopped = false

  const safePlay = (audio: HTMLAudioElement) => {
    try {
      const result = audio.play()
      if (result && typeof result.catch === 'function') {
        result.catch(() => {
          // Missing file or autoplay block: the podium continues silently.
        })
      }
    } catch {
      // Browsers without audio support.
    }
  }

  return {
    startDrumRoll() {
      stopped = false
      if (!drum) {
        drum = new Audio(DRUM_ROLL)
        drum.loop = true
      }
      drum.volume = loudness(volume)
      safePlay(drum)
    },
    playCheer() {
      drum?.pause()
      if (stopped) return
      if (!cheer) {
        cheer = new Audio(CHEER)
      }
      cheer.currentTime = 0
      cheer.volume = loudness(volume)
      safePlay(cheer)
    },
    setVolume(next) {
      volume = next
      const level = loudness(next)
      if (drum) drum.volume = level
      if (cheer) cheer.volume = level
    },
    stop() {
      stopped = true
      drum?.pause()
      cheer?.pause()
    },
  }
}
