import { expect, test, type Page } from '@playwright/test'
import { network } from '../src/features/playground/network'
import { roundServer } from '../src/test/roundServer'
import { board } from './board'
import { serveLive } from './live-helpers'
import { contrastFailures, theme } from './theme-helpers'

// Fixture-backed: page.route answers the HTTP API and serveLive plays the STOMP broker.
const names = ['SpeedyFlow15', 'Alex', 'Nora', 'MinCutKing', 'WWWWWWWWWWWWWWW', 'Bottleneck', 'ZeroEdge']
const avatars = ['CIRCLE', 'SQUARE', 'TRIANGLE', 'DIAMOND', 'PENTAGON', 'HEXAGON', 'STAR', 'CROSS'] as const
const topic = '/topic/games/10'

async function serveLobby(page: Page) {
  const seat = { playerId: 1, sessionId: 10, nickname: 'SpeedyFlow15', avatar: 'CIRCLE' as string }
  const state = {
    seated: true,
    lobby: {
      state: 'LOBBY',
      rounds: [{ roundNumber: 1, timeLimitMinutes: 8, state: 'PENDING' }, { roundNumber: 2, timeLimitMinutes: 8, state: 'PENDING' }],
    } as { state: string; rounds: object[]; hostAwaySince?: string; closesAt?: string; sessionId?: number; title?: string },
  }
  await page.route('**/api/seats/me', route => {
    if (route.request().method() === 'DELETE') {
      state.seated = false
      return route.fulfill({ status: 204 })
    }
    if (!state.seated) return route.fulfill({ status: 401, json: { message: 'Not in a game', errors: [] } })
    return route.fulfill({
      json: {
        sessionId: 10, title: 'Graph basics', serverTime: new Date().toISOString(), me: seat, ...state.lobby,
        players: names.map((nickname, index) => ({ playerId: index + 1, nickname, avatar: index === 0 ? seat.avatar : avatars[index] })),
      },
    })
  })
  await page.route('**/api/seats/me/avatar', route => {
    seat.avatar = route.request().postDataJSON().avatar
    return route.fulfill({ json: seat })
  })
  return state
}

const settled = (page: Page) =>
  page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished'))

for (const width of [320, 390, 1440]) {
  test(`the lobby and avatar picker fit and stay readable at ${width}px`, async ({ page, browserName }, testInfo) => {
    const height = width === 1440 ? 900 : 700
    await page.setViewportSize({ width, height })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    const state = await serveLobby(page)
    const live = await serveLive(page)
    await page.goto('/lobby')
    await expect(page.getByRole('region', { name: 'You' })).toContainText('SpeedyFlow15')
    await expect.poll(live.topics).toEqual([topic])
    const away = { hostAwaySince: new Date().toISOString(), closesAt: new Date(Date.now() + 300_000).toISOString() }
    Object.assign(state.lobby, away)
    live.send(topic, 'HOST_AWAY', away)
    await expect(page.getByText(/Waiting for the host…/)).toBeVisible()

    const check = async (name: string, selector: string) => {
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
      for (const dark of [false, true]) {
        await theme(page, dark)
        await settled(page)
        expect(await contrastFailures(page.locator(selector))).toEqual([])
        if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`${name}-${dark ? 'dark' : 'light'}-${width}.png`) })
      }
      await theme(page, false)
    }
    await check('player-lobby', 'header p, [role=status], main h1, main h2, main p, main li span, main button')

    await page.getByRole('button', { name: 'Change avatar' }).click()
    const picker = page.getByRole('dialog', { name: 'Choose your avatar' })
    await check('avatar-picker', '[role=dialog] h2, [role=dialog] p, [role=dialog] button')
    expect(await picker.getByRole('radio').evaluateAll(radios => ({
      avatarWidths: new Set(radios.map(radio => Math.round(radio.querySelector('[data-testid^=player-avatar]')!.getBoundingClientRect().width))).size,
      // The tick hangs over the corner on purpose, so only the names are measured.
      spilling: radios.filter(radio => {
        const name = document.createRange()
        name.selectNodeContents([...radio.querySelectorAll('span')].find(span => span.textContent === radio.ariaLabel)!)
        const [text, tile] = [name.getBoundingClientRect(), radio.getBoundingClientRect()]
        return text.left < tile.left || text.right > tile.right
      }).map(radio => radio.ariaLabel),
    }))).toEqual({ avatarWidths: 1, spilling: [] })
    const box = (await picker.boundingBox())!
    // A sheet along the bottom of a phone, a centred dialog on a desktop.
    if (width < 640) {
      expect(Math.round(box.y + box.height)).toBe(height)
      expect(Math.round(box.width)).toBe(width)
    } else {
      expect(Math.abs(box.y + box.height / 2 - height / 2)).toBeLessThan(2)
    }
    await picker.getByRole('radio', { name: '6-7 Node' }).focus()
    await page.keyboard.press('ArrowRight', { delay: 50 })
    await expect(picker.getByRole('radio', { name: 'Sigma Bottleneck' })).toBeChecked()
    await picker.getByRole('button', { name: 'Done' }).click()
    await expect(picker).toBeHidden()
    await expect(page.getByRole('region', { name: 'You' }).getByTestId('player-avatar-SQUARE')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Change avatar' })).toBeFocused()
  })
}

