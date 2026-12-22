import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import { server } from '@/test/server'
import { renderWithProviders, testOrigin, useTestApiOrigin } from '@/test/render'
import App from '@/App'

describe('theme toggle', () => {
  useTestApiOrigin()

  it('toggles dark and light mode from the host navbar and stores the choice', async () => {
    server.use(http.get(`${testOrigin}/api/game-configurations`, () => HttpResponse.json([])))
    const user = userEvent.setup()

    renderWithProviders(<App />, { route: '/host/games' })

    const toDark = await screen.findByRole('button', { name: 'Switch to dark mode' })
    expect(toDark.closest('header')).toContainElement(screen.getByRole('link', { name: 'MaxFlow Racer' }))
    expect(document.documentElement).not.toHaveClass('dark')

    await user.click(toDark)
    expect(document.documentElement).toHaveClass('dark')
    expect(localStorage.getItem('mfr-theme')).toBe('dark')

    const toLight = screen.getByRole('button', { name: 'Switch to light mode' })
    await user.click(toLight)
    expect(document.documentElement).not.toHaveClass('dark')
    expect(localStorage.getItem('mfr-theme')).toBe('light')
    expect(screen.getByRole('button', { name: 'Switch to dark mode' })).toBeInTheDocument()
  })
})
