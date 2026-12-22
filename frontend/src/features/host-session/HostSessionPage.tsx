import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { RotateCw, TriangleAlert } from 'lucide-react'
import { ApiError } from '@/api/http'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { ExitGameDialog } from './ExitGameDialog'
import { sessionMetaSummary } from './format'
import { HostLobbyView } from './HostLobbyView'
import { HostRoundStatusView } from './HostRoundStatusView'
import { createLobbyMusicPlayer, type LobbyMusicPlayer } from './lobbyMusic'
import { ProjectorHeader } from './ProjectorHeader'
import { useHostSessionLive, type LiveClientFactory } from './useHostSessionLive'

/**
 * /host/sessions/:sessionId: Kahoot-style projector host screen (outside HostLayout).
 * Shows the live lobby while waiting for players, and a transitional countdown/timer view
 * once rounds begin (WEB-7 replaces the active-round view with the live scoreboard).
 */
export default function HostSessionPage({ connectLive }: { connectLive?: LiveClientFactory }) {
  const navigate = useNavigate()
  const { sessionId: rawId } = useParams()
  const sessionId = rawId && /^\d+$/.test(rawId) ? Number(rawId) : null
  const isValidId = sessionId !== null && sessionId > 0

  const { sessionQuery, playersQuery, liveStatus, clockOffsetMs } = useHostSessionLive(
    isValidId ? sessionId : 0,
    isValidId,
    connectLive,
  )

  const musicRef = useRef<LobbyMusicPlayer | null>(null)
  const [musicOn, setMusicOn] = useState(false)
  const [exiting, setExiting] = useState(false)
  const exitTriggerRef = useRef<HTMLElement | null>(null)

  const session = sessionQuery.data
  const inLobby = session?.state === 'LOBBY'
  const notFound = !isValidId || (sessionQuery.error instanceof ApiError && sessionQuery.error.status === 404)

  // Stop lobby music cleanly when leaving the lobby or unmounting the page.
  useEffect(() => {
    if (!inLobby && musicRef.current?.isPlaying()) {
      musicRef.current.stop()
    }
  }, [inLobby])

  useEffect(() => {
    return () => {
      musicRef.current?.stop()
    }
  }, [])

  const toggleMusic = () => {
    if (!musicRef.current) musicRef.current = createLobbyMusicPlayer()
    if (musicOn) {
      musicRef.current.stop()
      setMusicOn(false)
    } else {
      musicRef.current.start()
      setMusicOn(true)
    }
  }

  return (
    <div className="flex min-h-dvh flex-col bg-background">
      <title>{session ? `${session.title} · Host lobby · MaxFlow Racer` : 'Host lobby · MaxFlow Racer'}</title>
      <ProjectorHeader
        title={session?.title}
        meta={session ? sessionMetaSummary(session) : undefined}
        musicOn={inLobby && musicOn}
        onToggleMusic={inLobby ? toggleMusic : undefined}
        onExit={session && session.state !== 'FINISHED' ? trigger => {
          exitTriggerRef.current = trigger
          setExiting(true)
        } : undefined}
      />

      {notFound ? (
        <main className="mx-auto flex flex-1 flex-col items-center justify-center gap-4 px-6 py-16 text-center">
          <h1 className="text-2xl font-semibold text-foreground">This game session wasn&apos;t found.</h1>
          <Button asChild variant="outline" className="h-11 px-5">
            <Link to="/host/games">Back to My games</Link>
          </Button>
        </main>
      ) : sessionQuery.isPending || playersQuery.isPending ? (
        <LobbySkeleton />
      ) : sessionQuery.isError || playersQuery.isError || !session ? (
        <main className="mx-auto flex w-full max-w-xl flex-1 flex-col items-center justify-center px-6 py-16">
          <div role="alert" className="flex w-full flex-wrap items-center gap-3 rounded-lg border border-(--destructive-border) bg-(--destructive-surface) p-4 text-destructive">
            <TriangleAlert aria-hidden className="size-5 shrink-0" />
            <p className="flex-1">This lobby couldn&apos;t be loaded.</p>
            <Button
              type="button"
              variant="outline"
              className="h-11 px-4"
              onClick={() => {
                void sessionQuery.refetch()
                void playersQuery.refetch()
              }}
            >
              <RotateCw aria-hidden />
              Try again
            </Button>
          </div>
        </main>
      ) : session.state === 'LOBBY' ? (
        <HostLobbyView
          session={session}
          players={playersQuery.data ?? []}
          liveStatus={liveStatus}
        />
      ) : (
        <HostRoundStatusView
          session={session}
          clockOffsetMs={clockOffsetMs}
        />
      )}

      {exiting && session ? (
        <ExitGameDialog
          session={session}
          onStay={() => {
            setExiting(false)
            exitTriggerRef.current?.focus()
          }}
          onExit={() => navigate('/host/games')}
        />
      ) : null}
    </div>
  )
}

export function LobbySkeleton() {
  return (
    <main aria-busy="true" className="mx-auto flex w-full max-w-[1440px] flex-1 flex-col gap-6 px-4 py-6 sm:px-6 sm:py-8">
      <p role="status" className="sr-only">Loading lobby…</p>
      <Skeleton className="h-36 w-full rounded-2xl" />
      <Skeleton className="h-8 w-52 rounded-lg" />
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-4 xl:grid-cols-5">
        {[0, 1, 2, 3, 4].map(index => <Skeleton key={index} className="h-16 w-full rounded-xl" />)}
      </div>
    </main>
  )
}
