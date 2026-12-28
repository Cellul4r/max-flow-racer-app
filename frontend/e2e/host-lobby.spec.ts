import { expect, test, type Page } from '@playwright/test'
import jsQR from 'jsqr'
import { mockHostLogin } from './auth-helpers'
import { serveLive } from './live-helpers'
import { contrastFailures, theme } from './theme-helpers'

// Fixture-backed: page.route answers the HTTP API, so these check the Host live launch flow
// and the Kahoot-style Host Lobby layout, contrast, and responsive geometry in a real browser.

const gameConfig = {
  id: 42,
  revision: 1,
  title: 'Graph basics',
  description: 'Warm-up for week 3',
  difficulty: 'MEDIUM',
  mode: 'CHALLENGE',
  penaltiesEnabled: true,
  spectatingEnabled: false,
  createdAt: '2026-12-20T12:00:00Z',
  updatedAt: '2026-12-22T12:00:00Z',
  rounds: [
    { roundNumber: 1, timeLimitMinutes: 8, problemId: 1 },
    { roundNumber: 2, timeLimitMinutes: 10, problemId: 2 },
  ],
}

const lobbySession = {
  id: 10,
  joinCode: '042719',
  title: 'Graph basics',
  description: 'Warm-up for week 3',
  difficulty: 'MEDIUM',
  mode: 'CHALLENGE',
  penaltiesEnabled: true,
  spectatingEnabled: false,
  state: 'LOBBY',
  launchedAt: '2026-12-22T09:00:00Z',
  serverTime: new Date().toISOString(),
  sourceConfigurationId: 42,
  rounds: [
    { roundNumber: 1, timeLimitMinutes: 8, problemId: 1, state: 'PENDING' },
    { roundNumber: 2, timeLimitMinutes: 10, problemId: 2, state: 'PENDING' },
  ],
}

const avatars = ['CIRCLE', 'SQUARE', 'TRIANGLE', 'DIAMOND', 'PENTAGON', 'HEXAGON', 'STAR', 'CROSS'] as const
const nicknames = [
  'Mai', 'Alex', 'Nora', 'SpeedyFlow15', 'MinCutKing',
  'SigmaPipe', 'Bottleneck', 'PathFinder', 'ZeroEdge', 'TurboS',
  'SinkMaster', 'BackwardEdg', 'FlowChef', 'AugmentPro', 'GraphWiz',
]

const players = nicknames.map((nickname, index) => ({
  playerId: index + 1,
  nickname,
  avatar: avatars[index % avatars.length],
  connected: index !== 3,
}))

async function serveApi(page: Page, initialPlayers = players, changes: object = {}) {
  await mockHostLogin(page)
  let currentPlayers = [...initialPlayers]
  let currentSession: typeof lobbySession & { openUntil?: string } = { ...lobbySession, serverTime: new Date().toISOString(), ...changes }

  await page.route('**/api/game-configurations', route => route.fulfill({ json: [gameConfig] }))
  await page.route('**/api/problems/*', route => {
    const id = Number(route.request().url().split('/').pop())
    return route.fulfill({
      json: {
        id,
        difficulty: 'MEDIUM',
        generatorVersion: 'dag-v1',
        requestedSeed: String(id),
        graph: {
          nodes: [
            { id: 1, label: 'S' },
            { id: 2, label: '2' },
            { id: 3, label: '3' },
            { id: 4, label: '4' },
            { id: 5, label: 'T' },
          ],
          edges: [
            { id: 1, from: 1, to: 2, capacity: 9 },
            { id: 2, from: 2, to: 3, capacity: 4 },
            { id: 3, from: 3, to: 4, capacity: 5 },
            { id: 4, from: 4, to: 5, capacity: 9 },
            { id: 5, from: 2, to: 4, capacity: 6 },
            { id: 6, from: 3, to: 5, capacity: 7 },
          ],
          source: 1,
          sink: 5,
        },
        createdAt: '2026-12-20T12:00:00Z',
      },
    })
  })
  await page.route('**/api/sessions', route => {
    if (route.request().method() === 'POST') return route.fulfill({ status: 201, json: currentSession })
    return route.continue()
  })
  await page.route('**/api/sessions/10', route => route.fulfill({ json: currentSession }))
  await page.route('**/api/sessions/10/players', route => route.fulfill({ json: currentPlayers }))
  await page.route('**/api/sessions/10/players/*', route => {
    const id = Number(route.request().url().split('/').pop())
    currentPlayers = currentPlayers.filter(player => player.playerId !== id)
    return route.fulfill({ status: 204 })
  })
  await page.route('**/api/sessions/10/rounds/1/start', route => {
    currentSession = {
      ...currentSession,
      // A running round has no closing time.
      openUntil: undefined,
      state: 'IN_ROUND',
      serverTime: new Date().toISOString(),
      rounds: [
        {
          ...currentSession.rounds[0],
          state: 'COUNTDOWN',
          startedAt: new Date(Date.now() + 5_000).toISOString(),
          deadlineAt: new Date(Date.now() + 485_000).toISOString(),
        },
        currentSession.rounds[1],
      ],
    }
    return route.fulfill({ json: currentSession })
  })
  await page.route('**/api/sessions/10/end', route => {
    currentSession = {
      ...currentSession,
      state: 'FINISHED',
      endReason: 'ENDED_BY_HOST',
      rounds: currentSession.rounds.map(round => round.state === 'PENDING' ? round : { ...round, state: 'ENDED' }),
    } as typeof currentSession
    return route.fulfill({ json: currentSession })
  })
  await page.route('**/api/sessions/10/results', route => route.fulfill({
    json: {
      sessionId: 10,
      title: currentSession.title,
      state: 'FINISHED',
      endedRounds: [1],
      standings: currentPlayers.map(player => ({
        playerId: player.playerId,
        nickname: player.nickname,
        avatar: player.avatar,
        rank: 1,
        totalPoints: 0,
        rounds: [{ roundNumber: 1, points: 0 }],
      })),
    },
  }))
  return serveLive(page)
}

