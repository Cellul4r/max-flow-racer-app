import type { ReactNode } from 'react'
import { Wifi, WifiOff } from 'lucide-react'
import type { LiveConnection } from '@/api/live'
import { useNow } from '@/lib/useNow'
import { cn } from '@/lib/utils'
import type { ConnectionNews } from './useConnectionNews'

/**
 * Tells people that the live connection dropped, when it is tried next, and when it is back.
 * `news` comes from useConnectionNews, and `children` is the page's own message, shown only while the
 * connection is lost.
 */
export function ConnectionBanner({ connection, news, children }: { connection: LiveConnection; news: ConnectionNews; children?: ReactNode }) {
  const lost = connection.state === 'reconnecting'
  const Icon = lost ? WifiOff : Wifi
  return (
    <>
      {/* Always on the page, because screen readers only announce changes to a region they know. The
          countdown stays out of it, so they aren't interrupted every second. */}
      <p role="status" className="sr-only">
        {news === 'lost' ? 'Connection lost. Reconnecting.' : news === 'reconnected' ? 'Reconnected' : null}
      </p>
      {news === 'nothing' ? null : (
        <div
          data-testid="connection-banner"
          className={cn(
            'sticky top-14 z-10 flex items-center justify-center gap-2 border-b px-4 py-2.5 text-center text-sm font-medium tabular-nums sm:top-16 sm:text-base',
            lost ? 'bg-(--warning-surface) text-(--warning)' : 'bg-(--success-surface) text-(--success)',
          )}
        >
          <Icon aria-hidden className="size-4 shrink-0" />
          <p>
            <span aria-hidden>
              {connection.state !== 'reconnecting' ? 'Reconnected'
                : connection.nextTryAt === null ? 'Reconnecting…'
                  : <NextTry at={connection.nextTryAt} />}
            </span>
            {lost && children ? <> <span className="inline-block">{children}</span></> : null}
          </p>
        </div>
      )}
    </>
  )
}

function NextTry({ at }: { at: number }) {
  const seconds = Math.max(1, Math.ceil((at - useNow()) / 1000))
  return <>{`Connection lost — reconnecting in ${seconds}…`}</>
}
