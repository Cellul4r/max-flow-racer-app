import type { ReactNode } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { getGetMyLobbyQueryKey } from '@/api/generated/live-sessions/live-sessions'
import type { Problem } from '@/features/gameplay/rules/attempt'
import { activeMoves, visibleHistory } from '@/features/gameplay/rules/attempt'
import { ruleExamples } from '@/features/gameplay/rules/ruleExamples'
import { testOrigin, useTestApiOrigin } from '@/test/render'
import { roundServer } from '@/test/roundServer'
import { server } from '@/test/server'
import { useRoundAttempt } from './useRoundAttempt'

const { graph, moves } = ruleExamples
const [first, second, third, wrong] = [moves['S-2-T'], moves['S-3-T'], moves['S-2-3-T last'], moves['S-2-T with a wrong number']]
const rightAnswer = { flow: 5, sourceSide: [1], cutEdges: [1, 2] }
const url = `${testOrigin}/api/seats/me/rounds/2/attempt`
type Sent = { action: string; clientActionId: string; expectedRevision: number; expectedHead?: number }

/** Round 2 with a server. `fail` may answer, or drop the answer, in place of the server's own. */
async function open({ mode = 'GUIDED' as 'GUIDED' | 'CHALLENGE', before = [] as (typeof first)[], connected = true } = {}) {
  const round = roundServer({ graph, mode })
  for (const move of before) round.elsewhere('moves', { move })
  const sent: Sent[] = []
  const reads = { count: 0, answer: null as null | (() => Response | Promise<Response>) }
  const box = { fail: null as null | ((reply: ReturnType<typeof round.post>, tries: number) => Response | Promise<Response> | undefined) }
  server.use(
    http.get(url, () => {
      reads.count += 1
      return reads.answer ? reads.answer() : HttpResponse.json(round.view())
    }),
    http.post(`${url}/:action`, async ({ request, params }) => {
      const body = await request.json() as Sent
      sent.push({ ...body, action: String(params.action) })
      // The server does its work also when the answer gets lost afterwards.
      const reply = round.post(String(params.action), body as never)
      return await box.fail?.(reply, sent.length) ?? HttpResponse.json(reply.body, { status: reply.status })
    }),
  )
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const lobbyRead = vi.spyOn(client, 'invalidateQueries')
  const wrapper = ({ children }: { children: ReactNode }) => <QueryClientProvider client={client}>{children}</QueryClientProvider>
  const hook = renderHook(
    (props: { connected?: boolean; sessionId?: number }) => useRoundAttempt({ sessionId: 10, roundNumber: 2, connected: true, ...props }),
    { wrapper, initialProps: { connected } },
  )
  return {
    round, sent, reads, box, hook: { ...hook, wrapper },
    now: () => hook.result.current,
    ready: () => waitFor(() => expect(hook.result.current.attempt).toBeDefined()),
    lobbyReads: () => lobbyRead.mock.calls.filter(([filters]) => JSON.stringify(filters?.queryKey) === JSON.stringify(getGetMyLobbyQueryKey())).length,
    /** Does something whose answer comes later. `outcome` is undefined until then. */
    starts(action: (actions: ReturnType<typeof useRoundAttempt>['actions']) => Promise<Problem | null>) {
      const started = { outcome: undefined as Problem | null | undefined }
      act(() => { void action(hook.result.current.actions).then(outcome => { started.outcome = outcome }) })
      return started
    },
    /** Does something and waits for its answer. */
    async does(action: (actions: ReturnType<typeof useRoundAttempt>['actions']) => Promise<Problem | null>) {
      let problem: Problem | null = null
      await act(async () => { problem = await action(hook.result.current.actions) })
      return problem
    },
  }
}

const lost = () => HttpResponse.error()
const pass = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms))

