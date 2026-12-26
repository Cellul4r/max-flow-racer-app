import { useEffect, useState } from 'react'
import type { LiveConnection } from '@/api/live'

const RECONNECTED_SHOWN_MS = 3_000

export type ConnectionNews = 'nothing' | 'lost' | 'reconnected'

/**
 * What ConnectionBanner has to say. A page keeps this itself, because the banner may be built again
 * when the page changes, for example when a round ended while the connection was lost.
 */
export function useConnectionNews(connection: LiveConnection): ConnectionNews {
  const lost = connection.state === 'reconnecting'
  const [news, setNews] = useState<ConnectionNews>('nothing')
  if (lost && news !== 'lost') setNews('lost')
  if (!lost && news === 'lost') setNews(connection.state === 'connected' ? 'reconnected' : 'nothing')

  useEffect(() => {
    if (news !== 'reconnected') return
    const timer = window.setTimeout(() => setNews('nothing'), RECONNECTED_SHOWN_MS)
    return () => window.clearTimeout(timer)
  }, [news])

  return news
}
