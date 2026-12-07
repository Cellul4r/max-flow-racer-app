/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_API_BASE_URL?: string
  /** Temporary host identity sent as X-Owner-Id until HOST-AUTH. Not a secret and not authentication. */
  readonly VITE_DEV_OWNER_ID?: string
}
