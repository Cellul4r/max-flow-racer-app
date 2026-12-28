import { useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { RotateCw, TriangleAlert } from 'lucide-react'
import { ApiError } from '@/api/http'
import { ConnectionBanner } from '@/components/session/ConnectionBanner'
import { useConnectionNews } from '@/components/session/useConnectionNews'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { useHostSessionAuth } from '@/features/auth/session/useHostSessionAuth'
import { LoginExpiryNotice } from '@/features/auth/session/LoginExpiryNotice'
import { EndGameDialog } from './closing/EndGameDialog'
import { ExitGameDialog } from './closing/ExitGameDialog'
import { sessionMetaSummary } from './format'
import { HostClosingNotice } from './closing/HostClosingNotice'
import { HostLobbyView } from './lobby/HostLobbyView'
import { HostRoundStatusView } from './HostRoundStatusView'
import { IdleClosingNotice } from './closing/IdleClosingNotice'
import { ProjectorHeader } from './ProjectorHeader'
import { useHostSessionLive, type LiveClientFactory } from './useHostSessionLive'
import { useLobbyMusic } from './sound/useLobbyMusic'

/**
 * /host/sessions/:sessionId: Kahoot-style projector host screen (outside HostLayout).
 * Shows the live lobby while waiting for players, then each round's countdown over its network, its
 * live board, and how it changed the ranking.
 */
export default function HostSessionPage({ connectLive }: { connectLive?: LiveClientFactory }) {
  const auth = useHostSessionAuth()
  const navigate = useNavigate()
  const { sessionId: rawId } = useParams()
  const sessionId = rawId && /^\d+$/.test(rawId) ? Number(rawId) : null
  const isValidId = sessionId !== null && sessionId > 0

  const { sessionQuery, playersQuery, connection, clockOffsetMs } = useHostSessionLive(
    isValidId ? sessionId : 0,
    isValidId,
    connectLive,
    {
      onAuthLost: () => {
        void auth?.requestReauth()
      },
      reconnectKey: auth?.liveReconnectKey ?? 0,
    },
  )

  const connectionNews = useConnectionNews(connection)
  const [question, setQuestion] = useState<'exit' | 'endGame' | null>(null)
  const questionTriggerRef = useRef<HTMLElement | null>(null)
  const endedHeadingRef = useRef<HTMLHeadingElement | null>(null)

  const session = sessionQuery.data
  const firstRound = session?.rounds.find(round => round.roundNumber === 1)
  const inLobby = session?.state === 'LOBBY'
  const notFound = !isValidId || (sessionQuery.error instanceof ApiError && sessionQuery.error.status === 404)

  const music = useLobbyMusic(inLobby)

  const unfinished = session !== undefined && session.state !== 'FINISHED'
  const onStage = session !== undefined && session.state !== 'LOBBY'
  const showStageSound = session !== undefined && (
    unfinished
    || (
      session.state === 'FINISHED'
      && session.endReason !== 'HOST_LEFT'
      && session.endReason !== 'OPEN_TOO_LONG'
      && session.rounds.some(round => round.state === 'ENDED')
    )
  )
  const ask = (next: 'exit' | 'endGame', trigger: HTMLElement | null) => {
    questionTriggerRef.current = trigger
    setQuestion(next)
  }
  const questionClosed = () => {
    setQuestion(null)
    // Once the game has ended, the button that opened the question is gone.
    const next = endedHeadingRef.current ?? questionTriggerRef.current
    next?.focus()
  }

  return (
    <div className="flex min-h-dvh flex-col bg-background">
      <title>{session ? `${session.title} · Host lobby · MaxFlow Racer` : 'Host lobby · MaxFlow Racer'}</title>
      <ProjectorHeader
        title={session?.title}
        meta={session ? sessionMetaSummary(session) : undefined}
        music={showStageSound ? music : undefined}
        onStage={onStage}
        onEndGame={unfinished ? trigger => ask('endGame', trigger) : undefined}
        onExit={unfinished ? trigger => ask('exit', trigger) : undefined}
      />
      <LoginExpiryNotice />
      {unfinished ? (
        <ConnectionBanner connection={connection} news={connectionNews}>
          {connection.state === 'reconnecting' ? (
            <HostClosingNotice session={session} clockOffsetMs={clockOffsetMs} lostAt={connection.lostAt} />
          ) : null}
        </ConnectionBanner>
      ) : null}
      {session && connection.state === 'connected' ? (
        <IdleClosingNotice session={session} clockOffsetMs={clockOffsetMs} />
      ) : null}

      {notFound ? (
        <main className="mx-auto flex flex-1 flex-col items-center justify-center gap-4 px-6 py-16 text-center">
          <h1 className="text-2xl font-semibold text-foreground">This game session wasn&apos;t found.</h1>
          <Button asChild variant="outline" className="h-11 px-5">
            <Link to="/host/games">Back to My games</Link>
          </Button>
        </main>
      ) : sessionQuery.isPending || playersQuery.isPending ? (
        <LobbySkeleton />
      ) : !session || !playersQuery.data ? (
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
      ) : session.state === 'LOBBY' && firstRound ? (
        <HostLobbyView session={session} players={playersQuery.data} firstRound={firstRound} />
      ) : (
        <HostRoundStatusView
          key={session.id}
          session={session}
          players={playersQuery.data}
          clockOffsetMs={clockOffsetMs}
          mayMoveOn={question === null && connection.state === 'connected'}
          endedHeadingRef={endedHeadingRef}
          sound={music}
        />
      )}

      {question === 'exit' && session ? (
        <ExitGameDialog session={session} onStay={questionClosed} onExit={() => navigate('/host/games')} />
      ) : null}
      {question === 'endGame' && session ? <EndGameDialog session={session} onClosed={questionClosed} /> : null}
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
