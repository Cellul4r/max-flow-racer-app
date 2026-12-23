import { useCallback, useEffect, useState } from 'react'
import { createLobbyMusicPlayer } from './lobbyMusic'

export type LobbyMusic = {
  on: boolean
  toggle: () => void
  /** From 0 to 100. */
  volume: number
  changeVolume: (volume: number) => void
}

const MUSIC_STORAGE_KEY = 'mfr-lobby-music'
const VOLUME_STORAGE_KEY = 'mfr-lobby-volume'

/** Quiet background music: the track is mastered loud, and the host still has to be heard over it. */
const NORMAL_VOLUME = 35

/**
 * The host's lobby music, only while the lobby is open. It is off until they turn it on, and this
 * browser remembers their choice and volume, so a refresh doesn't end it.
 */
export function useLobbyMusic(inLobby: boolean): LobbyMusic {
  const [player] = useState(() => createLobbyMusicPlayer(rememberedVolume()))
  const [on, setOn] = useState(rememberedOn)
  const [blocked, setBlocked] = useState(false)
  const [volume, setVolume] = useState(rememberedVolume)

  const start = useCallback(() => {
    void player.start().then(result => {
      if (result === 'playing') return
      setOn(false)
      setBlocked(result === 'blocked')
    })
  }, [player])

  useEffect(() => {
    if (!inLobby) return
    if (rememberedOn()) start()
    return () => player.stop()
  }, [inLobby, player, start])

  // Many browsers play no sound after a refresh until the page is clicked. Any click will do; on the
  // music button it starts the same track, so it doesn't matter which of the two comes first.
  useEffect(() => {
    if (!blocked || !inLobby) return
    const startAgain = () => {
      setBlocked(false)
      setOn(true)
      start()
    }
    document.addEventListener('click', startAgain, { once: true })
    return () => document.removeEventListener('click', startAgain)
  }, [blocked, inLobby, start])

  return {
    on: inLobby && on,
    toggle: () => {
      setOn(!on)
      remember(MUSIC_STORAGE_KEY, on ? 'off' : 'on')
      if (on) player.stop()
      else start()
    },
    volume,
    changeVolume: next => {
      player.setVolume(next)
      setVolume(next)
      remember(VOLUME_STORAGE_KEY, String(next))
    },
  }
}

function rememberedOn(): boolean {
  return remembered(MUSIC_STORAGE_KEY) === 'on'
}

function rememberedVolume(): number {
  const stored = remembered(VOLUME_STORAGE_KEY)
  return /^\d{1,3}$/.test(stored) && Number(stored) <= 100 ? Number(stored) : NORMAL_VOLUME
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
