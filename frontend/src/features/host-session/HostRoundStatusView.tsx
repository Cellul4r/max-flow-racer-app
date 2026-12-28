import { useEffect, useMemo, useRef, useState, type MouseEvent, type RefObject } from 'react'
import { useGetScoreboard } from '@/api/generated/live-sessions/live-sessions'
import type { GameSessionResponse, HostLobbyPlayerResponse, ScoreboardResponse } from '@/api/generated/models'
import { roundPhase, roundSecondsLeft } from '@/lib/serverClock'
import { useNow } from '@/lib/useNow'
import { EndRoundDialog } from './round/EndRoundDialog'
import { LastRoundSummary } from './between-rounds/LastRoundSummary'
import { LiveRound } from './round/LiveRound'
import { PodiumView } from './podium/PodiumView'
import { createRoundAudioPlayer } from './sound/roundAudio'
import { RoundCountdown } from './round/RoundCountdown'
import { RoundSummary } from './between-rounds/RoundSummary'
import type { LobbyMusic } from './sound/useLobbyMusic'
import { hasSeenPodium } from './podium/usePodiumReveal'

/**
 * The host's big screen once round 1 starts: the countdown over the round's network, the live round,
 * how a round changed the ranking, the last-round summary, and the final podium (WEB-11b/d/f).
 */
