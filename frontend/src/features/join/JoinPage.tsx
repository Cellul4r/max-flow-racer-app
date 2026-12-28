import { useState } from 'react'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router'
import { useQueryClient } from '@tanstack/react-query'
import { getGetMyLobbyQueryKey, useGetMyLobby } from '@/api/generated/live-sessions/live-sessions'
import { SiteHeader } from '@/components/layout/SiteHeader'
import { Button } from '@/components/ui/button'
import { NicknameForm } from './NicknameForm'
import { PinForm } from './PinForm'

/**
 * /join: the game PIN, then a nickname (FR-001, FR-003, FR-031). A link or QR code may bring the
 * PIN as ?pin=042719.
 */
export default function JoinPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [params] = useSearchParams()
  const linkedPin = /^\d{6}$/.test(params.get('pin') ?? '') ? params.get('pin')! : ''
  const notice = (useLocation().state as { notice?: string } | null)?.notice

  const [step, setStep] = useState<'pin' | 'nickname'>('pin')
  const [pin, setPin] = useState(linkedPin)
  // The linked PIN is checked once; coming back to change it waits for the player.
  const [checkAtOnce, setCheckAtOnce] = useState(linkedPin !== '')
  const [pinError, setPinError] = useState<string | null>(null)

  const askForPin = (error: string | null) => {
    setCheckAtOnce(false)
    setPinError(error)
    setStep('pin')
  }

  return (
    <div className="lobby-grid flex min-h-dvh flex-col">
      <title>Join a game · MaxFlow Racer</title>
      <SiteHeader homeTo="/" />
      <main className="mx-auto grid w-full max-w-[440px] flex-1 content-start gap-6 px-4 py-8 sm:content-center sm:pb-[12vh]">
        <div className="grid gap-2 text-center">
          <h1 className="text-3xl font-semibold tracking-tight">Join a game</h1>
          <p className="text-base text-pretty text-muted-foreground">Join your class race with the code on the screen.</p>
        </div>
        {notice ? (
          <p role="status" className="rounded-lg border bg-accent px-4 py-3 text-sm font-medium text-accent-foreground">{notice}</p>
        ) : null}
        {step === 'pin' ? <ReturnToGame /> : null}
        <div className="rounded-2xl border bg-card p-5 shadow-[0_12px_32px_-16px_var(--shadow-dialog)] sm:p-6">
          {step === 'pin' ? (
            <PinForm
              pin={pin}
              error={pinError}
              checkAtOnce={checkAtOnce}
              onAccepted={accepted => {
                setPin(accepted)
                setPinError(null)
                setStep('nickname')
              }}
            />
          ) : (
            <NicknameForm
              pin={pin}
              onChangePin={() => askForPin(null)}
              onPinRefused={askForPin}
              onJoined={() => {
                // Whatever was cached belongs to an earlier seat, or to none.
                queryClient.removeQueries({ queryKey: getGetMyLobbyQueryKey() })
                navigate('/lobby')
              }}
            />
          )}
        </div>
      </main>
    </div>
  )
}

/** A browser that still has a seat in an unfinished game can go back to it. Most have none (401). */
function ReturnToGame() {
  const { data, isSuccess, isFetching } = useGetMyLobby({ query: { retry: false, refetchOnWindowFocus: false } })
  // A cached seat may be gone by now, for example after being removed: wait for the server's word.
  if (!isSuccess || isFetching || data.state === 'FINISHED') return null
  return (
    <section aria-label="Your game" className="flex flex-col gap-3 rounded-2xl border bg-card p-5 sm:flex-row sm:items-center sm:justify-between">
      <p className="min-w-0 text-sm break-words">
        You&apos;re in <strong className="font-semibold">{data.title}</strong> as <strong className="font-semibold">{data.me.nickname}</strong>.
      </p>
      <Button asChild variant="tonal" className="h-11 px-4">
        <Link to="/lobby">Return to game</Link>
      </Button>
    </section>
  )
}
