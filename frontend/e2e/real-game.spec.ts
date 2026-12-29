import { expect, test, type APIRequestContext, type BrowserContext } from '@playwright/test'
import type {
  GameConfigurationResponse,
  GameSessionResponse,
  GenerateProblemPreviewResponse,
  Graph,
  PlayerAttemptResponse,
  ResidualCapacityResponse,
  ResidualEdgeRequest,
  ResidualEditRequest,
} from '../src/api/generated/models'

// Whole-game verification against a running Spring Boot + Postgres backend (WEB-11e, WEB-12a).
// Skipped by default unless REAL_BACKEND=1 so fixture-backed suites require no database.
// REAL_SITE=https://maxflow.localhost:8443 plays on the real site's images behind nginx instead (WEB-SECURITY SEC-3).
test.skip(!process.env.REAL_BACKEND && !process.env.REAL_SITE, 'Set REAL_BACKEND=1 against a running dev backend on :8080')

/** Everything that the browser blocks because of nginx's Content-Security-Policy. The dev server sends none. */
async function watchForBlocked(context: BrowserContext): Promise<string[]> {
  const blocked: string[] = []
  await context.exposeFunction('reportBlocked', (what: string) => { blocked.push(what) })
  await context.addInitScript(() => {
    document.addEventListener('securitypolicyviolation', event => {
      const { reportBlocked } = window as unknown as { reportBlocked: (what: string) => void }
      reportBlocked(`${location.pathname}: ${event.effectiveDirective} ${event.blockedURI} (${event.sourceFile}:${event.lineNumber})`)
    })
  })
  return blocked
}

type ResidualKey = `${number}:${'FORWARD' | 'BACKWARD'}`
const keyOf = (edge: number, direction: 'FORWARD' | 'BACKWARD'): ResidualKey => `${edge}:${direction}`
const flip = (direction: 'FORWARD' | 'BACKWARD'): 'FORWARD' | 'BACKWARD' => (direction === 'FORWARD' ? 'BACKWARD' : 'FORWARD')

function snapshotMap(entries: ResidualCapacityResponse[]): Map<ResidualKey, number> {
  return new Map(entries.map(entry => [keyOf(entry.edge, entry.direction), entry.capacity]))
}

function nextAugmentingPath(graph: Graph, residual: Map<ResidualKey, number>): ResidualEdgeRequest[] | null {
  const prev = new Map<number, { from: number; step: ResidualEdgeRequest }>()
  const queue = [graph.source]
  const visited = new Set([graph.source])

  while (queue.length > 0) {
    const node = queue.shift()!
    if (node === graph.sink) break
    for (const edge of graph.edges) {
      if (edge.from === node && !visited.has(edge.to) && (residual.get(keyOf(edge.id, 'FORWARD')) ?? 0) > 0) {
        visited.add(edge.to)
        prev.set(edge.to, { from: node, step: { edge: edge.id, direction: 'FORWARD' } })
        queue.push(edge.to)
      }
      if (edge.to === node && !visited.has(edge.from) && (residual.get(keyOf(edge.id, 'BACKWARD')) ?? 0) > 0) {
        visited.add(edge.from)
        prev.set(edge.from, { from: node, step: { edge: edge.id, direction: 'BACKWARD' } })
        queue.push(edge.from)
      }
    }
  }

  if (!visited.has(graph.sink)) return null
  const path: ResidualEdgeRequest[] = []
  let cursor = graph.sink
  while (cursor !== graph.source) {
    const link = prev.get(cursor)!
    path.push(link.step)
    cursor = link.from
  }
  return path.reverse()
}

function reachableFromSource(graph: Graph, residual: Map<ResidualKey, number>): number[] {
  const queue = [graph.source]
  const visited = new Set([graph.source])
  while (queue.length > 0) {
    const node = queue.shift()!
    for (const edge of graph.edges) {
      if (edge.from === node && !visited.has(edge.to) && (residual.get(keyOf(edge.id, 'FORWARD')) ?? 0) > 0) {
        visited.add(edge.to)
        queue.push(edge.to)
      }
      if (edge.to === node && !visited.has(edge.from) && (residual.get(keyOf(edge.id, 'BACKWARD')) ?? 0) > 0) {
        visited.add(edge.from)
        queue.push(edge.from)
      }
    }
  }
  return [...visited].toSorted((a, b) => a - b)
}

