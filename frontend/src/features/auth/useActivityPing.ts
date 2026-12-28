import { useEffect, useRef } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { getGetMyAccountQueryKey, getMyAccount } from '@/api/generated/accounts/accounts'
import { isUnauthenticatedError } from './useCurrentAccount'

export const ACTIVITY_PING_INTERVAL_MS = 5 * 60 * 1000

/**
 * Slides the host's 30-minute idle timeout forward only while the host is actively using the page
 * (throttled to at most one `GET /api/accounts/me` per 5 minutes). Never polls on a background timer.
 */
export function useActivityPing({
  enabled,
  lastFreshAtMs,
  onUnauthorized,
}: {
  enabled: boolean
  lastFreshAtMs: number
  onUnauthorized: () => void
}) {
  const queryClient = useQueryClient()
  const lastPingAtRef = useRef(lastFreshAtMs)
  const inFlightRef = useRef(false)
  const onUnauthorizedRef = useRef(onUnauthorized)

  useEffect(() => {
    onUnauthorizedRef.current = onUnauthorized
  }, [onUnauthorized])

  useEffect(() => {
    if (lastFreshAtMs > lastPingAtRef.current) {
      lastPingAtRef.current = lastFreshAtMs
    }
  }, [lastFreshAtMs])

  useEffect(() => {
    if (!enabled) return

    function handleActivity() {
      const now = Date.now()
      if (inFlightRef.current || now - lastPingAtRef.current < ACTIVITY_PING_INTERVAL_MS) {
        return
      }

      lastPingAtRef.current = now
      inFlightRef.current = true
      void getMyAccount()
        .then(fresh => {
          queryClient.setQueryData(getGetMyAccountQueryKey(), fresh)
        })
        .catch(error => {
          if (isUnauthenticatedError(error)) {
            onUnauthorizedRef.current()
          }
        })
        .finally(() => {
          inFlightRef.current = false
        })
    }

    window.addEventListener('pointerdown', handleActivity, { passive: true })
    window.addEventListener('keydown', handleActivity, { passive: true })
    window.addEventListener('input', handleActivity, { passive: true })

    return () => {
      window.removeEventListener('pointerdown', handleActivity)
      window.removeEventListener('keydown', handleActivity)
      window.removeEventListener('input', handleActivity)
    }
  }, [enabled, queryClient])
}
