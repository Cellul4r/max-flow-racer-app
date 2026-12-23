import type { GameSessionResponse } from '@/api/generated/models'
import { difficultyLabel, modeLabel } from '@/features/host-games/format'

export const LOBBY_CAPACITY = 25

/** 2 minutes of grace plus 5 of suspension (FR-109), as in the backend's HostAbsence. */
export const HOST_AWAY_LIMIT_MINUTES = 7

/** A game in which no round has started for this long closes, as in the backend's GameSession.IDLE_LIMIT. */
export const IDLE_LIMIT_HOURS = 8

/** Inserts a visual reading gap in a 6-digit PIN: `'042719'` → `'042 719'`. */
export function formatJoinCode(code: string): string {
  const digits = code.replace(/\s+/g, '')
  return /^\d{6}$/.test(digits) ? `${digits.slice(0, 3)} ${digits.slice(3)}` : code
}

type PageAddress = Pick<Location, 'protocol' | 'host'>

/** The full address of the join page: VITE_PUBLIC_JOIN_URL when set, otherwise this site's own. */
function joinUrl(configured: string | undefined, page: PageAddress): string {
  const base = configured || `${page.protocol}//${page.host}`
  const withProtocol = /^https?:\/\//.test(base) ? base : `https://${base}`
  return `${withProtocol.replace(/\/$/, '').replace(/\/join$/, '')}/join`
}

/** The address players type, without the protocol. */
export function joinAddressDisplay(
  configured: string | undefined = import.meta.env.VITE_PUBLIC_JOIN_URL,
  page: PageAddress = window.location,
): string {
  return joinUrl(configured, page).replace(/^https?:\/\//, '')
}

/** What the QR code opens: the join page with the PIN filled in. */
export function joinLink(
  pin: string,
  configured: string | undefined = import.meta.env.VITE_PUBLIC_JOIN_URL,
  page: PageAddress = window.location,
): string {
  return `${joinUrl(configured, page)}?pin=${pin}`
}

/** Concise one-line session summary shown in the projector header (never includes graphs or answers). */
export function sessionMetaSummary(session: Pick<GameSessionResponse, 'rounds' | 'mode' | 'difficulty'>): string {
  const count = session.rounds.length
  const rounds = count === 1 ? '1 round' : `${count} rounds`
  return `${rounds} · ${modeLabel[session.mode]} · ${difficultyLabel[session.difficulty]}`
}
