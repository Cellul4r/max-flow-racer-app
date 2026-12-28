/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_API_BASE_URL?: string
  /** Where players join, e.g. https://race.example.com. Defaults to the address the host page was opened at. */
  readonly VITE_PUBLIC_JOIN_URL?: string
  /** Public operator contact email shown on /privacy and /terms. Optional. */
  readonly VITE_CONTACT_EMAIL?: string
}
