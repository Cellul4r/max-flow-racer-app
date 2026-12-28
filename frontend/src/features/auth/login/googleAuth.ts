export type GoogleErrorBanner = {
  message: string
  offerRegister?: boolean
}

/** Exact messages for `/login?google=...` from WEB-12f. `cancelled` shows nothing. */
export function googleErrorMessage(reason: string | null): GoogleErrorBanner | null {
  switch (reason) {
    case 'use-password':
      return { message: 'This email already has an account. Please log in with your password.' }
    case 'email-not-confirmed':
      return {
        message: "Google hasn't confirmed your email yet. Please register with a password.",
        offerRegister: true,
      }
    case 'try-later':
      return { message: 'Too many tries with Google. Please wait a minute and try again.' }
    case 'failed':
      return { message: "Logging in with Google didn't work. Please try again." }
    default:
      return null
  }
}

const EMBEDDED_WEBVIEW = /FBAN|FBAV|Instagram|Line\/|BytedanceWebview|TikTok|LinkedInApp|Snapchat|MicroMessenger|; wv\)/i
const IOS_WEBVIEW = /(iPhone|iPod|iPad).*AppleWebKit(?!.*Safari)/i

/**
 * Embedded browsers opened inside messaging/social apps fail Google's OAuth security rules.
 * `navigator.userAgent` defaults safely in browser/SSR environments.
 */
export function isInAppBrowser(userAgent: string = typeof navigator === 'undefined' ? '' : navigator.userAgent): boolean {
  return EMBEDDED_WEBVIEW.test(userAgent) || IOS_WEBVIEW.test(userAgent)
}