async function solveRoundOverHttp(api: APIRequestContext, roundNumber: number) {
  const startRes = await api.get(`/api/seats/me/rounds/${roundNumber}/attempt`)
  expect(startRes.ok()).toBe(true)
  const start = await startRes.json() as PlayerAttemptResponse
  let revision = start.revision
  let head = start.head ?? null
  let residual = snapshotMap(start.snapshot)
  let totalFlow = 0

  while (true) {
    const path = nextAugmentingPath(start.graph, residual)
    if (!path) break
    const bottleneck = Math.min(...path.map(step => residual.get(keyOf(step.edge, step.direction)) ?? 0))
    const edits: ResidualEditRequest[] = path.flatMap(step => {
      const opposite = flip(step.direction)
      return [
        { edge: step.edge, direction: step.direction, capacity: (residual.get(keyOf(step.edge, step.direction)) ?? 0) - bottleneck },
        { edge: step.edge, direction: opposite, capacity: (residual.get(keyOf(step.edge, opposite)) ?? 0) + bottleneck },
      ]
    })
    const moveRes = await api.post(`/api/seats/me/rounds/${roundNumber}/attempt/moves`, {
      data: {
        clientActionId: crypto.randomUUID(),
        expectedRevision: revision,
        expectedHead: head,
        move: { path, bottleneck, edits },
      },
    })
    expect(moveRes.ok(), await moveRes.text()).toBe(true)
    const reply = await moveRes.json() as { revision: number; head?: number | null; snapshot: ResidualCapacityResponse[] }
    revision = reply.revision
    head = reply.head ?? null
    residual = snapshotMap(reply.snapshot)
    totalFlow += bottleneck
  }

  const sourceSide = reachableFromSource(start.graph, residual)
  const sourceSet = new Set(sourceSide)
  const cutEdges = start.graph.edges
    .filter(edge => sourceSet.has(edge.from) && !sourceSet.has(edge.to))
    .map(edge => edge.id)

  const answerRes = await api.post(`/api/seats/me/rounds/${roundNumber}/attempt/final-answer`, {
    data: {
      clientActionId: crypto.randomUUID(),
      expectedRevision: revision,
      expectedHead: head,
      flow: totalFlow,
      sourceSide,
      cutEdges,
    },
  })
  expect(answerRes.ok(), await answerRes.text()).toBe(true)
  const verdict = await answerRes.json() as { status: string; failure?: string | null; message?: string | null }
  expect(verdict.status).toBe('VERIFIED_FINISHED')
}

