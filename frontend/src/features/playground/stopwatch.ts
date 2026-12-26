/**
 * The time a player has practised, in ms: what was counted `before`, and `since` when it runs now.
 * It keeps when it started and not how far it is, so a refresh or a sleeping phone can't make it wrong.
 */
export type Stopwatch = { before: number; since: number | null }

export const unused: Stopwatch = { before: 0, since: null }

export function elapsed({ before, since }: Stopwatch, now: number): number {
  return before + (since === null ? 0 : Math.max(0, now - since))
}

export function started(watch: Stopwatch, now: number): Stopwatch {
  return watch.since === null ? { ...watch, since: now } : watch
}

export function stopped(watch: Stopwatch, now: number): Stopwatch {
  return { before: elapsed(watch, now), since: null }
}

export function isUsed({ before, since }: Stopwatch): boolean {
  return since !== null || before > 0
}
