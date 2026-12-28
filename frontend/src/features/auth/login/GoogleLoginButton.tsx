import { Info } from 'lucide-react'
import { useGetLoginMethods } from '@/api/generated/accounts/accounts'
import { isInAppBrowser } from './googleAuth'

/**
 * Renders the "Log in with Google" anchor when `GET /api/login/methods` says Google login is on
 * (WEB-12f). Uses a plain `<a href="/api/login/google">` navigation so Spring Security's OAuth
 * redirect runs outside fetch, and warns when opened in an embedded WebView where Google refuses login.
 */
export function GoogleLoginButton({
  label,
  userAgent,
}: {
  label: string
  /** Optional override for tests verifying in-app browser detection. */
  userAgent?: string
}) {
  const { data } = useGetLoginMethods({
    query: {
      staleTime: Infinity,
      retry: false,
    },
  })

  if (!data?.google) return null

  return (
    <div className="mt-5 grid gap-4">
      <div className="flex items-center gap-3">
        <span aria-hidden="true" className="h-px flex-1 bg-border" />
        <span className="text-xs font-medium tracking-wider text-muted-foreground uppercase">or</span>
        <span aria-hidden="true" className="h-px flex-1 bg-border" />
      </div>
      {isInAppBrowser(userAgent) ? (
        <div
          role="note"
          className="flex items-start gap-2.5 rounded-lg border bg-muted/60 px-3.5 py-3 text-sm text-foreground"
        >
          <Info aria-hidden className="mt-0.5 size-4 shrink-0 text-primary" />
          <span>Open this page in your normal browser.</span>
        </div>
      ) : (
        <a
          href="/api/login/google"
          className="inline-flex min-h-12 w-full items-center justify-center gap-3 rounded-lg border border-[#747775] bg-white px-4 text-base font-medium text-[#1F1F1F] transition-colors outline-none hover:bg-[#F8F9FA] active:scale-[0.99] focus-visible:ring-3 focus-visible:ring-ring/50 dark:border-[#8E918F] dark:bg-[#131314] dark:text-[#E3E3E3] dark:hover:bg-[#1F1F21]"
        >
          <GoogleMark />
          <span>{label}</span>
        </a>
      )}
    </div>
  )
}

/** Official four-color Google "G" mark per Google Sign-In branding guidelines. */
export function GoogleMark() {
  return (
    <svg aria-hidden="true" viewBox="0 0 24 24" className="size-[18px] shrink-0">
      <path
        fill="#4285F4"
        d="M23.745 12.27c0-.7-.06-1.4-.19-2.07H12v4.51h6.6c-.29 1.52-1.14 2.82-2.4 3.68v3.05h3.88c2.27-2.09 3.665-5.17 3.665-9.17Z"
      />
      <path
        fill="#34A853"
        d="M12 24c3.3 0 6.08-1.09 8.1-2.96l-3.88-3.05c-1.1.74-2.51 1.18-4.22 1.18-3.25 0-6-2.19-6.98-5.14H1.01v3.14C3.02 21.17 7.19 24 12 24Z"
      />
      <path
        fill="#FBBC05"
        d="M5.02 14.03a7.21 7.21 0 0 1 0-4.06V6.83H1.01a11.99 11.99 0 0 0 0 10.34l4.01-3.14Z"
      />
      <path
        fill="#EA4335"
        d="M12 4.75c1.79 0 3.41.62 4.68 1.83l3.51-3.51C18.07 1.19 15.3 0 12 0 7.19 0 3.02 2.83 1.01 6.83l4.01 3.14c.98-2.95 3.73-5.14 6.98-5.14Z"
      />
    </svg>
  )
}
