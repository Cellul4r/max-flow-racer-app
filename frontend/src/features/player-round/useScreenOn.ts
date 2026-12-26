import { useEffect } from 'react'

/**
 * Keeps a phone's screen on while `on`, so that it doesn't go dark while the player thinks. The browser
 * lets go when the page is hidden, and may refuse, for example with a low battery. Then the screen goes
 * off as usual.
 */
export function useScreenOn(on: boolean) {
  useEffect(() => {
    if (!on) return
    let lock: WakeLockSentinel | undefined
    let over = false

    async function ask() {
      if (document.visibilityState !== 'visible') return
      try {
        lock = await navigator.wakeLock?.request('screen')
        if (over) await lock?.release()
      } catch {
        // Refused.
      }
    }

    void ask()
    document.addEventListener('visibilitychange', ask)
    return () => {
      over = true
      document.removeEventListener('visibilitychange', ask)
      void lock?.release()
    }
  }, [on])
}
