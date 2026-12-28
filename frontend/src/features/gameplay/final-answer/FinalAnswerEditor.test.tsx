import { useState } from 'react'
import type { ComponentProps } from 'react'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { startAttempt, submitFinalAnswer, submitMove } from '../rules/attempt'
import type { Attempt } from '../rules/attempt'
import { FinalAnswerEditor } from './FinalAnswerEditor'
import { ruleExamples } from '../rules/ruleExamples'
import { useFinalAnswer } from './useFinalAnswer'

const { graph, moves } = ruleExamples
const label = (id: number) => graph.nodes.find(node => node.id === id)!.label

function after(names: string[]): Attempt {
  return names.reduce((attempt, name) => {
    const result = submitMove(attempt, moves[name])
    if ('problem' in result) throw new Error(result.problem.message)
    return result.attempt
  }, startAttempt(graph, 'CHALLENGE'))
}

/** The panel with a button per node and edge in place of the board, checked in the browser like the playground. */
function Practice({ start, ...round }: { start: Attempt } & Partial<ComponentProps<typeof FinalAnswerEditor>>) {
  const [attempt, setAttempt] = useState(start)
  const answer = useFinalAnswer(attempt, sent => {
    const result = submitFinalAnswer(attempt, sent)
    if ('problem' in result) return result.problem
    setAttempt(result.attempt)
    return null
  })
  return (
    <>
      {graph.nodes.map(({ id }) => <button key={id} onClick={() => answer.tapNode(id)}>node {label(id)}</button>)}
      {graph.edges.map(({ id, from, to }) => <button key={id} onClick={() => answer.tapEdge(id)}>edge {label(from)} to {label(to)}</button>)}
      {answer.stage ? <FinalAnswerEditor answer={answer} {...round} /> : <button onClick={answer.open}>Submit solution</button>}
      {attempt.status === 'VERIFIED_FINISHED' ? <p>Finished</p> : null}
    </>
  )
}

async function open(names = ['S-2-T', 'S-3-T', 'S-2-3-T last'], round: Partial<ComponentProps<typeof FinalAnswerEditor>> = {}) {
  const user = userEvent.setup()
  render(<Practice start={after(names)} {...round} />)
  const press = (name: string) => user.click(screen.getByRole('button', { name }))
  await press('Submit solution')
  return {
    user, press,
    /** From the first step to the summary. */
    fill: async (flow: string, nodes: string[], edges: string[]) => {
      await user.keyboard(`${flow}{Enter}`)
      for (const node of nodes) await press(`node ${node}`)
      await press('Next')
      for (const edge of edges) await press(`edge ${edge}`)
      await press('Submit final answer')
    },
  }
}

const panel = () => screen.getByRole('region', { name: 'Final answer' })
const flow = () => screen.getByRole('textbox', { name: 'What is the maximum flow?' })
const step = () => within(screen.getByRole('list', { name: 'Steps of the final answer' })).getAllByRole('listitem').find(item => item.getAttribute('aria-current') === 'step')
const buttons = () => within(panel()).getAllByRole('button').map(button => button.textContent)
const rightCut = ['S to 3', '2 to 3', '2 to T']

