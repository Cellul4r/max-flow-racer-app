import type { GameSessionResponse } from '@/api/generated/models'
import { difficultyLabel, modeLabel } from '@/features/host-games/format'

export const LOBBY_CAPACITY = 25

/** 2 minutes of grace plus 5 of suspension (FR-109), as in the backend's HostAbsence. */
export const HOST_AWAY_LIMIT_MINUTES = 7

/** Inserts a visual reading gap in a 6-digit PIN: `'042719'` → `'042 719'`. */
export function formatJoinCode(code: string): string {
  const digits = code.replace(/\s+/g, '')
  return /^\d{6}$/.test(digits) ? `${digits.slice(0, 3)} ${digits.slice(3)}` : code
}

/** Displays the host join address shown on the classroom projector. */
export function joinAddressDisplay(): string {
  const configured = import.meta.env.VITE_PUBLIC_JOIN_URL
  const raw = configured || (typeof window !== 'undefined' ? window.location.host : 'localhost')
  return raw.replace(/^https?:\/\//, '').replace(/\/$/, '')
}

/** Concise one-line session summary shown in the projector header (never includes graphs or answers). */
export function sessionMetaSummary(session: Pick<GameSessionResponse, 'rounds' | 'mode' | 'difficulty'>): string {
  const count = session.rounds.length
  const rounds = count === 1 ? '1 round' : `${count} rounds`
  return `${rounds} · ${modeLabel[session.mode]} · ${difficultyLabel[session.difficulty]}`
}

/** Computes `serverTime - clientNow` in ms to align countdowns and timers with the backend clock. */
export function computeClockOffsetMs(serverTimeIso: string, nowMs = Date.now()): number {
  const serverMs = Date.parse(serverTimeIso)
  return Number.isNaN(serverMs) ? 0 : serverMs - nowMs
}

/** Whole seconds remaining until `targetIso`, adjusted by `clockOffsetMs`, never below 0. */
export function remainingSeconds(targetIso: string | undefined, clockOffsetMs: number, nowMs = Date.now()): number {
  if (!targetIso) return 0
  const targetMs = Date.parse(targetIso)
  if (Number.isNaN(targetMs)) return 0
  const serverNowMs = nowMs + clockOffsetMs
  return Math.max(0, Math.ceil((targetMs - serverNowMs) / 1000))
}

/** Formats seconds as `m:ss` (e.g. `125` → `'2:05'`). */
export function formatTimer(totalSeconds: number): string {
  const safe = Math.max(0, Math.floor(totalSeconds))
  const minutes = Math.floor(safe / 60)
  const seconds = safe % 60
  return `${minutes}:${String(seconds).padStart(2, '0')}`
}