describe('useRoundAttempt', () => {
  useTestApiOrigin()
  // The page waits 1, 2, 4 and 5 seconds between its tries; the tests don't.
  beforeEach(() => { vi.useFakeTimers({ shouldAdvanceTime: true, toFake: ['setTimeout', 'clearTimeout'] }) })
  afterEach(() => { vi.useRealTimers() })

  describe('reading the attempt', () => {
    it('waits when the page is a moment ahead of the server', async () => {
      const { reads, now, ready, round } = await open()
      let early = true
      reads.answer = () => early ? HttpResponse.json({ message: "This round hasn't started yet." }, { status: 409 }) : HttpResponse.json(round.view())
      await waitFor(() => expect(reads.count).toBeGreaterThan(1))
      expect(now().attempt).toBeUndefined()
      expect(now().failed).toBe(false)

      early = false
      await ready()
    })

    it('says when it does not work, and can be asked again', async () => {
      const { reads, now, ready } = await open()
      reads.answer = lost
      await pass(10_000)
      await waitFor(() => expect(now().failed).toBe(true))

      reads.answer = null
      act(() => now().readAgain())
      await ready()
      expect(now().failed).toBe(false)
    })

    it('reads again by itself once the connection is back', async () => {
      const { reads, hook, ready } = await open()
      await ready()
      hook.rerender({ connected: false })
      expect(reads.count).toBe(1)
      hook.rerender({ connected: true })
      await waitFor(() => expect(reads.count).toBe(2))
    })

    it('never shows the network of the game before', async () => {
      const { hook, ready, reads } = await open({ before: [first] })
      await ready()
      reads.answer = () => new Promise(() => {})
      hook.unmount()
      const other = renderHook(() => useRoundAttempt({ sessionId: 11, roundNumber: 2, connected: true }), { wrapper: hook.wrapper })
      expect(other.result.current.attempt).toBeUndefined()
    })

    it('lets the lobby find out why there is no seat or no round', async () => {
      const { reads, lobbyReads } = await open()
      reads.answer = () => HttpResponse.json({ message: "You're not in this game." }, { status: 401 })
      await waitFor(() => expect(lobbyReads()).toBeGreaterThan(0))
    })
  })

  describe('sending an action', () => {
    it('shows the new position from the reply, without reading the attempt again', async () => {
      const { does, now, ready, sent, reads } = await open()
      await ready()

      expect(await does(actions => actions.saveMove(first))).toBeNull()
      expect(await does(actions => actions.saveMove(second))).toBeNull()

      expect(activeMoves(now().attempt!)).toEqual([first, second])
      expect(sent.map(({ action, expectedRevision, expectedHead }) => [action, expectedRevision, expectedHead])).toEqual([['moves', 0, undefined], ['moves', 1, 1]])
      expect(sent[0].clientActionId).not.toBe(sent[1].clientActionId)
      expect(reads.count).toBe(1)
      expect(now().movedOn).toBe(0)
    })

    it('has every other action too', async () => {
      const { does, now, ready, sent } = await open({ mode: 'CHALLENGE', before: [first, second] })
      await ready()
      const shown = () => visibleHistory(now().attempt!).map(({ step, undone }) => [step, undone])

      await does(actions => actions.undo())
      expect(shown()).toEqual([[1, false], [2, true]])
      await does(actions => actions.redo())
      expect(shown()).toEqual([[1, false], [2, false]])
      await does(actions => actions.continueFrom(1))
      expect(shown()).toEqual([[1, false], [2, true]])
      await does(actions => actions.continueFrom(null))
      expect(shown()).toEqual([[1, true], [2, true]])
      await does(actions => actions.restart())
      expect(shown()).toEqual([])
      expect(sent.map(({ action }) => action)).toEqual(['undo', 'redo', 'move-to-step', 'move-to-step', 'restart'])
    })

    it('sends the same action again after a lost answer, and the server counts it once', async () => {
      const { starts, now, ready, sent, box, round } = await open()
      await ready()
      box.fail = (_, tries) => tries < 4 ? lost() : undefined

      const saving = starts(actions => actions.saveMove(first))
      await waitFor(() => expect(sent).toHaveLength(1))
      await pass(900)
      expect(sent).toHaveLength(1)
      await pass(200)
      await waitFor(() => expect(sent).toHaveLength(2))
      await pass(2_000)
      await waitFor(() => expect(sent).toHaveLength(3))
      expect(saving.outcome).toBeUndefined()
      await pass(4_000)

      await waitFor(() => expect(saving.outcome).toBeNull())
      expect(new Set(sent.map(({ clientActionId }) => clientActionId)).size).toBe(1)
      expect(round.view()).toMatchObject({ revision: 1, history: [{ step: 1 }] })
      expect(activeMoves(now().attempt!)).toEqual([first])
    })

    it('does the same when the server is down or never answers', async () => {
      const { starts, ready, sent, box, round } = await open({ mode: 'CHALLENGE' })
      await ready()
      // The browser's own clock can't be moved on, so the 8 seconds end at once here.
      const waits = vi.spyOn(AbortSignal, 'timeout').mockImplementationOnce(() => AbortSignal.abort(new DOMException('Too late', 'TimeoutError')))
      box.fail = (_, tries) => tries === 1 ? HttpResponse.json({ message: 'Unexpected server error' }, { status: 503 }) : undefined

      const answering = starts(actions => actions.submitAnswer(rightAnswer))
      await pass(1_100)
      await waitFor(() => expect(sent).toHaveLength(1))
      await pass(2_100)
      await waitFor(() => expect(answering.outcome).toEqual({ part: 'FLOW', message: 'The flow is not maximum.' }))

      expect(waits).toHaveBeenCalledWith(8_000)
      expect(sent).toHaveLength(2)
      expect(round.view().incorrectFinalSubmissions).toBe(1)
      waits.mockRestore()
    })

    it('stops trying once the page of the round is gone', async () => {
      const { starts, ready, sent, box, hook } = await open()
      await ready()
      box.fail = lost
      starts(actions => actions.saveMove(first))
      await waitFor(() => expect(sent).toHaveLength(1))

      hook.unmount()
      await pass(20_000)
      expect(sent).toHaveLength(1)
    })
  })

  describe('when the server refuses', () => {
    it('leads to the field that is wrong, and changes nothing', async () => {
      const { does, now, ready, reads } = await open({ before: [second] })
      await ready()

      expect(await does(actions => actions.saveMove(wrong))).toEqual({
        step: 'RESIDUALS', edge: { edge: 1, direction: 'FORWARD' }, message: 'Edge S->2 is on the path: subtract the bottleneck (2) from its capacity.',
      })
      expect(activeMoves(now().attempt!)).toEqual([second])
      expect(reads.count).toBe(1)
    })

    it('names the part of a wrong final answer, and counts it', async () => {
      const { does, now, ready } = await open({ mode: 'CHALLENGE', before: [wrong] })
      await ready()

      expect(await does(actions => actions.submitAnswer(rightAnswer))).toEqual({ part: 'MOVES', message: 'One of your moves is incorrect.' })
      expect(now().view).toMatchObject({ incorrectFinalSubmissions: 1, status: 'SOLVING', revision: 2 })
    })

    it('shows the newest position after the player went on in another tab', async () => {
      const { does, now, ready, round } = await open({ before: [first] })
      await ready()
      round.elsewhere('moves', { move: second })

      expect(await does(actions => actions.undo())).toEqual({ message: 'Your game has changed. Reload to continue.' })
      await waitFor(() => expect(activeMoves(now().attempt!)).toEqual([first, second]))
      expect(now().movedOn).toBe(1)
    })

    it('says how long to wait after going too fast, keeps the position, and lets the same move through later', async () => {
      const { does, now, ready, sent } = await open({ before: [second] })
      await ready()
      const refused = { message: "You're going too fast. Please try again in 1 second." }
      server.use(http.post(`${url}/:action`, () => HttpResponse.json(refused, { status: 429 }), { once: true }))

      expect(await does(actions => actions.saveMove(first))).toEqual(refused)
      expect(activeMoves(now().attempt!)).toEqual([second])
      expect(sent).toEqual([])

      expect(await does(actions => actions.saveMove(first))).toBeNull()
      expect(activeMoves(now().attempt!)).toEqual([second, first])
    })

    it('reads the lobby again when the round is over or the seat is gone', async () => {
      const { does, ready, box, lobbyReads } = await open()
      await ready()
      box.fail = () => HttpResponse.json({ message: 'This round has ended.' }, { status: 409 })
      expect(await does(actions => actions.saveMove(first))).toEqual({ message: 'This round has ended.' })
      expect(lobbyReads()).toBe(1)

      box.fail = () => HttpResponse.json({ message: "You're not in this game. Enter the game PIN to join." }, { status: 401 })
      await does(actions => actions.saveMove(second))
      expect(lobbyReads()).toBe(2)
    })
  })

  describe('other tabs and slow answers', () => {
    it('notices another tab when the player comes back to this one', async () => {
      const { now, ready, round } = await open({ before: [first] })
      await ready()
      round.elsewhere('undo')
      act(() => { document.dispatchEvent(new Event('visibilitychange', { bubbles: true })) })

      await waitFor(() => expect(now().movedOn).toBe(1))
      expect(activeMoves(now().attempt!)).toEqual([])
    })

    // The connection comes back before the next try, and the server had saved the move the first time.
    it("doesn't take the player's own move for another tab's", async () => {
      const { starts, now, ready, sent, box, hook, reads } = await open()
      await ready()
      box.fail = (_, tries) => tries === 1 ? lost() : undefined
      const saving = starts(actions => actions.saveMove(first))
      await waitFor(() => expect(sent).toHaveLength(1))
      hook.rerender({ connected: false })
      hook.rerender({ connected: true })
      act(() => { document.dispatchEvent(new Event('visibilitychange', { bubbles: true })) })
      await pass(1_100)

      await waitFor(() => expect(saving.outcome).toBeNull())
      expect(now().movedOn).toBe(0)
      expect(activeMoves(now().attempt!)).toEqual([first])
      expect(reads.count).toBe(1)
    })

    it('never goes back to an older position when a read was slow', async () => {
      const { does, now, ready, round, reads } = await open()
      await ready()
      const old = round.view()
      let arrive = () => {}
      reads.answer = () => new Promise(resolve => { arrive = () => resolve(HttpResponse.json(old)) })
      act(() => now().readAgain())
      await waitFor(() => expect(reads.count).toBe(2))
      await does(actions => actions.saveMove(first))
      arrive()
      await pass(100)

      expect(activeMoves(now().attempt!)).toEqual([first])
      expect(now().movedOn).toBe(0)
    })
  })

  it('reads the finish time after the right answer', async () => {
    const { does, now, ready, reads, round } = await open({ before: [first, second, third] })
    await ready()

    expect(await does(actions => actions.submitAnswer(rightAnswer))).toBeNull()
    expect(now().view!.status).toBe('VERIFIED_FINISHED')
    await waitFor(() => expect(now().view!.finishedAt).toBe(round.view().finishedAt))
    expect(reads.count).toBe(2)
    expect(now().movedOn).toBe(0)
  })
})