describe('FinalAnswerEditor', () => {
  it('asks one thing at a time, with the way back beside the way on', async () => {
    const { user, press } = await open()
    expect(step()).toHaveTextContent('Flow')
    expect(flow()).toHaveFocus()
    expect(buttons()).toEqual(['Back to moves', 'Next'])

    await user.keyboard('5{Enter}')
    expect(step()).toHaveTextContent('Nodes')
    // The screen reader reads it, and a second Enter must not skip the step.
    expect(screen.getByText('Tap every node S can still reach.')).toHaveFocus()
    expect(buttons()).toEqual(['Back', 'Next'])

    await press('Next')
    expect(step()).toHaveTextContent('Cut')
    expect(screen.getByText('Tap the edges of the minimum cut.')).toHaveFocus()
    expect(buttons()).toEqual(['Back', 'Submit final answer'])

    await press('Back')
    await press('Back')
    expect(flow()).toHaveValue('5')
    expect(flow()).toHaveFocus()
    await press('Back to moves')
    expect(screen.getByRole('button', { name: 'Submit solution' })).toBeInTheDocument()
  })

  it('shows the moves nowhere, and adds nothing up', async () => {
    await open()
    expect(panel()).not.toHaveTextContent(/\d{2}|bottleneck|5/i)
    expect(flow()).toHaveValue('')
  })

  it('says what a flow may be, in its field', async () => {
    const { user } = await open()
    await user.keyboard('-1{Enter}')

    expect(screen.getByRole('alert')).toHaveTextContent('The maximum flow must be a whole number from 0 to 9,999.')
    expect(flow()).toBeInvalid()
    expect(flow()).toHaveAccessibleDescription('The maximum flow must be a whole number from 0 to 9,999.')
    expect(flow()).toHaveFocus()
    await user.clear(flow())
    await user.keyboard('5{Enter}')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('sums the answer up before it is sent', async () => {
    const { press, fill } = await open()
    await fill('05', ['2'], ['2 to T', 'S to 3', '2 to 3'])

    const summary = screen.getByRole('alertdialog', { name: 'Submit this answer?' })
    expect(summary).toHaveAccessibleDescription('Your moves are checked too.')
    expect(within(summary).getAllByRole('term').map(term => term.textContent)).toEqual(['Maximum flow', 'Reachable nodes', 'Cut edges'])
    expect(within(summary).getAllByRole('definition').map(value => value.textContent)).toEqual(['5', 'S, 2', 'S → 3, 2 → 3, 2 → T'])

    await press('Cancel')
    expect(screen.queryByText('Finished')).not.toBeInTheDocument()
    expect(buttons()).toEqual(['Back', 'Submit final answer'])
    expect(screen.getByRole('button', { name: 'Submit final answer' })).toHaveFocus()
    await press('Submit final answer')
    await press('Submit')
    expect(await screen.findByText('Finished')).toBeInTheDocument()
  })

  it('says "None" when no edge is chosen', async () => {
    const { fill } = await open()
    await fill('5', [], [])
    expect(screen.getAllByRole('definition').map(value => value.textContent)).toEqual(['5', 'S', 'None'])
  })

  it.each([
    ['a wrong flow', '4', ['2'], rightCut, 'The flow is not maximum.', 'Flow'],
    ['a wrong cut', '5', ['3'], rightCut, 'The cut is not a minimum cut.', 'Nodes'],
  ])('names only %s, and leads to it', async (_, value, nodes, edges, message, wrongStep) => {
    const { press, fill } = await open()
    await fill(value, nodes, edges)
    await press('Submit')

    expect(await screen.findByRole('alert')).toHaveTextContent(message)
    expect(panel()).toHaveFocus()
    expect(screen.queryByText('Tap the edges of the minimum cut.')).not.toBeInTheDocument()
    expect(buttons()).toEqual(['Back to moves', 'Edit answer'])

    await press('Edit answer')
    expect(step()).toHaveTextContent(wrongStep)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('leads back to the moves when one of them is wrong', async () => {
    const { press, fill } = await open(['S-2-T with a wrong number'])
    await fill('5', ['2'], rightCut)
    await press('Submit')

    expect(await screen.findByRole('alert')).toHaveTextContent('One of your moves is incorrect.')
    // The main button is the last one.
    expect(buttons()).toEqual(['Edit answer', 'Back to moves'])
    await press('Back to moves')
    expect(screen.getByRole('button', { name: 'Submit solution' })).toBeInTheDocument()
  })
})

describe('in a real round', () => {
  const question = () => screen.getByRole('alertdialog')

  it.each([
    ['the cost of a wrong answer', { count: 4, costPoints: true }, 'Your moves are checked too. A wrong answer costs 50 points.'],
    ['nothing about it once the most is lost', { count: 5, costPoints: true }, 'Your moves are checked too.'],
    ['nothing about it without penalties', { count: 1, costPoints: false }, 'Your moves are checked too.'],
  ])('says %s before the answer is sent', async (_, wrongAnswers, text) => {
    const { fill } = await open(undefined, { wrongAnswers })
    await fill('5', ['2'], rightCut)
    expect(within(question()).getByText(/^Your moves/)).toHaveTextContent(new RegExp(`^${text}$`))
  })

  it('counts the wrong answers next to the reason, and not before', async () => {
    const { press, fill } = await open(undefined, { wrongAnswers: { count: 2, costPoints: true } })
    expect(screen.queryByText(/Incorrect final submissions/)).not.toBeInTheDocument()
    await fill('4', ['2'], rightCut)
    await press('Submit')

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('The flow is not maximum.')
    expect(alert).toHaveTextContent('Incorrect final submissions: 2 (−100 pts)')
  })

  it('says on its button that an answer takes long', async () => {
    const { user } = await open(undefined, { saving: true })
    await user.keyboard('5{Enter}')
    expect(buttons()).toEqual(['Back', 'Saving…'])
  })
})
