import { WifiOff, X } from 'lucide-react'
import type { HostLobbyPlayerResponse } from '@/api/generated/models'
import { AVATAR_METADATA } from '@/components/session/avatarMetadata'
import { PlayerAvatar } from '@/components/session/PlayerAvatar'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'

/** One player tile on the projector lobby grid. Never truncates nicknames (up to 15 chars). */
export function PlayerTile({
  player,
  onRemove,
}: {
  player: HostLobbyPlayerResponse
  onRemove: () => void
}) {
  const disconnected = !player.connected

  return (
    <li
      className={cn(
        'group relative flex min-h-16 items-center gap-3 rounded-xl border px-3.5 py-2.5 pr-12 transition-colors motion-safe:animate-tile-pop',
        disconnected
          ? 'border-dashed border-input bg-muted text-foreground'
          : 'border-border bg-card text-foreground shadow-[0_2px_10px_-4px_var(--shadow-soft)] hover:border-primary/40',
      )}
    >
      {/* Connected players bob gently, each in their own time; the wiggle on hover is separate. */}
      <div
        className={cn('shrink-0', !disconnected && 'motion-safe:animate-lobby-idle')}
        style={{ animationDelay: `${(player.playerId % 7) * -430}ms` }}
      >
        <PlayerAvatar
          avatar={player.avatar}
          className="size-11 rounded-full ring-2 ring-border/70 dark:ring-stage-line/40 motion-safe:group-hover:animate-avatar-wiggle"
        />
      </div>
      <div className="min-w-0 flex-1">
        <p className="text-base font-semibold leading-snug break-words sm:text-lg">{player.nickname}</p>
        {disconnected ? (
          <p className="mt-0.5 flex items-center gap-1 text-xs font-medium text-muted-foreground">
            <WifiOff aria-hidden className="size-3.5 shrink-0" />
            Disconnected
          </p>
        ) : (
          <p className="mt-0.5 truncate text-xs text-muted-foreground">{AVATAR_METADATA[player.avatar].label}</p>
        )}
      </div>
      <Button
        type="button"
        variant="ghost"
        size="icon"
        aria-label={`Remove ${player.nickname}`}
        onClick={onRemove}
        className="absolute right-1.5 top-1/2 size-11 -translate-y-1/2 text-muted-foreground hover:bg-(--destructive-surface) hover:text-destructive sm:opacity-0 sm:group-hover:opacity-100 sm:group-focus-within:opacity-100 focus-visible:opacity-100"
      >
        <X aria-hidden className="size-4" />
      </Button>
    </li>
  )
}
