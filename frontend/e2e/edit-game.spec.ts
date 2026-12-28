import { expect, test, type Page } from '@playwright/test'
import { mockHostLogin } from './auth-helpers'
import { contrastFailures, theme } from './theme-helpers'

// Fixture-backed: page.route answers the API, so these check the editor in a real browser,
// not the backend's behaviour.

function graph(nodeCount: number, connections: number[][]) {
  return {
    nodes: Array.from({ length: nodeCount }, (_, index) => ({ id: index + 1, label: index === 0 ? 'S' : index === nodeCount - 1 ? 'T' : String(index + 1) })),
    edges: connections.map(([from, to, capacity], index) => ({ id: index + 1, from, to, capacity })),
    source: 1,
    sink: nodeCount,
  }
}
const easy = graph(5, [[1, 2, 9], [2, 3, 3], [3, 4, 4], [4, 5, 9], [2, 4, 7], [3, 5, 7]])
const medium = graph(7, [[1, 2, 4], [2, 3, 12], [3, 4, 10], [4, 5, 2], [5, 6, 3], [6, 7, 5], [1, 5, 1], [1, 6, 4], [2, 7, 7], [2, 5, 15]])

const game = {
  id: 42, revision: 3, title: 'Graph basics', description: 'Warm-up for week 3',
  difficulty: 'EASY', mode: 'GUIDED', penaltiesEnabled: false, spectatingEnabled: true,
  createdAt: '2026-11-20T12:00:00Z', updatedAt: '2026-12-02T12:00:00Z',
  rounds: [{ roundNumber: 1, timeLimitMinutes: 8, problemId: 5 }, { roundNumber: 2, timeLimitMinutes: 10, problemId: 9 }],
}

/** Serves one saved game; returns what the editor sent (PUT bodies and DELETEs). */
async function serveApi(page: Page) {
  await mockHostLogin(page)
  const sent = { updates: [] as unknown[], deletes: 0 }
  let gone = false
  await page.route('**/api/game-configurations', route => route.fulfill({ json: gone ? [] : [game] }))
  await page.route('**/api/game-configurations/42', async route => {
    const method = route.request().method()
    if (method === 'PUT') {
      sent.updates.push(route.request().postDataJSON())
      await route.fulfill({ json: { ...game, revision: 4 } })
    } else if (method === 'DELETE') {
      sent.deletes += 1
      gone = true
      await route.fulfill({ status: 204 })
    } else {
      await route.fulfill({ json: game })
    }
  })
  await page.route('**/api/problems/*', route => {
    const id = Number(route.request().url().split('/').pop())
    return route.fulfill({ json: { id, difficulty: 'EASY', generatorVersion: 'dag-v1', requestedSeed: String(id), graph: easy, createdAt: '2026-11-20T12:00:00Z' } })
  })
  let previews = 0
  await page.route('**/api/problem-previews', async route => {
    previews += 1
    const { difficulty } = route.request().postDataJSON() as { difficulty: string }
    await route.fulfill({ json: { difficulty, generatorVersion: 'dag-v1', requestedSeed: String(previews), graph: medium } })
  })
  return sent
}

