import type { PlayerLobbyResponse } from '@/api/generated/models'
import { PlayerAvatar } from '@/components/session/PlayerAvatar'
import { WaitingDots } from '@/components/session/WaitingDots'
import { AvatarPicker } from './AvatarPicker'
import { useMyAvatar } from './useMyAvatar'

/** Before round 1: my own card first, then everyone else in the lobby (FR-003, FR-033). */
export function WaitingRoom({ lobby }: { lobby: PlayerLobbyResponse }) {
  const { avatar, choose, error } = useMyAvatar(lobby.me)
  // The page already says "Waiting for the host…" above, so the heading doesn't repeat it.
  const hostAway = Boolean(lobby.closesAt)
  const others = lobby.players.filter(player => player.playerId !== lobby.me.playerId)

  return (
    <div className="mx-auto grid w-full max-w-3xl content-start gap-6 px-4 py-6 sm:gap-8 sm:px-6 sm:py-10">
      <h1 className="text-center text-2xl font-semibold tracking-tight break-words sm:text-3xl">
        {hostAway ? `You're in, ${lobby.me.nickname}!` : <>Waiting for the host to start<WaitingDots /></>}
      </h1>

      <section
        aria-label="You"
        className="flex flex-col items-center gap-4 rounded-2xl border-2 border-primary bg-accent p-5 text-center sm:flex-row sm:p-6 sm:text-left"
      >
        <div className="motion-safe:animate-lobby-idle">
          {/* A new avatar pops in, so the change is seen behind the sheet too. */}
          <PlayerAvatar key={avatar} avatar={avatar} className="size-24 rounded-2xl motion-safe:animate-tile-pop sm:size-20" />
        </div>
        <div className="min-w-0 flex-1">
          <p className="text-2xl font-semibold break-words">{lobby.me.nickname}</p>
          <p className="text-sm text-muted-foreground">{hostAway ? 'Watch the big screen.' : "You're in. Watch the big screen."}</p>
        </div>
        <AvatarPicker avatar={avatar} onChoose={choice => void choose(choice)} error={error} />
      </section>

      <section aria-labelledby="others-heading" className="grid gap-3">
        <h2 id="others-heading" className="text-lg font-semibold tabular-nums">
          {others.length === 0 ? 'No one else yet' : `${others.length} other ${others.length === 1 ? 'player' : 'players'}`}
        </h2>
        {others.length === 0 ? (
          <p className="text-sm text-muted-foreground">Players show up here as they join.</p>
        ) : (
          <ul aria-label="Other players" className="grid grid-cols-2 gap-2 sm:grid-cols-3 sm:gap-3">
            {others.map(player => (
              <li
                key={player.playerId}
                className="flex min-w-0 items-center gap-2.5 rounded-xl border bg-card p-2 pr-3 motion-safe:animate-tile-pop"
              >
                <PlayerAvatar avatar={player.avatar} className="size-10" />
                <span className="min-w-0 text-sm font-medium break-words sm:text-base">{player.nickname}</span>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  )
}
