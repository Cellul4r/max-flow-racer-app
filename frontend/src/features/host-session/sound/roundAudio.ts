export type RoundSoundCue = 'countdownTick' | 'roundStart' | 'answerRight' | 'answerWrong' | 'roundEnd'

export type RoundAudioPlayer = {
  /** Starts the background loop for an active round. Downloads only when called. */
  startRoundMusic: () => void
  /** Stops the background loop when the round ends or music is turned off. */
  stopRoundMusic: () => void
  /** Plays a round cue MP3 if present, falling back to a soft synthesized tone otherwise. */
  playCue: (cue: RoundSoundCue) => void
  setMusicVolume: (volume: number) => void
  setSfxVolume: (volume: number) => void
  stop: () => void
}

const ROUND_MUSIC = '/sound/music/round_loop.mp3'

const CUE_SRC: Record<RoundSoundCue, string> = {
  countdownTick: '/sound/sfx/countdown_tick.mp3',
  roundStart: '/sound/sfx/round_start.mp3',
  answerRight: '/sound/sfx/answer_right.mp3',
  answerWrong: '/sound/sfx/answer_wrong.mp3',
  roundEnd: '/sound/sfx/round_end.mp3',
}

const MUSIC_QUIETEST = 0.025
const MUSIC_LOUDEST = 0.2
const SFX_QUIETEST = 0.08
const SFX_LOUDEST = 0.6

function curve(volume: number, quietest: number, loudest: number) {
  return quietest * (loudest / quietest) ** (volume / 100)
}

type ToneStep = {
  freq: number
  endFreq?: number
  type?: OscillatorType
  delay?: number
  duration: number
  gainScale?: number
}

const SYNTH_CUES: Record<RoundSoundCue, ToneStep[]> = {
  countdownTick: [{ freq: 660, endFreq: 520, duration: 0.065, gainScale: 0.7 }],
  roundStart: [
    { freq: 523.25, duration: 0.1 },
    { freq: 783.99, delay: 0.085, duration: 0.16 },
  ],
  answerRight: [
    { freq: 587.33, duration: 0.085 },
    { freq: 880, delay: 0.07, duration: 0.15 },
  ],
  answerWrong: [{ freq: 210, endFreq: 145, type: 'triangle', duration: 0.17, gainScale: 0.85 }],
  roundEnd: [
    { freq: 523.25, duration: 0.11 },
    { freq: 392, delay: 0.095, duration: 0.2 },
  ],
}

/**
 * Host big-screen audio controller for countdowns, live solving, and round transitions, with
 * independent Music and Sound effects volume curves.
 */
export function createRoundAudioPlayer(initialMusicVolume: number, initialSfxVolume: number): RoundAudioPlayer {
  let musicVolume = initialMusicVolume
  let sfxVolume = initialSfxVolume
  let roundMusic: HTMLAudioElement | null = null
  const cueElements = new Map<RoundSoundCue, HTMLAudioElement>()
  const missingCues = new Set<RoundSoundCue>()
  let audioContext: AudioContext | null = null

  const synthesizeCue = (cue: RoundSoundCue) => {
    const AudioCtx = globalThis.AudioContext
    if (!AudioCtx) return
    try {
      audioContext ??= new AudioCtx()
      if (audioContext.state === 'suspended') {
        void audioContext.resume().catch(() => {})
      }
      const startAt = audioContext.currentTime
      const peak = curve(sfxVolume, SFX_QUIETEST, SFX_LOUDEST) * 0.55
      for (const step of SYNTH_CUES[cue]) {
        const t0 = startAt + (step.delay ?? 0)
        const osc = audioContext.createOscillator()
        const gain = audioContext.createGain()
        osc.type = step.type ?? 'sine'
        osc.frequency.setValueAtTime(step.freq, t0)
        if (step.endFreq !== undefined) {
          osc.frequency.exponentialRampToValueAtTime(step.endFreq, t0 + step.duration)
        }
        gain.gain.setValueAtTime(0.0001, t0)
        gain.gain.exponentialRampToValueAtTime(peak * (step.gainScale ?? 1), t0 + 0.012)
        gain.gain.exponentialRampToValueAtTime(0.0001, t0 + step.duration)
        osc.connect(gain)
        gain.connect(audioContext.destination)
        osc.start(t0)
        osc.stop(t0 + step.duration + 0.01)
      }
    } catch {
      // Browsers without Web Audio support.
    }
  }

  return {
    startRoundMusic() {
      if (!roundMusic) {
        roundMusic = new Audio(ROUND_MUSIC)
        roundMusic.loop = true
      }
      roundMusic.volume = curve(musicVolume, MUSIC_QUIETEST, MUSIC_LOUDEST)
      try {
        const result = roundMusic.play()
        if (result && typeof result.catch === 'function') {
          result.catch(() => {
            // Missing track or autoplay restriction: the round continues silently.
          })
        }
      } catch {
        // Browsers without audio support.
      }
    },
    stopRoundMusic() {
      if (!roundMusic) return
      roundMusic.pause()
      roundMusic.currentTime = 0
    },
    playCue(cue) {
      if (missingCues.has(cue)) {
        synthesizeCue(cue)
        return
      }
      let audio = cueElements.get(cue)
      if (!audio) {
        audio = new Audio(CUE_SRC[cue])
        cueElements.set(cue, audio)
      }
      audio.currentTime = 0
      audio.volume = curve(sfxVolume, SFX_QUIETEST, SFX_LOUDEST)
      try {
        const result = audio.play()
        if (result && typeof result.catch === 'function') {
          result.catch((error: unknown) => {
            const name = error instanceof DOMException ? error.name : ''
            if (name === 'NotAllowedError' || name === 'AbortError') return
            missingCues.add(cue)
            synthesizeCue(cue)
          })
        }
      } catch {
        missingCues.add(cue)
        synthesizeCue(cue)
      }
    },
    setMusicVolume(next) {
      musicVolume = next
      if (roundMusic) roundMusic.volume = curve(next, MUSIC_QUIETEST, MUSIC_LOUDEST)
    },
    setSfxVolume(next) {
      sfxVolume = next
      const level = curve(next, SFX_QUIETEST, SFX_LOUDEST)
      for (const audio of cueElements.values()) audio.volume = level
    },
    stop() {
      if (roundMusic) {
        roundMusic.pause()
        roundMusic.currentTime = 0
      }
      for (const audio of cueElements.values()) audio.pause()
    },
  }
}
