export type LobbyMusicPlayer = {
  /** Starts the upbeat chiptune lobby groove. Returns `false` if Web Audio is unavailable. */
  start: () => boolean
  /** Smoothly stops the music and releases timers/nodes. */
  stop: () => void
  /** Whether the player is currently running. */
  isPlaying: () => boolean
}

const BPM = 124
const STEP_MS = (60_000 / BPM) / 2 // Eighth notes

// Funky C-major pentatonic / upbeat game-show loop (frequencies in Hz, 0 = rest).
const BASS_LINE = [
  130.81, 0, 130.81, 146.83, 164.81, 0, 164.81, 196.0,
  174.61, 0, 174.61, 164.81, 196.0, 0, 146.83, 0,
]

const LEAD_LINE = [
  523.25, 0, 659.25, 783.99, 0, 659.25, 587.33, 523.25,
  698.46, 0, 659.25, 587.33, 523.25, 659.25, 783.99, 1046.5,
]

// Funny "max-flow turbo" ascending arpeggio fill played every 4th bar.
const TURBO_FILL = [
  523.25, 587.33, 659.25, 783.99, 880.0, 1046.5, 1174.66, 1318.51,
  1046.5, 0, 783.99, 0, 659.25, 783.99, 1046.5, 0,
]

type AudioContextCtor = new () => AudioContext

function getAudioContextCtor(): AudioContextCtor | null {
  if (typeof window === 'undefined') return null
  const win = window as Window & { AudioContext?: AudioContextCtor; webkitAudioContext?: AudioContextCtor }
  return win.AudioContext ?? win.webkitAudioContext ?? null
}

/**
 * Lightweight procedural Web Audio lobby groove — zero external MP3 assets needed.
 * Starts muted by default and gracefully becomes a no-op where AudioContext is unavailable.
 */
export function createLobbyMusicPlayer(): LobbyMusicPlayer {
  let ctx: AudioContext | null = null
  let master: GainNode | null = null
  let timer: number | null = null
  let step = 0
  let playing = false

  const playNote = (
    frequency: number,
    type: OscillatorType,
    volume: number,
    durationSec: number,
  ) => {
    if (!ctx || !master || frequency <= 0) return
    const now = ctx.currentTime
    const osc = ctx.createOscillator()
    const gain = ctx.createGain()
    osc.type = type
    osc.frequency.setValueAtTime(frequency, now)
    gain.gain.setValueAtTime(0.0001, now)
    gain.gain.exponentialRampToValueAtTime(volume, now + 0.015)
    gain.gain.exponentialRampToValueAtTime(0.0001, now + durationSec)
    osc.connect(gain)
    gain.connect(master)
    osc.start(now)
    osc.stop(now + durationSec + 0.02)
  }

  const tick = () => {
    const bar = Math.floor(step / 16)
    const index = step % 16
    const bassFreq = BASS_LINE[index]
    const leadFreq = bar % 4 === 3 ? TURBO_FILL[index] : LEAD_LINE[index]
    playNote(bassFreq, 'triangle', 0.35, 0.2)
    playNote(leadFreq, 'square', 0.09, index % 4 === 0 ? 0.19 : 0.12)
    step += 1
  }

  const stop = () => {
    playing = false
    if (timer !== null) {
      window.clearInterval(timer)
      timer = null
    }
    if (ctx && master) {
      try {
        master.gain.setTargetAtTime(0.0001, ctx.currentTime, 0.04)
      } catch {
        // Ignore errors if the browser already closed the audio context.
      }
      const closing = ctx
      ctx = null
      master = null
      void closing.close().catch(() => undefined)
    }
  }

  const start = (): boolean => {
    if (playing) return true
    const Ctor = getAudioContextCtor()
    if (!Ctor) return false
    try {
      ctx = new Ctor()
      master = ctx.createGain()
      master.gain.setValueAtTime(0.14, ctx.currentTime)
      master.connect(ctx.destination)
      if (ctx.state === 'suspended') void ctx.resume().catch(() => undefined)
      playing = true
      step = 0
      tick()
      timer = window.setInterval(tick, STEP_MS)
      return true
    } catch {
      stop()
      return false
    }
  }

  return {
    start,
    stop,
    isPlaying: () => playing,
  }
}