async function settled(page: Page) {
  await page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished'))
}

test('opens Host live confirmation with round preview, launches empty lobby, and toggles music', async ({ page, browserName }, testInfo) => {
  await page.setViewportSize({ width: 1920, height: 1080 })
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await serveApi(page, [])
  await page.goto('/host/games')

  await page.getByRole('button', { name: 'Host live: Graph basics' }).click()
  const dialog = page.getByRole('dialog', { name: 'Host “Graph basics” live?' })
  await expect(dialog).toBeVisible()
  await dialog.getByRole('button', { name: 'Preview rounds' }).click()
  await expect(dialog.getByRole('img', { name: 'Network with 5 nodes and 6 edges' })).toBeVisible()
  for (const dark of [false, true]) {
    await theme(page, dark)
    await settled(page)
    expect(await contrastFailures(dialog.locator('h2, p, dt, dd, button'))).toEqual([])
  }
  await theme(page, false)
  if (browserName === 'chromium') {
    await page.screenshot({ path: testInfo.outputPath('my-games-host-live-dialog.png') })
  }

  await dialog.getByRole('button', { name: 'Start lobby' }).click()
  await expect(page).toHaveURL(/\/host\/sessions\/10$/)
  await expect(page.getByTestId('game-pin')).toHaveText('042 719')
  await expect(page.getByText('Waiting for players')).toBeVisible()
  await expect(page.getByRole('button', { name: 'Start round 1' })).toBeDisabled()
  // Kahoot-style projector bar replaces the dashboard navbar and has independent Sound settings.
  await expect(page.getByRole('banner').getByRole('link', { name: 'My games' })).toBeHidden()
  await expect(page.getByRole('banner').getByRole('button', { name: 'Exit' })).toBeVisible()

  await page.getByRole('button', { name: 'Sound settings' }).click()
  const musicSwitch = page.getByRole('switch', { name: 'Music' })
  const track = page.waitForResponse(response => response.url().endsWith('/sound/music/game_lobby_music.mp3'))
  await musicSwitch.click()
  expect((await track).ok()).toBe(true)
  await expect(musicSwitch).toBeChecked()
  if (browserName === 'chromium') {
    await page.screenshot({ path: testInfo.outputPath('host-lobby-empty-light-1920.png') })
  }
  // A track the browser couldn't play would turn the switch off again.
  await page.waitForTimeout(500)
  await musicSwitch.click()
  await expect(musicSwitch).not.toBeChecked()
})

