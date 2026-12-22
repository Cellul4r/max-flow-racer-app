import { describe, expect, it } from 'vitest'
import { backendOrigin } from './phoneOrigin'

describe('backendOrigin', () => {
  it("turns this site's own https origin into the http one the backend compares with", () => {
    expect(backendOrigin('https://192.168.1.20:5173', '192.168.1.20:5173')).toBe('http://192.168.1.20:5173')
  })

  it.each([
    ['another site', 'https://evil.example', '192.168.1.20:5173'],
    ['another port', 'https://192.168.1.20:9999', '192.168.1.20:5173'],
    ['a longer address that starts the same', 'https://192.168.1.20:51730', '192.168.1.20:5173'],
    ['no origin', undefined, '192.168.1.20:5173'],
    ['no host', 'https://192.168.1.20:5173', undefined],
  ])('leaves %s alone, so the backend still refuses it', (_, origin, host) => {
    expect(backendOrigin(origin, host)).toBe(origin)
  })
})