test('a host edits a time limit, changes the difficulty through its question, and saves', async ({ page, browserName }, testInfo) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  const sent = await serveApi(page)
  await page.goto('/host/games')
  await page.getByRole('link', { name: 'Edit Graph basics' }).click()

  const round1 = page.getByRole('group', { name: 'Round 1' })
  // The dev server compiles the editor on first use, which can take a while.
  await expect(round1.getByRole('textbox', { name: 'Time limit for round 1' })).toHaveValue('8', { timeout: 15_000 })
  await round1.getByRole('button', { name: 'Add 5 minutes to round 1' }).click()

  await page.getByRole('radio', { name: /Medium/ }).click()
  const ask = page.getByRole('alertdialog', { name: 'Change difficulty to Medium?' })
  await expect(ask).toContainText('Every round gets a new problem.')
  for (const dark of [false, true]) {
    await theme(page, dark)
    await page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished'))
    expect(await contrastFailures(ask.locator('h2, p, button'))).toEqual([])
    if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`edit-game-difficulty-${dark ? 'dark' : 'light'}.png`) })
  }
  await theme(page, false)
  await ask.getByRole('button', { name: 'Change and regenerate' }).click()
  await expect(page.getByRole('group', { name: 'Round 2' }).getByRole('img', { name: 'Network with 7 nodes and 10 edges' })).toBeVisible()
  await expect(round1.getByRole('img', { name: 'Network with 7 nodes and 10 edges' })).toBeVisible()

  await page.getByRole('button', { name: 'Save game' }).click()
  await expect(page.getByRole('status').filter({ hasText: 'Game saved' })).toBeVisible()
  expect(sent.updates).toEqual([expect.objectContaining({
    expectedRevision: 3,
    configuration: expect.objectContaining({
      difficulty: 'MEDIUM',
      rounds: [
        { roundNumber: 1, timeLimitMinutes: 13, problem: expect.objectContaining({ type: 'PREVIEW' }) },
        { roundNumber: 2, timeLimitMinutes: 10, problem: expect.objectContaining({ type: 'PREVIEW' }) },
      ],
    }),
  })])
})

test('a host deletes a game from its editor', async ({ page, browserName }, testInfo) => {
  const sent = await serveApi(page)
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await page.goto('/host/games/42/edit')
  await expect(page.getByRole('group', { name: 'Round 2' }).getByRole('img')).toBeVisible({ timeout: 15_000 })

  await page.getByRole('button', { name: 'Delete game' }).click()
  const dialog = page.getByRole('alertdialog', { name: 'Delete "Graph basics"?' })
  for (const dark of [false, true]) {
    await theme(page, dark)
    await page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished'))
    expect(await contrastFailures(dialog.locator('h2, p, button'))).toEqual([])
    if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`delete-game-${dark ? 'dark' : 'light'}.png`) })
  }
  await theme(page, false)
  await dialog.getByRole('button', { name: 'Delete game' }).click()

  await expect(page.getByRole('heading', { level: 1, name: 'My games' })).toBeVisible()
  await expect(page.getByRole('status').filter({ hasText: 'Game deleted' })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'No games yet' })).toBeVisible()
  await expect(page.getByRole('link', { name: 'Create game' })).toHaveCount(1)
  expect(sent.deletes).toBe(1)
})

test('validates character and time limits and confirms removing a round inline', async ({ page, browserName }, testInfo) => {
  await serveApi(page)
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await page.goto('/host/games/42/edit')
  const round1 = page.getByRole('group', { name: 'Round 1' })
  const round2 = page.getByRole('group', { name: 'Round 2' })
  await expect(round2.getByRole('img')).toBeVisible({ timeout: 15_000 })

  await expect(page.getByText('12 / 100')).toBeVisible()
  await expect(page.getByText('18 / 500')).toBeVisible()

  const minutes = round1.getByRole('textbox', { name: 'Time limit for round 1' })
  await minutes.fill('125')
  await page.keyboard.press('Tab')
  await expect(round1.getByText('Enter a whole number of minutes from 1 to 120.')).toBeVisible()
  await minutes.fill('10')

  await round2.getByRole('button', { name: 'Remove round' }).click()
  const confirm = round2.getByRole('group', { name: 'Confirm removing round 2' })
  await expect(confirm.getByText('Remove round 2?')).toBeVisible()
  for (const dark of [false, true]) {
    await theme(page, dark)
    await page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished'))
    expect(await contrastFailures(confirm.locator('p, button'))).toEqual([])
    if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`remove-round-inline-${dark ? 'dark' : 'light'}.png`) })
  }
  await theme(page, false)

  await confirm.getByRole('button', { name: 'Remove round' }).click()
  await expect(page.getByRole('heading', { name: 'Rounds (1 of 3)' })).toBeVisible()
})