for (const { width, height, label } of [
  { width: 390, height: 844, label: '390' },
  { width: 1920, height: 1080, label: '1920' },
]) {
  test(`host lobby passes contrast and layout checks at ${width}px`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await serveApi(page, players)
    await page.goto('/host/sessions/10')

    await expect(page.getByTestId('game-pin')).toHaveText('042 719')
    await expect(page.getByText('15 / 50 players')).toBeVisible()
    await expect(page.getByText('1 disconnected')).toBeVisible()
    await expect(page.getByText('SpeedyFlow15')).toBeVisible()
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)

    for (const dark of [false, true]) {
      await theme(page, dark)
      await settled(page)
      expect(await contrastFailures(page.locator('header p, header a, header button, main h1, main p, footer p, footer button'))).toEqual([])
      if (browserName === 'chromium') {
        await page.screenshot({ path: testInfo.outputPath(`host-lobby-${dark ? 'dark' : 'light'}-${label}.png`), fullPage: true })
      }
    }
    await theme(page, false)

    if (width === 1920) {
      await page.getByRole('button', { name: 'Remove Mai' }).focus()
      await page.getByRole('button', { name: 'Remove Mai' }).click()
      const dialog = page.getByRole('alertdialog')
      await expect(dialog).toContainText('Remove “Mai” from the game?')
      for (const dark of [false, true]) {
        await theme(page, dark)
        await settled(page)
        expect(await contrastFailures(dialog.locator('h2, p, button'))).toEqual([])
      }
      await theme(page, false)
      await dialog.getByRole('button', { name: 'Remove player' }).click()
      await expect(page.getByText('14 / 50 players')).toBeVisible()

      await page.getByRole('button', { name: 'Start round 1' }).click()
      await expect(page.getByText('Round 1 starts in')).toBeVisible()
      await expect(page.getByTestId('round-countdown')).toBeVisible()
    }
  })
}

const runningAnimations = (page: Page) => page.evaluate(() => document.getAnimations()
  .filter(animation => animation.playState === 'running')
  .map(animation => (animation as CSSAnimation).animationName))

test('the empty lobby moves while it waits, and holds still for reduced motion', async ({ page }) => {
  await serveApi(page, [])
  await page.goto('/host/sessions/10')
  await expect(page.getByText('Waiting for players')).toBeVisible()
  await expect.poll(() => runningAnimations(page)).toEqual(expect.arrayContaining([
    'dot-reveal-1', 'dot-reveal-2', 'dot-reveal-3', 'lobby-bob', 'edge-flow',
  ]))

  await page.emulateMedia({ reducedMotion: 'reduce' })
  await expect.poll(() => runningAnimations(page)).toEqual([])
})

for (const { place, url, dialogs } of [
  {
    place: 'My games',
    url: '/host/games',
    dialogs: [
      ['Host live: Graph basics', 'Cancel'],
      ['Preview Graph basics', 'Close'],
      ['Delete Graph basics', 'Cancel'],
    ],
  },
  { place: 'the lobby', url: '/host/sessions/10', dialogs: [['Remove Mai', 'Cancel'], ['End game', 'Cancel'], ['Exit', 'Stay here']] },
]) {
  test(`dialogs animate open and closed on ${place}`, async ({ page }) => {
    await serveApi(page)
    // Records every dialog animation: they are too short to catch reliably by polling.
    await page.addInitScript(() => {
      const names: string[] = []
      Object.assign(window, { dialogAnimations: names })
      document.addEventListener('animationstart', event => {
        if (event.animationName.startsWith('dialog-')) names.push(event.animationName)
      }, true)
    })
    const recorded = () => page.evaluate(() => {
      const names = (window as unknown as { dialogAnimations: string[] }).dialogAnimations
      return names.splice(0).toSorted()
    })

    await page.goto(url)
    for (const [trigger, close] of dialogs) {
      await page.getByRole('button', { name: trigger, exact: true }).click()
      const dialog = page.locator('[role=dialog], [role=alertdialog]')
      await dialog.getByRole('button', { name: close, exact: true }).click()
      await expect(dialog).toHaveCount(0)
      expect(await recorded(), trigger).toEqual(['dialog-panel-in', 'dialog-panel-out', 'dialog-scrim-in', 'dialog-scrim-out'])
    }
  })
}

