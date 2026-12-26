import { useState } from 'react'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { onlineManager } from '@tanstack/react-query'
import { delay, http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { GenerateProblemPreviewRequest } from '@/api/generated/models'
import { easyGraph, hardGraph } from '@/test/networks'
import { renderWithProviders, testOrigin, useTestApiOrigin } from '@/test/render'
import { server } from '@/test/server'
import { NewNetwork } from './NewNetwork'

const url = `${testOrigin}/api/problem-previews`
const FAILED = "A new network couldn't be loaded. Yours is still here."

/** Answers each request in turn; the last answer stays. Returns the levels asked for. */
function serve(...answers: (() => Response | Promise<Response>)[]) {
  const asked: string[] = []
  server.use(http.post(url, async ({ request }) => {
    asked.push((await request.json() as GenerateProblemPreviewRequest).difficulty)
    return answers[Math.min(asked.length, answers.length) - 1]() as Response
  }))
  return asked
}
const network = (graph = hardGraph) => HttpResponse.json({ difficulty: 'HARD', requestedSeed: '7', generatorVersion: 'dag-v1', graph })
const broken = () => HttpResponse.json({ message: 'no' }, { status: 500 })

function open({ clears = false } = {}) {
  const onNetwork = vi.fn()
  function Page() {
    const [shown, setShown] = useState(false)
    return (
      <>
        <button onClick={() => setShown(true)}>Open it</button>
        <NewNetwork open={shown} onOpenChange={setShown} clears={clears} onNetwork={graph => { onNetwork(graph); setShown(false) }} whenGone={() => null} />
      </>
    )
  }
  renderWithProviders(<Page />)
  return onNetwork
}
const openIt = async () => {
  await userEvent.click(screen.getByRole('button', { name: 'Open it' }))
  return within(await screen.findByRole('dialog', { name: 'New network' }))
}

describe('New network', () => {
  useTestApiOrigin()
  afterEach(() => onlineManager.setOnline(true))

  describe('the window', () => {
    it('asks only for the level, and opens a network of that level at once', async () => {
      const asked = serve(() => network())
      const onNetwork = open()
      const dialog = await openIt()

      expect(dialog.getByText('Choose a level.')).toBeInTheDocument()
      expect(dialog.getAllByRole('button').map(button => button.textContent)).toEqual([
        'Easy5 nodes, 6 edges', 'Medium7 nodes, 10 edges', 'Hard9 nodes, 15 edges', 'Close',
      ])
      await userEvent.click(dialog.getByRole('button', { name: /^Hard/ }))

      await waitFor(() => expect(onNetwork).toHaveBeenCalledExactlyOnceWith(hardGraph))
      expect(asked).toEqual(['HARD'])
      await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    })

    it('says when the moves will be cleared', async () => {
      open({ clears: true })
      expect((await openIt()).getByText('Choose a level. Your moves here are cleared.')).toBeInTheDocument()
    })
  })

  describe('when no network comes', () => {
    it('says that the old one is still here, and tries the same level again', async () => {
      const asked = serve(broken, () => network())
      const onNetwork = open()
      const dialog = await openIt()
      await userEvent.click(dialog.getByRole('button', { name: /^Medium/ }))

      expect(await dialog.findByRole('alert')).toHaveTextContent(FAILED)
      expect(onNetwork).not.toHaveBeenCalled()
      await userEvent.click(dialog.getByRole('button', { name: 'Try again' }))

      await waitFor(() => expect(onNetwork).toHaveBeenCalledOnce())
      expect(asked).toEqual(['MEDIUM', 'MEDIUM'])
    })

    it('says so as well when the answer has no network in it', async () => {
      serve(() => HttpResponse.json({ difficulty: 'EASY' }))
      const onNetwork = open()
      const dialog = await openIt()
      await userEvent.click(dialog.getByRole('button', { name: /^Easy/ }))
      expect(await dialog.findByRole('alert')).toHaveTextContent(FAILED)
      expect(onNetwork).not.toHaveBeenCalled()
    })

    it('says so at once on a phone without a connection, and does not wait for one', async () => {
      onlineManager.setOnline(false)
      serve(() => HttpResponse.error())
      open()
      const dialog = await openIt()
      await userEvent.click(dialog.getByRole('button', { name: /^Easy/ }))
      expect(await dialog.findByRole('alert')).toHaveTextContent(FAILED)
    })

    it('has forgotten it when it is opened again', async () => {
      serve(broken)
      open()
      const dialog = await openIt()
      await userEvent.click(dialog.getByRole('button', { name: /^Easy/ }))
      await dialog.findByRole('alert')
      await userEvent.click(dialog.getByRole('button', { name: 'Close' }))
      await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
      expect((await openIt()).queryByRole('alert')).not.toBeInTheDocument()
    })
  })

  it('keeps the old network when it is closed while the new one is still loading', async () => {
    let arrive = () => {}
    const answered = new Promise<void>(resolve => { arrive = resolve })
    serve(async () => {
      await answered
      return network(easyGraph)
    })
    const onNetwork = open()
    const dialog = await openIt()
    await userEvent.click(dialog.getByRole('button', { name: /^Easy/ }))
    expect(dialog.getByRole('button', { name: /^Easy/ })).toHaveAttribute('aria-busy', 'true')
    expect(dialog.getByRole('button', { name: /^Hard/ })).toBeDisabled()
    await userEvent.click(dialog.getByRole('button', { name: 'Close' }))

    const received = new Promise<void>(resolve => server.events.on('response:mocked', () => resolve()))
    arrive()
    await received
    await delay(40)
    expect(onNetwork).not.toHaveBeenCalled()
    // Back on the button that opened it.
    expect(screen.getByRole('button', { name: 'Open it' })).toHaveFocus()
  })
})
