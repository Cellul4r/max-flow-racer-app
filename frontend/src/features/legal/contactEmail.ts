/** Returns the optional build-time contact email configured via `VITE_CONTACT_EMAIL`, or `null`. */
export function getContactEmail(): string | null {
  const raw = (import.meta.env.VITE_CONTACT_EMAIL ?? '').trim()
  return raw.length > 0 ? raw : null
}
