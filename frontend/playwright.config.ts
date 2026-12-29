import dns from 'node:dns'
import { defineConfig, devices } from '@playwright/test'

// Set it to play on the real site's images instead of the dev server (docs/deploy/first-setup.md, step 7), with
// real-game.spec.ts only:
// REAL_SITE=https://maxflow.localhost:8443
const realSite = process.env.REAL_SITE
const onThisComputer = !!realSite && new URL(realSite).hostname.endsWith('.localhost')

// Browsers know that every name ending in .localhost is this computer. Node, which sends the tests' own requests,
// would ask the internet.
if (onThisComputer) {
  const lookup = dns.promises.lookup
  dns.promises.lookup = ((name: string, options: dns.LookupAllOptions) =>
    lookup(name.endsWith('.localhost') ? 'localhost' : name, options)) as typeof lookup
}

export default defineConfig({
  testDir: './e2e',
  // One browser at a time: parallel Chromium and Firefox workers overload development machines.
  workers: 1,
  forbidOnly: !!process.env.CI,
  retries: process.env.CI ? 1 : 0,
  use: {
    baseURL: realSite ?? 'http://127.0.0.1:4173',
    // On your own computer only a test service signed the certificate.
    ignoreHTTPSErrors: onThisComputer,
    trace: 'retain-on-failure',
  },
  projects: [
    { name: 'chromium', use: { ...devices['Desktop Chrome'] } },
    { name: 'firefox', use: { ...devices['Desktop Firefox'] } },
  ],
  webServer: realSite ? undefined : {
    command: 'npm run dev -- --host 127.0.0.1 --port 4173 --strictPort',
    url: 'http://127.0.0.1:4173',
    reuseExistingServer: !process.env.CI,
  },
})
