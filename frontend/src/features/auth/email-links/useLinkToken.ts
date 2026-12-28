import { useEffect, useState } from 'react'
import { useLocation } from 'react-router'

function parseHashToken(hash: string): string | null {
  const raw = hash.startsWith('#') ? hash.slice(1) : hash
  const trimmed = raw.trim()
  return trimmed.length > 0 ? trimmed : null
}

/**
 * Extracts an email-link secret from the URL `#<token>` fragment once on mount and clears the
 * fragment from the browser address bar immediately without writing it to storage or query params.
 */
export function useLinkToken(): { token: string | null } {
  const location = useLocation()
  const [token] = useState<string | null>(() => parseHashToken(location.hash))

  useEffect(() => {
    if (window.location.hash) {
      window.history.replaceState(
        window.history.state,
        '',
        `${window.location.pathname}${window.location.search}`,
      )
    }
  }, [])

  return { token }
}
