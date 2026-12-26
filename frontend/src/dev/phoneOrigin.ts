/**
 * For `npm run dev:phone` only. The page is served over https, but Vite forwards to the backend
 * over http, so the backend's same-origin check on the live updates compares the page's https
 * origin with an http address and refuses it. This gives it the http form, only when the origin is
 * this very site: any other origin stays as it is and is still refused.
 */
export function backendOrigin(origin: string | undefined, host: string | undefined): string | undefined {
  return host && origin === `https://${host}` ? `http://${host}` : origin
}
