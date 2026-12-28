import { useCallback, useEffect, useState } from 'react'
import { createLobbyMusicPlayer } from './lobbyMusic'

export type HostSound = {
  musicOn: boolean
  toggleMusic: () => void
  /** From 0 to 100. */
  musicVolume: number
  changeMusicVolume: (volume: number) => void
  sfxOn: boolean
  toggleSfx: () => void
  /** From 0 to 100. */
  sfxVolume: number
  changeSfxVolume: (volume: number) => void
  /** True when either Music or Sound effects is currently active. */
  anyOn: boolean
  muteAll: () => void
}

export type LobbyMusic = HostSound

const MUSIC_STORAGE_KEY = 'mfr-lobby-music'
const VOLUME_STORAGE_KEY = 'mfr-lobby-volume'
const SFX_STORAGE_KEY = 'mfr-sfx'
const SFX_VOLUME_STORAGE_KEY = 'mfr-sfx-volume'

/** Quiet background music: the tracks are mastered loud, and the host still has to be heard over them. */
const NORMAL_MUSIC_VOLUME = 35
const NORMAL_SFX_VOLUME = 65

/**
 * Shared sound preference and lobby music controller for the host's big screen. Keeps independent
 * Music (lobby + round loop) and Sound effects (countdown, round start/end, right/wrong answers,
 * podium drum roll & cheer) settings in localStorage.
 */
export function useLobbyMusic(inLobby: boolean): HostSound {
  const [player] = useState(() => createLobbyMusicPlayer(rememberedVolume(VOLUME_STORAGE_KEY, NORMAL_MUSIC_VOLUME)))
  const [musicPrefOn, setMusicPrefOn] = useState(() => rememberedOn(MUSIC_STORAGE_KEY))
  const [blocked, setBlocked] = useState(false)
  const [musicVolume, setMusicVolume] = useState(() => rememberedVolume(VOLUME_STORAGE_KEY, NORMAL_MUSIC_VOLUME))
  const [sfxOn, setSfxOn] = useState(() => rememberedOn(SFX_STORAGE_KEY))
  const [sfxVolume, setSfxVolume] = useState(() => rememberedVolume(SFX_VOLUME_STORAGE_KEY, NORMAL_SFX_VOLUME))

  const start = useCallback(() => {
    void player.start().then(result => {
      if (result === 'playing') {
        setBlocked(false)
        return
      }
      setBlocked(result === 'blocked')
      if (result !== 'blocked') setMusicPrefOn(false)
    })
  }, [player])

  useEffect(() => {
    if (!inLobby) return
    if (rememberedOn(MUSIC_STORAGE_KEY)) start()
    return () => player.stop()
  }, [inLobby, player, start])

  // Many browsers play no sound after a refresh until the page is clicked. Any click will do; on the
  // switch it starts the same track, so it doesn't matter which of the two comes first.
  useEffect(() => {
    if (!blocked || !inLobby) return
    const startAgain = () => {
      setBlocked(false)
      setMusicPrefOn(true)
      start()
    }
    document.addEventListener('click', startAgain, { once: true })
    return () => document.removeEventListener('click', startAgain)
  }, [blocked, inLobby, start])

  const musicOn = inLobby ? (musicPrefOn && !blocked) : musicPrefOn

  return {
    musicOn,
    toggleMusic: () => {
      const next = !musicOn
      setBlocked(false)
      setMusicPrefOn(next)
      remember(MUSIC_STORAGE_KEY, next ? 'on' : 'off')
      if (inLobby) {
        if (next) start()
        else player.stop()
      }
    },
    musicVolume,
    changeMusicVolume: next => {
      player.setVolume(next)
      setMusicVolume(next)
      remember(VOLUME_STORAGE_KEY, String(next))
    },
    sfxOn,
    toggleSfx: () => {
      const next = !sfxOn
      setSfxOn(next)
      remember(SFX_STORAGE_KEY, next ? 'on' : 'off')
    },
    sfxVolume,
    changeSfxVolume: next => {
      setSfxVolume(next)
      remember(SFX_VOLUME_STORAGE_KEY, String(next))
    },
    anyOn: musicOn || sfxOn,
    muteAll: () => {
      setBlocked(false)
      setMusicPrefOn(false)
      setSfxOn(false)
      remember(MUSIC_STORAGE_KEY, 'off')
      remember(SFX_STORAGE_KEY, 'off')
      if (inLobby) player.stop()
    },
  }
}

/**
 * Sound preference helper for standalone callers synced with the same localStorage keys.
 */
export function useSoundPreference(): HostSound {
  const [musicOn, setMusicOn] = useState(() => rememberedOn(MUSIC_STORAGE_KEY))
  const [musicVolume, setMusicVolume] = useState(() => rememberedVolume(VOLUME_STORAGE_KEY, NORMAL_MUSIC_VOLUME))
  const [sfxOn, setSfxOn] = useState(() => rememberedOn(SFX_STORAGE_KEY))
  const [sfxVolume, setSfxVolume] = useState(() => rememberedVolume(SFX_VOLUME_STORAGE_KEY, NORMAL_SFX_VOLUME))

  return {
    musicOn,
    toggleMusic: () => {
      const next = !musicOn
      setMusicOn(next)
      remember(MUSIC_STORAGE_KEY, next ? 'on' : 'off')
    },
    musicVolume,
    changeMusicVolume: next => {
      setMusicVolume(next)
      remember(VOLUME_STORAGE_KEY, String(next))
    },
    sfxOn,
    toggleSfx: () => {
      const next = !sfxOn
      setSfxOn(next)
      remember(SFX_STORAGE_KEY, next ? 'on' : 'off')
    },
    sfxVolume,
    changeSfxVolume: next => {
      setSfxVolume(next)
      remember(SFX_VOLUME_STORAGE_KEY, String(next))
    },
    anyOn: musicOn || sfxOn,
    muteAll: () => {
      setMusicOn(false)
      setSfxOn(false)
      remember(MUSIC_STORAGE_KEY, 'off')
      remember(SFX_STORAGE_KEY, 'off')
    },
  }
}

function rememberedOn(key: string): boolean {
  return remembered(key) === 'on'
}

function rememberedVolume(key: string, fallback: number): number {
  const stored = remembered(key)
  return /^\d{1,3}$/.test(stored) && Number(stored) <= 100 ? Number(stored) : fallback
}

function remembered(key: string): string {
  try {
    return localStorage.getItem(key) ?? ''
  } catch {
    return '' // Storage may be blocked.
  }
}

function remember(key: string, value: string) {
  try {
    localStorage.setItem(key, value)
  } catch {
    // Storage may be blocked; the change still counts, it just isn't remembered.
  }
}
