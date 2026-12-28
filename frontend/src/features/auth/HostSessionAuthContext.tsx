import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { getGetMyAccountQueryKey } from '@/api/generated/accounts/accounts'
import type { LoginResponse } from '@/api/generated/models'
import { registerHostUnauthorizedHandler } from '@/api/http'
import { ReauthDialog } from './ReauthDialog'
import { useActivityPing } from './useActivityPing'
import { HostSessionAuthContext, type HostSessionAuthContextValue } from './useHostSessionAuth'

/**
 * Coordinates in-place host session recovery (`WEB-12b`) and 5-minute activity pings (`WEB-12c`)
 * for all authenticated `/host/*` routes without clearing unsaved editor or session state.
 */
export function HostSessionAuthProvider({
  account,
  dataUpdatedAt,
  onLeave,
  children,
}: {
  account: LoginResponse
  dataUpdatedAt: number
  onLeave?: () => void
  children: ReactNode
}) {
  const queryClient = useQueryClient()
  const [reauthOpen, setReauthOpen] = useState(false)
  const [liveReconnectKey, setLiveReconnectKey] = useState(0)
  const pendingPromiseRef = useRef<Promise<boolean> | null>(null)
  const pendingResolveRef = useRef<((recovered: boolean) => void) | null>(null)

  const settlePending = useCallback((recovered: boolean) => {
    const resolve = pendingResolveRef.current
    pendingPromiseRef.current = null
    pendingResolveRef.current = null
    setReauthOpen(false)
    resolve?.(recovered)
  }, [])

  const requestReauth = useCallback(() => {
    if (pendingPromiseRef.current) {
      return pendingPromiseRef.current
    }
    const promise = new Promise<boolean>(resolve => {
      pendingResolveRef.current = resolve
    })
    pendingPromiseRef.current = promise
    setReauthOpen(true)
    return promise
  }, [])

  const handleSuccess = useCallback(() => {
    settlePending(true)
    setLiveReconnectKey(current => current + 1)
  }, [settlePending])

  const handleCancel = useCallback(() => {
    settlePending(false)
  }, [settlePending])

  const handleLeave = useCallback(() => {
    settlePending(false)
    queryClient.clear()
    queryClient.setQueryData(getGetMyAccountQueryKey(), null)
    onLeave?.()
  }, [onLeave, queryClient, settlePending])

  useEffect(() => {
    return registerHostUnauthorizedHandler(requestReauth)
  }, [requestReauth])

  useEffect(() => {
    return () => {
      const resolve = pendingResolveRef.current
      pendingPromiseRef.current = null
      pendingResolveRef.current = null
      resolve?.(false)
    }
  }, [])

  useActivityPing({
    enabled: !reauthOpen,
    lastFreshAtMs: dataUpdatedAt,
    onUnauthorized: () => {
      void requestReauth()
    },
  })

  const value = useMemo<HostSessionAuthContextValue>(
    () => ({ account, requestReauth, liveReconnectKey }),
    [account, liveReconnectKey, requestReauth],
  )

  return (
    <HostSessionAuthContext.Provider value={value}>
      {children}
      <ReauthDialog
        open={reauthOpen}
        account={account}
        onSuccess={handleSuccess}
        onCancel={handleCancel}
        onLeave={handleLeave}
      />
    </HostSessionAuthContext.Provider>
  )
}
