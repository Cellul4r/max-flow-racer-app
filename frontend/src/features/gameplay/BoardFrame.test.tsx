import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { expect, it } from 'vitest'
import { BoardFrame } from './BoardFrame'

it('has a place for a timer in its bar, and closes the menu when an item says so', async () => {
  const user = userEvent.setup()
  render(
    <MemoryRouter>
      <BoardFrame
        title="Round 2" mode="Guided" timer={<span>04:59</span>} tools={null} moves={null}
        menu={close => <button onClick={close}>Start again</button>}
        board={null} legend={null} editor={null} more={null}
      />
    </MemoryRouter>,
  )

  expect(within(screen.getByRole('banner')).getByText('04:59')).toBeInTheDocument()
  expect(screen.getByRole('heading', { level: 1, name: 'Round 2' })).toBeInTheDocument()
  await user.click(screen.getByRole('button', { name: 'Menu' }))
  await user.click(screen.getByRole('button', { name: 'Start again' }))
  expect(screen.queryByRole('button', { name: 'Start again' })).not.toBeInTheDocument()
})

it('is back on the menu button before an item opens a question, so the question can return there', async () => {
  let focused: Element | null = null
  render(
    <MemoryRouter>
      <BoardFrame
        title="Round 2" mode="Guided" tools={null} moves={null}
        menu={close => <button onClick={() => { close(); focused = document.activeElement }}>Start again</button>}
        board={null} legend={null} editor={null} more={null}
      />
    </MemoryRouter>,
  )
  await userEvent.click(screen.getByRole('button', { name: 'Menu' }))
  await userEvent.click(screen.getByRole('button', { name: 'Start again' }))
  expect(focused).toBe(screen.getByRole('button', { name: 'Menu' }))
})

it('has no way out of a real round by accident: no menu, and a logo that is not a link', () => {
  render(
    <MemoryRouter>
      <BoardFrame
        title="Round 2" longTitle="Round 2 of 3" mode="Guided" tools={null} moves={null} notice={<p>Connection lost</p>}
        board={null} legend={null} editor={null} more={null}
      />
    </MemoryRouter>,
  )

  expect(screen.queryByRole('link')).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Menu' })).not.toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Switch to dark mode' })).toBeInTheDocument()
  expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Round 2 of 3')
  expect(screen.getByText('Connection lost')).toBeInTheDocument()
  expect(document.title).toBe('Round 2 · MaxFlow Racer')
})