test('a full 2-round game on the real backend matches scores between the host screen and player phone', async ({ browser, playwright, request, baseURL, ignoreHTTPSErrors }, testInfo) => {
  test.slow()
  const hostContext = await browser.newContext({ viewport: { width: 1280, height: 720 } })
  const phoneContext = await browser.newContext({ viewport: { width: 390, height: 844 } })
  const botApi = await playwright.request.newContext({ baseURL, ignoreHTTPSErrors })
  const blocked = [await watchForBlocked(hostContext), await watchForBlocked(phoneContext)]
  let configId: number | null = null

  try {
    const hostEmail = `e2e-host-${crypto.randomUUID()}@school.com`
    const hostPassword = 'blue-river7'
    const registerRes = await hostContext.request.post('/api/accounts', { data: { email: hostEmail, password: hostPassword } })
    expect(registerRes.status(), await registerRes.text()).toBe(201)
    const loginRes = await hostContext.request.post('/api/login', { data: { email: hostEmail, password: hostPassword } })
    expect(loginRes.status(), await loginRes.text()).toBe(200)

    const preview1Res = await request.post('/api/problem-previews', { data: { difficulty: 'EASY' } })
    const preview2Res = await request.post('/api/problem-previews', { data: { difficulty: 'EASY' } })
    expect(preview1Res.ok()).toBe(true)
    expect(preview2Res.ok()).toBe(true)
    const p1 = await preview1Res.json() as GenerateProblemPreviewResponse
    const p2 = await preview2Res.json() as GenerateProblemPreviewResponse

    const createRes = await hostContext.request.post('/api/game-configurations', {
      data: {
        title: 'Real backend Wave 3 check',
        description: 'Temporary E2E game',
        difficulty: 'EASY',
        mode: 'GUIDED',
        penaltiesEnabled: false,
        spectatingEnabled: false,
        rounds: [
          { roundNumber: 1, timeLimitMinutes: 5, problem: { type: 'PREVIEW', requestedSeed: p1.requestedSeed, generatorVersion: p1.generatorVersion } },
          { roundNumber: 2, timeLimitMinutes: 5, problem: { type: 'PREVIEW', requestedSeed: p2.requestedSeed, generatorVersion: p2.generatorVersion } },
        ],
      },
    })
    expect(createRes.status(), await createRes.text()).toBe(201)
    const config = await createRes.json() as GameConfigurationResponse
    configId = config.id

    const launchRes = await hostContext.request.post('/api/sessions', {
      data: { configurationId: config.id },
    })
    expect(launchRes.status(), await launchRes.text()).toBe(201)
    const launched = await launchRes.json() as GameSessionResponse

    const hostPage = await hostContext.newPage()
    const phonePage = await phoneContext.newPage()

    await hostPage.goto(`/host/sessions/${launched.id}`)
    await expect(hostPage.getByText('Game PIN')).toBeVisible()

    // Player 1 joins through the real phone join flow.
    await phonePage.goto(`/join?pin=${launched.joinCode}`)
    await phonePage.getByLabel('Nickname').fill('Mai')
    await phonePage.getByRole('button', { name: 'Join game' }).click()
    await expect(phonePage).toHaveURL(/\/lobby$/)
    await expect(phonePage.getByRole('heading', { name: /Waiting for the host to start/ })).toBeVisible()

    // Player 2 joins via a separate HTTP client with its own seat cookie.
    const botJoinRes = await botApi.post('/api/seats', { data: { joinCode: launched.joinCode, nickname: 'Alex' } })
    expect(botJoinRes.ok(), await botJoinRes.text()).toBe(true)
    await expect(hostPage.getByText('2 / 30 players')).toBeVisible({ timeout: 10_000 })

    const seat = (await phoneContext.cookies()).find(cookie => cookie.name === 'mfr_seat')
    expect(seat).toMatchObject({ httpOnly: true, secure: true, sameSite: 'Strict', path: '/api' })
    expect((seat!.expires * 1000 - Date.now()) / 3_600_000).toBeCloseTo(12, 0)

    // Round 1: Host starts & skips countdown; both players solve for real -> ALL_FINISHED.
    await hostPage.getByRole('button', { name: 'Start round 1' }).click()
    await expect(hostPage.getByTestId('round-countdown')).toBeVisible()
    await hostPage.getByRole('button', { name: 'Start now' }).click()
    await expect(hostPage.getByTestId('round-timer')).toBeVisible()
    await expect(phonePage.locator('[data-board-page]')).toBeVisible({ timeout: 10_000 })

    await solveRoundOverHttp(phoneContext.request, 1)
    await phonePage.reload()
    await expect(phonePage.getByRole('heading', { name: 'You finished!' })).toBeVisible({ timeout: 10_000 })
    await solveRoundOverHttp(botApi, 1)

    await expect(hostPage.getByRole('heading', { name: 'Round 1 finished' })).toBeVisible({ timeout: 10_000 })
    await expect(phonePage.getByRole('heading', { name: 'Round 1 finished' })).toBeVisible({ timeout: 10_000 })
    await expect(phonePage.getByText(/Round 2 starts soon/)).toBeVisible()
    await expect(phonePage.getByRole('table', { name: 'Ranking' })).toBeVisible()

    // Pause host auto-start briefly to compare host and phone round 1 rankings cleanly.
    const pauseBtn = hostPage.getByRole('button', { name: 'Pause' })
    if (await pauseBtn.isVisible()) await pauseBtn.click()

    // Round 2 (final round): final-round freeze on host, both solve -> LastRoundSummary + Phone spoiler gate.
    await hostPage.getByRole('button', { name: 'Start round 2' }).click()
    await expect(hostPage.getByTestId('round-countdown')).toBeVisible()
    await hostPage.getByRole('button', { name: 'Start now' }).click()
    await expect(hostPage.getByText('Final round · Totals hidden')).toBeVisible()
    await expect(phonePage.locator('[data-board-page]')).toBeVisible({ timeout: 10_000 })

    await solveRoundOverHttp(phoneContext.request, 2)
    await solveRoundOverHttp(botApi, 2)

    await expect(hostPage.getByRole('heading', { name: 'Round 2 finished' })).toBeVisible({ timeout: 10_000 })
    await expect(hostPage.getByRole('columnheader', { name: 'Total' })).toHaveCount(0)
    await expect(phonePage.getByRole('heading', { name: 'This game has ended' })).toBeVisible({ timeout: 10_000 })
    await expect(phonePage.getByText('Look at the big screen for the winners')).toBeVisible()
    await expect(phonePage.getByRole('table')).toHaveCount(0)

    // Jump to final podium & phone final ranking, then assert exact score & rank parity.
    await hostPage.getByRole('button', { name: 'Show final results' }).click()
    const hostTable = hostPage.getByRole('table', { name: 'Ranking' })
    await expect(hostTable).toBeVisible({ timeout: 12_000 })

    await phonePage.getByRole('button', { name: 'See final results' }).click()
    const phoneTable = phonePage.getByRole('table', { name: 'Ranking' })
    await expect(phoneTable).toBeVisible({ timeout: 10_000 })

    const hostStandings = await hostContext.request.get(`/api/sessions/${launched.id}/results`)
    const phoneStandings = await phoneContext.request.get('/api/seats/me/results')
    expect(hostStandings.ok()).toBe(true)
    expect(phoneStandings.ok()).toBe(true)
    const hostJson = await hostStandings.json() as { standings: { playerId: number; nickname: string; rank: number; totalPoints: number }[] }
    const phoneJson = await phoneStandings.json() as { standings: { playerId: number; nickname: string; rank: number; totalPoints: number }[] }
    expect(phoneJson.standings).toEqual(hostJson.standings)

    for (const player of hostJson.standings) {
      await expect(hostTable.getByRole('row', { name: new RegExp(player.nickname) })).toContainText(String(player.totalPoints))
      await expect(phoneTable.getByRole('row', { name: new RegExp(player.nickname) })).toContainText(String(player.totalPoints))
    }

    expect(blocked.flat()).toEqual([])

    await hostPage.screenshot({ path: testInfo.outputPath('real-host-podium-1280.png') })
    await phonePage.screenshot({ path: testInfo.outputPath('real-phone-final-390.png') })
  } finally {
    await botApi.dispose()
    if (configId !== null) await hostContext.request.delete(`/api/game-configurations/${configId}`)
    await hostContext.close()
    await phoneContext.close()
  }
})

