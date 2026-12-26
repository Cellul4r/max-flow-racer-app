import { useEffect, useRef, useState } from 'react'
import type { PlayerLobbyResponse } from '@/api/generated/models'
import { AVATAR_METADATA } from '@/components/session/avatarMetadata'
import { PlayerAvatar } from '@/components/session/PlayerAvatar'
import { WaitingDots } from '@/components/session/WaitingDots'
import { cn } from '@/lib/utils'
import { AvatarPicker } from './AvatarPicker'
import { useMyAvatar } from './useMyAvatar'

/** Before round 1: my own Racer Pass card first, then everyone else in the lobby (FR-003, FR-033). */
export function WaitingRoom({ lobby }: { lobby: PlayerLobbyResponse }) {
  const { avatar, choose, error } = useMyAvatar(lobby.me)
  // The page already says "Waiting for the host…" above, so the heading doesn't repeat it.
  const hostAway = Boolean(lobby.closesAt)
  const others = lobby.players.filter(player => player.playerId !== lobby.me.playerId)
  const meta = AVATAR_METADATA[avatar]

  const [boopCount, setBoopCount] = useState(0)
  const [boopBubble, setBoopBubble] = useState<string | null>(null)
  const boopTimer = useRef<number | null>(null)

  useEffect(() => () => {
    if (boopTimer.current !== null) window.clearTimeout(boopTimer.current)
  }, [])

  const boop = () => {
    const next = boopCount + 1
    setBoopCount(next)
    setBoopBubble(meta.boops[(next - 1) % meta.boops.length])
    if (boopTimer.current !== null) window.clearTimeout(boopTimer.current)
    boopTimer.current = window.setTimeout(() => setBoopBubble(null), 1900)
  }

  return (
    <div className="mx-auto grid w-full max-w-3xl content-start gap-6 px-4 py-6 sm:gap-8 sm:px-6 sm:py-10">
      <h1 className="text-center text-2xl font-semibold tracking-tight break-words sm:text-3xl">
        {hostAway ? `You're in, ${lobby.me.nickname}!` : <>Waiting for the host to start<WaitingDots /></>}
      </h1>

      <section
        aria-label="You"
        className="relative flex flex-col items-center gap-4 rounded-2xl border-2 border-t-[6px] border-primary bg-card p-5 text-center shadow-[0_14px_34px_-16px_var(--shadow-dialog)] sm:flex-row sm:p-6 sm:text-left"
      >
        <div className="relative shrink-0 motion-safe:animate-lobby-idle">
          {boopBubble ? (
            <span
              key={boopCount}
              aria-live="polite"
              className="pointer-events-none absolute -top-10 left-1/2 z-20 -translate-x-1/2 rounded-full bg-foreground px-3 py-1 text-xs font-semibold whitespace-nowrap text-background shadow-md motion-safe:animate-boop-bubble sm:left-0 sm:translate-x-0"
            >
              {boopBubble}
            </span>
          ) : null}
          <button
            type="button"
            aria-label={`Boop ${meta.label}`}
            onClick={boop}
            className="cursor-pointer rounded-full bg-card text-foreground transition-transform outline-none active:scale-95 focus-visible:ring-3 focus-visible:ring-ring/50"
          >
            {/* A new avatar or boop pops in, so the reaction is seen cleanly. */}
            <PlayerAvatar
              key={`${avatar}-${boopCount}`}
              avatar={avatar}
              className={cn(
                'size-24 rounded-full ring-3 ring-primary/35 sm:size-20',
                boopCount > 0 ? 'motion-safe:animate-avatar-boop' : 'motion-safe:animate-tile-pop',
              )}
            />
          </button>
        </div>
        <div className="min-w-0 flex-1 space-y-1">
          <div className="flex flex-wrap items-center justify-center gap-2 sm:justify-start">
            <p className="text-2xl font-semibold break-words">{lobby.me.nickname}</p>
            <span className="inline-flex items-center rounded-full bg-accent px-2.5 py-0.5 text-xs font-semibold text-accent-foreground">
              {meta.label}
            </span>
          </div>
          <p className="text-sm text-muted-foreground">{meta.tagline}</p>
          <p className="text-xs font-medium text-muted-foreground">
            {hostAway ? 'Watch the big screen · Tap your mascot' : "You're in. Watch the big screen · Tap your mascot"}
          </p>
        </div>
        <AvatarPicker
          avatar={avatar}
          onChoose={choice => {
            setBoopBubble(null)
            void choose(choice)
          }}
          error={error}
        />
      </section>

      <section aria-labelledby="others-heading" className="grid gap-3">
        <h2 id="others-heading" className="flex items-center gap-2 text-lg font-semibold tabular-nums">
          {others.length > 0 ? (
            <svg aria-hidden viewBox="0 0 8 8" className="size-2 shrink-0 text-primary motion-safe:animate-pulse">
              <circle cx="4" cy="4" r="4" fill="currentColor" />
            </svg>
          ) : null}
          {others.length === 0 ? 'No one else yet' : `${others.length} other ${others.length === 1 ? 'player' : 'players'}`}
        </h2>
        {others.length === 0 ? (
          <p className="text-sm text-muted-foreground">Players show up here as they join.</p>
        ) : (
          <ul aria-label="Other players" className="grid grid-cols-2 gap-2 sm:grid-cols-3 sm:gap-3">
            {others.map(player => (
              <li
                key={player.playerId}
                className="flex min-w-0 items-center gap-2.5 rounded-xl border bg-card p-2 pr-3 shadow-[0_2px_8px_-4px_var(--shadow-soft)] motion-safe:animate-tile-pop"
              >
                <PlayerAvatar avatar={player.avatar} className="size-10 rounded-full ring-2 ring-border/70 dark:ring-stage-line/40" />
                <span className="min-w-0 flex-1">
                  <span className="block text-sm font-medium break-words sm:text-base">{player.nickname}</span>
                  <span className="block truncate text-xs text-muted-foreground">{AVATAR_METADATA[player.avatar].label}</span>
                </span>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  )
}
