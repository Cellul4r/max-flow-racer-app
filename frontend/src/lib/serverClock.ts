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
