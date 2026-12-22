import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { HostLobbyPlayerResponseAvatar } from '@/api/generated/models'
import { AVATAR_METADATA } from './avatarMetadata'
import { PlayerAvatar } from './PlayerAvatar'

const ALL_AVATARS = Object.values(HostLobbyPlayerResponseAvatar)

describe('PlayerAvatar', () => {
  it('renders a decorative avatar for every backend avatar enum value', () => {
    expect(ALL_AVATARS).toHaveLength(8)
    for (const avatar of ALL_AVATARS) {
      const { unmount } = render(<PlayerAvatar avatar={avatar} />)
      const mark = screen.getByTestId(`player-avatar-${avatar}`)
      expect(mark).toHaveAttribute('aria-hidden', 'true')
      expect(mark.tagName.toLowerCase()).toBe('img')
      expect(mark).toHaveAttribute('src', `/avatars/${avatar.toLowerCase()}.webp`)
      expect(mark).toHaveAttribute('alt', '')
      unmount()
    }
  })

  it('maps each current backend enum key to its Brainrot x MaxFlow display name and future rename key', () => {
    expect(AVATAR_METADATA.CIRCLE.label).toBe('6-7 Node')
    expect(AVATAR_METADATA.CIRCLE.suggestedEnumKey).toBe('SIX_SEVEN_NODE')
    expect(AVATAR_METADATA.SQUARE.label).toBe('Sigma Bottleneck')
    expect(AVATAR_METADATA.SQUARE.suggestedEnumKey).toBe('SIGMA_BOTTLENECK')
    expect(AVATAR_METADATA.TRIANGLE.label).toBe('Mewing Sink')
    expect(AVATAR_METADATA.TRIANGLE.suggestedEnumKey).toBe('MEWING_SINK')
    expect(AVATAR_METADATA.DIAMOND.label).toBe('Aura Source')
    expect(AVATAR_METADATA.DIAMOND.suggestedEnumKey).toBe('AURA_SOURCE')
    expect(AVATAR_METADATA.PENTAGON.label).toBe('Backward Gremlin')
    expect(AVATAR_METADATA.PENTAGON.suggestedEnumKey).toBe('BACKWARD_GREMLIN')
    expect(AVATAR_METADATA.HEXAGON.label).toBe('Locked-In Racer')
    expect(AVATAR_METADATA.HEXAGON.suggestedEnumKey).toBe('LOCKED_IN_RACER')
    expect(AVATAR_METADATA.STAR.label).toBe('Turbo Flow Star')
    expect(AVATAR_METADATA.STAR.suggestedEnumKey).toBe('TURBO_FLOW_STAR')
    expect(AVATAR_METADATA.CROSS.label).toBe('Min-Cut Goblin')
    expect(AVATAR_METADATA.CROSS.suggestedEnumKey).toBe('MIN_CUT_GOBLIN')
  })
})
