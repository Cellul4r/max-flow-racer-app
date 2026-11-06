import { setupServer } from 'msw/node'

// Each story supplies its own handlers; unexpected requests fail tests.
export const server = setupServer()
