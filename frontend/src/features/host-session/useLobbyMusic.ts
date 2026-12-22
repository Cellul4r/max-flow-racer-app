import { useEffect, useRef, useState } from 'react'
import { createLobbyMusicPlayer, type LobbyMusicPlayer } from './lobbyMusic'

export type LobbyMusic = {
  on: boolean
  toggle: () => void
  /** From 0 to 100. */
  volume: number
  changeVolume: (volume: number) => void
}

const VOLUME_STORAGE_KEY = 'mfr-lobby-volume'

/** Quiet background music: the track is mastered loud, and the host still has to be heard over it. */
const NORMAL_VOLUME = 35

/** The host's lobby music: off until they turn it on, and only while the lobby is open. */
export function useLobbyMusic(inLobby: boolean): LobbyMusic {
  const playerRef = useRef<LobbyMusicPlayer | null>(null)
  const [on, setOn] = useState(false)
  const [volume, setVolume] = useState(rememberedVolume)

  useEffect(() => {
    if (!inLobby) playerRef.current?.stop()
  }, [inLobby])

  useEffect(() => () => playerRef.current?.stop(), [])

  return {
    on: inLobby && on,
    toggle: () => {
      playerRef.current ??= createLobbyMusicPlayer(volume)
      if (on) {
        playerRef.current.stop()
        setOn(false)
        return
      }
      setOn(true)
      void playerRef.current.start().then(playing => {
        if (!playing) setOn(false)
      })
    },
    volume,
    changeVolume: next => {
      playerRef.current?.setVolume(next)
      setVolume(next)
      try {
        localStorage.setItem(VOLUME_STORAGE_KEY, String(next))
      } catch {
        // Storage may be blocked; the volume still changes, it just isn't remembered.
      }
    },
  }
}

function rememberedVolume(): number {
  try {
    const stored = localStorage.getItem(VOLUME_STORAGE_KEY) ?? ''
    if (/^\d{1,3}$/.test(stored) && Number(stored) <= 100) return Number(stored)
  } catch {
    // Storage may be blocked.
  }
  return NORMAL_VOLUME
}