export function HostRoundStatusView({
  session,
  players,
  clockOffsetMs,
  mayMoveOn,
  endedHeadingRef,
  sound,
}: {
  session: GameSessionResponse
  players: HostLobbyPlayerResponse[]
  clockOffsetMs: number
  /** Whether the next round may start by itself: the host is asked nothing and is connected. */
  mayMoveOn: boolean
  /** The heading once the game has ended, to move the focus to it. */
  endedHeadingRef: RefObject<HTMLHeadingElement | null>
  /** Shared sound preference + volume for the final podium. */
  sound: LobbyMusic
}) {
  const nowMs = useNow()
  /** The round the host is asked about ending, and the button that asked. */
  const [ending, setEnding] = useState<{ roundNumber: number; trigger: HTMLElement } | null>(null)
  const finishedHeadingRef = useRef<HTMLHeadingElement | null>(null)
  const lastRoundHeadingRef = useRef<HTMLHeadingElement | null>(null)
  const [dismissedLastRound, setDismissedLastRound] = useState(false)
  const [sawInLastRound, setSawInLastRound] = useState(false)
  const [sawBetweenRounds, setSawBetweenRounds] = useState(false)

  const rounds = useMemo(() => session.rounds.toSorted((a, b) => a.roundNumber - b.roundNumber), [session.rounds])
  const activeRound = rounds.find(round => round.state === 'COUNTDOWN' || round.state === 'ACTIVE')
  const phase = activeRound && roundPhase(activeRound, clockOffsetMs, nowMs)
  const nextRound = rounds.find(round => round.state === 'PENDING')
  const endedRounds = useMemo(() => rounds.filter(round => round.state === 'ENDED'), [rounds])
  const lastEnded = endedRounds.at(-1)
  const finalRoundNumber = rounds.at(-1)?.roundNumber

  // Live round music and SFX (countdown ticks, start, answers, round end) controlled independently.
  const [roundAudio] = useState(() => createRoundAudioPlayer(sound.musicVolume, sound.sfxVolume))
  const prevPhaseRef = useRef<'COUNTDOWN' | 'ACTIVE' | 'OTHER' | null>(null)
  const prevCountdownRef = useRef<string | null>(null)
  const currentAudioPhase: 'COUNTDOWN' | 'ACTIVE' | 'OTHER' = activeRound
    ? (phase === 'ACTIVE' ? 'ACTIVE' : 'COUNTDOWN')
    : 'OTHER'
  const countdownSeconds = activeRound && currentAudioPhase === 'COUNTDOWN'
    ? roundSecondsLeft(activeRound, clockOffsetMs, nowMs)
    : null

  useEffect(() => {
    roundAudio.setMusicVolume(sound.musicVolume)
  }, [roundAudio, sound.musicVolume])

  useEffect(() => {
    roundAudio.setSfxVolume(sound.sfxVolume)
  }, [roundAudio, sound.sfxVolume])

  useEffect(() => () => roundAudio.stop(), [roundAudio])

  useEffect(() => {
    const prevPhase = prevPhaseRef.current
    prevPhaseRef.current = currentAudioPhase

    if (sound.musicOn && currentAudioPhase === 'ACTIVE') {
      roundAudio.startRoundMusic()
    } else {
      roundAudio.stopRoundMusic()
    }

    if (!sound.sfxOn) {
      prevCountdownRef.current = null
      return
    }

    if (currentAudioPhase === 'COUNTDOWN' && activeRound) {
      const key = `${activeRound.roundNumber}:${countdownSeconds}`
      if (countdownSeconds !== null && countdownSeconds > 0 && prevCountdownRef.current !== key) {
        prevCountdownRef.current = key
        roundAudio.playCue('countdownTick')
      }
      return
    }

    prevCountdownRef.current = null

    if (currentAudioPhase === 'ACTIVE') {
      if (prevPhase === 'COUNTDOWN') {
        roundAudio.playCue('roundStart')
      }
      return
    }

    if (prevPhase === 'ACTIVE') {
      roundAudio.playCue('roundEnd')
    }
  }, [activeRound, countdownSeconds, currentAudioPhase, roundAudio, sound.musicOn, sound.sfxOn])

  if (session.state === 'IN_ROUND' && activeRound?.roundNumber === finalRoundNumber && (!sawInLastRound || sawBetweenRounds)) {
    setSawInLastRound(true)
    setSawBetweenRounds(false)
  } else if (session.state === 'BETWEEN_ROUNDS' && !sawBetweenRounds) {
    setSawBetweenRounds(true)
  }

  // Kept up to date by SCOREBOARD_CHANGED and read again after a reconnect (useHostSessionLive).
  const board = useGetScoreboard(session.id, activeRound?.roundNumber ?? 0, {
    query: { enabled: phase === 'ACTIVE', retry: false, refetchOnWindowFocus: false },
  })

  const askToEnd = (roundNumber: number) => (event: MouseEvent<HTMLButtonElement>) =>
    setEnding({ roundNumber, trigger: event.currentTarget })
  const questionClosed = () => {
    // Once the round has ended, the button that opened the question is gone.
    const next = finishedHeadingRef.current ?? lastRoundHeadingRef.current ?? endedHeadingRef.current ?? ending?.trigger
    setEnding(null)
    next?.focus()
  }

  const showLastRoundSummary = session.state === 'FINISHED'
    && endedRounds.length > 1
    && !dismissedLastRound
    && !hasSeenPodium(session.id)
    && !sawBetweenRounds
    && (session.endReason === 'COMPLETED' || (session.endReason === 'ENDED_BY_HOST' && sawInLastRound && endedRounds.length === rounds.length))

  return (
    <>
      {activeRound && phase === 'ACTIVE' ? (
        <LiveRound
          key={activeRound.roundNumber}
          round={activeRound}
          rounds={rounds}
          players={players}
          board={board}
          secondsLeft={roundSecondsLeft(activeRound, clockOffsetMs, nowMs)}
          nowMs={nowMs}
          onAnswerSound={sound.sfxOn ? answer => roundAudio.playCue(answer === 'right' ? 'answerRight' : 'answerWrong') : undefined}
          onEndRound={askToEnd(activeRound.roundNumber)}
        />
      ) : activeRound ? (
        <RoundCountdown
          key={activeRound.roundNumber}
          sessionId={session.id}
          round={activeRound}
          secondsLeft={roundSecondsLeft(activeRound, clockOffsetMs, nowMs)}
          onEndRound={askToEnd(activeRound.roundNumber)}
        />
      ) : session.state === 'BETWEEN_ROUNDS' && nextRound ? (
        <RoundSummary
          session={session}
          endedRound={lastEnded?.roundNumber ?? nextRound.roundNumber - 1}
          nextRound={nextRound}
          mayMoveOn={mayMoveOn}
          headingRef={finishedHeadingRef}
        />
      ) : showLastRoundSummary && lastEnded ? (
        <LastRoundSummary
          sessionId={session.id}
          endedRound={lastEnded.roundNumber}
          headingRef={lastRoundHeadingRef}
          onShowFinalResults={() => setDismissedLastRound(true)}
        />
      ) : (
        <PodiumView session={session} headingRef={endedHeadingRef} sound={sound} />
      )}
      {ending ? (
        <EndRoundDialog
          sessionId={session.id}
          roundNumber={ending.roundNumber}
          ended={activeRound?.roundNumber !== ending.roundNumber}
          consequence={whatEndingDoes(phase === 'COUNTDOWN', board.data)}
          onClosed={questionClosed}
        />
      ) : null}
    </>
  )
}

function whatEndingDoes(countingDown: boolean, board: ScoreboardResponse | undefined): string {
  if (countingDown) return 'Everyone gets 0 points for this round.'
  const solving = board?.rows.filter(row => row.status === 'RACING').length
  if (!solving) return 'Players still solving get 0 points for this round.'
  return `${solving === 1 ? '1 player is' : `${solving} players are`} still solving. They get 0 points for this round.`
}