for (const width of [320, 390, 767]) {
  test(`the projector bar collapses into a menu at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 720 })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await serveApi(page, [])
    await page.goto('/host/sessions/10')
    const banner = page.getByRole('banner')
    await expect(banner.getByText('Graph basics')).toBeVisible()
    await expect(banner.getByRole('button', { name: 'Exit' })).toBeHidden()

    // The menu opens over the page instead of pushing it down.
    const pinTop = async () => (await page.getByTestId('game-pin').boundingBox())!.y
    const before = await pinTop()
    await banner.getByRole('button', { name: 'Open game menu' }).click()
    expect(await pinTop()).toBe(before)
    for (const button of await page.getByTestId('projector-menu').getByRole('button').all()) {
      expect((await button.boundingBox())!.height).toBeGreaterThanOrEqual(44)
    }
    expect(await contrastFailures(page.getByTestId('projector-menu').locator('button:not([role=switch])'))).toEqual([])
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)

    await banner.getByRole('button', { name: 'Exit' }).click()
    const dialog = page.getByRole('alertdialog', { name: 'Exit this lobby?' })
    const box = (await dialog.boundingBox())!
    expect(box.x).toBeGreaterThanOrEqual(0)
    expect(box.x + box.width).toBeLessThanOrEqual(width)
    await dialog.getByRole('button', { name: 'Exit to My games' }).click()
    await expect(page).toHaveURL(/\/host\/games$/)
  })
}

test('a tall dialog scrolls inside a small phone screen', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 480 })
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await serveApi(page, [])
  await page.goto('/host/games')
  await page.getByRole('button', { name: 'Host live: Graph basics' }).click()
  const dialog = page.getByRole('dialog')
  await dialog.getByRole('button', { name: 'Preview rounds' }).click()
  const box = (await dialog.boundingBox())!
  expect(box.y).toBeGreaterThanOrEqual(0)
  expect(box.y + box.height).toBeLessThanOrEqual(480)
  await dialog.getByRole('button', { name: 'Start lobby' }).click()
  await expect(page).toHaveURL(/\/host\/sessions\/10$/)
})

/** Reads the QR code from a picture of it, as a phone's camera would. */
async function scan(page: Page) {
  const picture = await page.getByRole('img', { name: /QR code/ }).screenshot()
  const { data, width, height } = await page.evaluate(async source => {
    const image = new Image()
    image.src = source
    await image.decode()
    const canvas = Object.assign(document.createElement('canvas'), { width: image.width, height: image.height })
    const context = canvas.getContext('2d')!
    context.drawImage(image, 0, 0)
    return { data: [...context.getImageData(0, 0, image.width, image.height).data], width: image.width, height: image.height }
  }, `data:image/png;base64,${picture.toString('base64')}`)
  return jsQR(Uint8ClampedArray.from(data), width, height)?.data
}

for (const width of [320, 768, 1024, 1280, 1920]) {
  test(`the QR code opens the join page with the PIN in both themes at ${width}px, also after a refresh`, async ({ page, browserName, baseURL }, testInfo) => {
    await page.setViewportSize({ width, height: 900 })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await serveApi(page, [])
    await page.goto('/host/sessions/10')
    const link = `${baseURL}/join?pin=042719`
    // Read from the back of a room: neither the PIN nor the address may break across lines.
    for (const text of [page.getByTestId('game-pin'), page.getByText(/\/join$/)]) {
      expect(await text.evaluate(element => {
        const range = document.createRange()
        range.selectNodeContents(element)
        return new Set([...range.getClientRects()].map(rect => Math.round(rect.top))).size
      })).toBe(1)
    }
    for (const dark of [false, true]) {
      await theme(page, dark)
      await settled(page)
      expect(await scan(page)).toBe(link)
      if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`host-qr-${dark ? 'dark' : 'light'}-${width}.png`) })
    }
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    await page.reload()
    expect(await scan(page)).toBe(link)
  })
}

for (const width of [320, 390, 768, 1440]) {
  test(`the host can change the music volume at ${width}px`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height: 800 })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await serveApi(page, [])
    // The track isn't on the page itself, so keep hold of it to see whether it really plays.
    await page.addInitScript(() => {
      const tracks: HTMLAudioElement[] = []
      window.Audio = class extends Audio {
        constructor(source?: string) {
          super(source)
          tracks.push(this)
        }
      }
      Object.assign(window, { isPlaying: () => tracks.some(track => !track.paused && track.currentTime > 0) })
    })
    const playing = async () => await page.evaluate(() => (window as unknown as { isPlaying: () => boolean }).isPlaying()) ? 'playing' : 'silent'
    await page.goto('/host/sessions/10')
    const openMenu = async () => {
      await expect(page.getByTestId('game-pin')).toBeVisible()
      if (width < 768) await page.getByRole('button', { name: 'Open game menu' }).click()
      else await page.getByRole('button', { name: 'Sound settings' }).click()
    }
    await openMenu()
    await page.getByRole('switch', { name: 'Music' }).click()
    await page.getByRole('switch', { name: 'Sound effects' }).click()

    const slider = page.getByRole('slider', { name: 'Music volume' })
    const sfxSlider = page.getByRole('slider', { name: 'Sound effects volume' })
    await expect(slider).toBeInViewport({ ratio: 1 })
    await expect(sfxSlider).toBeInViewport({ ratio: 1 })
    const box = (await slider.boundingBox())!
    expect(box.height).toBeGreaterThanOrEqual(44)
    // Pressing near the right end makes it louder; the arrow keys change it in small steps.
    await page.mouse.click(box.x + box.width * 0.8, box.y + box.height / 2)
    const pressed = Number(await slider.inputValue())
    expect(pressed).toBeGreaterThan(65)
    expect(pressed).toBeLessThan(95)
    await slider.press('ArrowLeft')
    await expect(slider).toHaveValue(String(pressed - 5))

    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    const soundTexts = width >= 768
      ? '[data-slot=popover-content] p, [data-slot=popover-content] label, [data-slot=popover-content] span, [data-slot=popover-content] button:not([role=switch])'
      : '[data-testid=projector-menu] p, [data-testid=projector-menu] label, [data-testid=projector-menu] span, [data-testid=projector-menu] button:not([role=switch])'
    for (const dark of [false, true]) {
      await theme(page, dark)
      await settled(page)
      expect(await contrastFailures(page.locator(soundTexts))).toEqual([])
      if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`music-${dark ? 'dark' : 'light'}-${width}.png`), clip: { x: 0, y: 0, width, height: 520 } })
    }

    // The music goes on after a refresh, at the first click if the browser wants one before any sound.
    await page.reload()
    await expect(page.getByTestId('game-pin')).toBeVisible()
    testInfo.annotations.push({ type: 'music right after the refresh', description: await playing() })
    await page.getByTestId('game-pin').click()
    await expect.poll(playing).toBe('playing')
    await openMenu()
    await expect(slider).toHaveValue(String(pressed - 5))

    await page.getByRole('switch', { name: 'Music' }).click()
    await expect.poll(playing).toBe('silent')
    await page.reload()
    await page.getByTestId('game-pin').click()
    await openMenu()
    await expect(page.getByRole('switch', { name: 'Music' })).not.toBeChecked()
    await expect(page.getByRole('switch', { name: 'Sound effects' })).toBeChecked()
    expect(await playing()).toBe('silent')
  })
}

for (const { width, height } of [{ width: 390, height: 844 }, { width: 1920, height: 1080 }]) {
  test(`a host who loses the connection sees when the game closes at ${width}px`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    const live = await serveApi(page, players)
    await page.goto('/host/sessions/10')
    await expect.poll(live.topics).toEqual(['/topic/games/10', '/topic/games/10/host'])
    const banner = page.getByTestId('connection-banner')
    await expect(banner).toBeHidden()

    live.drop()
    await expect(banner).toContainText(/Connection lost — reconnecting in \d+…/)
    await expect(banner).toContainText(/The game closes in 6:\d\d if the connection doesn't come back\./)
    for (const dark of [false, true]) {
      await theme(page, dark)
      await settled(page)
      expect(await contrastFailures(banner.locator('p'))).toEqual([])
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
      if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`host-lost-${dark ? 'dark' : 'light'}-${width}.png`) })
    }

    await page.getByRole('button', { name: 'Start round 1' }).click()
    await expect(page.getByTestId('round-countdown')).toBeVisible()
    await expect(banner).toContainText('The round keeps going.')
    // The banner takes its place from the round's screen instead of making it scroll.
    expect(await page.evaluate(() => document.documentElement.scrollHeight <= innerHeight)).toBe(true)
    if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`host-lost-round-${width}.png`) })

    live.restore()
    await expect(banner).toHaveText('Reconnected', { timeout: 11_000 })
    await expect(banner).toBeHidden()
  })
}

for (const { width, height } of [{ width: 320, height: 640 }, { width: 390, height: 844 }, { width: 768, height: 1024 }, { width: 1920, height: 1080 }]) {
  test(`the host ends the game for everyone during a round at ${width}px`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await serveApi(page)
    await page.goto('/host/sessions/10')
    const bar = page.getByRole('banner')
    const endGame = bar.getByRole('button', { name: 'End game' })
    const shot = async (name: string) => {
      if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`${name}-${width}.png`) })
    }

    // The bar is fullest in the lobby with Sound settings active.
    if (width < 768) await page.getByRole('button', { name: 'Open game menu' }).click()
    else await bar.getByRole('button', { name: 'Sound settings' }).click()
    await page.getByRole('switch', { name: 'Music' }).click()
    if (width >= 768) await page.keyboard.press('Escape')
    for (const dark of [false, true]) {
      await theme(page, dark)
      await settled(page)
      expect(await contrastFailures(endGame)).toEqual([])
      await shot(`bar-${dark ? 'dark' : 'light'}`)
    }
    expect((await endGame.boundingBox())!.height).toBeGreaterThanOrEqual(44)
    // The title keeps its room beside the buttons, and the menu's labels line up.
    expect(await bar.getByText('Graph basics').evaluate(title => title.scrollWidth <= title.clientWidth)).toBe(true)
    if (width < 768) {
      const labels = await page.getByTestId('projector-menu').getByRole('button').evaluateAll(buttons => buttons.map(button => {
        const range = document.createRange()
        range.selectNodeContents([...button.childNodes].find(node => node.nodeType === Node.TEXT_NODE) ?? button.querySelector('span') ?? button)
        return Math.round(range.getBoundingClientRect().left)
      }))
      expect(new Set(labels).size, `label positions ${labels}`).toBe(1)
    }
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    if (width < 768) await page.keyboard.press('Escape')

    await page.getByRole('button', { name: 'Start round 1' }).click()
    await expect(page.getByTestId('round-countdown')).toBeVisible()
    if (width < 768) await page.getByRole('button', { name: 'Open game menu' }).click()
    await endGame.click()

    const dialog = page.getByRole('alertdialog', { name: 'End this game for everyone?' })
    await expect(dialog).toContainText('Round 1 ends now too, and players still solving get 0 points for it.')
    await expect(dialog.getByRole('button', { name: 'Cancel' })).toBeFocused()
    for (const dark of [false, true]) {
      await theme(page, dark)
      await settled(page)
      expect(await contrastFailures(dialog.locator('h2, p, button'))).toEqual([])
      await shot(`end-game-${dark ? 'dark' : 'light'}`)
    }
    for (const button of await dialog.getByRole('button').all()) {
      expect((await button.boundingBox())!.height).toBeGreaterThanOrEqual(44)
      await expect(button).toBeInViewport({ ratio: 1 })
    }

    await dialog.getByRole('button', { name: 'End game' }).click()
    await expect(page.getByRole('heading', { name: 'This game has ended' })).toBeFocused()
    await expect(page.getByText('You ended Graph basics. Finished rounds are kept.')).toBeVisible()
    await expect(dialog).toBeHidden()
    await expect(endGame).toHaveCount(0)
    await expect(page).toHaveURL(/\/host\/sessions\/10$/)
    await shot('ended')
  })

  test(`the host is warned before a game closes after 8 hours at ${width}px`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await serveApi(page, players, { openUntil: new Date(Date.now() + 9.5 * 60_000).toISOString() })
    await page.goto('/host/sessions/10')
    const notice = page.getByTestId('idle-closing-notice')
    await expect(notice).toHaveText(/^No round has started for almost 8 hours\. This game closes in 9:\d\d\.$/)
    for (const dark of [false, true]) {
      await theme(page, dark)
      await settled(page)
      expect(await contrastFailures(notice.locator('p'))).toEqual([])
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
      if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`idle-${dark ? 'dark' : 'light'}-${width}.png`) })
    }
    await page.getByRole('button', { name: 'Start round 1' }).click()
    await expect(page.getByTestId('round-countdown')).toBeVisible()
    await expect(notice).toBeHidden()
  })
}
