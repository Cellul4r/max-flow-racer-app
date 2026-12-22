import { describe, expect, it } from 'vitest'
import { joinAddressDisplay, joinLink } from './format'

const page = { protocol: 'https:', host: '192.168.1.20:5173' }

describe('the join address', () => {
  it.each([
    [undefined, '192.168.1.20:5173/join', 'https://192.168.1.20:5173/join?pin=042719'],
    ['race.example.com', 'race.example.com/join', 'https://race.example.com/join?pin=042719'],
    ['https://race.example.com/', 'race.example.com/join', 'https://race.example.com/join?pin=042719'],
    ['http://localhost:5173', 'localhost:5173/join', 'http://localhost:5173/join?pin=042719'],
    ['https://race.example.com/join', 'race.example.com/join', 'https://race.example.com/join?pin=042719'],
  ])('for VITE_PUBLIC_JOIN_URL %s shows %s and links to %s', (configured, shown, link) => {
    expect(joinAddressDisplay(configured, page)).toBe(shown)
    expect(joinLink('042719', configured, page)).toBe(link)
  })
})