for (const width of [320, 390, 1440]) {
  test(`a player leaves the lobby for good at ${width}px`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height: width === 1440 ? 900 : 700 })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await serveLobby(page)
    const live = await serveLive(page)
    let connections = 0
    page.on('websocket', socket => { if (socket.url().endsWith('/api/live')) connections += 1 })
    await page.goto('/lobby')
    await expect.poll(live.topics).toEqual([topic])
    const connectedBefore = connections

    const check = async (name: string, selector: string) => {
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
      for (const dark of [false, true]) {
        await theme(page, dark)
        await settled(page)
        expect(await contrastFailures(page.locator(selector))).toEqual([])
        if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`${name}-${dark ? 'dark' : 'light'}-${width}.png`) })
      }
      await theme(page, false)
    }
    const leave = page.getByRole('banner').getByRole('button', { name: 'Leave' })
    // The game's title keeps its room beside the button, and the button is big enough for a thumb.
    expect(await page.getByRole('banner').getByText('Graph basics').evaluate(title => title.scrollWidth <= title.clientWidth)).toBe(true)
    expect((await leave.boundingBox())!.height).toBeGreaterThanOrEqual(44)
    await check('leave-button', 'header p, header button')

    await leave.focus()
    await page.keyboard.press('Enter')
    const question = page.getByRole('alertdialog', { name: 'Leave this game?' })
    await expect(question.getByRole('button', { name: 'Cancel' })).toBeFocused()
    await check('leave-question', '[role=alertdialog] h2, [role=alertdialog] p, [role=alertdialog] button')
    await page.keyboard.press('Escape')
    await expect(question).toBeHidden()
    await expect(leave).toBeFocused()

    await leave.click()
    await question.getByRole('button', { name: 'Leave' }).click()
    await expect(page).toHaveURL(/\/join$/)
    await expect(page.getByText('You left Graph basics.')).toBeVisible()
    await expect(page.getByRole('textbox', { name: 'Game PIN' })).toBeVisible()
    await expect(page.getByRole('link', { name: 'Return to game' })).toHaveCount(0)
    if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`left-${width}.png`) })

    // Nothing connects again in the background: the client would try after 1 second.
    await page.waitForTimeout(1_500)
    expect(connections).toBe(connectedBefore)
    // The lobby is not behind the Back button, and opening it by hand asks for the PIN.
    await page.goto('/lobby')
    await expect(page.getByText("You're not in this game. Enter the game PIN to join.")).toBeVisible()
  })
}

