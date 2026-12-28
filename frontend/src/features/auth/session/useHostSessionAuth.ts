import { createContext, useContext } from 'react'
import type { LoginResponse } from '@/api/generated/models'

export type HostSessionAuthContextValue = {
  account: LoginResponse
  /** Prompts the host to re-login in place and resolves to `true` once a fresh session is active. */
  requestReauth: () => Promise<boolean>
  /** Incremented after every successful re-login so live STOMP clients reconnect cleanly. */
  liveReconnectKey: number
}

export const HostSessionAuthContext = createContext<HostSessionAuthContextValue | null>(null)

/**
 * Returns the active host auth coordinator when rendered inside `RequireHostAuth`, or `null` when
 * a page/component is rendered standalone (such as isolated unit tests).
 */
export function useHostSessionAuth(): HostSessionAuthContextValue | null {
  return useContext(HostSessionAuthContext)
}