test('the browser blocks nothing on the other pages of the real site', async ({ context, page }) => {
  test.skip(!process.env.REAL_SITE, 'Only nginx sends a Content-Security-Policy')
  const blocked = await watchForBlocked(context)
  const account = { email: `e2e-host-${crypto.randomUUID()}@school.com`, password: 'blue-river7' }

  for (const path of ['/', '/playground', '/privacy', '/terms', '/login', '/forgot-password', '/join', '/nowhere']) {
    await page.goto(path)
    await expect(page.getByRole('heading').first()).toBeVisible()
  }

  // Through the forms, because they check what is typed in the browser.
  await page.goto('/register')
  await page.getByLabel('Email').fill(account.email)
  await page.getByLabel('Password', { exact: true }).fill(account.password)
  await page.getByRole('button', { name: 'Create account' }).click()
  await expect(page).toHaveURL(/\/login$/)
  await page.getByLabel('Password', { exact: true }).fill(account.password)
  await page.getByRole('button', { name: 'Log in', exact: true }).click()
  await expect(page).toHaveURL(/\/host\/games$/)
  for (const path of ['/host/games/new', '/host/account']) {
    await page.goto(path)
    await expect(page.getByRole('heading').first()).toBeVisible()
  }

  const login = (await context.cookies()).find(cookie => cookie.name === '__Host-mfr_login')
  expect(login).toMatchObject({ httpOnly: true, secure: true, sameSite: 'Lax', path: '/' })
  expect(blocked).toEqual([])
})