test('the host starting a round closes the picker, counts down, and opens the network', async ({ page, browserName }, testInfo) => {
  await page.setViewportSize({ width: 390, height: 844 })
  const state = await serveLobby(page)
  const live = await serveLive(page)
  await page.route('**/api/seats/me/rounds/1/attempt', route => route.fulfill({ json: roundServer({ graph: network }).view() }))
  await page.goto('/lobby')
  await expect.poll(live.topics).toEqual([topic])
  await page.getByRole('button', { name: 'Change avatar' }).click()
  await expect(page.getByRole('dialog')).toBeVisible()

  const round = {
    roundNumber: 1, timeLimitMinutes: 8, state: 'COUNTDOWN',
    startedAt: new Date(Date.now() + 3_000).toISOString(), deadlineAt: new Date(Date.now() + 483_000).toISOString(),
  }
  state.lobby = { state: 'IN_ROUND', rounds: [round] }
  live.send(topic, 'COUNTDOWN_STARTED', round)
  await expect(page.getByRole('dialog')).toHaveCount(0)
  await expect(page.getByTestId('round-countdown')).toHaveText(/^[123]$/)
  if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath('player-countdown.png') })
  await expect(board(page)).toBeVisible()
})

test('a removed player is told, stops reconnecting, and is not offered the game again', async ({ page }) => {
  const state = await serveLobby(page)
  const live = await serveLive(page)
  let connections = 0
  page.on('websocket', socket => { if (socket.url().endsWith('/api/live')) connections += 1 })
  await page.goto('/lobby')
  await expect.poll(live.topics).toEqual([topic])
  const before = connections
  state.seated = false
  live.refuse('You were removed from this game.')
  await expect(page.getByRole('heading', { name: 'The host removed you from this game' })).toBeVisible()
  // The client would try again after 1 second.
  await page.waitForTimeout(2_600)
  expect(connections).toBe(before)

  await page.getByRole('link', { name: 'Join a game' }).click()
  await expect(page.getByRole('textbox', { name: 'Game PIN' })).toBeVisible()
  await expect(page.getByRole('link', { name: 'Return to game' })).toHaveCount(0)
})

test('a lost connection counts down, stays in view, and catches up once it is back', async ({ page, browserName }, testInfo) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await page.emulateMedia({ reducedMotion: 'reduce' })
  const state = await serveLobby(page)
  const live = await serveLive(page)
  await page.goto('/lobby')
  await expect.poll(live.topics).toEqual([topic])
  const banner = page.getByTestId('connection-banner')
  await expect(banner).toBeHidden()

  live.drop()
  await expect(banner).toContainText(/Connection lost — reconnecting in [1-9]…/)
  for (const dark of [false, true]) {
    await theme(page, dark)
    await settled(page)
    expect(await contrastFailures(banner.locator('p'))).toEqual([])
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`player-lost-${dark ? 'dark' : 'light'}.png`) })
  }
  await page.evaluate(() => window.scrollTo(0, document.body.scrollHeight))
  await expect(banner).toBeInViewport({ ratio: 1 })
  const [header, bar] = [(await page.getByRole('banner').boundingBox())!, (await banner.boundingBox())!]
  expect(Math.round(bar.y)).toBeGreaterThanOrEqual(Math.round(header.y + header.height))

  // Missed while the connection was down, so the page has to read it.
  Object.assign(state.lobby, { state: 'BETWEEN_ROUNDS', rounds: [{ roundNumber: 1, timeLimitMinutes: 8, state: 'ENDED' }, { roundNumber: 2, timeLimitMinutes: 8, state: 'PENDING' }] })
  live.restore()
  await expect(banner).toHaveText('Reconnected', { timeout: 11_000 })
  await expect(page.getByRole('heading', { name: 'Round 1 finished' })).toBeVisible()
  expect(live.topics()).toEqual([topic])
  await expect(banner).toBeHidden()
})

test('a tab left on the old lobby says the player joined another game and opens it', async ({ page, browserName }, testInfo) => {
  await page.setViewportSize({ width: 390, height: 844 })
  const state = await serveLobby(page)
  const live = await serveLive(page)
  await page.goto('/lobby')
  await expect.poll(live.topics).toEqual([topic])

  Object.assign(state.lobby, { sessionId: 11, title: 'Min cuts' })
  live.refuse('You were removed from this game.')
  await expect(page.getByRole('heading', { name: 'You joined another game' })).toBeVisible()
  if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath('player-other-game.png') })
  await page.getByRole('button', { name: 'Go to your game' }).click()
  await expect(page.getByText('Min cuts')).toBeVisible()
  await expect(page.getByRole('region', { name: 'You' })).toBeVisible()
  await expect.poll(live.topics).toEqual(['/topic/games/11'])
})
